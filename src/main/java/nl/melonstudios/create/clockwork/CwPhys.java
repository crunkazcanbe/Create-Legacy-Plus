package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroForces;
import nl.melonstudios.create.aeronautics.AeroJoints;
import nl.melonstudios.create.aeronautics.AeroShips;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.actor.TileEntityGantryShaft;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockTorqueProvider;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ShipData;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Clockwork's physics joints (PhysBearingBlockEntity, HingeBlock / HingeAssembly, PhysicalPistonBlockEntity,
 * PhysicalGantryBlockEntity, SpinoffBearingBlockEntity - Apache-2.0), on Valkyrien Skies 1. VS1 has no joints, so like
 * our Gimbal Bearing and the Aeronautics Swivel Bearing every joint is a pair of forces (AeroJoints.link: a ball joint /
 * slider spring-damper, AeroJoints.hinge: axis alignment + angle servo), each side applied on its own ship's physics
 * thread. The moving part is built as its own ship from the blocks in front (everything touching, a Honey Glue box
 * limits it); it gets a plate block in the joint block's own place (a Swivel Plate to the ship builder) that runs its
 * side of the joint. Right-click (empty hand) to assemble / disassemble, sneak + right-click for the status.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwPhys {
    private CwPhys() { }

    @Config(modid = "create", name = "create_clockwork_bearings")
    public static final class Cfg {
        @Config.Comment("Phys Piston: how far it pushes its head out, blocks (Clockwork: the extension poles; here a fixed stroke)")
        public static int physPistonStroke = 8;
        @Config.Comment("Phys Bearing, LOCKED mode: joint stiffness x this (FOLLOW_ANGLE = 1, rigid)")
        public static double lockedStiffness = 0.6;
        @Config.Comment("Phys Bearing, UNLOCKED mode: how hard the shaft drives the spin (1/s; higher = stiffer motor)")
        public static double unlockedDrive = 4.0;
        @Config.Comment("Hinge: friction of the free swing (0 = none)")
        public static double hingeFriction = 0.15;
        @Config.Comment("Spinoff Bearing: how close two faces must come to catch (blocks)")
        public static double spinoffReach = 1.5;
        @Config.Comment("Spinoff Bearing: faces further apart than this break the joint (blocks)")
        public static double spinoffBreak = 3.0;
        @Config.Comment("Spinoff Bearing: friction of the free spin (0 = none)")
        public static double spinoffFriction = 0.05;
        @Config.Comment("Copter Bearing: largest tilt of the rotor, degrees (Clockwork: 24)")
        public static double copterMaxTilt = 24.0;
        @Config.Comment("Copter Bearing: how fast the rotor tilts, degrees per tick (Clockwork: 120 deg/s = 6)")
        public static double copterTiltRate = 6.0;
    }

    // ================================================================== shared joint plumbing
    /** something with a rotor ship that the rotor's plate asks for the rotor side of the joint */
    interface Joint {
        Rotor rotor();

        /** one side of the joint on the physics thread (rotorSide: p is the rotor ship, else the base ship) */
        void joint(AeroForces.Phys p, boolean rotorSide);
    }

    /** link id -> live joint owner (server) */
    static final Map<UUID, Joint> JOINTS = new ConcurrentHashMap<>();

    /** the moving half of a joint: a ship built from the blocks in front of the joint block, with a plate in its place */
    static final class Rotor {
        final TileEntity te;
        final Joint owner;
        @Nullable
        UUID link, rotor, landing;
        /** the joint point in the rotor's block space */
        Vector3d rotorAnchor = new Vector3d();
        @Nullable
        BlockPos plateAt;
        @Nullable
        volatile PhysicsObject ship, rotorShip;

        Rotor(TileEntity te, Joint owner) {
            this.te = te;
            this.owner = owner;
        }

        boolean assembled() { return this.rotor != null; }

        /** the blocks in front of the joint (direction f) become a ship; anchor = the joint point (base space). Error key or null */
        @Nullable
        String assemble(EnumFacing f, Vector3dc anchor) {
            World w = this.te.getWorld();
            BlockPos front = this.te.getPos().offset(f);
            IBlockState fs = w.getBlockState(front);
            if (w.isAirBlock(front) || fs.getMaterial().isLiquid() || fs.getBlock() == Blocks.BEDROCK) return "create.aeronautics.swivel_blocked";
            if (this.link == null) this.link = UUID.randomUUID();
            AeroJoints.ROTOR_STARTS.put(front, f);
            ShipData made = AeroShips.buildShipData(w, front);
            if (made == null) { AeroJoints.ROTOR_STARTS.remove(front); return "create.aeronautics.swivel_failed"; }
            this.rotor = made.getUuid();
            Vector3dc c = made.getShipTransform().getCenterCoord();          // rotor block space: x <-> front + (x - c)
            this.rotorAnchor = new Vector3d(anchor).sub(front.getX(), front.getY(), front.getZ()).add(c);
            this.plateAt = new BlockPos(Math.round(c.x()), Math.round(c.y()), Math.round(c.z())).offset(f.getOpposite());
            this.te.markDirty();
            w.playSound(null, this.te.getPos(), SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.7F, 1.1F);
            return null;
        }

        /** server tick: find both ships, put the plate onto a new rotor, wake its physics */
        void tick(Block plate, EnumFacing f) {
            World w = this.te.getWorld();
            if (this.link != null) JOINTS.put(this.link, this.owner);
            PhysicsObject s = AeroContent.ship(w, this.te.getPos());
            this.ship = s;
            if (s != null) AeroForces.serverTick(w, this.te.getPos(), s);
            PhysicsObject r = AeroShips.byId(w, this.rotor);
            this.rotorShip = r;
            if (r == null) return;
            if (this.plateAt != null && w.getBlockState(this.plateAt).getBlock() != plate) {
                AeroJoints.ROTOR_STARTS.remove(this.te.getPos().offset(f));
                w.setBlockState(this.plateAt, plate.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f), 3);
                TileEntity pt = w.getTileEntity(this.plateAt);
                if (pt instanceof PlateTE) { ((PlateTE) pt).link = this.link; pt.markDirty(); }
            }
            if (!r.isPhysicsEnabled() && r.getDeconstructState() == PhysicsObject.DeconstructState.NOT_DECONSTRUCTING) r.setPhysicsEnabled(true);
        }

        /** put the rotor back: atInto (base space) and atFrom (rotor space) are made to meet. Error key or null */
        @Nullable
        String disassemble(Vector3dc atInto, Vector3dc atFrom, EnumFacing hint) {
            PhysicsObject r = this.rotorShip;
            World w = this.te.getWorld();
            if (r == null) { this.clear(); return null; }
            if (this.plateAt != null) w.setBlockToAir(this.plateAt);             // the plate never lands (the joint block stands there)
            String err = AeroJoints.Merge.into(w, AeroContent.ship(w, this.te.getPos()), r, atInto, atFrom, hint);
            if (err != null) return err;
            this.clear();
            this.landing = r.getUuid();
            w.playSound(null, this.te.getPos(), SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.7F, 1.1F);
            return null;
        }

        void clear() {
            this.rotor = null;
            this.rotorShip = null;
            this.plateAt = null;
            this.te.markDirty();
        }

        /** true while the joint block must keep its short body (rotor on, or one still landing) */
        boolean shortBody() {
            if (this.rotor != null) return true;
            if (this.landing != null && AeroShips.byId(this.te.getWorld(), this.landing) == null) this.landing = null;
            return this.landing != null;
        }

        /** angle of the rotor about axis (from ref), base frame, from the game-tick poses */
        double angle(Vector3dc axis, Vector3dc ref) {
            PhysicsObject r = this.rotorShip;
            if (r == null) return 0;
            Vector3d a = new Vector3d(axis), my = new Vector3d(ref), their = new Vector3d(ref);
            PhysicsObject s = this.ship;
            if (s != null) {
                s.getShipTransformationManager().getCurrentTickTransform().transformDirection(a, TransformType.SUBSPACE_TO_GLOBAL);
                s.getShipTransformationManager().getCurrentTickTransform().transformDirection(my, TransformType.SUBSPACE_TO_GLOBAL);
            }
            r.getShipTransformationManager().getCurrentTickTransform().transformDirection(their, TransformType.SUBSPACE_TO_GLOBAL);
            return Math.atan2(new Vector3d(my).cross(their).dot(a), my.dot(their));
        }

        /** how far the rotor's point stands out along axis from the base point (game-tick poses, base frame) */
        double along(Vector3dc basePoint, Vector3dc axis) {
            PhysicsObject r = this.rotorShip;
            if (r == null) return 0;
            Vector3d b = new Vector3d(basePoint), a = new Vector3d(axis), m = new Vector3d(this.rotorAnchor);
            PhysicsObject s = this.ship;
            if (s != null) {
                s.getShipTransformationManager().getCurrentTickTransform().transformPosition(b, TransformType.SUBSPACE_TO_GLOBAL);
                s.getShipTransformationManager().getCurrentTickTransform().transformDirection(a, TransformType.SUBSPACE_TO_GLOBAL);
            }
            r.getShipTransformationManager().getCurrentTickTransform().transformPosition(m, TransformType.SUBSPACE_TO_GLOBAL);
            return m.sub(b).dot(a);
        }

        void write(NBTTagCompound tag) {
            if (this.link != null) tag.setUniqueId("Link", this.link);
            if (this.rotor != null) tag.setUniqueId("Rotor", this.rotor);
            if (this.landing != null) tag.setUniqueId("Landing", this.landing);
            tag.setDouble("AX", this.rotorAnchor.x); tag.setDouble("AY", this.rotorAnchor.y); tag.setDouble("AZ", this.rotorAnchor.z);
            if (this.plateAt != null) tag.setLong("PlateAt", this.plateAt.toLong());
        }

        void read(NBTTagCompound tag) {
            this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null;
            this.rotor = tag.hasUniqueId("Rotor") ? tag.getUniqueId("Rotor") : null;
            this.landing = tag.hasUniqueId("Landing") ? tag.getUniqueId("Landing") : null;
            this.rotorAnchor = new Vector3d(tag.getDouble("AX"), tag.getDouble("AY"), tag.getDouble("AZ"));
            this.plateAt = tag.hasKey("PlateAt") ? BlockPos.fromLong(tag.getLong("PlateAt")) : null;
        }
    }

    /** angle (radians) of `rotor` about the base's axis from the base's ref, physics-thread poses */
    static double physAngle(@Nullable PhysicsObject base, @Nullable PhysicsObject rotor, Vector3dc axis, Vector3dc ref) {
        Vector3d a = AeroJoints.dirOf(base, axis), rb = AeroJoints.dirOf(base, ref), rr = AeroJoints.dirOf(rotor, ref);
        return Math.atan2(new Vector3d(rb).cross(rr).dot(a), rb.dot(rr));
    }

    /** drive the spin of `other` relative to p's ship about axis toward `want` rad/s (a velocity motor) */
    static void spinDrive(AeroForces.Phys p, Vector3dc axisLocal, @Nullable PhysicsObject other, double want, double gain) {
        Vector3d a = p.worldDir(axisLocal).normalize();
        double rel = AeroJoints.spinOf(other).sub(p.calc.getAngularVelocity()).dot(a);
        double ia = Math.min(AeroJoints.inertiaAbout(p.ship, a), AeroJoints.inertiaAbout(other, a));
        double t = ia * gain * (rel - want);
        double cap = ia * 200;
        if (Double.isFinite(cap)) t = MathHelper.clamp(t, -cap, cap);
        Vector3d torque = a.mul(t);
        if (torque.isFinite()) p.calc.addTorque(torque);
    }

    static AxisAlignedBB[] boxes(double depth, boolean back) {
        AxisAlignedBB[] out = new AxisAlignedBB[6];
        for (EnumFacing f : EnumFacing.VALUES) {
            EnumFacing s = back ? f.getOpposite() : f;                           // the side the box is cut away from
            double q = depth;
            out[f.getIndex()] = new AxisAlignedBB(s == EnumFacing.WEST ? q : 0, s == EnumFacing.DOWN ? q : 0, s == EnumFacing.NORTH ? q : 0,
                    s == EnumFacing.EAST ? 1 - q : 1, s == EnumFacing.UP ? 1 - q : 1, s == EnumFacing.SOUTH ? 1 - q : 1);
        }
        return out;
    }

    /** body without its top quarter (the plate there belongs to the rotor ship), per facing */
    static final AxisAlignedBB[] SHORT = boxes(4 / 16.0, false);

    static boolean wrench(EntityPlayer p, EnumHand h) { return p.getHeldItem(h).getItem() == ItemInit.WRENCH; }

    static String deg(double rad) { return Long.toString(Math.round(Math.toDegrees(rad))); }

    // ================================================================== the rotor's plate (phys bearing top, piston head, hinge attachment)
    public static class JointPlate extends AeroJoints.SwivelPlate {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PlateTE(); }
    }

    public static class PlateTE extends TileEntity implements ITickable, AeroForces.Source {
        @Nullable
        UUID link;

        @Override
        public void update() {
            if (this.world.isRemote) return;
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            if (s != null) AeroForces.serverTick(this.world, this.pos, s);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            Joint j = this.link == null ? null : JOINTS.get(this.link);
            if (j == null || ((TileEntity) j).isInvalid()) return;
            Rotor r = j.rotor();
            if (r.rotor == null || !r.rotor.equals(p.ship.getUuid())) return;
            j.joint(p, true);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.link != null) tag.setUniqueId("Link", this.link);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null;
        }
    }

    // ================================================================== kinetic joint blocks (phys bearing, phys piston)
    public abstract static class KineticJointBlock extends BlockKineticDirectionalBase implements ITileEntityProvider, IBlockTorqueProvider {
        public static final PropertyBool ASSEMBLED = PropertyBool.create("assembled");

        KineticJointBlock() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.5F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(ASSEMBLED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ASSEMBLED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(ASSEMBLED) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]).withProperty(ASSEMBLED, (meta & 8) != 0);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.getValue(ASSEMBLED) ? SHORT[s.getValue(FACING).getIndex()] : FULL_BLOCK_AABB;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return s.getValue(ASSEMBLED) && f == s.getValue(FACING) ? BlockFaceShape.UNDEFINED : BlockFaceShape.SOLID;
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }
    }

    static void setAssembled(World w, BlockPos pos, boolean on) {
        IBlockState s = w.getBlockState(pos);
        if (s.getBlock() instanceof KineticJointBlock && s.getValue(KineticJointBlock.ASSEMBLED) != on)
            nl.melonstudios.create.util.Utils.setBlockKineticTESafe(w, pos, s.withProperty(KineticJointBlock.ASSEMBLED, on), 3);
    }

    // ================================================================== Phys Bearing
    public enum BearingMode { LOCKED, UNLOCKED, FOLLOW_ANGLE }

    /**
     * Phys Bearing: the blocks on its face become their own ship on a revolute joint about the bearing's axis (or the
     * deck it sits on, if that is a ship). Wrench-click a side to change the mode (Clockwork's rotation mode):
     * LOCKED - a stiff motor: holds its angle, turns with the shaft (0.3 x RPM deg a tick); FOLLOW_ANGLE - the same,
     * rigid (Clockwork: a fixed joint at the target angle); UNLOCKED - a velocity motor at the shaft's RPM, a free
     * swing when the shaft stops. Disassembling turns the rotor back to 0 deg first, then puts it back.
     */
    public static class PhysBearing extends KineticJointBlock {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PhysBearingTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PhysBearingTE)) return false;
            PhysBearingTE b = (PhysBearingTE) te;
            if (wrench(player, hand) && !player.isSneaking() && side.getAxis() != state.getValue(FACING).getAxis()) {
                if (!world.isRemote) {
                    b.mode = BearingMode.values()[(b.mode.ordinal() + 1) % 3];
                    b.target = Double.NaN;
                    b.sync();
                    AeroBlocks.say(player, "create.clockwork.phys_bearing_mode." + b.mode.name().toLowerCase(Locale.ROOT));
                }
                return true;
            }
            if (!player.getHeldItem(hand).isEmpty()) return false;
            if (world.isRemote) return true;
            if (player.isSneaking()) {
                AeroBlocks.say(player, "create.clockwork.phys_bearing_status", b.mode.name().toLowerCase(Locale.ROOT), Math.round(b.getSpeed()),
                        b.r.rotorShip != null ? "yes" : b.r.rotor != null ? "not loaded" : "no", deg(b.r.angle(AeroJoints.vec(b.facing()), AeroJoints.ref(b.facing()))));
                return true;
            }
            b.toggle(player);
            return true;
        }
    }

    public static class PhysBearingTE extends TileEntityKinetic implements AeroForces.Source, Joint {
        final Rotor r = new Rotor(this, this);
        BearingMode mode = BearingMode.LOCKED;
        /** angle target (base frame, rad); NaN = take the current angle */
        volatile double target = Double.NaN;
        /** rad/s the shaft asks for (UNLOCKED) */
        volatile double omega;
        volatile boolean aligning;

        @Override
        public Rotor rotor() { return this.r; }

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof PhysBearing ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        Vector3d anchor() { return AeroJoints.face(this.pos, this.facing()); }

        void toggle(EntityPlayer player) {
            if (this.r.assembled()) {
                if (this.r.rotorShip == null) { this.r.clear(); return; }
                this.aligning = true;                                        // turn back to 0, then put it back (tick)
                AeroBlocks.say(player, "create.clockwork.phys_bearing_aligning");
                return;
            }
            String err = this.r.assemble(this.facing(), this.anchor());
            if (err != null) { AeroBlocks.say(player, err); return; }
            this.target = 0;
            this.aligning = false;
            setAssembled(this.world, this.pos, true);
            this.sync();
            AeroBlocks.say(player, "create.clockwork.phys_bearing_assembled");
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            EnumFacing f = this.facing();
            this.r.tick(CwContent.PHYS_BEARING_TOP, f);
            if (!this.r.shortBody()) setAssembled(this.world, this.pos, false);
            if (this.r.rotorShip == null) return;
            double sign = f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1;
            float speed = this.getSpeed();
            this.omega = Math.toRadians(speed * 6.0) * sign;
            double now = this.r.angle(AeroJoints.vec(f), AeroJoints.ref(f));
            if (this.aligning) {
                this.target = 0;
                if (Math.abs(now) < Math.toRadians(5)) {
                    this.r.disassemble(this.anchor(), this.r.rotorAnchor, f);     // on an error (deck not upright) it stays on
                    this.aligning = false;
                    this.sync();
                }
                return;
            }
            if (Double.isNaN(this.target) || this.mode == BearingMode.UNLOCKED) this.target = now;
            else this.target = AeroJoints.wrap(this.target + Math.toRadians(speed * 0.3) * sign);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            if (this.r.rotorShip != null) this.joint(p, false);
        }

        @Override
        public void joint(AeroForces.Phys p, boolean rotorSide) {
            PhysicsObject other = rotorSide ? this.r.ship : this.r.rotorShip;
            EnumFacing f = this.facing();
            double hz = AeroContent.Cfg.jointHz;
            Vector3d ax = AeroJoints.vec(f), ref = AeroJoints.ref(f);
            double s = rotorSide ? -1 : 1;
            AeroJoints.link(p, rotorSide ? this.r.rotorAnchor : this.anchor(), other, rotorSide ? this.anchor() : this.r.rotorAnchor, 0, hz, 1.0, false);
            if (this.aligning || this.mode != BearingMode.UNLOCKED) {
                double t = this.target;
                if (Double.isNaN(t)) t = physAngle(rotorSide ? other : p.ship, rotorSide ? p.ship : other, ax, ref);
                double k = this.mode == BearingMode.LOCKED && !this.aligning ? CwPhys.Cfg.lockedStiffness : 1;
                AeroJoints.hinge(p, ax, ref, other, ax, ref, s * t, hz * k, 0);
            } else {
                AeroJoints.hinge(p, ax, ref, other, ax, ref, Double.NaN, hz, 0);
                if (this.omega != 0) spinDrive(p, ax, other, s * this.omega, CwPhys.Cfg.unlockedDrive);
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            this.r.write(tag);
            tag.setInteger("Mode", this.mode.ordinal());
            if (!Double.isNaN(this.target)) tag.setDouble("Target", this.target);
            tag.setBoolean("Aligning", this.aligning);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.r.read(tag);
            this.mode = BearingMode.values()[MathHelper.clamp(tag.getInteger("Mode"), 0, 2)];
            this.target = tag.hasKey("Target") ? tag.getDouble("Target") : Double.NaN;
            this.aligning = tag.getBoolean("Aligning");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeByte(this.mode.ordinal());
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.mode = BearingMode.values()[buf.readByte() % 3];
        }
    }

    // ================================================================== Phys Piston
    /**
     * Phys Piston: the blocks on its face become a ship on a slider along the piston's axis (rotation locked). The shaft
     * (on its back) pushes it out or pulls it in like a mechanical piston (RPM / 512 blocks a tick), up to Cfg stroke
     * blocks; it holds where it is when the shaft stops. A redstone signal frees the slider (it slides under load
     * between its ends, Clockwork's unpowered-lock rule). Starting the shaft also assembles it, like Clockwork.
     */
    public static class PhysPiston extends KineticJointBlock {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PistonTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof PistonTE)) return true;
            PistonTE t = (PistonTE) te;
            if (player.isSneaking()) {
                AeroBlocks.say(player, "create.clockwork.phys_piston_status", Math.round(t.getSpeed()), t.r.rotorShip != null ? "yes" : t.r.rotor != null ? "not loaded" : "no",
                        Math.round(t.ext * 100) / 100.0, CwPhys.Cfg.physPistonStroke, t.free ? "free" : "held");
                return true;
            }
            t.toggle(player);
            return true;
        }
    }

    public static class PistonTE extends TileEntityKinetic implements AeroForces.Source, Joint {
        final Rotor r = new Rotor(this, this);
        /** wanted extension, blocks (base frame) */
        volatile double ext;
        volatile boolean free;
        /** client: shown extension (+ last tick's) for the poles */
        public float shownExt, shownExtOld;
        private float sentExt = -1;
        private float lastSpeed = Float.NaN;

        @Override
        public Rotor rotor() { return this.r; }

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof PhysPiston ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        Vector3d anchor() { return AeroJoints.face(this.pos, this.facing()); }

        void toggle(@Nullable EntityPlayer player) {
            EnumFacing f = this.facing();
            if (this.r.assembled()) {
                if (this.r.rotorShip == null) { this.r.clear(); return; }
                double e = Math.round(MathHelper.clamp(this.r.along(this.anchor(), AeroJoints.vec(f)), 0, CwPhys.Cfg.physPistonStroke));
                String err = this.r.disassemble(new Vector3d(AeroJoints.vec(f)).mul(e).add(this.anchor()), this.r.rotorAnchor, f);
                if (err != null) { if (player != null) AeroBlocks.say(player, err); return; }
                this.ext = 0;
                this.sync();
                if (player != null) AeroBlocks.say(player, "create.clockwork.phys_piston_disassembled");
                return;
            }
            String err = this.r.assemble(f, this.anchor());
            if (err != null) { if (player != null) AeroBlocks.say(player, err); return; }
            this.ext = 0;
            setAssembled(this.world, this.pos, true);
            this.sync();
            if (player != null) AeroBlocks.say(player, "create.clockwork.phys_piston_assembled");
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.isVirtual()) return;
            if (this.world.isRemote) {
                this.shownExtOld = this.shownExt;
                return;
            }
            EnumFacing f = this.facing();
            float speed = this.getSpeed();
            if (!this.r.assembled() && this.lastSpeed == 0 && speed != 0 && !this.world.isAirBlock(this.pos.offset(f))) this.toggle(null);
            this.lastSpeed = speed;
            this.r.tick(CwContent.PHYS_PISTON_HEAD, f);
            if (!this.r.shortBody()) setAssembled(this.world, this.pos, false);
            double max = CwPhys.Cfg.physPistonStroke;
            if (this.r.rotorShip != null) {
                double now = this.r.along(this.anchor(), AeroJoints.vec(f));
                this.free = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
                // Clockwork's travel sign: + speed pushes out on +Z / -X / -Y facings ... the same rule as its pistons
                double sign = (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1) * (f.getAxis() == EnumFacing.Axis.Z ? 1 : -1);
                double v = MathHelper.clamp(convertToLinear(speed), -0.49F, 0.49F) * sign;
                if (this.free) this.ext = MathHelper.clamp(now, 0, max);
                else this.ext = MathHelper.clamp(MathHelper.clamp(this.ext + v, now - 0.5, now + 0.5), 0, max);
            } else if (!this.r.assembled()) this.ext = 0;
            if (Math.abs(this.sentExt - this.ext) > 0.04) { this.sentExt = (float) this.ext; this.sync(); }
        }

        @Override
        public void physics(AeroForces.Phys p) {
            if (this.r.rotorShip != null) this.joint(p, false);
        }

        @Override
        public void joint(AeroForces.Phys p, boolean rotorSide) {
            PhysicsObject other = rotorSide ? this.r.ship : this.r.rotorShip;
            PhysicsObject base = rotorSide ? other : p.ship, rot = rotorSide ? p.ship : other;
            EnumFacing f = this.facing();
            Vector3d ax = AeroJoints.vec(f), ref = AeroJoints.ref(f);
            double e = this.ext;
            if (this.free) {                                                   // slide: no push along the axis between the ends
                Vector3d a = AeroJoints.worldOf(base, this.anchor()), m = AeroJoints.worldOf(rot, this.r.rotorAnchor);
                e = MathHelper.clamp(m.sub(a).dot(AeroJoints.dirOf(base, ax)), 0, CwPhys.Cfg.physPistonStroke);
            }
            Vector3d basePt = new Vector3d(ax).mul(e).add(this.anchor());
            double hz = AeroContent.Cfg.jointHz;
            AeroJoints.link(p, rotorSide ? this.r.rotorAnchor : basePt, other, rotorSide ? basePt : this.r.rotorAnchor, 0, hz, 1.0, false);
            AeroJoints.hinge(p, ax, ref, other, ax, ref, 0, hz, 0);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            this.r.write(tag);
            tag.setDouble("Ext", this.ext);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.r.read(tag);
            this.ext = tag.getDouble("Ext");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeFloat((float) this.ext);
            buf.writeBoolean(this.r.assembled());
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            float e = buf.readFloat();
            boolean on = buf.readBoolean();
            this.shownExt = on ? e : 0;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }
    }

    // ================================================================== plain directional joint blocks (hinge, gantry, spinoff)
    public abstract static class DirBlock extends Block implements ITileEntityProvider, IBlockTorqueProvider {
        DirBlock(Material m, MapColor c) {
            super(m, c);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockKineticDirectionalBase.FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockKineticDirectionalBase.FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.VALUES[(meta & 7) % 6]); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, side);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) {
            return s.withProperty(BlockKineticDirectionalBase.FACING, r.rotate(s.getValue(BlockKineticDirectionalBase.FACING)));
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }

        static EnumFacing facing(IBlockAccess w, BlockPos p) {
            IBlockState s = w.getBlockState(p);
            return s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING) ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }
    }

    /** a plain tile that keeps its state through property changes */
    public abstract static class PlainTE extends TileEntity implements ITickable {
        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newSate) { return oldState.getBlock() != newSate.getBlock(); }

        void sync() {
            this.markDirty();
            if (this.world != null && !this.world.isRemote) {
                IBlockState s = this.world.getBlockState(this.pos);
                this.world.notifyBlockUpdate(this.pos, s, s, 3);
            }
        }

        @Override
        public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

        @Nullable
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

        @Override
        public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

        EnumFacing facing() { return DirBlock.facing(this.world, this.pos); }

        /** the facing as of the last server tick (the physics thread reads this, never the world) */
        volatile EnumFacing face = EnumFacing.UP;

        void cacheFacing() { this.face = this.facing(); }
    }

    // ================================================================== Hinge
    /**
     * Hinge: a passive pin at right angles to the face it is put on (Clockwork's hinge: no shaft). Right-click turns the
     * blocks on its face into a ship that swings about the pin, between its angle limits (default -90..+90 deg). Wrench:
     * click a pin end to raise that side's limit (15 deg steps, 0..180, 180 = free), click the face or back to turn the
     * pin a quarter (only while apart). The rotor gets a Hinge Attachment in the hinge's place. It comes apart only near
     * 0 deg (Clockwork: "return the hinge to its straight position").
     */
    public static class Hinge extends DirBlock {
        /** false: the pin lies along the first axis at right angles to the face (X, else Z for an east / west face); true: the other one */
        public static final PropertyBool ALT = PropertyBool.create("alt");
        static final AxisAlignedBB[] BACK = boxes(11 / 16.0, false);

        public Hinge() {
            super(Material.IRON, MapColor.IRON);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.UP).withProperty(ALT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockKineticDirectionalBase.FACING, ALT); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockKineticDirectionalBase.FACING).getIndex() | (s.getValue(ALT) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.VALUES[(meta & 7) % 6]).withProperty(ALT, (meta & 8) != 0);
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            boolean alt = side.getAxis() == EnumFacing.Axis.Y && placer.getHorizontalFacing().getAxis() == EnumFacing.Axis.X;
            return super.getStateForPlacement(w, p, side, hx, hy, hz, meta, placer, hand).withProperty(ALT, alt);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) {
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            EnumFacing.Axis turned = r.rotate(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis(s))).getAxis();
            EnumFacing nf = r.rotate(f);
            IBlockState out = s.withProperty(BlockKineticDirectionalBase.FACING, nf).withProperty(ALT, false);
            return axis(out) == turned ? out : out.withProperty(ALT, true);
        }

        /** the pin's axis */
        static EnumFacing.Axis axis(IBlockState s) {
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            boolean alt = s.getValue(ALT);
            switch (f.getAxis()) {
                case Y: return alt ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
                case Z: return alt ? EnumFacing.Axis.Y : EnumFacing.Axis.X;
                default: return alt ? EnumFacing.Axis.Y : EnumFacing.Axis.Z;
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BACK[s.getValue(BlockKineticDirectionalBase.FACING).getIndex()]; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == s.getValue(BlockKineticDirectionalBase.FACING).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new HingeTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof HingeTE)) return false;
            HingeTE h = (HingeTE) te;
            if (wrench(player, hand) && !player.isSneaking()) {
                if (world.isRemote) return true;
                EnumFacing.Axis ax = axis(state);
                if (side.getAxis() == ax) {
                    if (side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE) h.upper = (h.upper + 15) % 195;
                    else h.lower = (h.lower + 15) % 195;
                    h.sync();
                    AeroBlocks.say(player, "create.clockwork.hinge_limits", h.lower, h.upper);
                } else if (!h.r.assembled()) {
                    world.setBlockState(pos, state.cycleProperty(ALT), 3);
                    AeroBlocks.say(player, "create.clockwork.hinge_axis", axis(world.getBlockState(pos)).getName().toUpperCase(Locale.ROOT));
                }
                return true;
            }
            if (!player.getHeldItem(hand).isEmpty()) return false;
            if (world.isRemote) return true;
            if (player.isSneaking()) {
                AeroBlocks.say(player, "create.clockwork.hinge_status", h.r.rotorShip != null ? "yes" : h.r.rotor != null ? "not loaded" : "no",
                        deg(h.r.angle(h.axisVec(), h.refVec())), h.lower, h.upper);
                return true;
            }
            h.toggle(player);
            return true;
        }
    }

    public static class HingeTE extends PlainTE implements AeroForces.Source, Joint {
        final Rotor r = new Rotor(this, this);
        /** limits, degrees (lower is the negative side) */
        int lower = 90, upper = 90;

        @Override
        public Rotor rotor() { return this.r; }

        volatile Vector3d axisC = new Vector3d(1, 0, 0);

        Vector3d axisVec() {
            IBlockState s = this.world.getBlockState(this.pos);
            EnumFacing.Axis a = s.getBlock() instanceof Hinge ? Hinge.axis(s) : EnumFacing.Axis.X;
            return AeroJoints.vec(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, a));
        }

        /** 12 o'clock of the pin: the way the hinge faces */
        Vector3d refVec() { return AeroJoints.vec(this.facing()); }

        Vector3d anchor() { return AeroJoints.centre(this.pos); }

        void toggle(EntityPlayer player) {
            if (this.r.assembled()) {
                if (this.r.rotorShip == null) { this.r.clear(); return; }
                if (Math.abs(this.r.angle(this.axisVec(), this.refVec())) > Math.toRadians(5)) {
                    AeroBlocks.say(player, "create.clockwork.hinge_neutral"); return;
                }
                String err = this.r.disassemble(this.anchor(), this.r.rotorAnchor, this.facing());
                AeroBlocks.say(player, err != null ? err : "create.clockwork.hinge_disassembled");
                this.sync();
                return;
            }
            String err = this.r.assemble(this.facing(), this.anchor());
            AeroBlocks.say(player, err != null ? err : "create.clockwork.hinge_assembled");
            this.sync();
        }

        @Override
        public void update() {
            if (this.world.isRemote) return;
            this.cacheFacing();
            this.axisC = this.axisVec();
            this.r.tick(CwContent.HINGE_ATTACHMENT, this.facing());
            this.r.shortBody();
        }

        @Override
        public void physics(AeroForces.Phys p) {
            if (this.r.rotorShip != null) this.joint(p, false);
        }

        @Override
        public void joint(AeroForces.Phys p, boolean rotorSide) {
            PhysicsObject other = rotorSide ? this.r.ship : this.r.rotorShip;
            Vector3d ax = new Vector3d(this.axisC), ref = AeroJoints.vec(this.face);
            double hz = AeroContent.Cfg.jointHz;
            AeroJoints.link(p, rotorSide ? this.r.rotorAnchor : this.anchor(), other, rotorSide ? this.anchor() : this.r.rotorAnchor, 0, hz, 1.0, false);
            // free between the limits (a little friction), held at a limit beyond it
            double angle = physAngle(rotorSide ? other : p.ship, rotorSide ? p.ship : other, ax, ref);
            double lo = -Math.toRadians(this.lower), hi = Math.toRadians(this.upper);
            double t = this.upper >= 180 && this.lower >= 180 ? Double.NaN : angle > hi ? hi : angle < lo ? lo : Double.NaN;
            AeroJoints.hinge(p, ax, ref, other, ax, ref, Double.isNaN(t) ? t : (rotorSide ? -t : t), hz, CwPhys.Cfg.hingeFriction);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            this.r.write(tag);
            tag.setInteger("Lower", this.lower);
            tag.setInteger("Upper", this.upper);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.r.read(tag);
            if (tag.hasKey("Lower")) this.lower = MathHelper.clamp(tag.getInteger("Lower"), 0, 180);
            if (tag.hasKey("Upper")) this.upper = MathHelper.clamp(tag.getInteger("Upper"), 0, 180);
        }
    }

    // ================================================================== Phys Gantry
    /**
     * Physical Gantry Carriage: put it on a Create Gantry Shaft (facing away from it). Right-click, or turning the shaft,
     * makes the carriage and everything on it a ship that slides along the shaft line (as far as the shaft goes),
     * rotation locked. The shaft drives it like a gantry (its pinion speed); wrench-click switches LOCKED (held by the
     * shaft) / FREE (slides under load between the shaft's ends). Right-click it again to put it back on the shaft.
     */
    public static class PhysGantry extends DirBlock {
        public PhysGantry() {
            super(Material.IRON, MapColor.GOLD);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.UP));
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new GantryTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof GantryTE)) return false;
            GantryTE g = (GantryTE) te;
            if (wrench(player, hand) && !player.isSneaking()) {
                if (!world.isRemote) {
                    g.freeMode = !g.freeMode;
                    g.sync();
                    AeroBlocks.say(player, g.freeMode ? "create.clockwork.phys_gantry_free" : "create.clockwork.phys_gantry_locked");
                }
                return true;
            }
            if (!player.getHeldItem(hand).isEmpty()) return false;
            if (world.isRemote) return true;
            if (player.isSneaking()) {
                AeroBlocks.say(player, "create.clockwork.phys_gantry_status", g.assembled ? "yes" : "no", Math.round(g.ext * 100) / 100.0, g.lo, g.hi,
                        g.freeMode ? "free" : "locked");
                return true;
            }
            g.toggle(player);
            return true;
        }
    }

    public static class GantryTE extends PlainTE implements AeroForces.Source {
        boolean assembled, freeMode;
        /** the shaft block under the carriage when it was built (base space), the shaft's direction, its extent there */
        @Nullable
        BlockPos railOrigin, startPos;
        EnumFacing railDir = EnumFacing.NORTH;
        int lo, hi;
        @Nullable
        UUID baseId;
        volatile double ext;
        @Nullable
        volatile PhysicsObject base, me;
        private boolean lastTurning;
        private final AeroForces.Source reaction = p -> { if (this.me != null && !this.isInvalid()) this.joint(p, false); };
        @Nullable
        private UUID listedOn;

        private int waiting;

        Vector3d basePoint(double e) {
            BlockPos o = this.railOrigin == null ? this.pos : this.railOrigin;
            return AeroJoints.centre(o).add(AeroJoints.vec(this.face)).add(AeroJoints.vec(this.railDir).mul(e));
        }

        void toggle(@Nullable EntityPlayer player) {
            if (this.assembled) {
                PhysicsObject m = this.me;
                if (m == null) return;
                double e = Math.round(MathHelper.clamp(this.measure(), this.lo, this.hi));
                this.assembled = false;                                        // the copy that lands is a plain carriage again
                this.lastTurning = true;
                String err = AeroJoints.Merge.into(this.world, this.base, m, this.basePoint(e), AeroJoints.centre(this.pos), this.facing());
                if (err != null) this.assembled = true;
                else this.list(null);
                if (player != null) AeroBlocks.say(player, err != null ? err : "create.clockwork.phys_gantry_disassembled");
                return;
            }
            EnumFacing f = this.facing();
            BlockPos origin = this.pos.offset(f.getOpposite());
            IBlockState shaft = this.world.getBlockState(origin);
            if (shaft.getBlock() != BlockInit.GANTRY_SHAFT || shaft.getValue(BlockKineticDirectionalBase.FACING).getAxis() == f.getAxis()) {
                if (player != null) AeroBlocks.say(player, "create.clockwork.phys_gantry_no_shaft");
                return;
            }
            EnumFacing dir = shaft.getValue(BlockKineticDirectionalBase.FACING);
            int a = 0, b = 0;
            while (a > -256 && isRail(origin.offset(dir, a - 1), dir)) a--;
            while (b < 256 && isRail(origin.offset(dir, b + 1), dir)) b++;
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            this.railOrigin = origin;
            this.railDir = dir;
            this.lo = a;
            this.hi = b;
            this.baseId = s == null ? null : s.getUuid();
            this.ext = 0;
            this.assembled = true;
            this.startPos = this.pos;
            this.waiting = 0;
            this.markDirty();
            AeroJoints.ROTOR_STARTS.put(this.pos, f);
            ShipData made = AeroShips.buildShipData(this.world, this.pos);
            if (made == null) {
                AeroJoints.ROTOR_STARTS.remove(this.pos);
                this.assembled = false;
                this.markDirty();
                if (player != null) AeroBlocks.say(player, "create.aeronautics.swivel_failed");
                return;
            }
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.7F, 1.2F);
            if (player != null) AeroBlocks.say(player, "create.clockwork.phys_gantry_assembled");
        }

        boolean isRail(BlockPos p, EnumFacing dir) {
            IBlockState s = this.world.getBlockState(p);
            return s.getBlock() == BlockInit.GANTRY_SHAFT && s.getValue(BlockKineticDirectionalBase.FACING) == dir;
        }

        /** how far along the rail the carriage is now (game-tick poses) */
        double measure() {
            PhysicsObject m = this.me, b = this.base;
            if (m == null) return 0;
            Vector3d at = new Vector3d(AeroJoints.centre(this.pos)), o = this.basePoint(0), d = AeroJoints.vec(this.railDir);
            m.getShipTransformationManager().getCurrentTickTransform().transformPosition(at, TransformType.SUBSPACE_TO_GLOBAL);
            if (b != null) {
                b.getShipTransformationManager().getCurrentTickTransform().transformPosition(o, TransformType.SUBSPACE_TO_GLOBAL);
                b.getShipTransformationManager().getCurrentTickTransform().transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
            }
            return at.sub(o).dot(d);
        }

        @Override
        public void update() {
            if (this.world.isRemote) return;
            this.cacheFacing();
            PhysicsObject m = AeroContent.ship(this.world, this.pos);
            if (!this.assembled) {
                this.list(null);
                // a turning shaft under it assembles it (Clockwork), once per start
                TileEntity st = this.world.getTileEntity(this.pos.offset(this.facing().getOpposite()));
                boolean turning = st instanceof TileEntityGantryShaft && ((TileEntityGantryShaft) st).pinionSpeed() != 0;
                if (turning && !this.lastTurning) this.toggle(null);
                this.lastTurning = turning;
                return;
            }
            if (m == null || m.getUuid().equals(this.baseId)) {
                // the world copy before VS has moved it onto the new ship; if VS never does, give up after 5 s
                if (++this.waiting > 100) { this.assembled = false; this.markDirty(); }
                return;
            }
            if (this.startPos != null) { AeroJoints.ROTOR_STARTS.remove(this.startPos); }
            this.me = m;
            AeroForces.serverTick(this.world, this.pos, m);
            if (!m.isPhysicsEnabled() && m.getDeconstructState() == PhysicsObject.DeconstructState.NOT_DECONSTRUCTING) m.setPhysicsEnabled(true);
            PhysicsObject b = AeroShips.byId(this.world, this.baseId);
            this.base = b;
            if (this.baseId != null && b == null) { this.list(null); this.me = null; return; }
            this.list(b == null ? null : b.getUuid());
            double now = this.measure();
            if (this.freeMode) { this.ext = MathHelper.clamp(now, this.lo, this.hi); return; }
            BlockPos under = this.railOrigin == null ? null : this.railOrigin.offset(this.railDir, (int) Math.round(MathHelper.clamp(now, this.lo, this.hi)));
            TileEntity st = under == null ? null : this.world.getTileEntity(under);
            double v = st instanceof TileEntityGantryShaft ? ((TileEntityGantryShaft) st).pinionSpeed() : 0;
            this.ext = MathHelper.clamp(MathHelper.clamp(this.ext + v, now - 0.5, now + 0.5), this.lo, this.hi);
        }

        /** keep the base-side reaction on the rail's ship (if the rail is on one) */
        private void list(@Nullable UUID on) {
            if (on != null && on.equals(this.listedOn)) return;
            if (this.listedOn != null) {
                List<AeroForces.Source> l = AeroForces.EXTRA.get(this.listedOn);
                if (l != null) l.remove(this.reaction);
            }
            this.listedOn = on;
            if (on != null) AeroForces.EXTRA.computeIfAbsent(on, k -> new CopyOnWriteArrayList<>()).add(this.reaction);
        }

        @Override
        public void invalidate() {
            super.invalidate();
            if (this.world != null && !this.world.isRemote) this.list(null);
        }

        @Override
        public void onChunkUnload() {
            super.onChunkUnload();
            if (!this.world.isRemote) this.list(null);
        }

        /** the carriage's own ship (rotor side) */
        @Override
        public void physics(AeroForces.Phys p) {
            if (this.assembled && this.me != null && this.me.getUuid().equals(p.ship.getUuid())) this.joint(p, true);
        }

        void joint(AeroForces.Phys p, boolean carriageSide) {
            PhysicsObject other = carriageSide ? this.base : this.me;
            EnumFacing f = this.face;
            Vector3d ax = AeroJoints.vec(f), ref = AeroJoints.ref(f);
            double e = this.ext;
            if (this.freeMode) {
                PhysicsObject b = carriageSide ? other : p.ship, m = carriageSide ? p.ship : other;
                Vector3d d = AeroJoints.worldOf(m, AeroJoints.centre(this.pos)).sub(AeroJoints.worldOf(b, this.basePoint(0)));
                e = MathHelper.clamp(d.dot(AeroJoints.dirOf(b, AeroJoints.vec(this.railDir))), this.lo, this.hi);
            }
            Vector3d bp = this.basePoint(e), mp = AeroJoints.centre(this.pos);
            double hz = AeroContent.Cfg.jointHz;
            AeroJoints.link(p, carriageSide ? mp : bp, other, carriageSide ? bp : mp, 0, hz, 1.0, false);
            AeroJoints.hinge(p, ax, ref, other, ax, ref, 0, hz, 0);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setBoolean("Assembled", this.assembled);
            tag.setBoolean("Free", this.freeMode);
            if (this.railOrigin != null) tag.setLong("RailOrigin", this.railOrigin.toLong());
            if (this.startPos != null) tag.setLong("StartPos", this.startPos.toLong());
            tag.setByte("RailDir", (byte) this.railDir.getIndex());
            tag.setInteger("Lo", this.lo);
            tag.setInteger("Hi", this.hi);
            if (this.baseId != null) tag.setUniqueId("Base", this.baseId);
            tag.setDouble("Ext", this.ext);
            tag.setBoolean("Turning", this.lastTurning);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.lastTurning = tag.getBoolean("Turning");
            this.assembled = tag.getBoolean("Assembled");
            this.freeMode = tag.getBoolean("Free");
            this.railOrigin = tag.hasKey("RailOrigin") ? BlockPos.fromLong(tag.getLong("RailOrigin")) : null;
            this.startPos = tag.hasKey("StartPos") ? BlockPos.fromLong(tag.getLong("StartPos")) : null;
            this.railDir = EnumFacing.VALUES[tag.getByte("RailDir") % 6];
            this.lo = tag.getInteger("Lo");
            this.hi = tag.getInteger("Hi");
            this.baseId = tag.hasUniqueId("Base") ? tag.getUniqueId("Base") : null;
            this.ext = tag.getDouble("Ext");
        }
    }

    // ================================================================== Spinoff Bearing
    static final Set<SpinoffTE> SPINOFFS = ConcurrentHashMap.newKeySet();

    /**
     * Spinoff Bearing: two of them facing each other on different bodies (two ships, or a ship and the ground) catch when
     * their faces come within reach and join as a free-spinning axle (a wheel on a cart, a rotor on a mast). A redstone
     * signal on either lets go (and keeps it from catching). Not powered by a shaft.
     */
    public static class SpinoffBearing extends DirBlock {
        public SpinoffBearing() {
            super(Material.IRON, MapColor.STONE);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.UP));
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new SpinoffTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty() || !player.isSneaking()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof SpinoffTE) {
                SpinoffTE s = (SpinoffTE) te;
                AeroBlocks.say(player, "create.clockwork.spinoff_status", s.partner != null ? "joined" : s.cooldown > 0 || world.isBlockIndirectlyGettingPowered(pos) > 0 ? "released" : "waiting");
            }
            return true;
        }
    }

    public static class SpinoffTE extends PlainTE implements AeroForces.Source {
        @Nullable
        volatile SpinoffTE partner;
        @Nullable
        volatile PhysicsObject ship, partnerShip;
        volatile boolean leader;
        int cooldown;

        Vector3d face() { return AeroJoints.face(this.pos, this.facing()); }

        /** face point + facing in the world (game-tick pose) */
        Vector3d worldFace() {
            Vector3d v = this.face();
            PhysicsObject s = this.ship;
            if (s != null) s.getShipTransformationManager().getCurrentTickTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
            return v;
        }

        Vector3d worldDir() {
            Vector3d v = AeroJoints.vec(this.facing());
            PhysicsObject s = this.ship;
            if (s != null) s.getShipTransformationManager().getCurrentTickTransform().transformDirection(v, TransformType.SUBSPACE_TO_GLOBAL);
            return v;
        }

        void release() {
            SpinoffTE o = this.partner;
            this.partner = null;
            this.partnerShip = null;
            this.cooldown = 10;
            if (o != null && o.partner == this) { o.partner = null; o.partnerShip = null; o.cooldown = 10; }
        }

        @Override
        public void update() {
            if (this.world.isRemote) return;
            this.cacheFacing();
            SPINOFFS.add(this);
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            this.ship = s;
            if (s != null) AeroForces.serverTick(this.world, this.pos, s);
            if (this.cooldown > 0) this.cooldown--;
            boolean powered = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
            SpinoffTE o = this.partner;
            if (o != null) {
                if (powered || o.isInvalid() || o.getWorld() != this.world || o.partner != this
                        || o.worldFace().distance(this.worldFace()) > CwPhys.Cfg.spinoffBreak) { this.release(); return; }
                this.partnerShip = o.ship;
                return;
            }
            if (powered || this.cooldown > 0) return;
            Vector3d me = this.worldFace(), dir = this.worldDir();
            UUID myShip = s == null ? null : s.getUuid();
            for (SpinoffTE c : SPINOFFS) {
                if (c == this || c.isInvalid()) { if (c.isInvalid()) SPINOFFS.remove(c); continue; }
                if (c.getWorld() != this.world || c.partner != null || c.cooldown > 0) continue;
                PhysicsObject cs = c.ship;
                UUID theirShip = cs == null ? null : cs.getUuid();
                if (myShip == null && theirShip == null) continue;                    // one end must be a ship
                if (myShip != null && myShip.equals(theirShip)) continue;
                if (c.world.isBlockIndirectlyGettingPowered(c.pos) > 0) continue;
                if (c.worldFace().distance(me) > CwPhys.Cfg.spinoffReach || c.worldDir().dot(dir) > -0.75) continue;
                this.partner = c;
                this.partnerShip = cs;
                this.leader = true;
                c.partner = this;
                c.partnerShip = s;
                c.leader = false;
                this.world.playSound(null, this.pos, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.6F, 1.4F);
                break;
            }
        }

        @Override
        public void invalidate() {
            super.invalidate();
            if (this.world != null && !this.world.isRemote) { this.release(); SPINOFFS.remove(this); }
        }

        @Override
        public void onChunkUnload() {
            super.onChunkUnload();
            if (!this.world.isRemote) { this.release(); SPINOFFS.remove(this); }
        }

        @Override
        public void physics(AeroForces.Phys p) {
            SpinoffTE o = this.partner;
            if (o == null) return;
            PhysicsObject other = this.partnerShip;
            EnumFacing f = this.face, of = o.face;
            double hz = AeroContent.Cfg.jointHz;
            AeroJoints.link(p, AeroJoints.face(this.pos, f), other, AeroJoints.face(o.pos, of), 0, hz, 1.0, false);
            AeroJoints.hinge(p, AeroJoints.vec(f), AeroJoints.ref(f), other, AeroJoints.vec(of).negate(), AeroJoints.ref(of), Double.NaN, hz, CwPhys.Cfg.spinoffFriction);
        }
    }
}
