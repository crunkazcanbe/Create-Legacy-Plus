package nl.melonstudios.create.block.fluid;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.ParametersAreNonnullByDefault;

/** A pipe segment that only runs along one axis (Create's AxisPipeBlock, MIT): glass pipe, smart pipe. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public abstract class BlockAxisPipe extends Block implements IPipe {
    public static final PropertyEnum<EnumFacing.Axis> AXIS = BlockStateProperties.AXIS;

    public BlockAxisPipe() {
        super(Material.IRON, MapColor.ADOBE);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setHarvestLevel("pickaxe", 0);
        this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Y));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS); }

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

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rot) {
        EnumFacing.Axis a = state.getValue(AXIS);
        if (a == EnumFacing.Axis.Y || rot == Rotation.NONE || rot == Rotation.CLOCKWISE_180) return state;
        return state.withProperty(AXIS, a == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
    }

    @Override
    public boolean connectsTowards(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) {
        return state.getBlock() == this && side.getAxis() == state.getValue(AXIS);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        switch (state.getValue(AXIS)) {
            case X: return new AxisAlignedBB(0, 3 / 16.0, 3 / 16.0, 1, 13 / 16.0, 13 / 16.0);
            case Z: return new AxisAlignedBB(3 / 16.0, 3 / 16.0, 0, 13 / 16.0, 13 / 16.0, 1);
            default: return new AxisAlignedBB(3 / 16.0, 0, 3 / 16.0, 13 / 16.0, 1, 13 / 16.0);
        }
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
