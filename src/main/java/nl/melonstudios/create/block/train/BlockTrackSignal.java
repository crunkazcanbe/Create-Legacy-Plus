package nl.melonstudios.create.block.train;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.train.TileEntityTrackSignal;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Train Signal (Create, art from Create): beside the track, facing the way trains pass it.
 * Red while a train is in the section ahead (up to the next signal) or while powered; trains wait at red.
 * Gives a redstone signal while red, like Create's.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockTrackSignal extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyBool RED = PropertyBool.create("red");

    public BlockTrackSignal() {
        super(Material.IRON, MapColor.STONE);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(RED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, RED); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(RED) ? 4 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(RED, (meta & 4) != 0);
    }

    /** face the way you are looking: that is the direction trains travel through it */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityTrackSignal(); }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return state.getValue(RED) ? 15 : 0; }

    /** is there a red signal guarding this track cell for a train heading this way? */
    public static boolean redFor(World w, BlockPos track, EnumFacing heading) {
        for (EnumFacing f : EnumFacing.HORIZONTALS) for (int d = 1; d <= 2; d++) {
            IBlockState s = w.getBlockState(track.offset(f, d));
            if (s.getBlock() instanceof BlockTrackSignal && s.getValue(FACING) == heading && s.getValue(RED)) return true;
        }
        return false;
    }

    public static boolean hasSignal(World w, BlockPos track, EnumFacing heading) {
        for (EnumFacing f : EnumFacing.HORIZONTALS) for (int d = 1; d <= 2; d++) {
            IBlockState s = w.getBlockState(track.offset(f, d));
            if (s.getBlock() instanceof BlockTrackSignal && s.getValue(FACING) == heading) return true;
        }
        return false;
    }
}
