package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroForces;
import nl.melonstudios.create.aeronautics.AeroJoints;
import nl.melonstudios.create.aeronautics.AeroShips;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Clockwork's Wanderwand (WanderwandItem / WandLinks, Apache-2.0), its three joint tools:
 * ATTACH - right-click a face, then another (on a ship, another ship or the ground): the two are held together
 *          exactly as they stand now (a ball joint + an orientation lock - VS1 has no joints, so a stiff force pair);
 * BIND   - a rope between the two clicks, as long as they are apart (pulls only); right-click a rope end again
 *          to reel it in a block (sneak + click = pay out a block);
 * WELD   - the first ship's blocks move onto the second (or the world), the two clicked faces meeting (they must
 *          stand upright to each other, quarter turns snap - AeroJoints.Merge).
 * Sneak + right-click the air cycles the tool. Left-click near an anchor with the wand removes the joint there. Every joint is an entity (it saves with the
 * chunk and every client draws it); while it lives its ends push their ships through the Aeronautics force hub.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwWand {
    private CwWand() { }

    public enum Tool { ATTACH, BIND, WELD, SELECT }

    /** player -> first click {ship uuid (or null), local x, y, z, face} */
    static final Map<UUID, Object[]> FIRST = new ConcurrentHashMap<>();

    public static class Wanderwand extends Item {
        public Wanderwand() { this.setMaxStackSize(1); }

        static Tool tool(ItemStack s) {
            NBTTagCompound t = s.getTagCompound();
            return Tool.values()[t == null ? 0 : Math.max(0, Math.min(Tool.values().length - 1, t.getInteger("Tool")))];
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
            ItemStack s = player.getHeldItem(hand);
            if (player.isSneaking()) {
                if (!world.isRemote) {
                    Tool next = Tool.values()[(tool(s).ordinal() + 1) % Tool.values().length];
                    if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
                    s.getTagCompound().setInteger("Tool", next.ordinal());
                    FIRST.remove(player.getUniqueID());
                    AeroBlocks.say(player, "create.clockwork.wand_tool." + next.name().toLowerCase(java.util.Locale.ROOT));
                }
                return new ActionResult<>(EnumActionResult.SUCCESS, s);
            }
            // a click at a rope in the air: ride it (Clockwork's rope riding)
            if (!world.isRemote && Riding.start(world, player)) return new ActionResult<>(EnumActionResult.SUCCESS, s);
            return new ActionResult<>(EnumActionResult.PASS, s);
        }

        @Override
        public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, EnumHand hand) {
            if (player.isSneaking() && tool(player.getHeldItem(hand)) != Tool.BIND) return EnumActionResult.PASS;
            if (world.isRemote) return EnumActionResult.SUCCESS;
            click(world, player, player.getHeldItem(hand), pos, side, hx, hy, hz);
            return EnumActionResult.SUCCESS;
        }

        /** only reached when onItemUseFirst did not run (a block that ate the click first, /aeroships use) */
        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return this.onItemUseFirst(player, world, pos, side, hx, hy, hz, hand);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format("create.clockwork.wand_tool_line",
                    net.minecraft.client.resources.I18n.format("create.clockwork.wand_tool." + tool(stack).name().toLowerCase(java.util.Locale.ROOT))));
            tooltip.add(net.minecraft.client.resources.I18n.format("create.clockwork.wand_tip"));
        }

        @Override
        public boolean hasEffect(ItemStack stack) { return false; }
    }

    /** a clicked face: its ship (null = world) and the point on the face in that ship's block space */
    static Object[] anchor(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz) {
        PhysicsObject ship = AeroContent.ship(world, pos);
        Vector3d local = new Vector3d(pos.getX() + hx, pos.getY() + hy, pos.getZ() + hz);
        // VS hands us the hit offset of a ship block click measured in the WORLD (hit point - shipyard pos), so
        // pos + hit is the world point: bring it into the ship's block space, or the joint end sits millions away
        if (ship != null && local.distanceSquared(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 4)
            ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(local, TransformType.GLOBAL_TO_SUBSPACE);
        return new Object[]{ship == null ? null : ship.getUuid(), local, side, pos};
    }

    static void click(World world, EntityPlayer player, ItemStack wand, BlockPos pos, EnumFacing side, float hx, float hy, float hz) {
        Tool tool = Wanderwand.tool(wand);
        Object[] here = anchor(world, pos, side, hx, hy, hz);
        // BIND: clicking near an existing rope end reels it (sneak = pay out)
        if (tool == Tool.BIND && FIRST.get(player.getUniqueID()) == null) {
            LinkEntity near = nearest(world, (UUID) here[0], (Vector3d) here[1], 1.5, true);
            if (near != null) {
                near.length = Math.max(0.5, Math.min(CwContent.Cfg.wandRopeMax, near.length + (player.isSneaking() ? 1 : -1)));
                near.syncData();
                AeroBlocks.say(player, "create.clockwork.wand_rope", Math.round(near.length * 10) / 10.0);
                world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.PLAYERS, 0.6F, 1.4F);
                return;
            }
            if (player.isSneaking()) return;
        }
        if (tool == Tool.SELECT) { select(world, player, pos); return; }
        Object[] first = FIRST.remove(player.getUniqueID());
        if (first == null) {
            FIRST.put(player.getUniqueID(), here);
            AeroBlocks.say(player, "create.clockwork.wand_first." + tool.name().toLowerCase(java.util.Locale.ROOT));
            world.playSound(null, pos, SoundEvents.BLOCK_NOTE_CHIME, SoundCategory.PLAYERS, 0.5F, 1.6F);
            return;
        }
        UUID sa = (UUID) first[0], sb = (UUID) here[0];
        if (sa == null && sb == null) { AeroBlocks.say(player, "create.clockwork.wand_world_world"); return; }
        if (sa != null && sa.equals(sb)) { AeroBlocks.say(player, "create.clockwork.wand_same_ship"); return; }
        PhysicsObject a = AeroShips.byId(world, sa), b = AeroShips.byId(world, sb);
        if ((sa != null && a == null) || (sb != null && b == null)) { AeroBlocks.say(player, "create.clockwork.wand_unloaded"); return; }
        Vector3d la = (Vector3d) first[1], lb = (Vector3d) here[1];
        if (tool == Tool.WELD) {
            if (a == null) { AeroBlocks.say(player, "create.clockwork.wand_weld_world_first"); return; }
            EnumFacing fb = (EnumFacing) here[2];
            BlockPos pa = (BlockPos) first[3], pb = (BlockPos) here[3];
            // A's clicked block lands in the space in front of B's clicked face
            Vector3d atFrom = new Vector3d(pa.getX() + 0.5, pa.getY() + 0.5, pa.getZ() + 0.5);
            BlockPos into = pb.offset(fb);
            Vector3d atInto = new Vector3d(into.getX() + 0.5, into.getY() + 0.5, into.getZ() + 0.5);
            String err = AeroJoints.Merge.into(world, b, a, atInto, atFrom, fb);
            if (err != null) { AeroBlocks.say(player, err); return; }
            AeroBlocks.say(player, "create.clockwork.wand_welded");
            world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 0.5F, 1.5F);
            return;
        }
        LinkEntity e = new LinkEntity(world);
        e.rope = tool == Tool.BIND;
        e.shipA = sa; e.shipB = sb;
        e.la = la; e.lb = lb;
        Vector3d wa = worldOf(a, la), wb = worldOf(b, lb);
        e.length = wa.distance(wb);
        if (!e.rope) {
            // lock the orientation as it is: world X / Y seen from each side
            e.axA = toLocal(a, new Vector3d(1, 0, 0)); e.refA = toLocal(a, new Vector3d(0, 1, 0));
            e.axB = toLocal(b, new Vector3d(1, 0, 0)); e.refB = toLocal(b, new Vector3d(0, 1, 0));
        } else if (e.length > CwContent.Cfg.wandRopeMax) {
            AeroBlocks.say(player, "create.clockwork.wand_too_far", Math.round(e.length)); return;
        }
        Vector3d mid = new Vector3d(wa).add(wb).mul(0.5);
        e.setPosition(mid.x, mid.y, mid.z);
        e.syncData();
        world.spawnEntity(e);
        AeroBlocks.say(player, e.rope ? "create.clockwork.wand_bound" : "create.clockwork.wand_attached", Math.round(e.length * 10) / 10.0);
        world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.PLAYERS, 0.8F, 1.0F);
    }

    /**
     * SELECT (Clockwork's wand selection + physics infuser): click two corners in the world; the blocks inside the box
     * that hang together become a ship (an Aeronautics Honey Glue box limits VS's block search to the selection).
     */
    static void select(World world, EntityPlayer player, BlockPos pos) {
        if (AeroContent.ship(world, pos) != null) { AeroBlocks.say(player, "create.clockwork.wand_select_ship"); return; }
        Object[] first = FIRST.remove(player.getUniqueID());
        if (first == null) {
            FIRST.put(player.getUniqueID(), new Object[]{null, null, null, pos});
            AeroBlocks.say(player, "create.clockwork.wand_first.select");
            world.playSound(null, pos, SoundEvents.BLOCK_NOTE_CHIME, SoundCategory.PLAYERS, 0.5F, 1.6F);
            return;
        }
        BlockPos a = (BlockPos) first[3];
        int sx = Math.abs(a.getX() - pos.getX()) + 1, sy = Math.abs(a.getY() - pos.getY()) + 1, sz = Math.abs(a.getZ() - pos.getZ()) + 1;
        if (Math.max(sx, Math.max(sy, sz)) > 64) { AeroBlocks.say(player, "create.aeronautics.honey_too_big"); return; }
        BlockPos start = null;
        for (BlockPos p : BlockPos.getAllInBox(a, pos)) if (!world.isAirBlock(p)) { start = p.toImmutable(); break; }
        if (start == null) { AeroBlocks.say(player, "create.clockwork.wand_select_empty"); return; }
        AeroJoints.HoneyGlueEntity glue = new AeroJoints.HoneyGlueEntity(world, a, pos);
        world.spawnEntity(glue);
        if (AeroShips.buildShipData(world, start) == null) { glue.setDead(); AeroBlocks.say(player, "create.clockwork.wand_unloaded"); return; }
        GLUE_UNTIL.put(glue, world.getTotalWorldTime() + 60);        // the box only steers this one assembly
        AeroBlocks.say(player, "create.clockwork.wand_selected", sx, sy, sz);
        world.playSound(null, pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.PLAYERS, 0.8F, 0.6F);
    }

    static final Map<Entity, Long> GLUE_UNTIL = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void serverTick(net.minecraftforge.fml.common.gameevent.TickEvent.WorldTickEvent e) {
        if (e.phase != net.minecraftforge.fml.common.gameevent.TickEvent.Phase.END || e.world.isRemote) return;
        if (!GLUE_UNTIL.isEmpty()) GLUE_UNTIL.entrySet().removeIf(en -> {
            if (en.getKey().world != e.world || e.world.getTotalWorldTime() < en.getValue()) return false;
            en.getKey().setDead();
            return true;
        });
        Riding.tick(e.world);
    }

    /** Clockwork's rope riding: right-click a rope with the wand to hang on and slide down it; sneak to let go */
    static final class Riding {
        /** player -> {rope, position 0..1 from end A, speed (blocks / tick, + = towards B)} */
        static final Map<UUID, Object[]> RIDERS = new ConcurrentHashMap<>();

        static boolean start(World world, EntityPlayer player) {
            Vec3d eye = player.getPositionEyes(1), look = player.getLookVec();
            LinkEntity best = null;
            double bestD = 1.2 * 1.2, bestT = 0;
            for (Entity en : world.loadedEntityList) {
                if (!(en instanceof LinkEntity) || en.isDead || !((LinkEntity) en).rope) continue;
                LinkEntity l = (LinkEntity) en;
                Vector3d a = worldOf(l.a, l.la), b = worldOf(l.b, l.lb);
                // closest approach between the look ray (<= 6 blocks) and the rope segment, sampled
                for (int i = 0; i <= 40; i++) {
                    double t = i / 40.0;
                    double px = a.x + (b.x - a.x) * t, py = a.y + (b.y - a.y) * t, pz = a.z + (b.z - a.z) * t;
                    double rx = px - eye.x, ry = py - eye.y, rz = pz - eye.z;
                    double along = rx * look.x + ry * look.y + rz * look.z;
                    if (along < 0 || along > 6) continue;
                    double dx = rx - look.x * along, dy = ry - look.y * along, dz = rz - look.z * along;
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d < bestD) { bestD = d; best = l; bestT = t; }
                }
            }
            if (best == null) return false;
            Vector3d a = worldOf(best.a, best.la), b = worldOf(best.b, best.lb);
            double dir = Math.abs(a.y - b.y) > 0.3 ? (b.y < a.y ? 1 : -1)
                    : (b.x - a.x) * player.getLookVec().x + (b.z - a.z) * player.getLookVec().z >= 0 ? 1 : -1;
            RIDERS.put(player.getUniqueID(), new Object[]{best, bestT, 0.15 * dir});
            player.dismountRidingEntity();
            AeroBlocks.say(player, "create.clockwork.wand_ride");
            world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.PLAYERS, 0.8F, 0.8F);
            return true;
        }

        static void tick(World world) {
            if (RIDERS.isEmpty()) return;
            RIDERS.entrySet().removeIf(en -> {
                EntityPlayer p = world.getPlayerEntityByUUID(en.getKey());
                Object[] r = en.getValue();
                LinkEntity l = (LinkEntity) r[0];
                if (p == null || l.world != world) return p == null;
                if (l.isDead || p.isSneaking() || p.isDead) { p.fallDistance = 0; return true; }
                Vector3d a = worldOf(l.a, l.la), b = worldOf(l.b, l.lb);
                double len = Math.max(0.5, a.distance(b));
                double t = (Double) r[1], v = (Double) r[2];
                // gravity along the rope, a little friction, at most 1 block a tick
                double slope = (a.y - b.y) / len;                 // + = going towards B is downhill
                v = Math.max(-1, Math.min(1, (v + 0.04 * slope) * 0.98));
                if (Math.abs(v) < 0.08) v = v < 0 ? -0.08 : 0.08;
                t += v / len;
                if (t <= 0 || t >= 1) {                            // the end: let go, standing at the anchor (not hanging in the ground)
                    p.fallDistance = 0;
                    Vector3d end = t >= 1 ? b : a;
                    if (p instanceof net.minecraft.entity.player.EntityPlayerMP)
                        ((net.minecraft.entity.player.EntityPlayerMP) p).connection.setPlayerLocation(end.x, end.y + 0.05, end.z, p.rotationYaw, p.rotationPitch);
                    p.motionX = (b.x - a.x) / len * v; p.motionZ = (b.z - a.z) / len * v; p.velocityChanged = true;
                    return true;
                }
                r[1] = t; r[2] = v;
                double x = a.x + (b.x - a.x) * t, y = a.y + (b.y - a.y) * t - 2.05, z = a.z + (b.z - a.z) * t;
                p.fallDistance = 0;
                p.motionX = p.motionY = p.motionZ = 0;
                if (p instanceof net.minecraft.entity.player.EntityPlayerMP)
                    ((net.minecraft.entity.player.EntityPlayerMP) p).connection.setPlayerLocation(x, y, z, p.rotationYaw, p.rotationPitch);
                else p.setPosition(x, y, z);
                return false;
            });
        }
    }

    static Vector3d worldOf(@Nullable PhysicsObject ship, Vector3dc local) {
        Vector3d v = new Vector3d(local);
        if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    static Vector3d toLocal(@Nullable PhysicsObject ship, Vector3d worldDir) {
        if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(worldDir, TransformType.GLOBAL_TO_SUBSPACE);
        return worldDir;
    }

    @Nullable
    static LinkEntity nearest(World world, @Nullable UUID ship, Vector3dc local, double range, boolean ropesOnly) {
        LinkEntity best = null;
        double bd = range * range;
        for (Entity en : world.loadedEntityList) {
            if (!(en instanceof LinkEntity) || en.isDead) continue;
            LinkEntity l = (LinkEntity) en;
            if (ropesOnly && !l.rope) continue;
            for (int end = 0; end < 2; end++) {
                UUID s = end == 0 ? l.shipA : l.shipB;
                Vector3d p = end == 0 ? l.la : l.lb;
                if (s == null ? ship != null : !s.equals(ship)) continue;
                double d = p.distanceSquared(local);
                if (d < bd) { bd = d; best = l; }
            }
        }
        return best;
    }

    /** left-click with the wand: remove the joints anchored at that block */
    @SubscribeEvent
    public static void leftClick(PlayerInteractEvent.LeftClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!(held.getItem() instanceof Wanderwand)) return;
        event.setCanceled(true);
        World world = event.getWorld();
        if (world.isRemote) return;
        PhysicsObject ship = AeroContent.ship(world, event.getPos());
        BlockPos p = event.getPos();
        LinkEntity l = nearest(world, ship == null ? null : ship.getUuid(), new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5), 1.6, false);
        if (l != null) {
            l.setDead();
            AeroBlocks.say(event.getEntityPlayer(), "create.clockwork.wand_removed");
            world.playSound(null, p, SoundEvents.ENTITY_LEASHKNOT_BREAK, SoundCategory.PLAYERS, 0.8F, 1.0F);
        }
        FIRST.remove(event.getEntityPlayer().getUniqueID());
    }

    // ================================================================== the joint itself
    public static class LinkEntity extends Entity implements net.minecraftforge.fml.common.registry.IEntityAdditionalSpawnData {
        static final DataParameter<Float>[] ENDS = makeEnds();
        static final DataParameter<Float> LENGTH = EntityDataManager.createKey(LinkEntity.class, DataSerializers.FLOAT);
        static final DataParameter<Boolean> HOSE = EntityDataManager.createKey(LinkEntity.class, DataSerializers.BOOLEAN);

        @SuppressWarnings("unchecked")
        private static DataParameter<Float>[] makeEnds() {
            DataParameter<Float>[] d = new DataParameter[6];
            for (int i = 0; i < 6; i++) d[i] = EntityDataManager.createKey(LinkEntity.class, DataSerializers.FLOAT);
            return d;
        }

        boolean rope;
        /** a gas hose between two Hose Ports (CwGas3): drawn as rubber, the ports own it */
        boolean hose;
        @Nullable
        UUID shipA, shipB;
        Vector3d la = new Vector3d(), lb = new Vector3d();
        Vector3d axA = new Vector3d(1, 0, 0), refA = new Vector3d(0, 1, 0), axB = new Vector3d(1, 0, 0), refB = new Vector3d(0, 1, 0);
        volatile double length;
        @Nullable
        private volatile PhysicsObject a, b;
        private final End endA = new End(true), endB = new End(false);
        private boolean registered;

        public LinkEntity(World world) {
            super(world);
            this.noClip = true;
            this.setSize(0.2F, 0.2F);
        }

        @Override
        protected void entityInit() {
            for (DataParameter<Float> d : ENDS) this.dataManager.register(d, 0F);
            this.dataManager.register(LENGTH, 0F);
            this.dataManager.register(HOSE, false);
        }

        void syncData() { this.dataManager.set(LENGTH, (float) this.length); this.dataManager.set(HOSE, this.hose); }

        public boolean isHose() { return this.dataManager.get(HOSE); }

        /** client: world positions of both ends (server writes them every tick) */
        public Vector3d endWorld(int i) {
            return new Vector3d(this.dataManager.get(ENDS[i * 3]), this.dataManager.get(ENDS[i * 3 + 1]), this.dataManager.get(ENDS[i * 3 + 2]));
        }

        public boolean isRope() { return this.rope; }

        @Override
        public void onUpdate() {
            super.onUpdate();
            if (this.world.isRemote) return;
            this.a = AeroShips.byId(this.world, this.shipA);
            this.b = AeroShips.byId(this.world, this.shipB);
            boolean live = (this.shipA == null || this.a != null) && (this.shipB == null || this.b != null);
            if (live && !this.registered) { this.register(true); }
            else if (!live && this.registered) this.register(false);
            Vector3d wa = worldOf(this.a, this.la), wb = worldOf(this.b, this.lb);
            for (int i = 0; i < 3; i++) {
                this.dataManager.set(ENDS[i], (float) wa.get(i));
                this.dataManager.set(ENDS[3 + i], (float) wb.get(i));
            }
            Vector3d mid = new Vector3d(wa).add(wb).mul(0.5);
            this.setPosition(mid.x, mid.y, mid.z);
        }

        private void register(boolean on) {
            this.registered = on;
            if (this.shipA != null) list(this.shipA, this.endA, on);
            if (this.shipB != null) list(this.shipB, this.endB, on);
        }

        private static void list(UUID ship, AeroForces.Source s, boolean add) {
            List<AeroForces.Source> l = AeroForces.EXTRA.computeIfAbsent(ship, k -> new CopyOnWriteArrayList<>());
            if (add) { if (!l.contains(s)) l.add(s); } else l.remove(s);
        }

        @Override
        public void setDead() {
            super.setDead();
            if (!this.world.isRemote && this.registered) this.register(false);
        }

        @Override
        public void onRemovedFromWorld() {
            super.onRemovedFromWorld();
            if (!this.world.isRemote && this.registered) this.register(false);
        }

        /** one end's push on its own ship (physics thread) */
        final class End implements AeroForces.Source {
            final boolean isA;

            End(boolean isA) { this.isA = isA; }

            @Override
            public void physics(AeroForces.Phys p) {
                LinkEntity l = LinkEntity.this;
                PhysicsObject other = this.isA ? l.b : l.a;
                Vector3d mine = this.isA ? l.la : l.lb, theirs = this.isA ? l.lb : l.la;
                double hz = AeroContent.Cfg.jointHz;
                if (l.rope) {
                    AeroJoints.link(p, mine, other, theirs, Math.max(0.1, l.length), hz, 1.0, true);
                } else {
                    AeroJoints.link(p, mine, other, theirs, 0, hz, 1.0, false);
                    if (this.isA) AeroJoints.hinge(p, l.axA, l.refA, other, l.axB, l.refB, 0, hz, 0);
                    else AeroJoints.hinge(p, l.axB, l.refB, other, l.axA, l.refA, 0, hz, 0);
                }
            }
        }

        @Override
        public boolean canBeCollidedWith() { return false; }

        @Override
        public boolean canBePushed() { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean isInRangeToRenderDist(double d) { return d < 160 * 160; }

        @Override
        protected void readEntityFromNBT(NBTTagCompound t) {
            this.rope = t.getBoolean("Rope");
            this.hose = t.getBoolean("Hose");
            this.shipA = t.hasUniqueId("ShipA") ? t.getUniqueId("ShipA") : null;
            this.shipB = t.hasUniqueId("ShipB") ? t.getUniqueId("ShipB") : null;
            this.la = vec(t, "LA"); this.lb = vec(t, "LB");
            this.axA = vec(t, "XA"); this.refA = vec(t, "RA"); this.axB = vec(t, "XB"); this.refB = vec(t, "RB");
            this.length = t.getDouble("Length");
            this.syncData();
        }

        @Override
        protected void writeEntityToNBT(NBTTagCompound t) {
            t.setBoolean("Rope", this.rope);
            t.setBoolean("Hose", this.hose);
            if (this.shipA != null) t.setUniqueId("ShipA", this.shipA);
            if (this.shipB != null) t.setUniqueId("ShipB", this.shipB);
            put(t, "LA", this.la); put(t, "LB", this.lb);
            put(t, "XA", this.axA); put(t, "RA", this.refA); put(t, "XB", this.axB); put(t, "RB", this.refB);
            t.setDouble("Length", this.length);
        }

        private static Vector3d vec(NBTTagCompound t, String k) { return new Vector3d(t.getDouble(k + "x"), t.getDouble(k + "y"), t.getDouble(k + "z")); }

        private static void put(NBTTagCompound t, String k, Vector3d v) { t.setDouble(k + "x", v.x); t.setDouble(k + "y", v.y); t.setDouble(k + "z", v.z); }

        @Override
        public void writeSpawnData(io.netty.buffer.ByteBuf buf) { buf.writeBoolean(this.rope); }

        @Override
        public void readSpawnData(io.netty.buffer.ByteBuf buf) { this.rope = buf.readBoolean(); }
    }
}
