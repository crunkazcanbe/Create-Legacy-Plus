package nl.melonstudios.create.loconautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.init.SoundInit;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.network.MessageStartPiloting;
import org.valkyrienskies.mod.common.network.MessageStopPiloting;
import org.valkyrienskies.mod.common.piloting.ITileEntityPilotable;
import org.valkyrienskies.mod.common.piloting.PilotControlsMessage;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Loconautics part 2: the driver's seat at an Analog Controller on a physics car, and the Creative Train Relocator. */
public final class PhysParts {
    private PhysParts() { }

    /** Valkyrien Skies pilot keys (PilotControlsMessage bits) */
    static final int UP = 1, DOWN = 2, FORWARD = 4, BACK = 8, LEFT = 16, RIGHT = 32, SPRINT = 64;

    // ================================================================== driver's seat
    /** sit down behind the controller: VS mounts the player on the ship and sends us the pilot keys */
    static void mount(World w, BlockPos pos, EntityPlayer p, PhysicsObject ship) {
        net.minecraft.tileentity.TileEntity te = w.getTileEntity(pos);
        if (!(te instanceof ControllerTE) || p.isRiding()) return;
        // VS hands us the player in ship space here; mounting needs world coordinates (as its own chairs do)
        Vector3d pp = new Vector3d(p.posX, p.posY, p.posZ);
        ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(pp, TransformType.SUBSPACE_TO_GLOBAL);
        p.posX = pp.x; p.posY = pp.y; p.posZ = pp.z;
        EnumFacing f = w.getBlockState(pos).getValue(LocoBlocks.FACING);
        Vector3d seat = new Vector3d(pos.getX() + 0.5 - f.getFrontOffsetX() * 0.9, pos.getY(), pos.getZ() + 0.5 - f.getFrontOffsetZ() * 0.9);
        ValkyrienUtils.fixEntityToShip(p, seat, ship);
        ((ControllerTE) te).setPilotEntity(p);
        ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(pp, TransformType.GLOBAL_TO_SUBSPACE);
        p.posX = pp.x; p.posY = pp.y; p.posZ = pp.z;
        LocoPhys.say(p, TextFormatting.GOLD + "Driving: W/S notch, Space brake, A/D train brake handle, X emergency, Ctrl horn, Shift leaves");
    }

    /**
     * The Analog Controller's tile when VS is installed (same registry id): on a physics car it is a VS pilot seat.
     * W / S move the lever a notch at a time (Loconautics AnalogControllerBlockEntity ramping), Space applies the air
     * brake while held, X is the emergency brake, Ctrl sounds the horn. The notch stays where you left it.
     */
    public static class ControllerTE extends LocoBlocks.ControllerTE implements ITileEntityPilotable {
        @Nullable volatile UUID pilot;
        volatile int keys;
        boolean brakeKey, emergency;
        /** the driver's automatic brake handle (A / D): Release / Service / Full Service / Emergency, same as a Brake Lever */
        int autoBrake;
        private int ramp, horn, lastKeys;

        @Override
        public void update() {
            super.update();
            if (this.world.isRemote) return;
            if (this.pilot == null) { this.brakeKey = this.emergency = false; return; }
            EntityPlayer p = this.getPilotEntity();
            PhysicsObject ship = LocoPhys.ship(this.world, this.pos);
            if (p == null || !p.isRiding() || ship == null) {
                if (p != null && ship == null) p.dismountRidingEntity();
                this.setPilotEntity(null);
                return;
            }
            int k = this.keys, before = this.notch;
            int dir = (k & FORWARD) != 0 ? 1 : (k & BACK) != 0 ? -1 : 0;
            if (dir == 0) this.ramp = 0;
            else if (this.ramp-- <= 0) {
                this.notch = Math.max(-LocoState.MAX_NOTCH, Math.min(LocoState.MAX_NOTCH, this.notch + dir));
                this.ramp = this.notch != 0 && Integer.signum(this.notch) != dir ? 2 : 4;
            }
            this.brakeKey = (k & UP) != 0;
            this.emergency = (k & DOWN) != 0;
            int step = (k & RIGHT) != 0 && (this.lastKeys & RIGHT) == 0 ? 1 : (k & LEFT) != 0 && (this.lastKeys & LEFT) == 0 ? -1 : 0;
            this.lastKeys = k;
            if (step != 0) this.brakeHandle(Math.max(0, Math.min(3, this.autoBrake + step)), p, ship);
            if (this.horn > 0) this.horn--;
            if ((k & SPRINT) != 0 && this.horn == 0) {
                Vector3d hp = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 1, this.pos.getZ() + 0.5);
                ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(hp, TransformType.SUBSPACE_TO_GLOBAL);
                this.world.playSound(null, hp.x, hp.y, hp.z, SoundInit.block_whistle_low, SoundCategory.BLOCKS, 2.0F, 0.8F);
                this.horn = 24;
            }
            if (this.notch != before) {
                this.sync();
                this.world.playSound(null, p.posX, p.posY, p.posZ, net.minecraft.init.SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.3F, 0.6F + Math.abs(this.notch) / 30F);
            }
            if (this.world.getTotalWorldTime() % 4 == 0) this.hud(p, ship);
        }

        /** A / D from the seat: move the brake handle; every Brake Lever on the train follows it */
        private void brakeHandle(int n, EntityPlayer p, PhysicsObject ship) {
            this.autoBrake = n;
            PhysTrain t = LocoPhys.TRAINS.get(ship.getUuid());
            if (t != null) for (PhysTrain c : t.consistCars()) for (BlockPos lp : c.levers) {
                IBlockState s = this.world.getBlockState(lp);
                if (s.getBlock() instanceof LocoBlocks.BrakeLever && s.getValue(LocoBlocks.BrakeLever.POSITION) != n)
                    this.world.setBlockState(lp, s.withProperty(LocoBlocks.BrakeLever.POSITION, n), 3);
            }
            this.world.playSound(null, p.posX, p.posY, p.posZ, n == 3 ? net.minecraft.init.SoundEvents.BLOCK_PISTON_CONTRACT : net.minecraft.init.SoundEvents.BLOCK_LEVER_CLICK,
                    SoundCategory.BLOCKS, 0.6F, 0.5F + n * 0.15F);
            p.sendMessage(new net.minecraft.util.text.TextComponentString((n == 0 ? TextFormatting.GREEN : n == 3 ? TextFormatting.DARK_RED : TextFormatting.RED)
                    + "Train brake: " + LocoBlocks.BrakeLever.NAMES[n]));
        }

        private void hud(EntityPlayer p, PhysicsObject ship) {
            PhysTrain t = LocoPhys.TRAINS.get(ship.getUuid());
            if (t == null) return;
            double kmh = Math.abs(t.speed) * 3.6;
            int bars = (int) Math.round(t.brake * 5);
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 5; i++) b.append(i < bars ? '▌' : '·');
            String warn = "";
            int der = 0;
            for (PhysTrain c : t.consistCars()) der += c.derailed();
            if (der > 0) warn = TextFormatting.RED + " | DERAILED";
            else if (t.worstFlange > 0.7) warn = TextFormatting.RED + " | FLANGE " + Math.round(t.worstFlange * 100) + "%";
            else if (t.worstFlange > 0.4) warn = TextFormatting.YELLOW + " | flange " + Math.round(t.worstFlange * 100) + "%";
            double adv = Double.MAX_VALUE;
            for (PhysTrain c : t.consistCars()) adv = Math.min(adv, c.advice);
            if (der == 0 && adv < 1e6) warn += (Math.abs(t.speed) > adv ? TextFormatting.RED + " | SLOW " : TextFormatting.YELLOW + " | max ")
                    + Math.round(adv * 3.6) + " km/h";
            if (this.autoBrake > 0) warn += TextFormatting.RED + " | " + LocoBlocks.BrakeLever.NAMES[this.autoBrake];
            LocoPhys.say(p, String.format(Locale.ROOT, "%sNotch %s%d %s| %s%.1f km/h %s| %sBrake %s %.1f bar %s| %s%.0f kN %s| %d cars%s",
                    TextFormatting.GOLD, this.notch > 0 ? "+" : "", this.notch, TextFormatting.GRAY, TextFormatting.AQUA, kmh, TextFormatting.GRAY,
                    t.brake > 0.05 ? TextFormatting.RED : TextFormatting.GRAY, b, t.brake * 3.8, TextFormatting.GRAY,
                    TextFormatting.GREEN, consistTraction(t), TextFormatting.GRAY, t.consistCars().size(), warn));
        }

        private static double consistTraction(PhysTrain t) {
            double s = 0;
            for (PhysTrain c : t.consistCars()) s += c.tractionKn;
            return s;
        }

        @Override
        public void onPilotControlsMessage(PilotControlsMessage message, EntityPlayerMP sender) {
            if (sender.getUniqueID().equals(this.pilot)) this.keys = message.getUsedControls();
        }

        @Nullable
        @Override
        public EntityPlayer getPilotEntity() { return this.pilot == null || this.world == null ? null : this.world.getPlayerEntityByUUID(this.pilot); }

        @Override
        public void setPilotEntity(@Nullable EntityPlayer player) {
            if (this.world != null && !this.world.isRemote) {
                EntityPlayer old = this.getPilotEntity();
                if (old instanceof EntityPlayerMP && old != player) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStopPiloting(this.pos), (EntityPlayerMP) old);
                if (player instanceof EntityPlayerMP) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStartPiloting(this.pos), (EntityPlayerMP) player);
            }
            this.pilot = player == null ? null : player.getUniqueID();
            this.keys = 0;
        }

        @Override
        public void playerWantsToStopPiloting(EntityPlayer player) {
            if (player == this.getPilotEntity()) {
                this.setPilotEntity(null);
                player.dismountRidingEntity();
            }
        }

        @Nullable
        @Override
        public PhysicsObject getParentPhysicsEntity() { return LocoPhys.ship(this.world, this.pos); }

        @Override
        public void onBlockBroken() {
            EntityPlayer p = this.getPilotEntity();
            if (p != null) p.dismountRidingEntity();
            this.setPilotEntity(null);
        }

        @Override
        public void onStartTileUsage() { }

        @Override
        public void onStopTileUsage() { }
    }

    // ================================================================== Creative Train Relocator
    /**
     * creative_train_relocator (Loconautics): right-click a physics car to pick its train (every coupled car), then
     * right-click a straight track block: the train is lifted there, upright, lined up along the track in the same
     * order, put back on the rails (derailments cleared) and stopped. Sneak + right-click the air to forget the pick.
     */
    public static class Relocator extends Item {
        public Relocator() { this.setMaxStackSize(1); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (w.isRemote) return EnumActionResult.SUCCESS;
            ItemStack stack = p.getHeldItem(hand);
            PhysicsObject ship = LocoPhys.ship(w, pos);
            if (ship != null) {
                PhysTrain t = LocoPhys.TRAINS.get(ship.getUuid());
                if (t == null) { LocoPhys.say(p, TextFormatting.RED + "Not a physics train car"); return EnumActionResult.SUCCESS; }
                NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
                tag.setUniqueId("Car", t.id);
                stack.setTagCompound(tag);
                LocoPhys.say(p, TextFormatting.GOLD + "Picked a train of " + t.consistCars().size() + " car(s) - now right-click a straight track block");
                return EnumActionResult.SUCCESS;
            }
            IBlockState s = w.getBlockState(pos);
            if (!(s.getBlock() instanceof BlockTrack)) { LocoPhys.say(p, TextFormatting.GRAY + "Right-click a physics car, then a straight track block"); return EnumActionResult.SUCCESS; }
            UUID id = stack.hasTagCompound() && stack.getTagCompound().hasUniqueId("Car") ? stack.getTagCompound().getUniqueId("Car") : null;
            PhysTrain t = id == null ? null : LocoPhys.TRAINS.get(id);
            if (t == null || t.ship == null) t = nearest(w, pos);   // nothing picked: the nearest physics car (and its train)
            if (t == null) { LocoPhys.say(p, TextFormatting.RED + "Pick a train first (right-click one of its cars)"); return EnumActionResult.SUCCESS; }
            int[] res = relocate(t, pos, s.getValue(BlockTrack.AXIS));
            LocoPhys.say(p, res[1] == 0 ? TextFormatting.GOLD + "Moved " + res[0] + " car(s) onto the track"
                    : TextFormatting.YELLOW + "Moved " + res[0] + " car(s); " + res[1] + " bogey(s) found no straight track under them");
            w.playSound(null, pos, net.minecraft.init.SoundEvents.ENTITY_ENDERMEN_TELEPORT, SoundCategory.PLAYERS, 0.6F, 1.2F);
            return EnumActionResult.SUCCESS;
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer p, EnumHand hand) {
            ItemStack stack = p.getHeldItem(hand);
            if (p.isSneaking() && stack.hasTagCompound()) {
                stack.getTagCompound().removeTag("CarMost");
                stack.getTagCompound().removeTag("CarLeast");
                if (!w.isRemote) LocoPhys.say(p, TextFormatting.GRAY + "Pick cleared");
                return new ActionResult<>(EnumActionResult.SUCCESS, stack);
            }
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }

        @Override
        public boolean hasEffect(ItemStack stack) { return stack.hasTagCompound() && stack.getTagCompound().hasUniqueId("Car"); }

        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag flag) {
            tip.add(TextFormatting.GRAY + "Right-click a physics car, then a straight track block:");
            tip.add(TextFormatting.GRAY + "the whole train is put back on the rails there");
            tip.add(TextFormatting.DARK_GRAY + "Sneak + right-click the air to clear the pick");
        }
    }

    @Nullable
    static PhysTrain nearest(World w, BlockPos pos) {
        PhysTrain best = null;
        double bd = 160 * 160;
        for (PhysTrain t : LocoPhys.TRAINS.values()) {
            if (t.world != w || t.ship == null || t.bogeys.length == 0) continue;
            ShipTransform st = t.ship.getShipTransformationManager().getCurrentTickTransform();
            if (st == null) continue;
            double d = pos.distanceSq(st.getPosX(), st.getPosY(), st.getPosZ());
            if (d < bd) { bd = d; best = t; }
        }
        return best;
    }

    /** returns {cars moved, bogeys without track under them} */
    static int[] relocate(PhysTrain hubCar, BlockPos cell, EnumFacing.Axis axis) {
        // the clicked car keeps the way it points; every coupled car then follows its coupling, coupler facing
        // coupler a hair apart, down the chain (so even a tangled pile comes out in the right order and the right way round)
        ShipTransform ht = hubCar.ship.getShipTransformationManager().getCurrentTickTransform();
        Vector3d hubAxisW = axisOf(hubCar);
        ht.transformDirection(hubAxisW, TransformType.SUBSPACE_TO_GLOBAL);
        hubAxisW.y = 0;
        if (hubAxisW.lengthSquared() < 1e-6) hubAxisW.set(1, 0, 0);
        Vector3d e = new Vector3d(axis == EnumFacing.Axis.X ? 1 : 0, 0, axis == EnumFacing.Axis.Z ? 1 : 0);
        Vector3d r0 = new Vector3d(cell.getX() + 0.5, cell.getY() + 1.0, cell.getZ() + 0.5);
        Map<PhysTrain, Quaterniond> rot = new HashMap<>();
        Map<PhysTrain, Vector3d> mids = new HashMap<>();
        java.util.ArrayDeque<PhysTrain> todo = new java.util.ArrayDeque<>();
        Vector3d hubTarget = new Vector3d(e).mul(e.dot(hubAxisW) < 0 ? -1 : 1);
        rot.put(hubCar, yawTo(axisOf(hubCar), hubTarget));
        mids.put(hubCar, new Vector3d(r0));
        todo.add(hubCar);
        while (!todo.isEmpty()) {
            PhysTrain a = todo.poll();
            Quaterniond qa = rot.get(a);
            Vector3d ma = mid(a);
            for (PhysTrain.Link l : a.links) {
                PhysTrain b = l.other;
                if (rot.containsKey(b) || b.ship == null || b.bogeys.length == 0) continue;
                Vector3d fa = vec(l.mineF);
                qa.transform(fa);                                       // my coupler's direction in the world
                Quaterniond qb = yawTo(vec(l.theirsF), new Vector3d(fa).negate());   // their coupler faces mine
                Vector3d mb = mid(b);
                // the coupling keeps its own length: the two nearest bogeys go exactly `rest` apart along the track
                BlockPos ba = PhysTrain.nearestBogey(a, l.mine), bb = PhysTrain.nearestBogey(b, l.theirs);
                if (ba == null || bb == null) continue;
                Vector3d pa = new Vector3d(ba.getX() + 0.5, ba.getY(), ba.getZ() + 0.5).sub(ma);
                qa.transform(pa).add(mids.get(a));
                Vector3d ob = new Vector3d(bb.getX() + 0.5, bb.getY(), bb.getZ() + 0.5).sub(mb);
                qb.transform(ob);
                Vector3d want = new Vector3d(fa).mul(l.rest).add(pa).sub(ob);
                double along = new Vector3d(want).sub(r0).dot(e);           // keep it on the track line
                rot.put(b, qb);
                mids.put(b, new Vector3d(e).mul(along).add(r0));
                todo.add(b);
            }
        }
        int moved = 0, lost = 0;
        for (PhysTrain car : rot.keySet()) {
            Quaterniond q = rot.get(car);
            Vector3d tgtMid = mids.get(car);
            Vector3d m = mid(car);
            ShipTransform ct = car.ship.getShipTransformationManager().getCurrentTickTransform();
            Vector3dc centre = LocoPhys.centerCoord(ct);
            Vector3d off = new Vector3d(m).sub(centre);
            q.transform(off);
            Vector3d pos = new Vector3d(tgtMid).sub(off);
            ShipTransform pose = LocoPhys.newTransform(pos.x, pos.y, pos.z, q, new Vector3d(centre));
            Map<BlockPos, BlockPos> anchors = new HashMap<>();
            for (PhysTrain.Bogey b : car.bogeys) {
                Vector3d c = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5).sub(m);
                q.transform(c);
                c.add(tgtMid);
                BlockPos under = new BlockPos(MathHelper.floor(c.x), MathHelper.floor(c.y + 0.05) - 1, MathHelper.floor(c.z));
                IBlockState us = car.world.getBlockState(under);
                if (us.getBlock() instanceof BlockTrack && us.getValue(BlockTrack.AXIS) == axis) anchors.put(b.pos, under);
                else lost++;
            }
            car.teleport(pose, anchors, axis);
            ControllerTE ctl = car.controllerTile();
            if (ctl != null && ctl.notch != 0) { ctl.notch = 0; ctl.sync(); }   // put down stopped, lever back to 0
            moved++;
        }
        return new int[]{moved, lost};
    }

    private static Vector3d vec(EnumFacing f) { return new Vector3d(f.getFrontOffsetX(), 0, f.getFrontOffsetZ()); }

    /** the yaw-only rotation that turns horizontal vector a onto b */
    private static Quaterniond yawTo(Vector3d a, Vector3d b) {
        return new Quaterniond().rotateY(Math.atan2(a.z * b.x - a.x * b.z, a.x * b.x + a.z * b.z));
    }

    /** middle of a car's bogeys' wheel contacts, ship space */
    private static Vector3d mid(PhysTrain car) {
        Vector3d m = new Vector3d();
        for (PhysTrain.Bogey b : car.bogeys) m.add(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
        return m.div(Math.max(1, car.bogeys.length));
    }

    private static Vector3d axisOf(PhysTrain car) {
        return car.bogeys.length > 0 && car.bogeys[0].axis == EnumFacing.Axis.Z ? new Vector3d(0, 0, 1) : new Vector3d(1, 0, 0);
    }
}
