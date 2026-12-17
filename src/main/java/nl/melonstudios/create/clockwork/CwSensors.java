package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.IDisplaySource;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Locale;

/**
 * Clockwork's sensors (curiosities/altmeter + curiosities/sensor/*, Apache-2.0), on VS1. One block class, one ticking
 * tile; the Screwdriver changes each sensor's setting (as in Clockwork), sneak + empty hand shows the reading.
 * Facing = Clockwork's FACING: the sensor looks / points out of its front and its signal comes out of its back
 * (Altimeter: every side). The Pilot Link family of our Aeronautics port (AeroParts.Sensor) are different readings
 * (helm keys, tilt, nav) and stay as they are; these follow Clockwork's numbers exactly:
 * - Altimeter: trigger height / sensitivity / direction (UP: 0 at height - sensitivity rising to 15 at the height and
 *   above; DOWN mirrored; BOTH: 15 at the height, falling off both ways). Right-click: set the height to here; sneak +
 *   right-click: direction; Screwdriver: sensitivity 1..128.
 * - Distance Sensor: ray out of the front, 16 x range blocks (Screwdriver: range 1..4); signal = distance / range
 *   (nothing in reach = 15, blocked at the face = 0). Glass in the way is a lens (seen through); after blue stained
 *   glass it sees water, after red any fluid. Sees the ground and other ships, never its own ship.
 * - Impact Sensor: 15 when something stands in front; else looks around the block in front and, with
 *   predictiveness 1..3 (Screwdriver), where the ship will be 1..3 quarter-seconds ahead: 16 - distance x predictiveness.
 * - Gyroscopic Sensor: how far the ship has turned the sensor's front about a reference axis (Screwdriver: X / Y / Z),
 *   one level per 12 degrees, out of the positive side for one way and the negative side for the other.
 * - Dizzitron (motion sensor): the ship's speed in m/s (0..15) out of its back.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwSensors {
    private CwSensors() { }

    public enum Kind { ALTITUDE, DISTANCE, IMPACT, GYROSCOPIC, MOTION }

    static final int[] ALT_SENSITIVITY = {1, 2, 4, 8, 16, 32, 64, 128};
    static final String[] ALT_DIRECTION = {"up", "down", "both"};

    // ------------------------------------------------------------------ ship helpers (also used by CwPhysicalities)
    @Nullable
    static ShipTransform tickTransform(@Nullable PhysicsObject ship) {
        return ship == null ? null : ship.getShipTransformationManager().getCurrentTickTransform();
    }

    /** a ship-space point (or a world point when not on a ship) to world space */
    static Vector3d toWorld(@Nullable PhysicsObject ship, Vector3d v) {
        ShipTransform t = tickTransform(ship);
        if (t != null) t.transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    static Vector3d dirToWorld(@Nullable PhysicsObject ship, Vector3d v) {
        ShipTransform t = tickTransform(ship);
        if (t != null) t.transformDirection(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    static Vector3d vec(EnumFacing f) { return new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ()); }

    /** the ship's centre-of-mass velocity (m/s), zero off a ship */
    static Vector3d velocity(@Nullable PhysicsObject ship) {
        PhysicsCalculations c = ship == null ? null : ship.getPhysicsCalculations();
        Vector3d v = c == null ? null : c.getLinearVelocity();
        return v == null || !v.isFinite() ? new Vector3d() : new Vector3d(v);
    }

    static Vector3d spin(@Nullable PhysicsObject ship) {
        PhysicsCalculations c = ship == null ? null : ship.getPhysicsCalculations();
        Vector3d v = c == null ? null : c.getAngularVelocity();
        return v == null || !v.isFinite() ? new Vector3d() : new Vector3d(v);
    }

    /**
     * The block at a world point: the world's own, or the first other ship's block there.
     * @return {pos (ship or world space), state} or null when air in every one
     */
    @Nullable
    static Object[] blockAt(World w, Vector3d p, @Nullable PhysicsObject skip) {
        BlockPos bp = new BlockPos(MathHelper.floor(p.x), MathHelper.floor(p.y), MathHelper.floor(p.z));
        IBlockState s = w.getBlockState(bp);
        if (s.getMaterial() != Material.AIR) return new Object[]{bp, s};
        Iterable<PhysicsObject> ships = ValkyrienUtils.getPhysosLoadedInWorld(w);
        if (ships == null) return null;
        for (PhysicsObject o : ships) {
            if (o == null || o == skip) continue;
            ShipTransform t = tickTransform(o);
            if (t == null) continue;
            Vector3d l = new Vector3d(p);
            t.transformPosition(l, TransformType.GLOBAL_TO_SUBSPACE);
            BlockPos lp = new BlockPos(MathHelper.floor(l.x), MathHelper.floor(l.y), MathHelper.floor(l.z));
            IBlockState ls = w.getBlockState(lp);
            if (ls.getMaterial() != Material.AIR) return new Object[]{lp, ls};
        }
        return null;
    }

    static boolean lens(IBlockState s) { return s.getMaterial() == Material.GLASS; }

    static boolean screwdriver(ItemStack s) { return s.getItem() == CwContent.SCREWDRIVER; }

    // ================================================================== block
    public static class Sensor extends Block implements ITileEntityProvider {
        public final Kind kind;
        private static final AxisAlignedBB ALT_BOX = new AxisAlignedBB(2 / 16.0, 0, 2 / 16.0, 14 / 16.0, 14 / 16.0, 14 / 16.0);

        public Sensor(Kind kind) {
            super(Material.IRON, kind == Kind.ALTITUDE ? MapColor.GOLD : MapColor.IRON);
            this.kind = kind;
            this.setHardness(1.5F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockKineticDirectionalBase.FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockKineticDirectionalBase.FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.VALUES[(meta & 7) % 6]); }

        /** Clockwork: the front looks where the player looks (the signal comes back toward the player) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing f = this.kind == Kind.ALTITUDE ? EnumFacing.UP : EnumFacing.getDirectionFromEntityLiving(p, placer).getOpposite();
            return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) {
            return s.withProperty(BlockKineticDirectionalBase.FACING, r.rotate(s.getValue(BlockKineticDirectionalBase.FACING)));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(BlockKineticDirectionalBase.FACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return this.kind == Kind.ALTITUDE ? ALT_BOX : FULL_BLOCK_AABB; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return this.kind == Kind.ALTITUDE && f != EnumFacing.DOWN ? BlockFaceShape.UNDEFINED : BlockFaceShape.SOLID;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState state) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof SensorTE ? ((SensorTE) te).signal(s, side) : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            return this.kind == Kind.ALTITUDE ? 0 : this.getWeakPower(s, w, pos, side);
        }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) { return true; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new SensorTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            ItemStack held = player.getHeldItem(hand);
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof SensorTE)) return false;
            SensorTE t = (SensorTE) te;
            boolean sd = screwdriver(held);
            if (!sd && !held.isEmpty()) return false;
            if (world.isRemote) return true;
            if (sd && !player.isSneaking()) {
                t.cycle();
                world.playSound(null, pos, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.4F, 1.6F + world.rand.nextFloat() * 0.3F);
            } else if (!sd && this.kind == Kind.ALTITUDE) {
                if (player.isSneaking()) t.altDir = (t.altDir + 1) % 3;
                else t.altHeight = (int) Math.floor(toWorld(AeroContent.ship(world, pos), new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)).y);
                t.sync();
            }
            AeroBlocks.say(player, "create.clockwork.sensor." + this.kind.name().toLowerCase(Locale.ROOT), t.settingText(), t.displayText().replace('|', ' '), t.power);
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            super.breakBlock(world, pos, state);
            for (EnumFacing f : EnumFacing.VALUES) world.notifyNeighborsOfStateChange(pos.offset(f), this, false);
        }
    }

    // ================================================================== tile
    public static class SensorTE extends LPTileBase implements ITickable, IDisplaySource {
        int power;
        /** gyroscopic: the angle was negative (signal out of the negative side) */
        boolean negative;
        double value = Double.NaN;
        /** setting: distance range 1..4, impact predictiveness 0..3, gyro reference axis 0..2, altimeter sensitivity index */
        int setting = -1;
        int altHeight = 64, altDir;
        @Nullable
        private Vector3d last;

        Kind kind() {
            Block b = this.world.getBlockState(this.pos).getBlock();
            return b instanceof Sensor ? ((Sensor) b).kind : Kind.ALTITUDE;
        }

        EnumFacing facing() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING) ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        int setting() {
            if (this.setting >= 0) return this.setting;
            switch (this.kind()) {
                case DISTANCE: return 1;
                case IMPACT: return 1;
                case GYROSCOPIC: return gyroDefaultAxis(this.facing());
                default: return 0;
            }
        }

        /** Clockwork's default reference axis: the facing turned a quarter clockwise (Y for up / down) */
        static int gyroDefaultAxis(EnumFacing f) { return f.getAxis() == EnumFacing.Axis.Y ? 0 : f.rotateY().getAxis().ordinal(); }

        void cycle() {
            int s = this.setting();
            switch (this.kind()) {
                case DISTANCE: s = s % 4 + 1; break;
                case IMPACT: s = (s + 1) % 4; break;
                case GYROSCOPIC: s = (s + 1) % 3; break;
                case ALTITUDE: s = (s + 1) % ALT_SENSITIVITY.length; break;
                default: return;
            }
            this.setting = s;
            this.sync();
        }

        String settingText() {
            int s = this.setting();
            switch (this.kind()) {
                case DISTANCE: return "range " + (16 * s) + " blocks";
                case IMPACT: return "predictiveness " + s;
                case GYROSCOPIC: return "axis " + EnumFacing.Axis.values()[s].getName().toUpperCase(Locale.ROOT);
                case ALTITUDE: return "height " + this.altHeight + ", sensitivity " + ALT_SENSITIVITY[s] + ", " + ALT_DIRECTION[this.altDir];
                default: return motionReadings(this.world, this.pos, this.facing());
            }
        }

        /** redstone toward `side` (= direction from the asking neighbour to us) */
        int signal(IBlockState s, EnumFacing side) {
            if (this.power == 0) return 0;
            Kind k = s.getBlock() instanceof Sensor ? ((Sensor) s.getBlock()).kind : Kind.ALTITUDE;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            switch (k) {
                case ALTITUDE: return this.power;
                case GYROSCOPIC: {
                    EnumFacing.Axis a = gyroOutputAxis(f);
                    if (side.getAxis() != a) return 0;
                    EnumFacing pos = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, a);
                    return side == (this.negative ? pos.getOpposite() : pos) ? this.power : 0;
                }
                default: return side == f ? this.power : 0;
            }
        }

        static EnumFacing.Axis gyroOutputAxis(EnumFacing f) {
            return f == EnumFacing.EAST || f == EnumFacing.WEST ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
        }

        @Override
        public void update() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 2 != 0) return;
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            Kind k = this.kind();
            EnumFacing f = this.facing();
            Vector3d at = toWorld(ship, new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5));
            int p;
            boolean neg = false;
            switch (k) {
                case ALTITUDE: {
                    this.value = at.y;
                    int sens = ALT_SENSITIVITY[MathHelper.clamp(this.setting(), 0, ALT_SENSITIVITY.length - 1)];
                    int d = (int) (at.y - this.altHeight);
                    int raw = this.altDir == 2 ? sens - Math.abs(d) : this.altDir == 1 ? sens - d : sens + d;
                    p = (int) ((float) MathHelper.clamp(raw, 0, sens) / sens * 15);
                    break;
                }
                case DISTANCE: {
                    double d = this.distance(ship, f, at);
                    this.value = d;
                    p = d < 0 ? 15 : MathHelper.clamp((int) (d / this.setting()), 0, 15);
                    break;
                }
                case IMPACT:
                    p = (int) (this.value = this.proximity(ship, f, at));
                    break;
                case GYROSCOPIC: {
                    double a = this.angle(ship, f);
                    this.value = a;
                    int s = Double.isFinite(a) ? MathHelper.clamp((int) Math.round(a / 12.0), -15, 15) : 0;
                    neg = s < 0;
                    p = Math.abs(s);
                    break;
                }
                default: {
                    double v = ship == null ? 0 : velocity(ship).length();
                    this.value = v;
                    p = MathHelper.clamp((int) v, 0, 15);
                }
            }
            this.last = at;
            p = MathHelper.clamp(p, 0, 15);
            if (p != this.power || neg != this.negative) {
                this.power = p;
                this.negative = neg;
                this.markDirty();
                Block b = this.getBlockType();
                this.world.notifyNeighborsOfStateChange(this.pos, b, false);
                for (EnumFacing n : EnumFacing.VALUES) this.world.notifyNeighborsOfStateChange(this.pos.offset(n), b, false);
            }
        }

        /** blocks from the front face to the first thing seen, or -1 when nothing in range */
        double distance(@Nullable PhysicsObject ship, EnumFacing f, Vector3d centre) {
            IBlockState front = this.world.getBlockState(this.pos.offset(f));
            if (front.getMaterial() != Material.AIR && !lens(front) && front.isOpaqueCube()) return 0;
            Vector3d dir = dirToWorld(ship, vec(f)).normalize();
            double range = this.setting() * 16 - 1.0;
            boolean water = false, fluids = false;
            BlockPos lastPos = null;
            for (double t = 0.55; t <= range; t += 0.25) {        // 0.55: never the sensor's own block
                Vector3d p = new Vector3d(dir).mul(t).add(centre);
                Object[] hit = blockAt(this.world, p, ship);
                if (hit == null) continue;
                IBlockState s = (IBlockState) hit[1];
                if (lens(s)) {
                    if (s.getBlock() == Blocks.STAINED_GLASS) {
                        EnumDyeColor c = s.getValue(net.minecraft.block.BlockStainedGlass.COLOR);
                        if (c == EnumDyeColor.BLUE) water = true;
                        if (c == EnumDyeColor.RED) fluids = true;
                    }
                    continue;
                }
                if (s.getMaterial().isLiquid()) {
                    if (fluids || (water && s.getMaterial() == Material.WATER)) return t - 0.5;
                    continue;
                }
                BlockPos hp = (BlockPos) hit[0];
                if (hp.equals(lastPos)) continue;
                lastPos = hp;
                if (s.getCollisionBoundingBox(this.world, hp) == null) continue;
                return t - 0.5;
            }
            return -1;
        }

        /** Clockwork's impact proximity 0..15 */
        double proximity(@Nullable PhysicsObject ship, EnumFacing f, Vector3d centre) {
            IBlockState front = this.world.getBlockState(this.pos.offset(f));
            if (front.getMaterial() != Material.AIR && front.isOpaqueCube()) return 15;
            int pred = this.setting();
            Vector3d dir = dirToWorld(ship, vec(f));
            Vector3d ahead = new Vector3d(dir).add(centre);
            Vector3d v = velocity(ship);
            double found = 0;
            for (int k = 0; k <= pred && found < 15; k++) {
                Vector3d target = new Vector3d(v).mul(k * 0.25).add(ahead);
                double score = MathHelper.clamp(16 - target.distance(centre) * pred, 0, 15);
                if (score <= found) continue;
                if (this.anythingNear(target, ship)) found = score;
            }
            return found;
        }

        private boolean anythingNear(Vector3d p, @Nullable PhysicsObject ship) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++)
                    for (int dz = -1; dz <= 1; dz++) {
                        Object[] hit = blockAt(this.world, new Vector3d(p).add(dx, dy, dz), ship);
                        if (hit != null && (ship != null || !hit[0].equals(this.pos))) return true;
                    }
            return false;
        }

        /** Clockwork's axialDistanceTo: degrees the ship turned the front about the reference axis (NaN = undefined) */
        double angle(@Nullable PhysicsObject ship, EnumFacing f) {
            {   // 12-09 parity: a Lodefocus with a compass in front -> heading to the world spawn (Clockwork rotation sensor + lodestone lens)
                Vector3d fw = ship == null ? vec(f) : dirToWorld(ship, vec(f));
                Vector3d at = toWorld(ship, new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5));
                double lf = CwParity.lodefocusHeading(this.world, this.pos, f, fw.x, fw.z, at.x, at.z);
                if (!Double.isNaN(lf)) return lf;
            }
            if (ship == null) return 0;
            Vector3d target = vec(f);
            Vector3d turned = dirToWorld(ship, vec(f));
            EnumFacing.Axis ax = EnumFacing.Axis.values()[MathHelper.clamp(this.setting(), 0, 2)];
            Vector3d axis = dirToWorld(ship, vec(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, ax))).normalize();
            Vector3d a = new Vector3d(target).sub(new Vector3d(axis).mul(target.dot(axis)));
            Vector3d b = new Vector3d(turned).sub(new Vector3d(axis).mul(turned.dot(axis)));
            if (a.lengthSquared() < 1e-12 || b.lengthSquared() < 1e-12) return Double.NaN;
            a.normalize();
            b.normalize();
            double sign = new Vector3d(a).cross(b).dot(axis);
            return Math.toDegrees(Math.atan2(sign, a.dot(b)));
        }

        @Override
        public String displayText() {
            switch (this.kind()) {
                case DISTANCE: return "DISTANCE|" + (this.value < 0 ? "-" : String.format("%.1f M", this.value));
                case IMPACT: return "PROXIMITY|" + Math.round(this.value);
                case GYROSCOPIC: return "ANGLE|" + (Double.isFinite(this.value) ? Math.round(this.value) + " DEG" : "-");
                case MOTION: return "SPEED|" + String.format("%.1f M/S", this.value);
                default: return "ALTITUDE|" + Math.round(this.value) + " M";
            }
        }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setInteger("Power", this.power);
            tag.setBoolean("Negative", this.negative);
            tag.setInteger("Setting", this.setting);
            tag.setInteger("TriggerHeight", this.altHeight);
            tag.setInteger("TriggerDirection", this.altDir);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.power = tag.getInteger("Power");
            this.negative = tag.getBoolean("Negative");
            this.setting = tag.hasKey("Setting") ? tag.getInteger("Setting") : -1;
            this.altHeight = tag.hasKey("TriggerHeight") ? tag.getInteger("TriggerHeight") : 64;
            this.altDir = tag.getInteger("TriggerDirection");
        }
    }

    /** Dizzitron extras for the status line: Clockwork's thinkable readings (forward / right / up velocity, pitch, roll) */
    static String motionReadings(World w, BlockPos pos, EnumFacing facing) {
        PhysicsObject ship = AeroContent.ship(w, pos);
        Vector3d fwd = dirToWorld(ship, vec(facing)).normalize();
        EnumFacing upF = facing == EnumFacing.UP ? EnumFacing.SOUTH : facing == EnumFacing.DOWN ? EnumFacing.NORTH : EnumFacing.UP;
        Vector3d up = dirToWorld(ship, vec(upF)).normalize();
        Vector3d right = new Vector3d(fwd).cross(up);
        Vector3d v = velocity(ship), om = spin(ship);
        double pitch = Math.toDegrees(Math.atan2(fwd.y, Math.hypot(fwd.x, fwd.z)));
        double roll = Math.toDegrees(Math.atan2(-right.y, up.y));
        return String.format("fwd %.1f, right %.1f, up %.1f m/s; pitch %.0f, roll %.0f deg; yaw rate %.0f deg/s",
                v.dot(fwd), v.dot(right), v.dot(up), pitch, roll, Math.toDegrees(-om.dot(up)));
    }
}
