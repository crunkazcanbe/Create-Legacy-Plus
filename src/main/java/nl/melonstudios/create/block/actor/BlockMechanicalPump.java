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
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tileentity.actor.TileEntityMechanicalPump;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Mechanical Pump (Pride addition, art from Create). A pipe segment that moves fluid from its back to its front
 * (Create 0.5+: the flow follows the arrow whichever way it turns). Its cog meshes with cogwheels beside it, like Create.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockMechanicalPump extends BlockKineticDirectionalBase implements ITileEntityProvider, nl.melonstudios.create.util.interfaces.ICogwheel {
    public BlockMechanicalPump(Material material, MapColor color) { super(material, color); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityMechanicalPump(); }

    /** Create's PumpBlock: the cog rings the pipe and turns about the flow axis; it is driven by meshing cogwheels only */
    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
        return false;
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
