package nl.melonstudios.create.block.train;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurve;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurveEnd;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/** Where a curve rejoins straight track; points back at its curve. Breaking it breaks the curve. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockTrackCurveEnd extends Block implements ITileEntityProvider {
    public BlockTrackCurveEnd() {
        super(Material.IRON, MapColor.STONE);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityTrackCurveEnd(); }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityTrackCurveEnd && ((TileEntityTrackCurveEnd) te).curve != null) {
            BlockPos c = ((TileEntityTrackCurveEnd) te).curve;
            super.breakBlock(world, pos, state);
            if (world.getBlockState(c).getBlock() == BlockInit.TRACK_CURVE) world.destroyBlock(c, true);
            return;
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return net.minecraft.init.Items.AIR; }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return new AxisAlignedBB(0, 0, 0, 1, 4 / 16.0, 1); }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return new AxisAlignedBB(0, 0, 0, 1, 2 / 16.0, 1); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }
}
