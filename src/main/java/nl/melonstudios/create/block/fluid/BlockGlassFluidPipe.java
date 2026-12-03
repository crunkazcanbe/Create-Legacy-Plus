package nl.melonstudios.create.block.fluid;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.fluid.TileEntityGlassFluidPipe;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Glass Fluid Pipe (Create's GlassFluidPipeBlock, MIT, simibubi): a straight pipe you can see the flow through.
 * Made by wrenching a straight Fluid Pipe; wrench again to turn it back. Drops a normal fluid pipe.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockGlassFluidPipe extends BlockAxisPipe implements ITileEntityProvider, IWrenchable {
    public BlockGlassFluidPipe() {
        this.setSoundType(net.minecraft.block.SoundType.GLASS);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityGlassFluidPipe(); }

    @Override
    public void onFluidPassed(World world, BlockPos pos, FluidStack fluid) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityGlassFluidPipe) ((TileEntityGlassFluidPipe) te).show(fluid);
    }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (!world.isRemote) world.setBlockState(pos, BlockInit.FLUID_PIPE.getDefaultState(), 3);
        return true;
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Item.getItemFromBlock(BlockInit.FLUID_PIPE); }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return new ItemStack(BlockInit.FLUID_PIPE);
    }
}
