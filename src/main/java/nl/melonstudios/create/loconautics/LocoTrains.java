package nl.melonstudios.create.loconautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.init.SoundInit;

import javax.annotation.Nullable;
import java.util.Map;

/**
 * The Loconautics port's hooks into our trains (called from EntityContraptionTrain). Based on Create: Loconautics by
 * Lycoris (MIT): AnalogControllerBlockEntity / TrainHorn (driving + horn), TrainBrakes (handbrakes), KnuckleConnectionManager
 * / KnuckleRailCoupler (couplers snap together when they touch, the coupled car is pulled along its own track) and
 * SmokestackExhaust. Their versions push Sable rigid bodies; ours move our rail-following trains directly.
 */
public final class LocoTrains {
    private LocoTrains() { }

    /** a TE that wants to know about the train it rides on (gauges, controller lever) */
    public interface Part {
        void trainTick(EntityContraptionTrain train);
    }

    // ------------------------------------------------------------------ every tick, both sides
    public static void tick(EntityContraptionTrain t) {
        LocoState s = t.loco;
        if (!s.scanned) scan(t);
        for (TileEntity te : s.parts) ((Part) te).trainTick(t);
        if (t.world.isRemote) { smoke(t); return; }
        s.odometer += t.speed;
        // driver keys (Analog Controller): hold W/S to move the lever a notch at a time, space = brake, sprint = horn
        if (++s.keyAge > 10) s.keys = 0;
        int before = s.notch;
        int dir = (s.keys & LocoState.KEY_UP) != 0 ? 1 : (s.keys & LocoState.KEY_DOWN) != 0 ? -1 : 0;
        if (dir == 0) s.ramp = 0;
        else if (s.ramp-- <= 0) {
            s.notch = Math.max(-LocoState.MAX_NOTCH, Math.min(LocoState.MAX_NOTCH, s.notch + dir));
            s.ramp = s.notch != 0 && Integer.signum(s.notch) != dir ? 2 : 4;   // pulling back towards 0 is quicker
        }
        s.brakeKey = (s.keys & LocoState.KEY_BRAKE) != 0;
        if (s.hornCooldown > 0) s.hornCooldown--;
        if ((s.keys & LocoState.KEY_HORN) != 0 && s.hornCooldown == 0) {
            t.world.playSound(null, t.posX, t.posY, t.posZ, SoundInit.block_whistle_low, SoundCategory.BLOCKS, 2.0F, 0.8F);
            s.hornCooldown = 24;
        }
        s.handbrakesOn = 0;
        for (BlockPos p : s.handbrakes) {
            IBlockState b = t.contraption.blocks.get(p);
            if (b != null && b.getBlock() instanceof LocoBlocks.Handbrake && b.getValue(LocoBlocks.Handbrake.POWERED)) s.handbrakesOn++;
        }
        if (s.leader == null && t.ticksExisted % 10 == 0) consist(t);   // handbrakes on the cars we pull count for us
        // brake cylinder: fills while the train is being slowed down, bleeds off when released
        boolean braking = s.brakeKey || s.handbrakesOn > 0 || s.consistHand > 0 || t.speed < s.lastSpeed - EntityContraptionTrain.ACCEL * 0.75;
        s.brake = braking ? Math.min(1F, s.brake + 0.12F) : Math.max(0F, s.brake - 0.04F);
        s.lastSpeed = t.speed;
        if (s.notch != before) t.syncNow();
        if (!s.couplers.isEmpty() && t.speed > 0 && t.ticksExisted % 2 == 0) tryCouple(t);
    }

    /** sum handbrakes + blocks of every car coupled behind/in front of this lead train (chains included) */
    private static void consist(EntityContraptionTrain t) {
        int hand = t.loco.handbrakesOn, blocks = t.loco.blockCount;
        java.util.Set<EntityContraptionTrain> seen = new java.util.HashSet<>();
        java.util.ArrayDeque<EntityContraptionTrain> todo = new java.util.ArrayDeque<>();
        todo.add(t);
        seen.add(t);
        while (!todo.isEmpty() && seen.size() < 64) {
            EntityContraptionTrain c = todo.poll();
            for (EntityContraptionTrain o : t.world.getEntitiesWithinAABB(EntityContraptionTrain.class, c.getEntityBoundingBox().grow(32)))
                if (!seen.contains(o) && c.getUniqueID().equals(o.loco.leader)) {
                    seen.add(o);
                    todo.add(o);
                    hand += o.loco.handbrakesOn;
                    blocks += o.loco.blockCount;
                }
        }
        t.loco.consistHand = hand - t.loco.handbrakesOn;
        t.loco.consistBlocks = blocks;
    }

    private static void scan(EntityContraptionTrain t) {
        LocoState s = t.loco;
        s.scanned = true;
        s.blockCount = Math.max(1, t.contraption.blocks.size());
        Vec3d f0 = t.assemblyForward();
        for (Map.Entry<BlockPos, IBlockState> e : t.contraption.blocks.entrySet()) {
            IBlockState b = e.getValue();
            if (b.getBlock() instanceof LocoBlocks.AnalogController) {
                s.analog = true;
                EnumFacing f = b.getValue(LocoBlocks.FACING);
                s.notchSign = f.getFrontOffsetX() * f0.x + f.getFrontOffsetZ() * f0.z < 0 ? -1 : 1;
            } else if (b.getBlock() instanceof LocoBlocks.Coupler) s.couplers.add(e.getKey());
            else if (b.getBlock() == LocoInit.SMOKESTACK) s.smokestacks.add(e.getKey());
            else if (b.getBlock() instanceof LocoBlocks.Handbrake) s.handbrakes.add(e.getKey());
        }
        for (TileEntity te : t.contraption.tileEntities.values()) if (te instanceof Part) s.parts.add(te);
    }

    /** centre of a contraption block in the world (yaw only; pitch on slopes is ignored) */
    static Vec3d world(EntityContraptionTrain t, Vec3d local) {
        double r = Math.toRadians(t.theta), c = Math.cos(r), sn = Math.sin(r);
        return new Vec3d(t.posX + local.x * c + local.z * sn, t.posY + local.y, t.posZ - local.x * sn + local.z * c);
    }

    /** the tip of a coupler: half a block out of its block, the way it points */
    static Vec3d tip(EntityContraptionTrain t, BlockPos local) {
        IBlockState b = t.contraption.blocks.get(local);
        EnumFacing f = b != null && b.getBlock() instanceof LocoBlocks.Coupler ? b.getValue(LocoBlocks.FACING) : EnumFacing.NORTH;
        return world(t, new Vec3d(local).addVector(f.getFrontOffsetX() * 0.5, 0, f.getFrontOffsetZ() * 0.5));
    }

    // ------------------------------------------------------------------ smokestacks puff harder the more notch / speed
    private static void smoke(EntityContraptionTrain t) {
        LocoState s = t.loco;
        if (s.smokestacks.isEmpty()) return;
        double work = Math.max(t.speed / EntityContraptionTrain.TOP_SPEED, s.analog ? Math.abs(s.notch) / (double) LocoState.MAX_NOTCH : 0);
        for (BlockPos p : s.smokestacks) {
            if (t.world.rand.nextFloat() > 0.15 + work * 0.85) continue;
            Vec3d w = world(t, new Vec3d(p).addVector(0, 0.6, 0));
            t.world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, w.x, w.y, w.z, 0, 0.05 + work * 0.12, 0);
            if (work > 0.5) t.world.spawnParticle(EnumParticleTypes.CLOUD, w.x, w.y + 0.2, w.z, 0, 0.08, 0);
        }
    }

    // ------------------------------------------------------------------ couplers
    private static void tryCouple(EntityContraptionTrain t) {
        for (EntityContraptionTrain o : t.world.getEntitiesWithinAABB(EntityContraptionTrain.class, t.getEntityBoundingBox().grow(24))) {
            if (o == t || o.contraption == null || o.loco.couplers.isEmpty() || t.loco.coupledWith(t.getUniqueID(), o)) continue;
            if (o.getUniqueID().equals(t.loco.apart) || t.getUniqueID().equals(o.loco.apart)) {   // just let go of each other
                double near = Double.MAX_VALUE;
                for (BlockPos a : t.loco.couplers) for (BlockPos b : o.loco.couplers) near = Math.min(near, tip(t, a).squareDistanceTo(tip(o, b)));
                if (near > 1.5 * 1.5) t.loco.apart = o.loco.apart = null;
                continue;
            }
            for (BlockPos a : t.loco.couplers) for (BlockPos b : o.loco.couplers) {
                Vec3d ta = tip(t, a), tb = tip(o, b);
                if (ta.squareDistanceTo(tb) > 1.0) continue;
                // the driven one (or the one that ran into the other) leads; a train follows at most one other
                EntityContraptionTrain lead = t, follow = o;
                BlockPos lc = a, fc = b;
                if (o.hasControls() && !t.hasControls() || follow.loco.leader != null) { lead = o; follow = t; lc = b; fc = a; }
                if (follow.loco.leader != null || inChain(lead, follow)) continue;
                follow.loco.leader = lead.getUniqueID();
                follow.loco.mine = fc;
                follow.loco.theirs = lc;
                follow.loco.rest = Math.max(0.3, Math.sqrt(ta.squareDistanceTo(tb)));
                follow.loco.lostTicks = 0;
                t.world.playSound(null, ta.x, ta.y, ta.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.5F, 1.6F);
                follow.syncNow();
                return;
            }
        }
    }

    /**
     * both trains carry couplers and ours are still apart: let the train roll on until the tips touch (tryCouple) instead
     * of the bogey look-ahead stopping it 2-4 blocks short, which made coupling impossible at walking pace
     */
    public static boolean closingOnCoupler(EntityContraptionTrain t, EntityContraptionTrain o) {
        if (t.loco.couplers.isEmpty() || o.loco.couplers.isEmpty() || o.contraption == null) return false;
        if (o.loco.leader != null && t.loco.leader != null) return false;   // tryCouple would refuse: keep the normal stop
        if (o.getUniqueID().equals(t.loco.apart) || t.getUniqueID().equals(o.loco.apart)) return false;
        Vec3d head = t.pathPoint(0);
        double best = Double.MAX_VALUE;
        for (BlockPos a : t.loco.couplers) {
            Vec3d ta = tip(t, a);
            if (ta.squareDistanceTo(head.x, ta.y, head.z) > 4 * 4) continue;   // only a coupler on our leading end
            for (BlockPos b : o.loco.couplers) best = Math.min(best, ta.squareDistanceTo(tip(o, b)));
        }
        return best < 6 * 6 && best > 0.3 * 0.3;
    }

    /** would `follow` end up leading itself (lead is already somewhere behind follow)? */
    private static boolean inChain(EntityContraptionTrain lead, EntityContraptionTrain follow) {
        EntityContraptionTrain c = lead;
        for (int i = 0; i < 64 && c != null; i++) {
            if (c == follow) return true;
            c = c.loco.leader == null ? null : find(c.world, c, c.loco.leader);
        }
        return false;
    }

    @Nullable
    static EntityContraptionTrain find(World w, EntityContraptionTrain near, java.util.UUID id) {
        for (EntityContraptionTrain o : w.getEntitiesWithinAABB(EntityContraptionTrain.class, near.getEntityBoundingBox().grow(64)))
            if (o.getUniqueID().equals(id)) return o;
        return null;
    }

    static void uncouple(EntityContraptionTrain follower, @Nullable EntityPlayer by) {
        if (follower.loco.leader == null) return;
        EntityContraptionTrain lead = find(follower.world, follower, follower.loco.leader);
        follower.loco.apart = follower.loco.leader;                    // otherwise the touching tips re-couple at once
        if (lead != null) lead.loco.apart = follower.getUniqueID();
        follower.loco.leader = null;
        follower.speed = 0;
        follower.world.playSound(null, follower.posX, follower.posY, follower.posZ, SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 0.8F, 0.7F);
        if (by != null) by.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Uncoupled"), true);
        follower.syncNow();
    }

    // ------------------------------------------------------------------ server: followers + handbrakes take over the tick
    /** true = this tick is handled here (a coupled car being pulled/pushed, or an autopilot train held by its handbrakes) */
    public static boolean serverHold(EntityContraptionTrain t) {
        LocoState s = t.loco;
        if (s.leader != null) { follow(t); return true; }
        // a car with a coupler but no controls and no schedule is a wagon: it waits to be picked up instead of
        // driving off on its own like our autopilot trains do
        boolean wagon = !s.couplers.isEmpty() && !t.hasControls() && t.schedule.isEmpty();
        if ((s.handbrakesOn > 0 || wagon) && !t.hasControls()) {
            if (t.speed > 0) {
                t.speed = Math.max(0, t.speed - Math.max(s.brakeDecel(), EntityContraptionTrain.ACCEL / 2));
                if (t.speed > 0) t.advance(t.speed);
                t.syncNow();
            }
            return true;
        }
        return false;
    }

    /** one of the cars we push is jammed against the end of the track: the leader stops dead (no driving through it) */
    public static boolean pushingJammed(EntityContraptionTrain t) {
        Vec3d fwd = t.pathPoint(0).subtract(t.pathPoint(-0.5));
        for (EntityContraptionTrain o : t.world.getEntitiesWithinAABB(EntityContraptionTrain.class, t.getEntityBoundingBox().grow(32)))
            if (o != t && o.loco.jammed && t.getUniqueID().equals(o.loco.leader)
                    && fwd.dotProduct(tip(o, o.loco.mine).subtract(t.pathPoint(0))) > 0) return true;   // only when heading into it
        return false;
    }

    /** move along our own track so our coupler stays `rest` away from the leader's (pulled or pushed) */
    private static void follow(EntityContraptionTrain t) {
        LocoState s = t.loco;
        EntityContraptionTrain lead = find(t.world, t, s.leader);
        if (lead == null || lead.contraption == null) {
            t.speed = 0;
            if (++s.lostTicks > 100) uncouple(t, null);
            return;
        }
        s.lostTicks = 0;
        Vec3d me = tip(t, s.mine), them = tip(lead, s.theirs), gap = them.subtract(me);
        double d = gap.lengthVector(), err = d - s.rest;
        if (err > 4) { uncouple(t, null); return; }                     // torn apart (derailed leader, track gone)
        Vec3d fwd = t.pathPoint(0).subtract(t.pathPoint(-0.5));
        double c = d < 1e-4 || fwd.lengthSquared() < 1e-6 ? 1 : fwd.normalize().dotProduct(gap.scale(1 / d));
        if (Math.abs(c) < 0.25) c = c < 0 ? -0.25 : 0.25;               // coupler sideways to our track (tight curve)
        double m = Math.max(-0.7, Math.min(0.7, err / c));                // moving forward by m closes the gap by ~m*c
        boolean pushed = err < -0.005;                                    // leader closing in on us (whichever way we face)
        if (m < -0.005) { t.turnAround(); m = -m; t.syncNow(); }
        boolean blocked = pushed && pushingJammed(t);                    // a car further down the chain is stuck
        double moved = m > 0.005 && !blocked ? t.advance(m) : 0;
        if (moved <= 0) t.speed = 0;
        // shoved against the end of the track; stays set while the leader stands still, cleared once we get pulled
        s.jammed = pushed ? moved < m - 0.01 : m <= 0.005 && s.jammed;
        s.notch = lead.loco.notch;
        if (t.ticksExisted % 5 == 0) t.syncNow();
    }

    // ------------------------------------------------------------------ clicking cab blocks on a moving train
    static void click(EntityPlayer p, EntityContraptionTrain t, BlockPos local) {
        IBlockState b = t.contraption.blocks.get(local);
        if (b == null) return;
        if (b.getBlock() instanceof LocoBlocks.Coupler) {
            if (local.equals(t.loco.mine)) { uncouple(t, p); return; }
            for (EntityContraptionTrain o : t.world.getEntitiesWithinAABB(EntityContraptionTrain.class, t.getEntityBoundingBox().grow(24)))
                if (t.getUniqueID().equals(o.loco.leader) && local.equals(o.loco.theirs)) { uncouple(o, p); return; }
            p.sendStatusMessage(new TextComponentString(TextFormatting.GRAY + "Not coupled - drive into another train's coupler"), true);
        } else if (b.getBlock() instanceof LocoBlocks.Handbrake) {
            boolean on = !b.getValue(LocoBlocks.Handbrake.POWERED);
            t.contraption.blocks.put(local, b.withProperty(LocoBlocks.Handbrake.POWERED, on));
            t.world.playSound(null, t.posX, t.posY, t.posZ, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.6F, on ? 0.6F : 0.5F);
            p.sendStatusMessage(new TextComponentString(on ? TextFormatting.RED + "Handbrake on" : TextFormatting.GREEN + "Handbrake off"), true);
        }
    }
}
