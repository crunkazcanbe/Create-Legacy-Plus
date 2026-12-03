package nl.melonstudios.create.block.actor;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.tileentity.actor.TileEntityHosePulley;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Hose Pulley (Create, art from Create). Turn its shaft to lower the hose into a lake (reverse = reel in). Pumps and
 * pipes can then drain the lake through it (lakes of 10,000+ blocks never run dry) or fill fluid back down there.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockHosePulley extends BlockKineticHorizontalBase implements ITileEntityProvider {
    public BlockHosePulley() { super(Material.IRON, MapColor.ADOBE); this.setHardness(2.0F); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta)); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityHosePulley(); }

    /** shaft on the facing's clockwise side, like Create */
    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).rotateY().getAxis(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).rotateY(); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
