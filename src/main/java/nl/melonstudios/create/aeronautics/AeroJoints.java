package nl.melonstudios.create.aeronautics;

import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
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
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraftforge.fml.common.registry.IEntityAdditionalSpawnData;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import org.joml.Matrix3d;
import org.joml.Matrix3dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockTorqueProvider;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ShipData;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Aeronautics port, phase 3: things that join ships to each other (Create Simulated, code MIT): Swivel Bearing (+ its
 * plate), Spring, Docking Connector + Merging Glue, Redstone Magnet, Honey Glue (which blocks a ship is built from).
 * Valkyrien Skies 1 has no joints, so every joint here is a pair of forces: each end runs on its own ship's physics
 * thread (AeroForces hub) and pulls toward the other end - a stiff spring-damper scaled by the two ships' masses,
 * which makes a ball joint; hinges add an axis-aligning torque and an angle servo. A world end never moves.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AeroJoints {
    private AeroJoints() { }

    // ================================================================== joint math (physics thread)
    @Nullable
    public static ShipTransform phys(@Nullable PhysicsObject ship) {
        return ship == null ? null : ship.getShipTransformationManager().getCurrentPhysicsTransform();
    }

    /** world position of a point in `ship` space (world point when ship == null) */
    public static Vector3d worldOf(@Nullable PhysicsObject ship, Vector3dc pt) {
        Vector3d v = new Vector3d(pt);
        ShipTransform t = phys(ship);
        if (t != null) t.transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    public static Vector3d dirOf(@Nullable PhysicsObject ship, Vector3dc d) {
        Vector3d v = new Vector3d(d);
        ShipTransform t = phys(ship);
        if (t != null) t.transformDirection(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    public static Vector3d velocityOf(@Nullable PhysicsObject ship, Vector3dc pt) {
        PhysicsCalculations c = ship == null ? null : ship.getPhysicsCalculations();
        if (c == null) return new Vector3d();
        Vector3d r = new Vector3d(pt).sub(c.getPhysCenterOfMass());
        ShipTransform t = phys(ship);
        if (t != null) t.transformDirection(r, TransformType.SUBSPACE_TO_GLOBAL);
        return new Vector3d(c.getVelocityAtPoint(r));
    }

    public static Vector3d spinOf(@Nullable PhysicsObject ship) {
        PhysicsCalculations c = ship == null ? null : ship.getPhysicsCalculations();
        Vector3d w = c == null ? null : c.getAngularVelocity();
        return w == null ? new Vector3d() : new Vector3d(w);
    }

    public static double massOf(@Nullable PhysicsObject ship) {
        return ship == null || ship.getInertiaData() == null ? Double.POSITIVE_INFINITY : Math.max(1, ship.getInertiaData().getGameTickMass());
    }

    /** moment of inertia about a world axis (infinite for the world) */
    public static double inertiaAbout(@Nullable PhysicsObject ship, Vector3dc axis) {
        PhysicsCalculations c = ship == null ? null : ship.getPhysicsCalculations();
        Matrix3d m = c == null ? null : c.getPhysMOITensor();
        if (m == null) return Double.POSITIVE_INFINITY;
        return Math.max(1, axis.dot(m.transform(new Vector3d(axis))));
    }

    /**
     * Pull my anchor toward the other one (ball joint when rest = 0, else a spring of that length; pullOnly = rope).
     * Spring-damper with natural frequency `hz` and damping ratio `zeta` on the two ships' reduced mass.
     */
    public static void link(AeroForces.Phys p, Vector3dc mine, @Nullable PhysicsObject other, Vector3dc theirs, double rest, double hz, double zeta, boolean pullOnly) {
        Vector3d a = p.worldPos(mine), b = worldOf(other, theirs);
        Vector3d va = p.velocityAt(mine), vb = velocityOf(other, theirs);
        double ma = p.mass(), mb = massOf(other);
        double mu = Double.isInfinite(mb) ? ma : ma * mb / (ma + mb);
        double w = 2 * Math.PI * hz;
        Vector3d f;
        if (rest <= 0) {
            f = new Vector3d(b).sub(a).mul(w * w).add(new Vector3d(vb).sub(va).mul(2 * zeta * w)).mul(mu);
        } else {
            Vector3d d = new Vector3d(b).sub(a);
            double dist = d.length();
            if (dist < 1e-6) return;
            d.div(dist);
            double stretch = dist - rest;
            if (pullOnly && stretch <= 0) return;
            double closing = new Vector3d(vb).sub(va).dot(d);
            f = d.mul(mu * (w * w * stretch + 2 * zeta * w * closing));
        }
        double cap = mu * 300;                                     // never more than 30 g: a broken pose must not explode
        if (f.length() > cap) f.normalize(cap);
        p.push(mine, f);
    }

    /**
     * Turn my axis toward the other's (hinge) and, with an angle target, servo the angle about it.
     * @param target radians the other end should sit at, measured from my reference about my axis (NaN = free)
     */
    public static void hinge(AeroForces.Phys p, Vector3dc myAxis, Vector3dc myRef, @Nullable PhysicsObject other, Vector3dc theirAxis,
                      Vector3dc theirRef, double target, double hz, double friction) {
        Vector3d a = p.worldDir(myAxis).normalize(), b = dirOf(other, theirAxis).normalize();
        Vector3d rel = spinOf(other).sub(p.calc.getAngularVelocity());
        double ia = Math.min(inertiaAbout(p.ship, a), inertiaAbout(other, a));
        Vector3d perp = new Vector3d(a).cross(1, 0, 0);
        if (perp.lengthSquared() < 0.1) perp = new Vector3d(a).cross(0, 1, 0);
        perp.normalize();
        double ip = Math.min(inertiaAbout(p.ship, perp), inertiaAbout(other, perp));
        double w = 2 * Math.PI * hz;
        Vector3d relPerp = new Vector3d(rel).sub(new Vector3d(a).mul(rel.dot(a)));
        Vector3d torque = new Vector3d(a).cross(b).mul(w * w).add(relPerp.mul(2 * w)).mul(ip);
        double spin = rel.dot(a);
        if (Double.isNaN(target)) {
            torque.add(new Vector3d(a).mul(spin * friction * ia));
        } else {
            Vector3d r = p.worldDir(myRef), q = dirOf(other, theirRef);
            double angle = Math.atan2(new Vector3d(r).cross(q).dot(a), r.dot(q));
            double err = wrap(angle - target);
            torque.add(new Vector3d(a).mul(ia * (w * w * err + 2 * w * spin)));
        }
        double cap = Math.min(ia, ip) * 200;
        if (!Double.isFinite(cap)) cap = 1e9;
        if (torque.length() > cap) torque.normalize(cap);
        if (torque.isFinite()) p.calc.addTorque(torque);
    }

    public static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    public static Vector3d vec(EnumFacing f) { return new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ()); }

    /** a unit vector at right angles to a facing (the "12 o'clock" of a hinge) */
    public static Vector3d ref(EnumFacing f) { return f.getAxis() == EnumFacing.Axis.Y ? new Vector3d(0, 0, 1) : new Vector3d(0, 1, 0); }

    public static Vector3d centre(BlockPos p) { return new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    public static Vector3d face(BlockPos p, EnumFacing f) { return centre(p).add(vec(f).mul(0.5)); }

    /** a world end's "ship space" is the world itself; a ship end's is its block space */
    @Nullable
    static Vector3d worldPos(World w, BlockPos pos, Vector3dc local) {
        PhysicsObject ship = AeroContent.ship(w, pos);
        Vector3d v = new Vector3d(local);
        if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    // ================================================================== a block that can run its ship's forces
    /**
     * Joint blocks must push their ship even when it has no Physics Assembler: their tiles take part in the ship's
     * force hub (one of them, or the assembler, applies everything) - see AeroForces.serverTick.
     */
    public abstract static class HubBlock extends Block implements ITileEntityProvider, IBlockTorqueProvider {
        HubBlock(Material m, MapColor c) { super(m, c); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    /** directional hub block (facing = the side it works toward), placed facing away from the clicked face */
    public abstract static class DirHubBlock extends HubBlock {
        DirHubBlock(Material m, MapColor c) {
            super(m, c);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.UP));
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

        static EnumFacing facing(World w, BlockPos p) {
            IBlockState s = w.getBlockState(p);
            return s.getPropertyKeys().contains(BlockKineticDirectionalBase.FACING) ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }
    }

    /** the tile part of a hub block: it keeps its ship's force hub alive (AeroForces.serverTick) */
    public abstract static class HubTE extends LPTileBase implements ITickable, AeroForces.Source {
        @Nullable
        volatile PhysicsObject ship;

        @Override
        public void update() {
            if (this.world.isRemote) { this.clientTick(); return; }
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            this.ship = s;
            if (s != null) AeroForces.serverTick(this.world, this.pos, s);
            this.serverTick();
        }

        void clientTick() { }

        abstract void serverTick();

        EnumFacing facing() { return DirHubBlock.facing(this.world, this.pos); }
    }

    // ================================================================== ship building rules (VS detector hook)
    /**
     * VS asks this for every block it might take into a new ship (MixinShipSpawnDetector). A Swivel Bearing never
     * spreads the search into its other side (unless the search starts at it), and a Honey Glue region around the
     * start takes exactly the solid blocks inside it - stone and dirt too - and nothing outside.
     * @return null = VS's own rule
     */
    @Nullable
    public static Boolean expansion(World world, BlockPos first, int x, int y, int z) {
        BlockPos p = new BlockPos(x, y, z);
        IBlockState s = world.getBlockState(p);
        IBlockState firstState = world.getBlockState(first);
        EnumFacing rf = ROTOR_STARTS.get(first);                                          // building a swivel rotor
        if (rf == null && firstState.getBlock() instanceof SwivelPlate) rf = firstState.getValue(BlockKineticDirectionalBase.FACING);
        boolean rotor = rf != null;
        if (rotor && s.getBlock() instanceof SwivelBearing) return Boolean.FALSE;
        if (rotor) {                     // only what stands in front of the bearing's face: never the deck it sits on
            EnumFacing f = rf;
            int ahead = (x - first.getX()) * f.getFrontOffsetX() + (y - first.getY()) * f.getFrontOffsetY() + (z - first.getZ()) * f.getFrontOffsetZ();
            if (ahead < 0) return Boolean.FALSE;
        }
        if (!rotor && s.getBlock() instanceof SwivelPlate && !p.equals(first)) return Boolean.FALSE;
        AxisAlignedBB glue = HoneyGlue.regionAt(world, first);
        if (glue == null) return null;
        if (!glue.contains(new net.minecraft.util.math.Vec3d(x + 0.5, y + 0.5, z + 0.5))) return Boolean.FALSE;
        return s.getMaterial() != Material.AIR && !s.getMaterial().isLiquid() && s.getBlock() != Blocks.BEDROCK;
    }

    // ================================================================== Swivel Bearing + plate
    /** link id -> live swivel bearing (server) */
    static final Map<UUID, SwivelTE> SWIVELS = new ConcurrentHashMap<>();
    /** block in front of a swivel bearing whose rotor ship is being built -> the bearing's facing (VS detector hook) */
    public static final Map<BlockPos, EnumFacing> ROTOR_STARTS = new ConcurrentHashMap<>();

    /**
     * Right-click (empty hand) with blocks standing on its face: the block on the face and everything touching it (in
     * front of the bearing's face only - a Honey Glue box around it limits it further) becomes its own ship, hinged to
     * this one about the bearing's axis (works on the ground and on a flying ship). Like Aeronautics, the bearing's top
     * plate turns with the rotor: the rotor ship gets a swivel plate in the bearing's own top quarter (the bearing body
     * shrinks to 12/16 while assembled), so the blocks sit right on the plate - no gap. Free-swinging while unpowered and still; a shaft turns it (like a mechanical bearing, 0.3 x RPM degrees a
     * tick); a redstone signal locks it where it is. Right-click again (it snaps to the nearest quarter turn) to put the
     * rotor back. The bearing never joins its two sides when a ship is built.
     */
    public static class SwivelBearing extends BlockKineticDirectionalBase implements ITileEntityProvider, IBlockTorqueProvider {
        public static final net.minecraft.block.properties.PropertyBool ASSEMBLED = net.minecraft.block.properties.PropertyBool.create("assembled");
        /** the body without its plate (assembled), per facing */
        private static final AxisAlignedBB[] BODY = new AxisAlignedBB[6];

        static {
            for (EnumFacing f : EnumFacing.VALUES) {
                double q = 4 / 16.0;
                BODY[f.getIndex()] = new AxisAlignedBB(f == EnumFacing.WEST ? q : 0, f == EnumFacing.DOWN ? q : 0, f == EnumFacing.NORTH ? q : 0,
                        f == EnumFacing.EAST ? 1 - q : 1, f == EnumFacing.UP ? 1 - q : 1, f == EnumFacing.SOUTH ? 1 - q : 1);
            }
        }

        public SwivelBearing() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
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

        /** assembled: the plate belongs to the rotor ship, so the bearing's own box stops short of it (hulls never overlap) */
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.getValue(ASSEMBLED) ? BODY[s.getValue(FACING).getIndex()] : FULL_BLOCK_AABB;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return !s.getValue(ASSEMBLED); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return !s.getValue(ASSEMBLED); }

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
        public TileEntity createNewTileEntity(World world, int meta) { return new SwivelTE(); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof SwivelTE)) return true;
            SwivelTE t = (SwivelTE) te;
            if (player.isSneaking()) {
                AeroBlocks.say(player, "create.aeronautics.swivel_status", Math.round(t.getSpeed()), t.rotorShip != null ? "yes" : t.rotor != null ? "not loaded" : "no",
                        t.locked ? Math.round(Math.toDegrees(t.target)) + " deg" : "free", Math.round(Math.toDegrees(t.currentAngle())));
                return true;
            }
            t.toggle(player);
            return true;
        }
    }

    public static class SwivelTE extends TileEntityKinetic implements AeroForces.Source {
        @Nullable
        UUID link, rotor;
        /** the hinge point / axis / 12 o'clock in the rotor's block space (it was built unrotated) */
        Vector3d rotorAnchor = new Vector3d();
        volatile double target = Double.NaN;
        volatile boolean locked;
        @Nullable
        volatile PhysicsObject ship, rotorShip;
        private int lockedSignal;
        /** where the rotor's plate sits in the rotor's block space (the bearing's own place); null = none / old rotor */
        @Nullable
        BlockPos plateAt;
        /** a rotor put back into the world, still landing: the bearing keeps its short body until it is gone */
        @Nullable
        UUID landing;

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof SwivelBearing ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        Vector3d anchor() { return face(this.pos, this.facing()); }

        void toggle(EntityPlayer player) {
            if (this.rotor != null) { this.disassemble(player); return; }
            EnumFacing f = this.facing();
            BlockPos front = this.pos.offset(f);
            IBlockState fs = this.world.getBlockState(front);
            if (this.world.isAirBlock(front) || fs.getMaterial().isLiquid() || fs.getBlock() == Blocks.BEDROCK) {
                AeroBlocks.say(player, "create.aeronautics.swivel_blocked"); return;
            }
            if (this.link == null) this.link = UUID.randomUUID();
            ROTOR_STARTS.put(front, f);
            ShipData made = AeroShips.buildShipData(this.world, front);
            if (made == null) { ROTOR_STARTS.remove(front); AeroBlocks.say(player, "create.aeronautics.swivel_failed"); return; }
            this.rotor = made.getUuid();
            Vector3dc c = made.getShipTransform().getCenterCoord();              // the rotor's block space: x <-> front + (x - c)
            this.rotorAnchor = new Vector3d(this.anchor()).sub(front.getX(), front.getY(), front.getZ()).add(c);
            // the bearing's own place in the rotor's block space: the plate goes there once VS has built the ship
            this.plateAt = new BlockPos(Math.round(c.x()), Math.round(c.y()), Math.round(c.z())).offset(f.getOpposite());
            this.setAssembled(true);
            this.target = Double.NaN;
            this.sync();
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.7F, 1.2F);
            AeroBlocks.say(player, "create.aeronautics.swivel_assembled");
        }

        /** put the rotor's blocks back: snap to the nearest quarter turn and merge them into this side */
        void disassemble(EntityPlayer player) {
            PhysicsObject r = this.rotorShip;
            if (r == null) { this.rotor = null; this.plateAt = null; this.sync(); return; }
            // the plate never lands: Merge skips it (the bearing stands there), MixinMoveBlocks skips it for the world
            String err = Merge.into(this.world, AeroContent.ship(this.world, this.pos), r, this.anchor(), this.rotorAnchor, this.facing());
            if (err != null) { AeroBlocks.say(player, err); return; }
            BlockPos front = this.pos.offset(this.facing());
            if (this.world.getBlockState(front).getBlock() == AeroContent.SWIVEL_PLATE) this.world.setBlockToAir(front);   // rotors from before 12-02
            this.rotor = null;
            this.rotorShip = null;
            this.plateAt = null;
            this.landing = r.getUuid();                     // the body grows back once the rotor ship is gone (tick)
            this.sync();
            AeroBlocks.say(player, "create.aeronautics.swivel_disassembled");
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            if (this.link != null) SWIVELS.put(this.link, this);
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            this.ship = s;
            if (s != null) AeroForces.serverTick(this.world, this.pos, s);
            this.rotorShip = AeroShips.byId(this.world, this.rotor);
            IBlockState me = this.world.getBlockState(this.pos);
            if (this.rotor == null && me.getBlock() instanceof SwivelBearing && me.getValue(SwivelBearing.ASSEMBLED)
                    && (this.landing == null || AeroShips.byId(this.world, this.landing) == null)) {
                this.landing = null;
                this.setAssembled(false);
            }
            if (this.rotorShip == null) return;
            if (this.plateAt != null && this.world.getBlockState(this.plateAt).getBlock() != AeroContent.SWIVEL_PLATE) {
                ROTOR_STARTS.remove(this.pos.offset(this.facing()));
                this.world.setBlockState(this.plateAt, AeroContent.SWIVEL_PLATE.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, this.facing()), 3);
                TileEntity pt = this.world.getTileEntity(this.plateAt);
                if (pt instanceof PlateTE) { ((PlateTE) pt).link = this.link; pt.markDirty(); }
            }
            // VS builds ships with physics off (the Physics Assembler switches it on for its ship): the rotor swings
            if (!this.rotorShip.isPhysicsEnabled() && this.rotorShip.getDeconstructState() == PhysicsObject.DeconstructState.NOT_DECONSTRUCTING)
                this.rotorShip.setPhysicsEnabled(true);
            float speed = this.getSpeed();
            int signal = this.world.isBlockIndirectlyGettingPowered(this.pos);
            boolean lock = speed != 0 || signal > 0;
            if (lock && (!this.locked || Double.isNaN(this.target))) this.target = this.currentAngle();
            if (speed != 0) {
                double step = Math.toRadians(speed * 0.3) * (this.facing().getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1);
                this.target = wrap(this.target + step);
            }
            this.locked = lock;
            if (signal != this.lockedSignal) { this.lockedSignal = signal; this.markDirty(); }
        }

        void setAssembled(boolean on) {
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof SwivelBearing && s.getValue(SwivelBearing.ASSEMBLED) != on)
                nl.melonstudios.create.util.Utils.setBlockKineticTESafe(this.world, this.pos, s.withProperty(SwivelBearing.ASSEMBLED, on), 3);   // keeps this TE (rotor link)
        }

        /** angle of the rotor about the axis, from the game-tick poses */
        double currentAngle() {
            PhysicsObject r = this.rotorShip;
            if (r == null) return 0;
            EnumFacing f = this.facing();
            Vector3d a = vec(f), my = ref(f), their = ref(f);
            PhysicsObject s = this.ship;
            if (s != null) {
                s.getShipTransformationManager().getCurrentTickTransform().transformDirection(a, TransformType.SUBSPACE_TO_GLOBAL);
                s.getShipTransformationManager().getCurrentTickTransform().transformDirection(my, TransformType.SUBSPACE_TO_GLOBAL);
            }
            r.getShipTransformationManager().getCurrentTickTransform().transformDirection(their, TransformType.SUBSPACE_TO_GLOBAL);
            return Math.atan2(new Vector3d(my).cross(their).dot(a), my.dot(their));
        }

        @Override
        public void physics(AeroForces.Phys p) {
            PhysicsObject r = this.rotorShip;
            if (r == null) return;
            EnumFacing f = this.facing();
            link(p, this.anchor(), r, this.rotorAnchor, 0, AeroContent.Cfg.jointHz, 1.0, false);
            hinge(p, vec(f), ref(f), r, vec(f), ref(f), this.locked ? this.target : Double.NaN, AeroContent.Cfg.jointHz, AeroContent.Cfg.swivelFriction);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.link != null) tag.setUniqueId("Link", this.link);
            if (this.rotor != null) tag.setUniqueId("Rotor", this.rotor);
            tag.setDouble("AX", this.rotorAnchor.x); tag.setDouble("AY", this.rotorAnchor.y); tag.setDouble("AZ", this.rotorAnchor.z);
            if (!Double.isNaN(this.target)) tag.setDouble("Target", this.target);
            if (this.plateAt != null) tag.setLong("PlateAt", this.plateAt.toLong());
            if (this.landing != null) tag.setUniqueId("Landing", this.landing);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null;
            this.rotor = tag.hasUniqueId("Rotor") ? tag.getUniqueId("Rotor") : null;
            this.rotorAnchor = new Vector3d(tag.getDouble("AX"), tag.getDouble("AY"), tag.getDouble("AZ"));
            this.target = tag.hasKey("Target") ? tag.getDouble("Target") : Double.NaN;
            this.plateAt = tag.hasKey("PlateAt") ? BlockPos.fromLong(tag.getLong("PlateAt")) : null;
            this.landing = tag.hasUniqueId("Landing") ? tag.getUniqueId("Landing") : null;
        }
    }

    /** the rotor's base plate: the rotor side of the hinge (and its ship's force hub) */
    public static class SwivelPlate extends DirHubBlock {
        private static final AxisAlignedBB[] BOX = new AxisAlignedBB[6];

        static {                         // the bearing's top quarter on the facing side (it sits in the bearing's place)
            for (EnumFacing f : EnumFacing.VALUES) {
                double q = 12 / 16.0;
                BOX[f.getIndex()] = new AxisAlignedBB(f == EnumFacing.EAST ? q : 0, f == EnumFacing.UP ? q : 0, f == EnumFacing.SOUTH ? q : 0,
                        f == EnumFacing.WEST ? 1 - q : 1, f == EnumFacing.DOWN ? 1 - q : 1, f == EnumFacing.NORTH ? 1 - q : 1);
            }
        }

        public SwivelPlate() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX[s.getValue(BlockKineticDirectionalBase.FACING).getIndex()]; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == s.getValue(BlockKineticDirectionalBase.FACING) ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PlateTE(); }
    }

    public static class PlateTE extends HubTE {
        @Nullable
        UUID link;

        @Override
        void serverTick() { }

        @Override
        public void physics(AeroForces.Phys p) {
            SwivelTE s = this.link == null ? null : SWIVELS.get(this.link);
            if (s == null || s.isInvalid() || s.rotor == null || !s.rotor.equals(p.ship.getUuid())) return;
            EnumFacing f = s.facing();
            PhysicsObject base = s.ship;
            link(p, s.rotorAnchor, base, s.anchor(), 0, AeroContent.Cfg.jointHz, 1.0, false);
            double t = s.locked ? -s.target : Double.NaN;
            hinge(p, vec(f), ref(f), base, vec(f), ref(f), t, AeroContent.Cfg.jointHz, AeroContent.Cfg.swivelFriction);
        }

        @Override
        protected void save(NBTTagCompound tag) { if (this.link != null) tag.setUniqueId("Link", this.link); }

        @Override
        protected void load(NBTTagCompound tag) { this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null; }
    }

    // ================================================================== merging (docking + swivel disassembly)
    public static final class Merge {
        private Merge() { }

        /**
         * Copy every block of `from` into `into` (null = the world) where it is now, after snapping
         * the relative turn to the nearest quarter turn about the vertical. Joined points: `atInto` (into's space) and
         * `atFrom` (from's space) are made to meet exactly. Returns an error message key, or null when done.
         */
        @Nullable
        public static String into(World world, @Nullable PhysicsObject into, PhysicsObject from, Vector3dc atInto, Vector3dc atFrom, EnumFacing axisHint) {
            ShipTransform tf = from.getShipTransformationManager().getCurrentTickTransform();
            // relative turn from -> into (the world: no turn), snapped to the nearest axis permutation
            Matrix3d rel = new Matrix3d(tf.createRotationMatrix(TransformType.SUBSPACE_TO_GLOBAL));
            if (into != null) rel = new Matrix3d(into.getShipTransformationManager().getCurrentTickTransform().createRotationMatrix(TransformType.GLOBAL_TO_SUBSPACE)).mul(rel);
            Vector3d up = rel.transform(new Vector3d(0, 1, 0));
            if (up.y < 0.95 && into == null) {
                // tipped over (a sideways swivel's rotor): let VS align it and put it down. VS turns it about its centre
                // of mass, so it may land a block off the joint - only the upright case below is exact
                from.setPhysicsEnabled(true);
                from.setShipAligningToGrid(true);
                from.setDeconstructState(PhysicsObject.DeconstructState.DECONSTRUCT_NORMAL);
                return null;
            }
            if (up.y < 0.95) return "create.aeronautics.merge_not_upright";
            Vector3d east = rel.transform(new Vector3d(1, 0, 0));
            int quarter = (int) Math.round(Math.atan2(-east.z, east.x) / (Math.PI / 2)) & 3;   // turns about +Y (counter-clockwise from above)
            Rotation rot = quarter == 0 ? Rotation.NONE : quarter == 1 ? Rotation.COUNTERCLOCKWISE_90 : quarter == 2 ? Rotation.CLOCKWISE_180 : Rotation.CLOCKWISE_90;
            // block offset: from-point atFrom lands on into-point atInto
            Vector3d turnedAt = turn(new Vector3d(atFrom), quarter);
            Vector3d shift = new Vector3d(atInto).sub(turnedAt);
            int dx = (int) Math.round(shift.x), dy = (int) Math.round(shift.y), dz = (int) Math.round(shift.z);
            List<BlockPos> blocks = new ArrayList<>();
            for (Chunk c : from.getClaimedChunkCache()) {
                if (c == null) continue;
                ExtendedBlockStorage[] st = c.getBlockStorageArray();
                for (int i = 0; i < st.length; i++) {
                    if (st[i] == Chunk.NULL_BLOCK_STORAGE || st[i].isEmpty()) continue;
                    for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                        if (st[i].get(x, y, z).getMaterial() != Material.AIR)
                            blocks.add(new BlockPos((c.x << 4) + x, (i << 4) + y, (c.z << 4) + z));
                }
            }
            // read everything first, then empty and freeze the old ship, then build it into the new one: the two hulls
            // never overlap for the physics thread (overlapping hulls shove each other apart)
            List<IBlockState> states = new ArrayList<>();
            List<NBTTagCompound> tags = new ArrayList<>();
            for (BlockPos b : blocks) {
                states.add(world.getBlockState(b).withRotation(rot));
                TileEntity te = world.getTileEntity(b);
                tags.add(te == null ? null : te.writeToNBT(new NBTTagCompound()));
            }
            from.setPhysicsEnabled(false);
            for (BlockPos b : blocks) {                                          // empty the old ship so it is not dropped as items
                world.removeTileEntity(b);
                world.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
            }
            for (int i = 0; i < blocks.size(); i++) {
                BlockPos b = blocks.get(i);
                Vector3d t = turn(new Vector3d(b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5), quarter);
                BlockPos to = new BlockPos(Math.floor(t.x) + dx, Math.floor(t.y) + dy, Math.floor(t.z) + dz);
                if (!world.isAirBlock(to)) continue;                            // never overwrite the receiving ship
                world.setBlockState(to, states.get(i), 2);
                NBTTagCompound tag = tags.get(i);
                if (tag != null) {
                    tag.setInteger("x", to.getX()); tag.setInteger("y", to.getY()); tag.setInteger("z", to.getZ());
                    TileEntity copy = TileEntity.create(world, tag);
                    if (copy != null) world.setTileEntity(to, copy);
                }
            }
            from.setDeconstructState(PhysicsObject.DeconstructState.DECONSTRUCT_IMMEDIATE_NO_COPY);
            AeroBlocks.resetKinetics(world, new BlockPos(atInto.x(), atInto.y(), atInto.z()));
            return null;
        }

        /** turn a point by `quarter` quarter turns about the vertical (counter-clockwise seen from above) */
        static Vector3d turn(Vector3d v, int quarter) {
            for (int i = 0; i < quarter; i++) v.set(v.z, v.y, -v.x);
            return v;
        }
    }

    // ================================================================== Spring
    /** spring id -> live end (per side: 0 server, 1 client) */
    @SuppressWarnings("unchecked")
    static final Map<UUID, SpringTE>[] SPRINGS = new Map[]{new ConcurrentHashMap<>(), new ConcurrentHashMap<>()};
    /** player -> the first spring they clicked (to link) */
    static final Map<UUID, UUID> PICKED = new ConcurrentHashMap<>();
    static final double[] SPRING_HZ = {0.6, 1.2, 2.5};

    /**
     * A sprung link between two points (two ships, or a ship and the ground): right-click one Spring, then another
     * (empty hand) to join them at their present distance. Right-click a joined one to cycle soft / medium / stiff,
     * sneak + right-click to unhook. Use it for suspension, towing, a bouncy gangway or a crane that settles.
     */
    public static class Spring extends DirHubBlock {
        public Spring() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(1.5F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new SpringTE(); }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof SpringTE)) return true;
            ((SpringTE) te).click(player);
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof SpringTE && !world.isRemote && AeroContent.ship(world, pos) == null) ((SpringTE) te).unhook();
            super.breakBlock(world, pos, state);
        }
    }

    public static class SpringTE extends HubTE {
        UUID self = UUID.randomUUID();
        @Nullable
        UUID partner;
        double rest = 2;
        int stiffness = 1;

        Vector3d attach() { return face(this.pos, this.facing()); }

        @Nullable
        SpringTE partner() {
            SpringTE t = this.partner == null ? null : SPRINGS[this.world.isRemote ? 1 : 0].get(this.partner);
            return t == null || t.isInvalid() || t.getWorld() != this.world ? null : t;
        }

        void click(EntityPlayer player) {
            if (player.isSneaking()) { this.unhook(); AeroBlocks.say(player, "create.aeronautics.spring_unhooked"); return; }
            if (this.partner != null) {
                this.stiffness = (this.stiffness + 1) % 3;
                SpringTE o = this.partner();
                if (o != null) { o.stiffness = this.stiffness; o.sync(); }
                this.sync();
                AeroBlocks.say(player, "create.aeronautics.spring_stiffness", this.stiffness == 0 ? "soft" : this.stiffness == 1 ? "medium" : "stiff");
                return;
            }
            UUID first = PICKED.remove(player.getUniqueID());
            SpringTE o = first == null ? null : SPRINGS[0].get(first);
            if (o == null || o == this || o.isInvalid()) {
                PICKED.put(player.getUniqueID(), this.self);
                SPRINGS[0].put(this.self, this);
                AeroBlocks.say(player, "create.aeronautics.spring_picked");
                return;
            }
            Vector3d a = worldPos(this.world, this.pos, this.attach()), b = worldPos(o.world, o.pos, o.attach());
            this.rest = o.rest = Math.max(0.5, a.distance(b));
            this.partner = o.self;
            o.partner = this.self;
            this.stiffness = o.stiffness = 1;
            this.sync();
            o.sync();
            AeroBlocks.say(player, "create.aeronautics.spring_linked", String.format("%.1f", this.rest));
        }

        void unhook() {
            SpringTE o = this.partner();
            if (o != null) { o.partner = null; o.sync(); }
            this.partner = null;
            this.sync();
        }

        @Override
        void clientTick() { SPRINGS[1].put(this.self, this); }

        @Override
        void serverTick() { SPRINGS[0].put(this.self, this); }

        @Override
        public void physics(AeroForces.Phys p) {
            SpringTE o = this.partner();
            if (o == null) return;
            link(p, this.attach(), o.ship, o.attach(), this.rest, SPRING_HZ[MathHelper.clamp(this.stiffness, 0, 2)], 0.35, false);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setUniqueId("Self", this.self);
            if (this.partner != null) tag.setUniqueId("Partner", this.partner);
            tag.setDouble("Rest", this.rest);
            tag.setInteger("Stiffness", this.stiffness);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            if (tag.hasUniqueId("Self")) this.self = tag.getUniqueId("Self");
            this.partner = tag.hasUniqueId("Partner") ? tag.getUniqueId("Partner") : null;
            this.rest = tag.getDouble("Rest");
            this.stiffness = tag.getInteger("Stiffness");
        }
    }

    // ================================================================== Docking Connector + Merging Glue
    static final Set<DockTE> DOCKS = ConcurrentHashMap.newKeySet();

    /**
     * Two Docking Connectors facing each other (on two ships, or a ship and the ground) catch when their faces come
     * within Cfg.dockRange blocks: they pull together and lock square (nearest quarter turn). A redstone signal on
     * either lets go (and keeps it from catching). Right-click a docked one with Merging Glue to make the two ships
     * one for good (both must stand upright to each other); docked to the ground, the ship lands there.
     */
    public static class DockingConnector extends DirHubBlock {
        public DockingConnector() {
            super(Material.IRON, MapColor.YELLOW);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new DockTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            ItemStack held = player.getHeldItem(hand);
            if (!(te instanceof DockTE)) return false;
            if (held.getItem() == AeroContent.MERGING_GLUE) {
                if (!world.isRemote) ((DockTE) te).merge(player, held);
                return true;
            }
            if (!held.isEmpty()) return false;
            if (!world.isRemote) AeroBlocks.say(player, ((DockTE) te).partner != null ? "create.aeronautics.dock_docked" : "create.aeronautics.dock_free");
            return true;
        }
    }

    public static class DockTE extends HubTE {
        @Nullable
        volatile DockTE partner;
        volatile double target;
        volatile Vector3d worldFace = new Vector3d();

        Vector3d faceLocal() { return face(this.pos, this.facing()); }

        @Override
        public void invalidate() {
            super.invalidate();
            DOCKS.remove(this);
            DockTE o = this.partner;
            if (o != null) o.partner = null;
        }

        @Override
        void serverTick() {
            DOCKS.add(this);
            this.worldFace = worldPos(this.world, this.pos, this.faceLocal());
            if (this.world.getTotalWorldTime() % 2 != 0) return;
            boolean released = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
            DockTE o = this.partner;
            if (o != null && (released || o.isInvalid() || o.world != this.world
                    || o.worldFace.distance(this.worldFace) > AeroContent.Cfg.dockRange * 2 || o.world.isBlockIndirectlyGettingPowered(o.pos) > 0)) {
                this.partner = null;
                if (o.partner == this) o.partner = null;
                this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.6F, 1.4F);
                return;
            }
            if (o != null || released) return;
            Vector3d myDir = dirTick(this.ship, vec(this.facing()));
            for (DockTE c : DOCKS) {
                if (c == this || c.isInvalid() || c.world != this.world || c.partner != null || c.ship == this.ship) continue;
                if (c.worldFace.distance(this.worldFace) > AeroContent.Cfg.dockRange) continue;
                if (myDir.dot(dirTick(c.ship, vec(c.facing()))) > -0.7) continue;
                if (c.world.isBlockIndirectlyGettingPowered(c.pos) > 0) continue;
                // lock at the nearest quarter turn about the joined axis
                Vector3d a = myDir, r = dirTick(this.ship, ref(this.facing())), q = dirTick(c.ship, ref(c.facing()));
                double angle = Math.atan2(new Vector3d(r).cross(q).dot(a), r.dot(q));
                this.target = Math.round(angle / (Math.PI / 2)) * (Math.PI / 2);
                c.target = this.target;                 // opposite axes: both ends measure the same angle
                this.partner = c;
                c.partner = this;
                this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.8F, 1.6F);
                return;
            }
        }

        static Vector3d dirTick(@Nullable PhysicsObject ship, Vector3d d) {
            if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
            return d;
        }

        @Override
        public void physics(AeroForces.Phys p) {
            DockTE o = this.partner;
            if (o == null) return;
            EnumFacing f = this.facing(), of = o.facing();
            link(p, this.faceLocal(), o.ship, o.faceLocal(), 0, AeroContent.Cfg.jointHz, 1.0, false);
            hinge(p, vec(f), ref(f), o.ship, vec(of).negate(), ref(of), this.target, AeroContent.Cfg.jointHz, 0);
        }

        void merge(EntityPlayer player, ItemStack glue) {
            DockTE o = this.partner;
            if (o == null) { AeroBlocks.say(player, "create.aeronautics.dock_free"); return; }
            PhysicsObject mine = this.ship, theirs = o.ship;
            String err;
            if (theirs == null && mine != null) err = Merge.into(this.world, null, mine, o.faceLocal(), this.faceLocal(), this.facing());
            else if (theirs != null) err = Merge.into(this.world, mine, theirs, this.faceLocal(), o.faceLocal(), this.facing());
            else err = "create.aeronautics.merge_nothing";
            if (err != null) { AeroBlocks.say(player, err); return; }
            this.partner = null;
            o.partner = null;
            if (!player.capabilities.isCreativeMode) glue.shrink(1);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_SLIME_PLACE, SoundCategory.BLOCKS, 1.0F, 0.8F);
            AeroBlocks.say(player, "create.aeronautics.merged");
        }

        @Override
        protected void save(NBTTagCompound tag) { }

        @Override
        protected void load(NBTTagCompound tag) { }
    }

    /** Merging Glue: used on a docked Docking Connector */
    public static class MergingGlue extends Item {
        public MergingGlue() { this.setMaxStackSize(16); }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format("create.aeronautics.merging_glue_tip"));
        }
    }

    // ================================================================== Redstone Magnet
    static final Set<MagnetTE> MAGNETS = ConcurrentHashMap.newKeySet();

    /**
     * Powered magnets pull each other (on two ships, or a ship toward one on the ground): force =
     * Cfg.magnetForce x (signal a / 15) x (signal b / 15) / distance^2, within Cfg.magnetRange blocks.
     */
    public static class RedstoneMagnet extends HubBlock {
        public RedstoneMagnet() {
            super(Material.IRON, MapColor.RED);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return true; }

        @Override
        public boolean isFullCube(IBlockState state) { return true; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.SOLID; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new MagnetTE(); }
    }

    public static class MagnetTE extends HubTE {
        volatile int power;
        volatile Vector3d at = new Vector3d();

        @Override
        public void invalidate() { super.invalidate(); MAGNETS.remove(this); }

        @Override
        void serverTick() {
            MAGNETS.add(this);
            this.at = worldPos(this.world, this.pos, centre(this.pos));
            if (this.world.getTotalWorldTime() % 4 == 0) this.power = this.strength();
        }

        /** 0..15 field strength (Clockwork's permanent Magnet overrides it: always 15) */
        protected int strength() { return this.world.isBlockIndirectlyGettingPowered(this.pos); }

        @Override
        void clientTick() {
            IBlockState s = this.world.getBlockState(this.pos);
            if (this.world.rand.nextInt(6) == 0 && this.world.isBlockIndirectlyGettingPowered(this.pos) > 0)
                this.world.spawnParticle(net.minecraft.util.EnumParticleTypes.REDSTONE, this.pos.getX() + this.world.rand.nextDouble(),
                        this.pos.getY() + 1.05, this.pos.getZ() + this.world.rand.nextDouble(), 0, 0, 0);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            if (this.power <= 0) return;
            Vector3d me = p.worldPos(centre(this.pos));
            double range = AeroContent.Cfg.magnetRange;
            for (MagnetTE o : MAGNETS) {
                if (o == this || o.isInvalid() || o.power <= 0 || o.ship == this.ship || o.world != this.world) continue;
                Vector3d d = new Vector3d(o.at).sub(me);
                double dist = d.length();
                if (dist > range || dist < 1e-3) continue;
                double f = AeroContent.Cfg.magnetForce * (this.power / 15.0) * (o.power / 15.0) / Math.max(1, dist * dist);
                p.push(centre(this.pos), d.div(dist).mul(f));
            }
        }

        @Override
        protected void save(NBTTagCompound tag) { }

        @Override
        protected void load(NBTTagCompound tag) { }
    }

    // ================================================================== Honey Glue
    /**
     * Honey Glue (Simulated): right-click one corner, then the opposite corner: a sticky box. A Physics Assembler (or
     * swivel bearing) inside it builds its ship from exactly the solid blocks in the box - stone, dirt and sand too -
     * and from nothing outside it, even if it touches. Sneak + right-click inside a box removes it.
     */
    public static class HoneyGlue extends Item {
        static final String CORNER = "HoneyCorner";

        public HoneyGlue() { this.setMaxStackSize(16); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (world.isRemote) return EnumActionResult.SUCCESS;
            ItemStack stack = player.getHeldItem(hand);
            if (player.isSneaking()) {
                for (HoneyGlueEntity e : world.getEntitiesWithinAABB(HoneyGlueEntity.class, new AxisAlignedBB(pos).grow(64)))
                    if (e.region().contains(new net.minecraft.util.math.Vec3d(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5))) {
                        e.setDead();
                        AeroBlocks.say(player, "create.aeronautics.honey_removed");
                        return EnumActionResult.SUCCESS;
                    }
                return EnumActionResult.PASS;
            }
            NBTTagCompound tag = stack.getTagCompound();
            if (tag == null || !tag.hasKey(CORNER)) {
                stack.setTagInfo(CORNER, new net.minecraft.nbt.NBTTagLong(pos.toLong()));
                AeroBlocks.say(player, "create.aeronautics.honey_first");
                return EnumActionResult.SUCCESS;
            }
            BlockPos a = BlockPos.fromLong(tag.getLong(CORNER));
            tag.removeTag(CORNER);
            if (a.distanceSq(pos) > 64 * 64) { AeroBlocks.say(player, "create.aeronautics.honey_too_big"); return EnumActionResult.SUCCESS; }
            HoneyGlueEntity e = new HoneyGlueEntity(world, a, pos);
            world.spawnEntity(e);
            if (!player.capabilities.isCreativeMode) stack.shrink(1);
            world.playSound(null, pos, SoundEvents.BLOCK_SLIME_PLACE, SoundCategory.BLOCKS, 1.0F, 1.2F);
            AeroBlocks.say(player, "create.aeronautics.honey_done", e.sx, e.sy, e.sz);
            return EnumActionResult.SUCCESS;
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
            return new ActionResult<>(EnumActionResult.PASS, player.getHeldItem(hand));
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format("create.aeronautics.honey_tip"));
        }

        /** the honey box around `p` (server, ship assembly), cached for the tick */
        @Nullable
        static AxisAlignedBB regionAt(World world, BlockPos p) {
            long key = p.toLong() ^ world.getTotalWorldTime() * 31;
            Object[] c = CACHE;
            if (c != null && (long) c[0] == key && c[2] == world) return (AxisAlignedBB) c[1];
            AxisAlignedBB found = null;
            for (HoneyGlueEntity e : world.getEntitiesWithinAABB(HoneyGlueEntity.class, new AxisAlignedBB(p).grow(64)))
                if (e.region().contains(new net.minecraft.util.math.Vec3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5))) { found = e.region(); break; }
            CACHE = new Object[]{key, found, world};
            return found;
        }

        private static volatile Object[] CACHE;
    }

    /** the honey box (an entity so it saves with the chunk and reaches every client by itself) */
    public static class HoneyGlueEntity extends Entity implements IEntityAdditionalSpawnData {
        int sx = 1, sy = 1, sz = 1;

        public HoneyGlueEntity(World world) {
            super(world);
            this.noClip = true;
            this.setSize(0.1F, 0.1F);
        }

        public HoneyGlueEntity(World world, BlockPos a, BlockPos b) {
            this(world);
            int x0 = Math.min(a.getX(), b.getX()), y0 = Math.min(a.getY(), b.getY()), z0 = Math.min(a.getZ(), b.getZ());
            this.sx = Math.abs(a.getX() - b.getX()) + 1; this.sy = Math.abs(a.getY() - b.getY()) + 1; this.sz = Math.abs(a.getZ() - b.getZ()) + 1;
            this.setPosition(x0, y0, z0);
        }

        AxisAlignedBB region() {
            double x = Math.floor(this.posX + 1e-3), y = Math.floor(this.posY + 1e-3), z = Math.floor(this.posZ + 1e-3);
            return new AxisAlignedBB(x, y, z, x + this.sx, y + this.sy, z + this.sz);
        }

        @Override
        protected void entityInit() { }

        @Override
        public void onUpdate() { }

        @Override
        public boolean canBeCollidedWith() { return false; }

        @Override
        public boolean canBePushed() { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public boolean isInRangeToRenderDist(double d) { return d < 128 * 128; }

        @Override
        protected void readEntityFromNBT(NBTTagCompound tag) { this.sx = tag.getInteger("SX"); this.sy = tag.getInteger("SY"); this.sz = tag.getInteger("SZ"); }

        @Override
        protected void writeEntityToNBT(NBTTagCompound tag) { tag.setInteger("SX", this.sx); tag.setInteger("SY", this.sy); tag.setInteger("SZ", this.sz); }

        @Override
        public void writeSpawnData(ByteBuf buf) { buf.writeInt(this.sx); buf.writeInt(this.sy); buf.writeInt(this.sz); }

        @Override
        public void readSpawnData(ByteBuf buf) { this.sx = buf.readInt(); this.sy = buf.readInt(); this.sz = buf.readInt(); }
    }
}
