package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroContent;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Clockwork's wings: a Wing / Flap block on a ship is a 1 x 1 m lifting surface. Clockwork lets VS2 compute wing lift;
 * VS1 has no wings, so the aerodynamics here are Clockwork's own propeller-blade polar (PropellerAerodynamics.kt,
 * Apache-2.0: thin-aerofoil lift 2 pi alpha that blends into flat-plate sin 2 alpha past the stall at 12-30 deg, drag
 * 0.01 + 0.01 CL^2 -> 2 sin^2 alpha) applied to each block as a section whose chord follows the airflow across it.
 * Horizontal wings get Clockwork's camber bias (+10 deg: they lift a little when flying level); vertical ones (fins,
 * rudders) stay symmetric. Force = 0.5 rho |v| A (CL span x v - CD v) x gameplay multiplier (blocks weigh 500 kg+).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwAero {
    private CwAero() { }

    private static final double PROFILE_DRAG = 0.01;
    private static final double STALL_START = Math.toRadians(12.0), STALL_END = Math.toRadians(30.0);

    /** {lift, drag} coefficients at this angle of attack (radians) - Clockwork's polar */
    static double[] coefficients(double alpha) {
        if (!Double.isFinite(alpha)) return new double[]{0, 0};
        double a = Math.IEEEremainder(alpha, Math.PI);
        double tr = Math.max(0, Math.min(1, (Math.abs(a) - STALL_START) / (STALL_END - STALL_START)));
        double blend = tr * tr * (3 - 2 * tr);
        double attachedLift = 2 * Math.PI * a;
        double separatedLift = Math.sin(2 * a);
        double attachedDrag = PROFILE_DRAG + 0.01 * attachedLift * attachedLift;
        double separatedDrag = PROFILE_DRAG + 2 * Math.pow(Math.sin(a), 2);
        return new double[]{attachedLift * (1 - blend) + separatedLift * blend, attachedDrag * (1 - blend) + separatedDrag * blend};
    }

    /** air density (kg/m^3) at a world height: thins like the Aeronautics balloons (same scale height) */
    static double density(double y) {
        return 1.225 * Math.exp(-Math.max(0, y - 63) / Math.max(10, AeroContent.Cfg.airScaleHeight));
    }

    /**
     * Force (world space, newtons) on a flat surface of `area` m^2 with unit normal n moving through still air at v.
     * @param camber extra angle of attack (radians) toward +n (0 = symmetric surface)
     */
    static Vector3d plate(Vector3dc v, Vector3dc n, double area, double camber, double rho, double multiplier) {
        double speed = v.length();
        if (speed < 0.3 || !Double.isFinite(speed)) return new Vector3d();
        if (speed > CwContent.Cfg.maxAirspeed) speed = CwContent.Cfg.maxAirspeed;            // stiff forces must not explode
        double vn = v.dot(n);
        Vector3d chord = new Vector3d(v).sub(new Vector3d(n).mul(vn));
        double vc = chord.length();
        if (vc < 1e-6) chord.set(perpendicular(n)); else chord.div(vc);
        Vector3d span = new Vector3d(chord).cross(n);                                          // span x chord = n
        double alpha = Math.atan2(-vn, vc) + camber;
        double[] c = coefficients(alpha);
        Vector3d vs = new Vector3d(v).normalize(speed);
        double q = 0.5 * rho * speed * area * multiplier;
        Vector3d f = new Vector3d(span).cross(vs).mul(c[0]).sub(new Vector3d(vs).mul(c[1])).mul(q);
        double cap = CwContent.Cfg.maxForcePerBlock * area;
        if (f.length() > cap) f.normalize(cap);
        return f.isFinite() ? f : new Vector3d();
    }

    static Vector3d perpendicular(Vector3dc a) {
        Vector3d c = Math.abs(a.y()) < 0.9 ? new Vector3d(0, 1, 0) : new Vector3d(0, 0, -1);
        return c.sub(new Vector3d(a).mul(c.dot(a))).normalize();
    }

    /** right-handed turn of v about a unit axis by `rad` (same sense as GlStateManager.rotate) */
    static Vector3d turn(Vector3dc v, Vector3dc axis, double rad) {
        return new Vector3d(v).rotateAxis(rad, axis.x(), axis.y(), axis.z());
    }

    static Vector3d unit(EnumFacing.Axis a) {
        return a == EnumFacing.Axis.X ? new Vector3d(1, 0, 0) : a == EnumFacing.Axis.Y ? new Vector3d(0, 1, 0) : new Vector3d(0, 0, 1);
    }

    /** physics-thread view of one point on a ship: velocity + world frame */
    public static final class Air {
        final PhysicsObject ship;
        final PhysicsCalculations calc;
        final ShipTransform t;

        @Nullable
        public static Air of(@Nullable PhysicsObject ship) {
            if (ship == null) return null;
            PhysicsCalculations c = ship.getPhysicsCalculations();
            ShipTransform t = ship.getShipTransformationManager().getCurrentPhysicsTransform();
            return c == null || t == null ? null : new Air(ship, c, t);
        }

        private Air(PhysicsObject ship, PhysicsCalculations calc, ShipTransform t) {
            this.ship = ship;
            this.calc = calc;
            this.t = t;
        }

        Vector3d dir(Vector3dc shipDir) {
            Vector3d d = new Vector3d(shipDir);
            this.t.transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
            return d;
        }

        Vector3d pos(Vector3dc shipPoint) {
            Vector3d d = new Vector3d(shipPoint);
            this.t.transformPosition(d, TransformType.SUBSPACE_TO_GLOBAL);
            return d;
        }

        Vector3d velocity(Vector3dc shipPoint) {
            Vector3d r = new Vector3d(shipPoint).sub(this.calc.getPhysCenterOfMass());
            this.t.transformDirection(r, TransformType.SUBSPACE_TO_GLOBAL);
            return new Vector3d(this.calc.getVelocityAtPoint(r));
        }

        /** the lift/drag of a surface at a ship-space point with a ship-space normal; camber only for flat-lying WINGS
         *  (flaps are control surfaces: symmetric, so a tail of flaps does not lift the tail and tip the nose down) */
        public Vector3d surface(Vector3dc shipPoint, Vector3dc shipNormal, double area, boolean cambered) {
            Vector3d n = this.dir(shipNormal).normalize();
            double camber = cambered && Math.abs(shipNormal.y()) > 0.7 ? Math.toRadians(CwContent.Cfg.wingCamber) * Math.signum(shipNormal.y()) : 0;
            Vector3d v = this.velocity(shipPoint);
            double rho = density(this.pos(shipPoint).y);
            return plate(v, n, area, camber, rho, CwContent.Cfg.wingForceMultiplier);
        }
    }

    // ================================================================== Wing / Flap blocks
    public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class);
    /** in-plane neighbours of the same kind (the corner caps sit only where the panel ends) - actual state only */
    public static final PropertyBool N = PropertyBool.create("n"), S = PropertyBool.create("s"), E = PropertyBool.create("e"), W = PropertyBool.create("w");

    private static final AxisAlignedBB[] PLATE = {
            new AxisAlignedBB(6 / 16.0, 0, 0, 10 / 16.0, 1, 1),
            new AxisAlignedBB(0, 6 / 16.0, 0, 1, 10 / 16.0, 1),
            new AxisAlignedBB(0, 0, 6 / 16.0, 1, 1, 10 / 16.0)};

    /**
     * Wing (and Flap, the one flap bearings move): a thin panel; its normal is the axis of the face it was placed
     * against. Neighbouring panels of the same kind and axis stick together on contraptions (create:sticksToSelf).
     */
    public static class Wing extends Block implements IBlockForceProvider {
        public final boolean flap;
        /** dye colour (EnumDyeColor meta) of a dyed wing / flap, -1 = undyed canvas */
        public final int color;

        public Wing(boolean flap) { this(flap, -1); }

        public Wing(boolean flap, int color) {
            super(Material.WOOD, color >= 0 ? MapColor.getBlockColor(net.minecraft.item.EnumDyeColor.byMetadata(color)) : flap ? MapColor.SAND : MapColor.SNOW);
            this.flap = flap;
            this.color = color;
            this.setHardness(1.0F).setResistance(3.0F);
            this.setSoundType(SoundType.CLOTH);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Y)
                    .withProperty(N, false).withProperty(S, false).withProperty(E, false).withProperty(W, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, N, S, E, W); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AXIS).ordinal(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, meta)]); }

        /** n/s/e/w are the panel's own "up/down/right/left" in its plane, from the model's point of view (see gen_clockwork) */
        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            EnumFacing[] in = inPlane(s.getValue(AXIS));
            return s.withProperty(N, same(w, p, s, in[0])).withProperty(S, same(w, p, s, in[1]))
                    .withProperty(E, same(w, p, s, in[2])).withProperty(W, same(w, p, s, in[3]));
        }

        private boolean same(IBlockAccess w, BlockPos p, IBlockState s, EnumFacing f) {
            IBlockState o = w.getBlockState(p.offset(f));
            // any wing / flap of the same kind continues the panel (dyed ones too: the brass caps only sit on the ends)
            return o.getBlock() instanceof Wing && ((Wing) o.getBlock()).flap == this.flap && o.getValue(AXIS) == s.getValue(AXIS);
        }

        /** the four in-plane directions, in model order n, s, e, w (the model for axis Y; X/Z are it turned) */
        static EnumFacing[] inPlane(EnumFacing.Axis a) {
            switch (a) {
                case X: return new EnumFacing[]{EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.UP, EnumFacing.DOWN};
                case Z: return new EnumFacing[]{EnumFacing.UP, EnumFacing.DOWN, EnumFacing.EAST, EnumFacing.WEST};
                default: return new EnumFacing[]{EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.EAST, EnumFacing.WEST};
            }
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            // against a block: the panel lies flat on that face; sneaking: lie along the look direction instead
            EnumFacing.Axis a = placer.isSneaking() ? EnumFacing.getDirectionFromEntityLiving(p, placer).getAxis() : side.getAxis();
            return this.getDefaultState().withProperty(AXIS, a);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) {
            EnumFacing.Axis a = s.getValue(AXIS);
            if (a != EnumFacing.Axis.Y && (r == Rotation.CLOCKWISE_90 || r == Rotation.COUNTERCLOCKWISE_90))
                return s.withProperty(AXIS, a == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
            return s;
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState s, Mirror m) { return s; }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return PLATE[s.getValue(AXIS).ordinal()]; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        // ---------------- lift (VS physics thread)
        @Nullable
        @Override
        public Vector3dc getBlockForceInWorldSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            Air air = Air.of(ship);
            if (air == null) return null;
            Vector3d at = new Vector3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            return air.surface(at, unit(state.getValue(AXIS)), 1.0, !this.flap);
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) { return null; }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }
    }
}
