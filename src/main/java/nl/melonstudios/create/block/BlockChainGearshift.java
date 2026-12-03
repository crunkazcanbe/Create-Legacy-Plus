package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityChainGearshift;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Adjustable Chain Gearshift (Create): a chain drive that speeds up what it drives by 1 + (signal+1)/16 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockChainGearshift extends BlockChainDrive {
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, PART, ALONG_FIRST, POWERED); }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return super.getActualState(state, world, pos).withProperty(POWERED, te instanceof TileEntityChainGearshift && ((TileEntityChainGearshift) te).signal > 0);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityChainGearshift(); }
}
