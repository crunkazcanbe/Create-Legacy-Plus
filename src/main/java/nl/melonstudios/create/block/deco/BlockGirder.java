package nl.melonstudios.create.block.deco;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockWall;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;

/**
 * Metal Girder (port of Create's GirderBlock, MIT, simibubi). Placed against a side it becomes a horizontal beam along
 * that axis, against a top / bottom a vertical pole. Beams join up with girders next to them (crossing beams make a
 * cross), and a beam grows a short pole stub up / down to girders, walls or girder shafts above and below it.
 * Right-click a beam with a shaft to run the shaft through it (Metal Girder Encased Shaft).
 * Differences: connections are worked out from neighbours each render (the placed axis is the only thing saved), no
 * placement helper, no wrench toggling of single connections, no hanging nixie tubes / placards / lanterns.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public class BlockGirder extends Block {
    public static final PropertyEnum<EnumFacing.Axis> AXIS = BlockStateProperties.AXIS;
    public static final PropertyBool X = PropertyBool.create("x");
    public static final PropertyBool Z = PropertyBool.create("z");
    public static final PropertyBool TOP = PropertyBool.create("top");
    public static final PropertyBool BOTTOM = PropertyBool.create("bottom");

    static final AxisAlignedBB POLE = new AxisAlignedBB(4 / 16.0, 0, 4 / 16.0, 12 / 16.0, 1, 12 / 16.0);
    static final AxisAlignedBB BEAM_X = new AxisAlignedBB(0, 2 / 16.0, 4 / 16.0, 1, 14 / 16.0, 12 / 16.0);
    static final AxisAlignedBB BEAM_Z = new AxisAlignedBB(4 / 16.0, 2 / 16.0, 0, 12 / 16.0, 14 / 16.0, 1);
    static final AxisAlignedBB STUB_TOP = new AxisAlignedBB(4 / 16.0, 14 / 16.0, 4 / 16.0, 12 / 16.0, 1, 12 / 16.0);
    static final AxisAlignedBB STUB_BOTTOM = new AxisAlignedBB(4 / 16.0, 0, 4 / 16.0, 12 / 16.0, 2 / 16.0, 12 / 16.0);

    public BlockGirder() {
        this("metal_girder");
    }

    /** Bits 'n' Bobs weathered metal girder */
    protected BlockGirder(String name) {
        super(Material.IRON, MapColor.GRAY);
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(SoundType.METAL);
        this.setHardness(2.0F);
        this.setResistance(6.0F);
        this.setHarvestLevel("pickaxe", 0);
        this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
        this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Y)
                .withProperty(X, false).withProperty(Z, false).withProperty(TOP, false).withProperty(BOTTOM, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, X, Z, TOP, BOTTOM); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(AXIS).ordinal(); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, meta & 3)]);
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                            int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(AXIS, facing.getAxis());
    }

    // ---------------------------------------------------------------- connections (Create's updateState)
    /** a girder (or girder shaft) whose beam runs along X */
    static boolean isXGirder(IBlockState s) {
        return (s.getBlock() instanceof BlockGirder && s.getValue(AXIS) == EnumFacing.Axis.X)
                || (s.getBlock() instanceof BlockGirderEncasedShaft && s.getValue(BlockGirderEncasedShaft.AXIS) == EnumFacing.Axis.Z);
    }

    static boolean isZGirder(IBlockState s) {
        return (s.getBlock() instanceof BlockGirder && s.getValue(AXIS) == EnumFacing.Axis.Z)
                || (s.getBlock() instanceof BlockGirderEncasedShaft && s.getValue(BlockGirderEncasedShaft.AXIS) == EnumFacing.Axis.X);
    }

    /** Create's updateVerticalProperty: something above / below a beam that the beam grows a stub towards */
    static boolean canAttachVertically(IBlockAccess world, BlockPos pos, EnumFacing d) {
        IBlockState s = world.getBlockState(pos.offset(d));
        Block b = s.getBlock();
        if (b instanceof BlockGirder || b instanceof BlockGirderEncasedShaft || b instanceof BlockWall) return true;
        return b instanceof net.minecraft.block.BlockFence || b instanceof net.minecraft.block.BlockLever && d == EnumFacing.DOWN;
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        EnumFacing.Axis axis = state.getValue(AXIS);
        boolean x = axis == EnumFacing.Axis.X || isXGirder(world.getBlockState(pos.east())) || isXGirder(world.getBlockState(pos.west()));
        boolean z = axis == EnumFacing.Axis.Z || isZGirder(world.getBlockState(pos.north())) || isZGirder(world.getBlockState(pos.south()));
        boolean pole = axis == EnumFacing.Axis.Y;
        return state.withProperty(X, x).withProperty(Z, z)
                .withProperty(TOP, pole || canAttachVertically(world, pos, EnumFacing.UP))
                .withProperty(BOTTOM, pole || canAttachVertically(world, pos, EnumFacing.DOWN));
    }

    private static List<AxisAlignedBB> parts(IBlockState s) {
        List<AxisAlignedBB> l = new ArrayList<>(4);
        if (s.getValue(AXIS) == EnumFacing.Axis.Y) l.add(POLE);
        if (s.getValue(X)) l.add(BEAM_X);
        if (s.getValue(Z)) l.add(BEAM_Z);
        if (s.getValue(AXIS) != EnumFacing.Axis.Y) {
            if (s.getValue(TOP)) l.add(STUB_TOP);
            if (s.getValue(BOTTOM)) l.add(STUB_BOTTOM);
        }
        return l;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        AxisAlignedBB box = null;
        for (AxisAlignedBB b : parts(state.getActualState(world, pos))) box = box == null ? b : box.union(b);
        return box == null ? POLE : box;
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox,
                                      List<AxisAlignedBB> list, @Nullable Entity entity, boolean isActualState) {
        for (AxisAlignedBB b : parts(state.getActualState(world, pos))) addCollisionBoxToList(pos, entityBox, list, b);
    }

    protected BlockGirderEncasedShaft encasedShaft() { return BlockInit.METAL_GIRDER_ENCASED_SHAFT; }

    /** Create: right-click a girder with a shaft to run it through (the shaft is used up, it drops again on break) */
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        if (held.isEmpty() || !(held.getItem() instanceof ItemBlock) || ((ItemBlock) held.getItem()).getBlock() != BlockInit.SHAFT)
            return false;
        IBlockState actual = state.getActualState(world, pos);
        if (actual.getValue(X) && actual.getValue(Z)) return false;
        if (!world.isRemote) {
            EnumFacing.Axis shaftAxis = actual.getValue(X) ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
            world.setBlockState(pos, this.encasedShaft().getDefaultState().withProperty(BlockGirderEncasedShaft.AXIS, shaftAxis), 3);
            world.playSound(null, pos, SoundType.METAL.getPlaceSound(), SoundCategory.BLOCKS, 1.0F, 0.8F);
            if (!player.capabilities.isCreativeMode) held.shrink(1);
        }
        return true;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return side.getAxis() == EnumFacing.Axis.Y && state.getValue(AXIS) == EnumFacing.Axis.Y;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
