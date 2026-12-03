package nl.melonstudios.create.block.fluid;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;

/**
 * Anything the Mechanical Pump's pipe walk treats as a pipe segment (fluid pipe, valve, smart / encased / glass pipe).
 * Stands in for Create's FluidTransportBehaviour (MIT, simibubi): which faces connect, which faces let fluid through.
 */
public interface IPipe {
    /** a pipe connection is drawn / made on this face */
    boolean connectsTowards(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side);

    /** fluid may leave / enter through this face right now (closed valves and blocked encased faces say no) */
    default boolean canFlowTowards(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) {
        return this.connectsTowards(world, pos, state, side);
    }

    /** the only fluid allowed through this segment, null = anything (Smart Fluid Pipe) */
    @Nullable
    default FluidStack getFilter(World world, BlockPos pos) {
        return null;
    }

    /** a pump just moved this fluid through the segment (Glass Fluid Pipe shows it) */
    default void onFluidPassed(World world, BlockPos pos, FluidStack fluid) {}
}
