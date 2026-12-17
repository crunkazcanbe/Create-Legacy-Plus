package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.actor.BlockMechanicalPump;
import nl.melonstudios.create.block.fluid.BlockEncasedFluidPipe;
import nl.melonstudios.create.block.fluid.BlockGlassFluidPipe;
import nl.melonstudios.create.block.fluid.IPipe;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Fluid Pipe (Pride addition, art from Create). Connects to pipes, pumps and anything holding fluid; a flange ("rim")
 * is drawn where it meets a tank/machine. Pipes are passive: Mechanical Pumps move fluid through them.
 * Create Legacy+ (logic after Create's FluidPipeBlock, MIT, simibubi): right-click with a copper casing to encase it,
 * wrench a straight pipe to turn it into a glass pipe, and it can carry a wooden / metal bracket (kept in the meta).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockFluidPipe extends Block implements IPipe, IWrenchable {
    public enum Link implements IStringSerializable {
        NONE, PIPE, RIM;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    /** none, then wooden_down..wooden_east, metal_down..metal_east (EnumFacing index order) = the block meta */
    public enum Bracket implements IStringSerializable {
        NONE, WOODEN_DOWN, WOODEN_UP, WOODEN_NORTH, WOODEN_SOUTH, WOODEN_WEST, WOODEN_EAST,
        METAL_DOWN, METAL_UP, METAL_NORTH, METAL_SOUTH, METAL_WEST, METAL_EAST;
        @Override public String getName() { return this.name().toLowerCase(); }
        public static Bracket of(boolean metal, EnumFacing facing) { return values()[1 + (metal ? 6 : 0) + facing.getIndex()]; }
        public boolean metal() { return this.ordinal() > 6; }
        public EnumFacing facing() { return EnumFacing.getFront((this.ordinal() - 1) % 6); }
    }
    public static final PropertyEnum<Link>[] SIDES = makeSides();
    public static final PropertyEnum<Bracket> BRACKET = PropertyEnum.create("bracket", Bracket.class);
    /** render-only (actual state): false on a straight run, so it draws as one clean pipe; true shows the coupling */
    public static final net.minecraft.block.properties.PropertyBool JOINT = net.minecraft.block.properties.PropertyBool.create("joint");

    @SuppressWarnings("unchecked")
    private static PropertyEnum<Link>[] makeSides() {
        PropertyEnum<Link>[] p = new PropertyEnum[6];
        for (EnumFacing f : EnumFacing.VALUES) p[f.getIndex()] = PropertyEnum.create(f.getName(), Link.class);
        return p;
    }

    public BlockFluidPipe() {
        super(Material.IRON, MapColor.ADOBE);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.makeDefaultState());
    }

    protected IBlockState makeDefaultState() {
        IBlockState s = this.blockState.getBaseState().withProperty(BRACKET, Bracket.NONE).withProperty(JOINT, true);
        for (PropertyEnum<Link> p : SIDES) s = s.withProperty(p, Link.NONE);
        return s;
    }

    @Override
    protected BlockStateContainer createBlockState() {
        net.minecraft.block.properties.IProperty<?>[] all = new net.minecraft.block.properties.IProperty<?>[8];
        System.arraycopy(SIDES, 0, all, 0, 6);
        all[6] = BRACKET;
        all[7] = JOINT;
        return new BlockStateContainer(this, all);
    }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(BRACKET).ordinal(); }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(BRACKET, Bracket.values()[meta < Bracket.values().length ? meta : 0]);
    }

    /** what this side of a pipe at pos connects to */
    public static Link linkTo(IBlockAccess w, BlockPos pos, EnumFacing side) {
        BlockPos o = pos.offset(side);
        IBlockState s = w.getBlockState(o);
        if (s.getBlock() instanceof IPipe)
            return ((IPipe) s.getBlock()).connectsTowards(w, o, s, side.getOpposite()) ? Link.PIPE : Link.NONE;
        if (s.getBlock() instanceof BlockMechanicalPump)
            return s.getValue(BlockMechanicalPump.FACING).getAxis() == side.getAxis() ? Link.RIM : Link.NONE;
        TileEntity te = w.getTileEntity(o);
        return te != null && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, side.getOpposite()) ? Link.RIM : Link.NONE;
    }

    @Override
    public boolean connectsTowards(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) {
        return true;
    }

    /** add-on hook (Create: Pipes'n Physics Legacy): pipe ends open onto the world like Create's open-ended pipes */
    public static boolean OPEN_ENDS;
    /** add-on hook: which pipes may be open ends (null = all); lets old builds keep their sealed stubs */
    @Nullable public static java.util.function.BiPredicate<IBlockAccess, BlockPos> OPEN_END_FILTER;

    /**
     * Create's open end: a pipe with exactly one connection runs straight through its block and stays open on the far
     * side, when that side faces air, a fluid or something replaceable. Null = no open end (or OPEN_ENDS is off).
     */
    @Nullable
    public static EnumFacing openEnd(IBlockAccess w, BlockPos pos) {
        if (!OPEN_ENDS || (OPEN_END_FILTER != null && !OPEN_END_FILTER.test(w, pos))) return null;
        EnumFacing only = null;
        for (EnumFacing f : EnumFacing.VALUES) {
            if (linkTo(w, pos, f) == Link.NONE) continue;
            if (only != null) return null;
            only = f;
        }
        if (only == null) return null;
        EnumFacing open = only.getOpposite();
        BlockPos o = pos.offset(open);
        IBlockState s = w.getBlockState(o);
        if (s.getBlock() instanceof IPipe) return null;
        boolean free = s.getMaterial().isReplaceable() || s.getMaterial().isLiquid() || s.getBlock() instanceof net.minecraftforge.fluids.IFluidBlock
                || s.getBlock() == net.minecraft.init.Blocks.CAULDRON || s.getBlock() == net.minecraft.init.Blocks.FARMLAND;
        return free ? open : null;
    }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        IBlockState s = state;
        boolean any = false;
        for (EnumFacing f : EnumFacing.VALUES) {
            Link l = linkTo(world, pos, f);
            any |= l != Link.NONE;
            s = s.withProperty(SIDES[f.getIndex()], l);
        }
        if (!any) s = s.withProperty(SIDES[EnumFacing.UP.getIndex()], Link.RIM).withProperty(SIDES[EnumFacing.DOWN.getIndex()], Link.RIM);
        EnumFacing open = openEnd(world, pos);
        if (open != null) s = s.withProperty(SIDES[open.getIndex()], Link.RIM);
        int n = 0;
        EnumFacing.Axis axis = null;
        boolean straight = true;
        for (EnumFacing f : EnumFacing.VALUES) {
            if (s.getValue(SIDES[f.getIndex()]) == Link.NONE) continue;
            n++;
            if (axis != null && axis != f.getAxis()) straight = false;
            axis = f.getAxis();
        }
        return s.withProperty(JOINT, !(straight && n == 2));
    }

    /** Create's FluidPropagator#getStraightPipeAxis: the axis if exactly the two ends of one axis connect, else null */
    @Nullable
    public static EnumFacing.Axis straightAxis(IBlockAccess world, BlockPos pos) {
        EnumFacing.Axis axis = null;
        int count = 0;
        for (EnumFacing f : EnumFacing.VALUES) {
            if (linkTo(world, pos, f) == Link.NONE) continue;
            count++;
            if (axis != null && axis != f.getAxis()) return null;
            axis = f.getAxis();
        }
        if (count == 0) return EnumFacing.Axis.Y;
        return axis;
    }

    @Override
    @SuppressWarnings("deprecation")
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        IBlockState s = this.getActualState(state, source, pos);
        double lo = 4 / 16.0, hi = 12 / 16.0;
        double x0 = lo, y0 = lo, z0 = lo, x1 = hi, y1 = hi, z1 = hi;
        if (s.getValue(SIDES[EnumFacing.WEST.getIndex()]) != Link.NONE) x0 = 0;
        if (s.getValue(SIDES[EnumFacing.EAST.getIndex()]) != Link.NONE) x1 = 1;
        if (s.getValue(SIDES[EnumFacing.DOWN.getIndex()]) != Link.NONE) y0 = 0;
        if (s.getValue(SIDES[EnumFacing.UP.getIndex()]) != Link.NONE) y1 = 1;
        if (s.getValue(SIDES[EnumFacing.NORTH.getIndex()]) != Link.NONE) z0 = 0;
        if (s.getValue(SIDES[EnumFacing.SOUTH.getIndex()]) != Link.NONE) z1 = 1;
        return new AxisAlignedBB(x0, y0, z0, x1, y1, z1);
    }

    /** Create: right-click a pipe with a copper casing to encase it (the casing is not used up, like the shafts) */
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        Block bolted = player.isSneaking() ? null : nl.melonstudios.create.loconautics.LocoExtras.boltedPipeFor(held);   // Loconautics bolted casings
        if (bolted == null && !player.isSneaking()) bolted = nl.melonstudios.create.encase.EncaseMore.pipeFor(held);   // andesite / brass / railway / radiance / shadow casings
        if (bolted == null && (player.isSneaking() || held.isEmpty() || !(held.getItem() instanceof ItemBlock)
                || ((ItemBlock) held.getItem()).getBlock() != BlockInit.CASING || held.getMetadata() != BlockCasing.Variant.COPPER.getID()))
            return false;
        if (!world.isRemote) {
            int mask = 0;
            for (EnumFacing f : EnumFacing.VALUES) if (linkTo(world, pos, f) != Link.NONE) mask |= 1 << f.getIndex();
            this.dropBracket(world, pos, state);
            world.setBlockState(pos, (bolted != null ? bolted : BlockInit.ENCASED_FLUID_PIPE).getDefaultState(), 3);
            BlockEncasedFluidPipe.setMask(world, pos, mask);
            world.playSound(null, pos, SoundType.METAL.getPlaceSound(), SoundCategory.BLOCKS, 1.0F, 0.8F);
        }
        return true;
    }

    /** Create: wrenching a straight pipe swaps it for a glass pipe (and back) */
    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        EnumFacing.Axis axis = straightAxis(world, pos);
        if (axis == null) return false;
        if (!world.isRemote) {
            this.dropBracket(world, pos, state);
            world.setBlockState(pos, BlockInit.GLASS_FLUID_PIPE.getDefaultState().withProperty(BlockGlassFluidPipe.AXIS, axis), 3);
        }
        return true;
    }

    protected void dropBracket(World world, BlockPos pos, IBlockState state) {
        Bracket b = state.getValue(BRACKET);
        if (b != Bracket.NONE) spawnAsEntity(world, pos, new ItemStack(b.metal() ? BlockInit.METAL_BRACKET : BlockInit.WOODEN_BRACKET));
    }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        drops.add(new ItemStack(BlockInit.FLUID_PIPE));
        Bracket b = state.getValue(BRACKET);
        if (b != Bracket.NONE) drops.add(new ItemStack(b.metal() ? BlockInit.METAL_BRACKET : BlockInit.WOODEN_BRACKET));
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
