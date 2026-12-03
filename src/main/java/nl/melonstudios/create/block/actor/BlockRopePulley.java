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
import nl.melonstudios.create.tileentity.actor.TileEntityRopePulley;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Rope Pulley (Create, art from Create): turn its shaft to lower everything stuck to the block under its magnet,
 * reverse to pull it back up. Stops on the ground or at the top; when the shaft stops it sets the load down
 * as blocks again with the rope hanging. Build a platform and you have an elevator.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockRopePulley extends BlockKineticHorizontalBase implements ITileEntityProvider {
    public BlockRopePulley() { super(Material.IRON, MapColor.STONE); this.setHardness(2.0F); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta)); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityRopePulley(); }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).rotateY().getAxis(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(FACING).rotateY().getAxis(); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
