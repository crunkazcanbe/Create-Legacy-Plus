package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityRotationSpeedController;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Rotation Speed Controller (Create, art from Create). A shaft runs through it; put a large cogwheel on top and that
 * cog turns at the speed you set (wrench + scroll on the block: -256..256 rpm), powered by the shaft's network.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockRotationSpeedController extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
    public BlockRotationSpeedController() {
        super(Material.IRON, MapColor.GOLD);
        this.setHardness(2.0F);
    }

    /** horizontal shaft only */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        IBlockState s = super.getStateForPlacement(world, pos, facing, hx, hy, hz, meta, placer, hand);
        if (s.getValue(AXIS) == EnumFacing.Axis.Y) s = s.withProperty(AXIS, placer.getHorizontalFacing().getAxis());
        return s;
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityRotationSpeedController(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(AXIS); }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(AXIS); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }
}
