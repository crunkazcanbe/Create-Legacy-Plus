package nl.melonstudios.create.block.train;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.train.TileEntityTrainObserver;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Train Observer (Create, art from Create): beside the track, gives redstone while a train is on the rails next to it. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockTrainObserver extends Block implements ITileEntityProvider {
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    public BlockTrainObserver() {
        super(Material.IRON, MapColor.STONE);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(POWERED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, POWERED); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(POWERED) ? 1 : 0; }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(POWERED, meta == 1); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityTrainObserver(); }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return state.getValue(POWERED) ? 15 : 0; }

    @Override
    public int getStrongPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return state.getValue(POWERED) ? 15 : 0; }
}
