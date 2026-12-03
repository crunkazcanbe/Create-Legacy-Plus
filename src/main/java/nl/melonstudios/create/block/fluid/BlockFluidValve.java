package nl.melonstudios.create.block.fluid;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.tileentity.fluid.TileEntityFluidValve;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Fluid Valve (Create's FluidValveBlock, MIT, simibubi): a straight pipe segment with a shaft input. Turn the shaft one
 * way to open it, the other way to close it (see {@link TileEntityFluidValve}). Closed valves stop the pump's flow.
 * Shaft comes in from one side only: from below for horizontal pipes, from the north for vertical ones; the handle
 * sits on the opposite face.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public class BlockFluidValve extends BlockKineticBase implements IPipe, ITileEntityProvider {
    public static final PropertyEnum<EnumFacing.Axis> AXIS = BlockStateProperties.AXIS;
    public static final PropertyBool OPEN = PropertyBool.create("open");

    public BlockFluidValve() {
        super(Material.IRON, MapColor.ADOBE);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Y).withProperty(OPEN, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, OPEN); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(AXIS).ordinal() | (state.getValue(OPEN) ? 4 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, meta & 3)]).withProperty(OPEN, (meta & 4) != 0);
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                            int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(AXIS, facing.getAxis());
    }

    /** the handle turns across the pipe: Z for vertical valves, Y for horizontal ones (same as our pump) */
    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) {
        return state.getValue(AXIS) == EnumFacing.Axis.Y ? EnumFacing.Axis.Z : EnumFacing.Axis.Y;
    }

    /** the side the shaft comes in from; the handle is on the opposite face */
    public static EnumFacing shaftSide(IBlockState state) {
        return state.getValue(AXIS) == EnumFacing.Axis.Y ? EnumFacing.NORTH : EnumFacing.DOWN;
    }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
        return side == shaftSide(state);
    }

    @Override
    public boolean connectsTowards(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) {
        return state.getBlock() == this && side.getAxis() == state.getValue(AXIS);
    }

    @Override
    public boolean canFlowTowards(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) {
        return this.connectsTowards(world, pos, state, side) && state.getValue(OPEN);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityFluidValve(); }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return new AxisAlignedBB(2 / 16.0, 2 / 16.0, 2 / 16.0, 14 / 16.0, 14 / 16.0, 14 / 16.0)
                .union(state.getValue(AXIS) == EnumFacing.Axis.Y ? new AxisAlignedBB(0.25, 0, 0.25, 0.75, 1, 0.75)
                        : state.getValue(AXIS) == EnumFacing.Axis.X ? new AxisAlignedBB(0, 0.25, 0.25, 1, 0.75, 0.75)
                        : new AxisAlignedBB(0.25, 0.25, 0, 0.75, 0.75, 1));
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public boolean isToolEffective(String type, IBlockState state) { return "pickaxe".equals(type); }
}
