package nl.melonstudios.create.aeronautics;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.deco.BlockCopycat;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ShipData;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Port of "Create: Linear Bearing" 1.3.5 by its author on Modrinth/CurseForge (Apache License 2.0 per both listings;
 * see META-INF/linearbearing/NOTICE.txt). Upstream runs on Sable; here every joint is a pair of forces on Valkyrien
 * Skies 1 ships, like our Swivel Bearing. Blocks: Linear Bearing + Linear Casing (+ the carriage plate the bearing
 * leaves on the slide), Magnetic Port, Torsional Anchor, Andesite Lamp, Redstone Converter, Gyroscopic Gearbox,
 * Slippery Copycat, Bubble Gum Block.
 * <p>
 * Plus our own Mechanical Cylinder (own code + art, built only from the public description of "Create: Linear Motion
 * Simulated" - that mod is source-available non-commercial / textures reserved, so nothing of it was used): a 1xN
 * multiblock that pushes the block in front of it - and everything glued to it - out as its own ship, N blocks at
 * most, at shaft speed; wrench cycles Normal / Hydraulic (length = signal strength) / Free (unlocked slide) / Spring.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AeroLinear {
    private AeroLinear() { }

    // ================================================================== orientation shared by bearing / casing / carriage
    public enum Face implements IStringSerializable {
        FLOOR, WALL, CEILING;

        @Override
        public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
    }

    public enum RailSide implements IStringSerializable {
        FRONT, BACK;

        @Override
        public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final PropertyEnum<Face> FACE = PropertyEnum.create("face", Face.class);
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyEnum<RailSide> SIDE = PropertyEnum.create("side", RailSide.class);

    /** the side the slide (carriage) sits on */
    public static EnumFacing front(IBlockState s) {
        Face f = s.getValue(FACE);
        return f == Face.FLOOR ? EnumFacing.UP : f == Face.CEILING ? EnumFacing.DOWN : s.getValue(FACING);
    }

    /** the positive direction of the slide axis (upstream: floor/ceiling along facing, wall front = vertical, back = sideways) */
    public static EnumFacing slide(IBlockState s) {
        Face f = s.getValue(FACE);
        EnumFacing.Axis a = f != Face.WALL ? s.getValue(FACING).getAxis()
                : s.getValue(SIDE) == RailSide.FRONT ? EnumFacing.Axis.Y : s.getValue(FACING).rotateY().getAxis();
        return EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, a);
    }

    static int meta(IBlockState s) {
        int h = s.getValue(FACING).getHorizontalIndex();
        switch (s.getValue(FACE)) {
            case FLOOR: return h;
            case CEILING: return 4 + h;
            default: return 8 + h + (s.getValue(SIDE) == RailSide.BACK ? 4 : 0);
        }
    }

    static IBlockState fromMeta(IBlockState d, int m) {
        m &= 15;
        if (m < 4) return d.withProperty(FACE, Face.FLOOR).withProperty(FACING, EnumFacing.getHorizontal(m)).withProperty(SIDE, RailSide.FRONT);
        if (m < 8) return d.withProperty(FACE, Face.CEILING).withProperty(FACING, EnumFacing.getHorizontal(m - 4)).withProperty(SIDE, RailSide.FRONT);
        return d.withProperty(FACE, Face.WALL).withProperty(FACING, EnumFacing.getHorizontal(m & 3)).withProperty(SIDE, m >= 12 ? RailSide.BACK : RailSide.FRONT);
    }

    /** upstream getStateForPlacement: on a floor / ceiling it faces back at you, on a wall it faces out of the wall */
    static IBlockState place(IBlockState d, EnumFacing clicked, EntityLivingBase placer) {
        IBlockState s = d.withProperty(FACING, placer.getHorizontalFacing().getOpposite()).withProperty(SIDE, RailSide.FRONT);
        if (clicked == EnumFacing.DOWN) return s.withProperty(FACE, Face.CEILING);
        if (clicked == EnumFacing.UP) return s.withProperty(FACE, Face.FLOOR);
        return s.withProperty(FACE, Face.WALL).withProperty(FACING, clicked);
    }

    /** upstream onWrenched: on a wall flip front/back (vertical / sideways slide), else turn clockwise */
    static IBlockState wrenched(IBlockState s) {
        if (s.getValue(FACE) == Face.WALL) return s.withProperty(SIDE, s.getValue(SIDE) == RailSide.FRONT ? RailSide.BACK : RailSide.FRONT);
        return s.withProperty(FACING, s.getValue(FACING).rotateY());
    }

    static IBlockState copyOrientation(IBlockState from, IBlockState to) {
        return to.withProperty(FACE, from.getValue(FACE)).withProperty(FACING, from.getValue(FACING)).withProperty(SIDE, from.getValue(SIDE));
    }

    /** a box filling `from`..`to` sixteenths measured up from the base (the side opposite the front) */
    static AxisAlignedBB layer(EnumFacing front, double from, double to) {
        double a = from / 16, b = to / 16;
        switch (front) {
            case UP: return new AxisAlignedBB(0, a, 0, 1, b, 1);
            case DOWN: return new AxisAlignedBB(0, 1 - b, 0, 1, 1 - a, 1);
            case NORTH: return new AxisAlignedBB(0, 0, 1 - b, 1, 1, 1 - a);
            case SOUTH: return new AxisAlignedBB(0, 0, a, 1, 1, b);
            case WEST: return new AxisAlignedBB(1 - b, 0, 0, 1 - a, 1, 1);
            default: return new AxisAlignedBB(a, 0, 0, b, 1, 1);
        }
    }

    // ================================================================== the slide constraint (physics thread)
    /**
     * Force on the slide (at its anchor `a`, world) that keeps it on the rail line b0 + d*t: always across the line,
     * along it only past an end stop or while braked. Spring-damper on the reduced mass like AeroJoints.link.
     * @param hold NaN = free to slide, else the rail position it is held at (brake / cylinder servo)
     */
    static Vector3d slideForce(Vector3d a, Vector3d va, Vector3d b0, Vector3d d, Vector3d vb, double mu, double tmin, double tmax,
                               double hold, double friction, double hz) {
        double t = new Vector3d(a).sub(b0).dot(d);
        boolean held = !Double.isNaN(hold);
        double tt = held ? MathHelper.clamp(hold, tmin, tmax) : MathHelper.clamp(t, tmin, tmax);
        boolean axial = held || t < tmin || t > tmax;
        Vector3d err = new Vector3d(d).mul(tt).add(b0).sub(a);
        Vector3d rel = new Vector3d(vb).sub(va);
        double relAxial = rel.dot(d);
        if (!axial) {
            err.sub(new Vector3d(d).mul(err.dot(d)));
            rel.sub(new Vector3d(d).mul(relAxial));
        }
        double w = 2 * Math.PI * hz;
        Vector3d f = err.mul(w * w).add(rel.mul(2 * w)).mul(mu);
        if (!axial) f.add(new Vector3d(d).mul(relAxial * friction * mu));
        double cap = mu * 300;
        if (f.length() > cap) f.normalize(cap);
        return f;
    }

    /** link id -> live owner (the casing the bearing turned into, or a cylinder's front block) */
    static final Map<UUID, SlideOwner> SLIDES = new ConcurrentHashMap<>();

    /** what a slide (carriage / cylinder head) asks its owner on the physics thread */
    interface SlideOwner {
        boolean alive();

        /** the force on the slide ship and the orientation lock */
        void slidePhysics(AeroForces.Phys p);

        void slidePowered(boolean on);
    }

    /**
     * Owner side of a prismatic joint: the slide ship was built unrotated, so its anchor / axis / reference sit in its
     * own block space exactly like ours did at assembly.
     */
    abstract static class SlideBase {
        @Nullable
        UUID link, slideId;
        Vector3d slideAnchor = new Vector3d();
        @Nullable
        BlockPos plateAt;
        volatile double tmin, tmax, hold = Double.NaN;
        volatile double friction = 0.4;
        volatile boolean slidePowered;
        @Nullable
        volatile PhysicsObject myShip, slideShip;

        abstract Vector3d anchor();

        abstract EnumFacing axis();

        abstract EnumFacing front();

        /** slide position along the axis from the game-tick poses */
        double currentT(World w) {
            PhysicsObject s = this.slideShip;
            if (s == null) return 0;
            Vector3d a = new Vector3d(this.slideAnchor);
            s.getShipTransformationManager().getCurrentTickTransform().transformPosition(a, TransformType.SUBSPACE_TO_GLOBAL);
            Vector3d b = new Vector3d(this.anchor()), d = AeroJoints.vec(this.axis());
            PhysicsObject m = this.myShip;
            if (m != null) {
                m.getShipTransformationManager().getCurrentTickTransform().transformPosition(b, TransformType.SUBSPACE_TO_GLOBAL);
                m.getShipTransformationManager().getCurrentTickTransform().transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
            }
            return a.sub(b).dot(d);
        }

        /** runs on the slide ship's physics thread */
        void onSlide(AeroForces.Phys p) {
            PhysicsObject base = this.myShip;
            Vector3d a = p.worldPos(this.slideAnchor), va = p.velocityAt(this.slideAnchor);
            Vector3d b0 = AeroJoints.worldOf(base, this.anchor()), d = AeroJoints.dirOf(base, AeroJoints.vec(this.axis())).normalize();
            double t = new Vector3d(a).sub(b0).dot(d);
            Vector3d vb = AeroJoints.velocityOf(base, new Vector3d(AeroJoints.vec(this.axis())).mul(t).add(this.anchor()));
            double ma = p.mass(), mb = AeroJoints.massOf(base);
            double mu = Double.isInfinite(mb) ? ma : ma * mb / (ma + mb);
            p.push(this.slideAnchor, slideForce(a, va, b0, d, vb, mu, this.tmin, this.tmax, this.hold, this.friction, AeroContent.Cfg.jointHz));
            EnumFacing ax = this.axis();
            AeroJoints.hinge(p, AeroJoints.vec(ax), AeroJoints.ref(ax), base, AeroJoints.vec(ax), AeroJoints.ref(ax), 0, AeroContent.Cfg.jointHz, 0);
        }

        /** runs on the owner's ship physics thread (only when the owner is on a ship): the reaction */
        void onBase(AeroForces.Phys p) {
            PhysicsObject s = this.slideShip;
            if (s == null) return;
            Vector3d a = AeroJoints.worldOf(s, this.slideAnchor), va = AeroJoints.velocityOf(s, this.slideAnchor);
            Vector3d b0 = p.worldPos(this.anchor()), d = p.worldDir(AeroJoints.vec(this.axis())).normalize();
            double t = new Vector3d(a).sub(b0).dot(d);
            Vector3d at = new Vector3d(AeroJoints.vec(this.axis())).mul(t).add(this.anchor());
            Vector3d vb = p.velocityAt(at);
            double ma = AeroJoints.massOf(s), mb = p.mass();
            double mu = ma * mb / (ma + mb);
            p.push(at, slideForce(a, va, b0, d, vb, mu, this.tmin, this.tmax, this.hold, this.friction, AeroContent.Cfg.jointHz).negate());
            EnumFacing ax = this.axis();
            AeroJoints.hinge(p, AeroJoints.vec(ax), AeroJoints.ref(ax), s, AeroJoints.vec(ax), AeroJoints.ref(ax), 0, AeroContent.Cfg.jointHz, 0);
        }

        void save(NBTTagCompound tag) {
            if (this.link != null) tag.setUniqueId("Link", this.link);
            if (this.slideId != null) tag.setUniqueId("Slide", this.slideId);
            tag.setDouble("AX", this.slideAnchor.x); tag.setDouble("AY", this.slideAnchor.y); tag.setDouble("AZ", this.slideAnchor.z);
            if (this.plateAt != null) tag.setLong("PlateAt", this.plateAt.toLong());
            if (!Double.isNaN(this.hold)) tag.setDouble("Hold", this.hold);
        }

        void load(NBTTagCompound tag) {
            this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null;
            this.slideId = tag.hasUniqueId("Slide") ? tag.getUniqueId("Slide") : null;
            this.slideAnchor = new Vector3d(tag.getDouble("AX"), tag.getDouble("AY"), tag.getDouble("AZ"));
            this.plateAt = tag.hasKey("PlateAt") ? BlockPos.fromLong(tag.getLong("PlateAt")) : null;
            this.hold = tag.hasKey("Hold") ? tag.getDouble("Hold") : Double.NaN;
        }

        /** build the slide ship from `start` (only what is ahead of `front`); false = nothing to build */
        boolean build(World world, BlockPos start, BlockPos ownerPos) {
            EnumFacing f = this.front();
            AeroJoints.ROTOR_STARTS.put(start, f);
            ShipData made = AeroShips.buildShipData(world, start);
            if (made == null) { AeroJoints.ROTOR_STARTS.remove(start); return false; }
            this.link = UUID.randomUUID();
            this.slideId = made.getUuid();
            Vector3dc c = made.getShipTransform().getCenterCoord();        // slide block space: x <-> start + (x - c)
            this.slideAnchor = AeroJoints.centre(ownerPos).sub(start.getX(), start.getY(), start.getZ()).add(c);
            this.plateAt = new BlockPos(Math.round(c.x()), Math.round(c.y()), Math.round(c.z())).add(ownerPos.subtract(start));
            this.hold = Double.NaN;
            return true;
        }

        /** keep the slide's plate block in its ship and the ship awake; false = no slide ship loaded */
        boolean tickSlide(World world, BlockPos start, IBlockState plate) {
            this.slideShip = AeroShips.byId(world, this.slideId);
            if (this.slideShip == null) return false;
            if (this.plateAt != null && world.getBlockState(this.plateAt).getBlock() != plate.getBlock()) {
                AeroJoints.ROTOR_STARTS.remove(start);
                world.setBlockState(this.plateAt, plate, 3);
                TileEntity pt = world.getTileEntity(this.plateAt);
                if (pt instanceof PlateTE) { ((PlateTE) pt).link = this.link; pt.markDirty(); }
            }
            if (!this.slideShip.isPhysicsEnabled() && this.slideShip.getDeconstructState() == PhysicsObject.DeconstructState.NOT_DECONSTRUCTING)
                this.slideShip.setPhysicsEnabled(true);
            return true;
        }

        /** snap to the nearest whole block and put the slide back; returns the offset it landed at, or null */
        @Nullable
        Integer land(World world, @Nullable EntityPlayer player) {
            PhysicsObject s = this.slideShip;
            if (s == null) { this.slideId = null; return 0; }
            int k = (int) Math.round(MathHelper.clamp(this.currentT(world), this.tmin, this.tmax));
            if (this.plateAt != null) { world.removeTileEntity(this.plateAt); world.setBlockState(this.plateAt, Blocks.AIR.getDefaultState(), 2); }
            Vector3d at = new Vector3d(AeroJoints.vec(this.axis())).mul(k).add(this.anchor());
            String err = AeroJoints.Merge.into(world, this.myShip, s, at, this.slideAnchor, this.front());
            if (err != null) { if (player != null) AeroBlocks.say(player, err); return null; }
            if (this.link != null) SLIDES.remove(this.link);
            this.slideId = null;
            this.slideShip = null;
            this.plateAt = null;
            this.hold = Double.NaN;
            return k;
        }
    }

    // ================================================================== Linear Bearing
    /**
     * Right-click with an empty hand: the block on its front and everything glued / touching it ahead becomes a ship
     * that can only slide along the bearing's rail axis; the bearing becomes a Linear Casing. Line up more Linear
     * Casings to make the rail longer (the ends are stops). Redstone on the casing or on the carriage = brake.
     * Right-click the carriage plate to put the load back down at the nearest whole block.
     */
    public static class Bearing extends Block implements IWrenchable {
        public Bearing() {
            super(Material.ROCK, MapColor.STONE);
            this.setHardness(2.0F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACE, Face.FLOOR).withProperty(FACING, EnumFacing.NORTH).withProperty(SIDE, RailSide.FRONT));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACE, FACING, SIDE); }

        @Override
        public int getMetaFromState(IBlockState s) { return meta(s); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return fromMeta(this.getDefaultState(), m); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return place(this.getDefaultState(), side, placer);
        }

        @Override
        public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) {
            if (!world.isRemote) world.setBlockState(pos, wrenched(state), 3);
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == front(s).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            if (world.isRemote) return true;
            EnumFacing f = front(state);
            BlockPos front = pos.offset(f);
            IBlockState fs = world.getBlockState(front);
            if (world.isAirBlock(front) || fs.getMaterial().isLiquid() || fs.getBlock() == Blocks.BEDROCK) {
                AeroBlocks.say(player, "create.linear.blocked");
                return true;
            }
            SlideBase tmp = new SlideBase() {
                @Override Vector3d anchor() { return AeroJoints.centre(pos); }
                @Override EnumFacing axis() { return slide(state); }
                @Override EnumFacing front() { return f; }
            };
            if (!tmp.build(world, front, pos)) { AeroBlocks.say(player, "create.linear.failed"); return true; }
            world.setBlockState(pos, copyOrientation(state, AeroContent.LINEAR_CASING.getDefaultState()), 3);
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof CasingTE) {
                CasingTE c = (CasingTE) te;
                c.s.link = tmp.link; c.s.slideId = tmp.slideId; c.s.slideAnchor = tmp.slideAnchor; c.s.plateAt = tmp.plateAt;
                c.markDirty();
                c.sync();
            }
            world.playSound(null, pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.7F, 1.2F);
            AeroBlocks.say(player, "create.linear.assembled");
            return true;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + net.minecraft.util.text.translation.I18n.translateToLocal("create.linear.bearing_tip"));
        }
    }

    // ================================================================== Linear Casing (the rail; the owner of a slide)
    public static class Casing extends AeroJoints.HubBlock implements IWrenchable {
        public Casing() {
            super(Material.ROCK, MapColor.STONE);
            this.setHardness(2.0F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACE, Face.FLOOR).withProperty(FACING, EnumFacing.NORTH).withProperty(SIDE, RailSide.FRONT));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACE, FACING, SIDE); }

        @Override
        public int getMetaFromState(IBlockState s) { return meta(s); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return fromMeta(this.getDefaultState(), m); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return place(this.getDefaultState(), side, placer);
        }

        @Override
        public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof CasingTE && ((CasingTE) te).s.slideId != null) return false;     // never turn a rail under a load
            if (!world.isRemote) world.setBlockState(pos, wrenched(state), 3);
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        /** the rails: 13/16 up from the base (the carriage plate takes the top 3/16 - hulls never overlap) */
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return layer(front(s), 0, 13); }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == front(s).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CasingTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty() || !player.isSneaking()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof CasingTE) {
                CasingTE c = (CasingTE) te;
                AeroBlocks.say(player, "create.linear.status", c.s.slideShip != null ? "yes" : c.s.slideId != null ? "not loaded" : "no",
                        String.format("%.2f", c.s.currentT(world)), Math.round(c.s.tmin), Math.round(c.s.tmax), Double.isNaN(c.s.hold) ? "free" : "braked");
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof CasingTE && ((CasingTE) te).s.link != null) SLIDES.remove(((CasingTE) te).s.link);
            super.breakBlock(world, pos, state);
        }
    }

    public static class CasingTE extends AeroJoints.HubTE implements SlideOwner {
        final SlideBase s = new SlideBase() {
            @Override Vector3d anchor() { return AeroJoints.centre(CasingTE.this.pos); }
            @Override EnumFacing axis() { return slide(CasingTE.this.state()); }
            @Override EnumFacing front() { return AeroLinear.front(CasingTE.this.state()); }
        };
        private int scan;

        IBlockState state() {
            IBlockState st = this.world.getBlockState(this.pos);
            return st.getBlock() instanceof Casing ? st : AeroContent.LINEAR_CASING.getDefaultState();
        }

        @Override
        void serverTick() {
            if (this.s.slideId == null) return;
            if (this.s.link != null) SLIDES.put(this.s.link, this);
            this.s.myShip = this.ship;
            IBlockState me = this.state();
            if (!this.s.tickSlide(this.world, this.pos.offset(front(me)), copyOrientation(me, AeroContent.LINEAR_MOVING.getDefaultState()))) return;
            if (this.scan-- <= 0) { this.scan = 10; this.scanRail(me); }
            boolean brake = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0 || this.s.slidePowered;
            if (brake && Double.isNaN(this.s.hold)) this.s.hold = this.s.currentT(this.world);
            else if (!brake) this.s.hold = Double.NaN;
            this.s.friction = AeroContent.Cfg.linearFriction;
        }

        /** count the casings in line with this one, same orientation, both ways: the end stops */
        void scanRail(IBlockState me) {
            EnumFacing ax = slide(me);
            int neg = 0, pos = 0;
            while (neg < 256 && same(me, this.pos.offset(ax, -(neg + 1)))) neg++;
            while (pos < 256 && same(me, this.pos.offset(ax, pos + 1))) pos++;
            this.s.tmin = -neg;
            this.s.tmax = pos;
        }

        boolean same(IBlockState me, BlockPos p) {
            IBlockState o = this.world.getBlockState(p);
            return o.getBlock() instanceof Casing && o.getValue(FACE) == me.getValue(FACE) && slide(o) == slide(me) && front(o) == front(me);
        }

        @Override
        public boolean alive() { return !this.isInvalid(); }

        @Override
        public void slidePhysics(AeroForces.Phys p) { this.s.onSlide(p); }

        @Override
        public void slidePowered(boolean on) { this.s.slidePowered = on; }

        @Override
        public void physics(AeroForces.Phys p) { if (this.s.slideId != null) this.s.onBase(p); }

        /** carriage clicked: put the load back down; the carriage lands as a Linear Bearing on the casing it stops over */
        void land(EntityPlayer player) {
            IBlockState me = this.state();
            Integer k = this.s.land(this.world, player);
            if (k == null) return;
            BlockPos to = this.pos.offset(slide(me), k);
            IBlockState there = this.world.getBlockState(to);
            if (there.getBlock() instanceof Casing && !to.equals(this.pos)) this.world.setBlockState(to, copyOrientation(there, AeroContent.LINEAR_BEARING.getDefaultState()), 3);
            else if (to.equals(this.pos)) this.world.setBlockState(to, copyOrientation(me, AeroContent.LINEAR_BEARING.getDefaultState()), 3);
            else { this.markDirty(); this.sync(); }
            AeroBlocks.say(player, "create.linear.disassembled");
        }

        @Override
        protected void save(NBTTagCompound tag) { this.s.save(tag); }

        @Override
        protected void load(NBTTagCompound tag) { this.s.load(tag); }
    }

    // ================================================================== the carriage plate / cylinder head on the slide ship
    /** shared tile of the two plates on a slide ship: asks its owner for the slide force on this ship's physics thread */
    public static class PlateTE extends AeroJoints.HubTE {
        @Nullable
        UUID link;

        @Nullable
        SlideOwner owner() {
            SlideOwner o = this.link == null ? null : SLIDES.get(this.link);
            return o == null || !o.alive() ? null : o;
        }

        @Override
        void serverTick() {
            SlideOwner o = this.owner();
            if (o != null) o.slidePowered(this.world.isBlockIndirectlyGettingPowered(this.pos) > 0);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            SlideOwner o = this.owner();
            if (o != null) o.slidePhysics(p);
        }

        @Override
        protected void save(NBTTagCompound tag) { if (this.link != null) tag.setUniqueId("Link", this.link); }

        @Override
        protected void load(NBTTagCompound tag) { this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null; }
    }

    /** upstream linear_moving: the carriage (no item); click it to put the load back */
    public static class Carriage extends AeroJoints.HubBlock {
        public Carriage() {
            super(Material.ROCK, MapColor.STONE);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.STONE);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACE, Face.FLOOR).withProperty(FACING, EnumFacing.NORTH).withProperty(SIDE, RailSide.FRONT));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACE, FACING, SIDE); }

        @Override
        public int getMetaFromState(IBlockState s) { return meta(s); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return fromMeta(this.getDefaultState(), m); }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return layer(front(s), 13, 16); }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == front(s) ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Override
        public int quantityDropped(java.util.Random r) { return 0; }

        /** no collision: the plate sits in the rail's cell, Valkyrien Skies would catch it on the casings */
        @Nullable
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PlateTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof PlateTE)) return true;
            SlideOwner o = ((PlateTE) te).owner();
            if (o instanceof CasingTE) ((CasingTE) o).land(player);
            else AeroBlocks.say(player, "create.linear.no_rail");
            return true;
        }
    }

    // ================================================================== Mechanical Cylinder (own build)
    public enum CylMode implements IStringSerializable {
        NORMAL, HYDRAULIC, FREE, SPRING;

        @Override
        public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final PropertyBool EXTENDED = PropertyBool.create("extended");

    /**
     * A 1xN cylinder (line the blocks up, all facing the same way). Shaft into the back of the rearmost block; a
     * redstone signal on any of them pushes the block in front - and what is glued / attached to it - out as its own
     * ship, up to N blocks, at |RPM| / 512 blocks a tick (Create piston speed). Signal off = it pulls back and the load
     * lands again. Wrench cycles the mode: Normal, Hydraulic (length = signal strength), Free (unlocked: only the end
     * stops hold it, gravity / thrusters move it), Spring (shaft winds it in, signal off fires it out at once).
     */
    public static class Cylinder extends BlockKineticDirectionalBase implements ITileEntityProvider, org.valkyrienskies.mod.common.block.IBlockTorqueProvider {
        public Cylinder() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(3.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(EXTENDED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, EXTENDED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(EXTENDED) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(m & 7) % 6]).withProperty(EXTENDED, (m & 8) != 0); }

        /** placed in line with a cylinder you click: same facing (the 1xN body) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            IBlockState o = w.getBlockState(p.offset(side.getOpposite()));
            if (o.getBlock() instanceof Cylinder && o.getValue(FACING).getAxis() == side.getAxis())
                return this.getDefaultState().withProperty(FACING, o.getValue(FACING));
            return this.getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(p, placer));
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            if (side != state.getValue(FACING).getOpposite()) return false;
            IBlockState b = world.getBlockState(pos.offset(side));
            return !(b.getBlock() instanceof Cylinder && b.getValue(FACING) == state.getValue(FACING));     // only the rearmost takes a shaft
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return !s.getValue(EXTENDED); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        /** extended: the head (on the load's ship) takes our front quarter */
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.getValue(EXTENDED) ? layer(s.getValue(FACING), 0, 12) : FULL_BLOCK_AABB;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CylinderTE(); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(org.valkyrienskies.mod.common.physics.PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }

        @Override
        public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof CylinderTE)) return false;
            CylinderTE c = ((CylinderTE) te).front();
            if (c.s.slideId != null) return false;
            if (!world.isRemote) {
                c.mode = CylMode.values()[(c.mode.ordinal() + 1) % CylMode.values().length];
                c.markDirty();
                c.sync();
                net.minecraft.entity.player.EntityPlayer pl = world.getClosestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, false);
                if (pl != null) AeroBlocks.say(pl, "create.cylinder.mode", c.mode.getName());
            }
            return true;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof CylinderTE) {
                CylinderTE c = ((CylinderTE) te).front();
                AeroBlocks.say(player, "create.cylinder.status", c.mode.getName(), c.length(), String.format("%.2f", c.ext),
                        Math.round(c.drive()), c.s.slideId != null ? "yes" : "no");
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof CylinderTE && ((CylinderTE) te).s.link != null) SLIDES.remove(((CylinderTE) te).s.link);
            super.breakBlock(world, pos, state);
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + net.minecraft.util.text.translation.I18n.translateToLocal("create.cylinder.tip"));
            tip.add(TextFormatting.DARK_GRAY + net.minecraft.util.text.translation.I18n.translateToLocal("create.cylinder.tip2"));
        }
    }

    public static class CylinderTE extends TileEntityKinetic implements AeroForces.Source, SlideOwner {
        final SlideBase s = new SlideBase() {
            @Override Vector3d anchor() { return AeroJoints.centre(CylinderTE.this.pos); }
            @Override EnumFacing axis() { return CylinderTE.this.facing(); }
            @Override EnumFacing front() { return CylinderTE.this.facing(); }
        };
        CylMode mode = CylMode.NORMAL;
        /** commanded extension in blocks (server); the client gets it for the rod */
        public volatile double ext;
        /** spring mode: how far it is wound in (0..1) */
        double wound;
        boolean wasPowered;
        private int syncWait;

        public EnumFacing facing() {
            IBlockState st = this.getState();
            return st.getBlock() instanceof Cylinder ? st.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        /** the front block of this cylinder's line (it owns the head) */
        CylinderTE front() {
            EnumFacing f = this.facing();
            BlockPos p = this.pos;
            for (int i = 0; i < 64; i++) {
                IBlockState n = this.world.getBlockState(p.offset(f));
                if (!(n.getBlock() instanceof Cylinder) || n.getValue(BlockKineticDirectionalBase.FACING) != f) break;
                p = p.offset(f);
            }
            TileEntity te = this.world.getTileEntity(p);
            return te instanceof CylinderTE ? (CylinderTE) te : this;
        }

        int length() {
            EnumFacing f = this.facing();
            int n = 1;
            while (n < 64) {
                IBlockState b = this.world.getBlockState(this.pos.offset(f, -n));
                if (!(b.getBlock() instanceof Cylinder) || b.getValue(BlockKineticDirectionalBase.FACING) != f) break;
                n++;
            }
            return n;
        }

        /** shaft speed at the rearmost block */
        float drive() {
            TileEntity te = this.world.getTileEntity(this.pos.offset(this.facing(), -(this.length() - 1)));
            return te instanceof TileEntityKinetic ? ((TileEntityKinetic) te).getSpeed() : 0;
        }

        int signal() {
            int best = 0, n = this.length();
            for (int i = 0; i < n; i++) best = Math.max(best, this.world.isBlockIndirectlyGettingPowered(this.pos.offset(this.facing(), -i)));
            return best;
        }

        boolean isFront() {
            IBlockState n = this.world.getBlockState(this.pos.offset(this.facing()));
            return !(n.getBlock() instanceof Cylinder && n.getValue(BlockKineticDirectionalBase.FACING) == this.facing());
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual() || !this.isFront()) return;
            PhysicsObject me = AeroContent.ship(this.world, this.pos);
            this.s.myShip = me;
            if (me != null) AeroForces.serverTick(this.world, this.pos, me);
            if (this.s.link != null) SLIDES.put(this.s.link, this);
            int n = this.length(), sig = this.signal();
            boolean on = sig > 0;
            float rpm = Math.abs(this.drive());
            double step = rpm / 512.0;
            BlockPos start = this.pos.offset(this.facing());
            IBlockState head = AeroContent.CYLINDER_HEAD.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, this.facing());
            if (this.s.slideId == null) {
                boolean wants = this.mode == CylMode.SPRING ? false : on && (this.mode == CylMode.FREE || step > 0);
                if (wants && !this.wasPowered) this.assemble(start);
                this.wasPowered = on;
                return;
            }
            if (!this.s.tickSlide(this.world, start, head)) { this.wasPowered = on; return; }
            this.s.tmin = 0;
            this.s.tmax = n;
            this.s.friction = AeroContent.Cfg.linearFriction;
            double target;
            switch (this.mode) {
                case HYDRAULIC: target = n * sig / 15.0; break;
                case FREE: target = on ? Double.NaN : 0; break;
                case SPRING:
                    if (on) { this.wound = Math.min(1, this.wound + step / Math.max(1, n)); target = n * (1 - this.wound); }
                    else { this.wound = 0; target = n; }
                    break;
                default: target = on ? n : 0;
            }
            if (Double.isNaN(target)) {
                this.s.hold = Double.NaN;
                this.ext = this.s.currentT(this.world);
            } else {
                double rate = this.mode == CylMode.SPRING && !on ? n : step;          // a spring lets go at once
                if (this.mode == CylMode.SPRING && on) this.ext = target;
                else this.ext += MathHelper.clamp(target - this.ext, -rate, rate);
                this.s.hold = this.ext;
            }
            if (!on && this.mode != CylMode.SPRING && this.ext < 0.02 && Math.abs(this.s.currentT(this.world)) < 0.15) this.retract();
            if (this.mode == CylMode.SPRING && !on && this.wasPowered) this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 1.0F, 0.6F);
            this.wasPowered = on;
            if (--this.syncWait <= 0) { this.syncWait = 2; this.sync(); }
        }

        void assemble(BlockPos start) {
            IBlockState fs = this.world.getBlockState(start);
            if (this.world.isAirBlock(start) || fs.getMaterial().isLiquid() || fs.getBlock() == Blocks.BEDROCK) return;
            if (!this.s.build(this.world, start, this.pos)) return;
            this.ext = 0;
            this.wound = 0;
            this.setExtended(true);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.6F, 0.9F);
            this.markDirty();
            this.sync();
        }

        void retract() {
            Integer k = this.s.land(this.world, null);
            if (k == null) return;
            this.ext = 0;
            this.setExtended(false);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.6F, 0.9F);
            this.markDirty();
            this.sync();
        }

        void setExtended(boolean on) {
            IBlockState st = this.world.getBlockState(this.pos);
            if (st.getBlock() instanceof Cylinder && st.getValue(EXTENDED) != on)
                nl.melonstudios.create.util.Utils.setBlockKineticTESafe(this.world, this.pos, st.withProperty(EXTENDED, on), 3);
        }

        @Override
        public float calculateImpact() {
            return this.lastStressApplied = this.s.slideId != null || this.mode == CylMode.SPRING ? 4.0F * Math.max(1, this.length()) : 1.0F;
        }

        @Override
        public boolean alive() { return !this.isInvalid(); }

        @Override
        public void slidePhysics(AeroForces.Phys p) { this.s.onSlide(p); }

        @Override
        public void slidePowered(boolean on) { }

        @Override
        public void physics(AeroForces.Phys p) { if (this.s.slideId != null) this.s.onBase(p); }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(66); }

        /** kinetic tiles sync by packet, not NBT: the rod length and mode ride along */
        @Override
        public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeFloat((float) this.ext);
            buf.writeByte(this.mode.ordinal());
        }

        @Override
        public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.ext = buf.readFloat();
            this.mode = CylMode.values()[MathHelper.clamp(buf.readByte(), 0, CylMode.values().length - 1)];
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            this.s.save(tag);
            tag.setInteger("Mode", this.mode.ordinal());
            tag.setDouble("Ext", this.ext);
            tag.setDouble("Wound", this.wound);
            tag.setBoolean("WasPowered", this.wasPowered);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.s.load(tag);
            this.mode = CylMode.values()[MathHelper.clamp(tag.getInteger("Mode"), 0, CylMode.values().length - 1)];
            this.ext = tag.getDouble("Ext");
            this.wound = tag.getDouble("Wound");
            this.wasPowered = tag.getBoolean("WasPowered");
        }
    }

    /** the cylinder's head plate on the pushed ship (no item) */
    public static class CylinderHead extends AeroJoints.DirHubBlock {
        public CylinderHead() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(3.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return layer(s.getValue(BlockKineticDirectionalBase.FACING), 12, 16); }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == s.getValue(BlockKineticDirectionalBase.FACING) ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Override
        public int quantityDropped(java.util.Random r) { return 0; }

        @Nullable
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PlateTE(); }
    }

    // ================================================================== Magnetic Port (upstream: wireless rotation over 3.5 blocks)
    static final Set<PortTE> PORTS = ConcurrentHashMap.newKeySet();

    public static class MagneticPort extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public MagneticPort() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PortTE(); }
    }

    /**
     * A turning port whose face looks at another port's face (within 3.5 blocks, across ships too) drives it: the
     * other one becomes a source at the same speed (16 su per RPM, which this one takes from its own network).
     */
    public static class PortTE extends TileEntityKineticGeneratorBase {
        public float received;
        boolean gotThisTick;
        public boolean transmitting;
        @Nullable
        public Vector3d beamTo;

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof MagneticPort ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        @Override
        public float getGeneratedSpeed() { return this.received; }

        @Override
        public float calculateCapacity() { return this.lastCapacityProvided = this.received != 0 ? 16.0F : 0.0F; }

        @Override
        public float calculateImpact() { return this.lastStressApplied = this.received == 0 && this.getSpeed() != 0 ? 16.0F : 0.0F; }

        void receive(float speed) {
            this.gotThisTick = true;
            if (this.received != speed) { this.received = speed; this.updateGeneratedRotation(); }
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            PORTS.add(this);
            boolean wasTx = this.transmitting;
            this.transmitting = false;
            if (this.getSpeed() != 0 && this.received == 0) {
                Vector3d me = AeroJoints.worldPos(this.world, this.pos, AeroJoints.face(this.pos, this.facing()));
                Vector3d dir = this.worldDir(this.facing());
                PortTE best = null;
                double bestD = 3.5;
                for (PortTE o : PORTS) {
                    if (o == this || o.isInvalid() || o.world != this.world) continue;
                    Vector3d them = AeroJoints.worldPos(o.world, o.pos, AeroJoints.face(o.pos, o.facing()));
                    Vector3d rel = new Vector3d(them).sub(me);
                    double along = rel.dot(dir);
                    if (along < -0.05 || along > bestD) continue;
                    if (new Vector3d(rel).sub(new Vector3d(dir).mul(along)).length() > 0.5) continue;
                    if (o.worldDir(o.facing()).dot(dir) > -0.7) continue;                 // must face back at us
                    best = o;
                    bestD = along;
                }
                if (best != null) {
                    best.receive(this.getSpeed());
                    this.transmitting = true;
                    this.beamTo = AeroJoints.worldPos(best.world, best.pos, AeroJoints.centre(best.pos));
                }
            }
            if (!this.gotThisTick && this.received != 0) { this.received = 0; this.updateGeneratedRotation(); }
            this.gotThisTick = false;
            if (wasTx != this.transmitting) this.sync();
        }

        Vector3d worldDir(EnumFacing f) {
            Vector3d d = AeroJoints.vec(f);
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            if (s != null) s.getShipTransformationManager().getCurrentTickTransform().transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
            return d;
        }

        @Override
        public void invalidate() { super.invalidate(); PORTS.remove(this); }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setFloat("Received", this.received);
            tag.setBoolean("Transmitting", this.transmitting);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.received = tag.getFloat("Received");
            this.transmitting = tag.getBoolean("Transmitting");
        }
    }

    // ================================================================== Torsional Anchor (upstream: rotation through springs)
    public static class TorsionalAnchor extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public TorsionalAnchor() {
            super(Material.IRON, MapColor.STONE);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AnchorTE(); }
    }

    /**
     * Put a Spring on the anchor's face and link it to a spring on another anchor: a turning anchor drives the other one
     * (same speed; opposite sign when they face each other). Capacity 32 su per RPM, less the more the spring is stretched.
     */
    public static class AnchorTE extends TileEntityKineticGeneratorBase {
        float injected;
        boolean driven;
        float stressMul = 1;

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof TorsionalAnchor ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        @Override
        public float getGeneratedSpeed() { return this.driven ? this.injected : 0; }

        @Override
        public boolean isSource() { return this.driven && this.injected != 0; }

        @Override
        public float calculateCapacity() { return this.lastCapacityProvided = this.isSource() ? 32.0F / this.stressMul : 0; }

        @Nullable
        AnchorTE partner() {
            TileEntity te = this.world.getTileEntity(this.pos.offset(this.facing()));
            if (!(te instanceof AeroJoints.SpringTE)) return null;
            AeroJoints.SpringTE o = ((AeroJoints.SpringTE) te).partner();
            if (o == null) return null;
            EnumFacing of = o.facing();
            TileEntity at = o.getWorld().getTileEntity(o.getPos().offset(of.getOpposite()));
            return at instanceof AnchorTE && ((AnchorTE) at).facing() == of ? (AnchorTE) at : null;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            AnchorTE o = this.partner();
            float mul = 1;
            if (o != null) {
                TileEntity st = this.world.getTileEntity(this.pos.offset(this.facing()));
                if (st instanceof AeroJoints.SpringTE) {
                    AeroJoints.SpringTE sp = (AeroJoints.SpringTE) st, op = sp.partner();
                    if (op != null) {
                        double dist = AeroJoints.worldPos(this.world, sp.getPos(), sp.attach()).distance(AeroJoints.worldPos(op.getWorld(), op.getPos(), op.attach()));
                        mul = 1 + (float) Math.max(0, (dist - sp.rest) * 0.5);
                    }
                }
                float want = 0;
                if (this.getSpeed() != 0 && !this.driven) want = this.facing() == o.facing().getOpposite() ? -this.getSpeed() : this.getSpeed();
                if (!this.driven && Math.abs(o.injected - want) > 0.001F) {
                    o.injected = want;
                    o.driven = want != 0;
                    o.updateGeneratedRotation();
                }
            } else if (this.driven) {
                this.injected = 0;
                this.driven = false;
                this.updateGeneratedRotation();
            }
            if (mul != this.stressMul) { this.stressMul = mul; if (this.isSource()) this.updateGeneratedRotation(); }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setFloat("Injected", this.injected);
            tag.setBoolean("Driven", this.driven);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.injected = tag.getFloat("Injected");
            this.driven = tag.getBoolean("Driven");
        }
    }

    // ================================================================== Andesite Lamp
    public static final net.minecraft.block.properties.PropertyInteger POWER = net.minecraft.block.properties.PropertyInteger.create("power", 0, 15);

    /** glows as bright as the redstone signal on it (wrench: inverted - the inverted lamp is its own block, like lit lamps) */
    public static class AndesiteLamp extends Block implements IWrenchable {
        final boolean inverted;

        public AndesiteLamp(boolean inverted) {
            super(Material.GLASS, MapColor.STONE);
            this.inverted = inverted;
            this.setHardness(0.3F);
            this.setSoundType(SoundType.GLASS);
            this.setDefaultState(this.blockState.getBaseState().withProperty(POWER, 0));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, POWER); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(POWER); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(POWER, m & 15); }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) {
            int power = s.getBlock() == this ? s.getValue(POWER) : 0;
            return this.inverted ? 15 - power : power;
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(POWER, w.isBlockIndirectlyGettingPowered(p));
        }

        @Override
        @SuppressWarnings("deprecation")
        public void neighborChanged(IBlockState s, World w, BlockPos p, Block b, BlockPos from) {
            if (w.isRemote) return;
            int now = w.isBlockIndirectlyGettingPowered(p);
            if (now != s.getValue(POWER)) w.setBlockState(p, s.withProperty(POWER, now), 2);
        }

        @Override
        public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) {
            if (!world.isRemote) {
                Block other = this.inverted ? AeroContent.ANDESITE_LAMP : AeroContent.ANDESITE_LAMP_INVERTED;
                world.setBlockState(pos, other.getDefaultState().withProperty(POWER, state.getValue(POWER)), 3);
            }
            return true;
        }

        @Override
        public net.minecraft.item.Item getItemDropped(IBlockState s, java.util.Random r, int fortune) { return net.minecraft.item.Item.getItemFromBlock(AeroContent.ANDESITE_LAMP); }

        @Override
        public int damageDropped(IBlockState s) { return 0; }

        @Override
        public ItemStack getPickBlock(IBlockState s, net.minecraft.util.math.RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(AeroContent.ANDESITE_LAMP); }
    }

    // ================================================================== Redstone Converter
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    /** shaft in at the back; outputs |RPM| / 8 as redstone (and to comparators) */
    public static class RedstoneConverter extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public RedstoneConverter() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(POWERED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POWERED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(POWERED) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(m & 7) % 6]).withProperty(POWERED, (m & 8) != 0); }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ConverterTE(); }

        static int signal(IBlockAccess w, BlockPos p) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof ConverterTE ? ((ConverterTE) te).signal() : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) { return signal(w, p); }

        @Override
        @SuppressWarnings("deprecation")
        public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) { return signal(w, p); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean hasComparatorInputOverride(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) { return signal(w, p); }
    }

    public static class ConverterTE extends TileEntityKinetic {
        int last;

        public int signal() { return MathHelper.clamp(MathHelper.floor(Math.abs(this.getSpeed()) / 8.0F), 0, 15); }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            int now = this.signal();
            IBlockState st = this.world.getBlockState(this.pos);
            boolean on = now > 0;
            if (now != this.last || st.getBlock() instanceof RedstoneConverter && st.getValue(POWERED) != on) {
                this.last = now;
                if (st.getBlock() instanceof RedstoneConverter && st.getValue(POWERED) != on)
                    nl.melonstudios.create.util.Utils.setBlockKineticTESafe(this.world, this.pos, st.withProperty(POWERED, on), 3);
                this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
                for (EnumFacing f : EnumFacing.VALUES) this.world.notifyNeighborsOfStateExcept(this.pos.offset(f), this.getBlockType(), f.getOpposite());
            }
        }
    }

    // ================================================================== Gyroscopic Gearbox
    /** on a ship it turns against the ship's turning about its axis (1 RPM per 6 deg/s), so what it drives stays still in the world */
    public static class GyroGearbox extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public GyroGearbox() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(p, placer).getOpposite());
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(FACING).getAxis(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new GyroTE(); }
    }

    public static class GyroTE extends TileEntityKineticGeneratorBase {
        @Nullable
        Quaterniond last;
        float generated;

        @Override
        public float getGeneratedSpeed() { return this.generated; }

        @Override
        public float calculateCapacity() { return this.lastCapacityProvided = 8192.0F; }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship == null) {
                this.last = null;
                if (this.generated != 0) { this.generated = 0; this.updateGeneratedRotation(); }
                return;
            }
            Quaterniond q = new Quaterniond();
            org.joml.Matrix3d m = new org.joml.Matrix3d(ship.getShipTransformationManager().getCurrentTickTransform().createRotationMatrix(TransformType.SUBSPACE_TO_GLOBAL));
            q.setFromNormalized(m);
            if (this.last == null) { this.last = q; return; }
            Quaterniond delta = new Quaterniond(this.last).invert().mul(q);
            this.last = q;
            Vector3d e = new Vector3d();
            delta.getEulerAnglesXYZ(e);
            IBlockState st = this.getState();
            EnumFacing.Axis ax = st.getBlock() instanceof GyroGearbox ? st.getValue(BlockKineticDirectionalBase.FACING).getAxis() : EnumFacing.Axis.Y;
            double d = ax == EnumFacing.Axis.X ? e.x : ax == EnumFacing.Axis.Y ? e.y : e.z;
            float target = (float) (-d * 190.9859);
            if (Math.abs(target) < 0.15F) target = 0;
            target = MathHelper.clamp(target, -256, 256);
            float blended = this.generated + (target - this.generated) * 0.5F;
            float rounded = Math.round(blended / 0.5F) * 0.5F;
            if (rounded != this.generated) { this.generated = rounded; this.updateGeneratedRotation(); }
        }
    }

    // ================================================================== Slippery Copycat + Bubble Gum Block
    /** a full copycat that is as slippery as blue ice (friction 0.989) */
    public static class SlipperyCopycat extends BlockCopycat {
        public SlipperyCopycat() {
            super("slippery_copycat");
            this.setCreativeTab(nl.melonstudios.create.init.ItemInit.TAB_CREATE);
            this.slipperiness = 0.989F;
        }

        @Override
        protected IProperty<?>[] listed() { return new IProperty<?>[0]; }

        @Override
        public AxisAlignedBB box(IBlockState state) { return FULL_BLOCK_AABB; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState state) { return true; }
    }

    /** you sink into it (no collision unless sneaking), it holds you like cobweb, no fall damage unless sneaking, no jumping */
    public static class BubbleGum extends Block {
        public BubbleGum() {
            super(Material.CLAY, MapColor.PINK);
            this.setHardness(0.5F);
            this.setSoundType(SoundType.SLIME);
        }

        @Nullable
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }

        @Override
        @SuppressWarnings("deprecation")
        public void addCollisionBoxToList(IBlockState s, World w, BlockPos p, AxisAlignedBB box, List<AxisAlignedBB> out, @Nullable Entity e, boolean actual) {
            if (e != null && e.isSneaking()) addCollisionBoxToList(p, box, out, FULL_BLOCK_AABB);
        }

        @Override
        public void onFallenUpon(World w, BlockPos p, Entity e, float dist) {
            if (e.isSneaking()) super.onFallenUpon(w, p, e, dist);
            else e.fallDistance = 0;
        }

        @Override
        public void onEntityCollidedWithBlock(World w, BlockPos p, IBlockState s, Entity e) {
            if (e instanceof EntityLivingBase && !e.isSneaking()) {
                e.motionX *= 0.3; e.motionZ *= 0.3;
                if (e.motionY > 0) e.motionY *= 0.0; else e.motionY *= 0.5;
                e.fallDistance = 0;
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.TRANSLUCENT; }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings("deprecation")
        public boolean shouldSideBeRendered(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) {
            return w.getBlockState(p.offset(side)).getBlock() != this && super.shouldSideBeRendered(s, w, p, side);
        }
    }
}
