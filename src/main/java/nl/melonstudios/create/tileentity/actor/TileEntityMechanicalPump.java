package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import nl.melonstudios.create.block.fluid.IPipe;
import nl.melonstudios.create.block.actor.BlockMechanicalPump;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import java.util.*;

/**
 * Moves fluid along the pipe network: everything reachable through pipes from the back is a source, everything
 * from the front a destination. Rate grows with speed. An open pipe end touching a water source = endless water.
 * Create Legacy+: closed valves / closed encased faces stop the walk, Smart Fluid Pipes on either side only let their
 * filter fluid through (ponytail: a filter applies to its whole side of the pump, not just its own branch), and Glass
 * Fluid Pipes on the way show what was moved.
 */
public class TileEntityMechanicalPump extends TileEntityKinetic {
    private static final int MAX_PIPES = 128;

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world == null || this.world.isRemote) return;
        float speed = this.getSpeed();
        if (speed == 0 || this.world.getTotalWorldTime() % 5 != 0) return;
        EnumFacing facing = this.getState().getValue(BlockMechanicalPump.FACING);
        EnumFacing out = speed > 0 ? facing : facing.getOpposite();
        int rate = Math.max(10, (int) (Math.abs(speed) * 2.5F));                     // mB per 5 ticks
        Ends src = this.ends(out.getOpposite()), dst = this.ends(out);
        if (dst.handlers.isEmpty()) return;
        int left = rate;
        FluidStack shown = null;
        if (src.water && this.allowed(new FluidStack(FluidRegistry.WATER, 1), src, dst)) {
            int moved = this.push(new FluidStack(FluidRegistry.WATER, left), dst, null);
            if (moved > 0) { left -= moved; shown = new FluidStack(FluidRegistry.WATER, moved); }
        }
        for (IFluidHandler s : src.handlers) {
            if (left <= 0) break;
            FluidStack can = s.drain(left, false);
            if (can == null || can.amount <= 0 || !this.allowed(can, src, dst)) continue;
            int moved = this.push(can, dst, s);
            if (moved > 0) { FluidStack d = can.copy(); d.amount = moved; s.drain(d, true); left -= moved; shown = d; }
        }
        if (shown != null) {
            for (BlockPos p : src.glass) ((IPipe) this.world.getBlockState(p).getBlock()).onFluidPassed(this.world, p, shown);
            for (BlockPos p : dst.glass) ((IPipe) this.world.getBlockState(p).getBlock()).onFluidPassed(this.world, p, shown);
        }
    }

    private boolean allowed(FluidStack fs, Ends src, Ends dst) {
        for (FluidStack f : src.filters) if (!f.isFluidEqual(fs)) return false;
        for (FluidStack f : dst.filters) if (!f.isFluidEqual(fs)) return false;
        return true;
    }

    private int push(FluidStack fs, Ends dst, IFluidHandler from) {
        int moved = 0;
        for (IFluidHandler d : dst.handlers) {
            if (d == from || moved >= fs.amount) continue;
            FluidStack part = fs.copy(); part.amount = fs.amount - moved;
            moved += d.fill(part, true);
        }
        return moved;
    }

    private static final class Ends {
        final List<IFluidHandler> handlers = new ArrayList<>();
        final List<FluidStack> filters = new ArrayList<>();
        final List<BlockPos> glass = new ArrayList<>();
        boolean water;
    }

    /** walk the pipes starting from the block on that side of the pump */
    private Ends ends(EnumFacing side) {
        Ends e = new Ends();
        Deque<BlockPos> todo = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        seen.add(this.pos);
        BlockPos start = this.pos.offset(side);
        IBlockState first = this.world.getBlockState(start);
        if (first.getBlock() instanceof IPipe) {
            if (!((IPipe) first.getBlock()).canFlowTowards(this.world, start, first, side.getOpposite())) return e;
            seen.add(start); todo.add(start); this.visit(start, first, e);
        } else this.endpoint(start, side, e);
        while (!todo.isEmpty() && seen.size() < MAX_PIPES) {
            BlockPos p = todo.poll();
            IBlockState here = this.world.getBlockState(p);
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (seen.contains(n)) continue;
                if (!((IPipe) here.getBlock()).canFlowTowards(this.world, p, here, f)) continue;
                IBlockState s = this.world.getBlockState(n);
                if (s.getBlock() instanceof IPipe) {
                    if (((IPipe) s.getBlock()).canFlowTowards(this.world, n, s, f.getOpposite())) { seen.add(n); todo.add(n); this.visit(n, s, e); }
                    continue;
                }
                if (s.getBlock() instanceof BlockMechanicalPump) continue;               // pumps split networks
                if (s.getBlock() == Blocks.WATER && s.getValue(net.minecraft.block.BlockLiquid.LEVEL) == 0) { e.water = true; continue; }
                if (this.endpoint(n, f, e)) seen.add(n);
            }
        }
        return e;
    }

    private void visit(BlockPos p, IBlockState s, Ends e) {
        IPipe pipe = (IPipe) s.getBlock();
        FluidStack filter = pipe.getFilter(this.world, p);
        if (filter != null) e.filters.add(filter);
        if (s.getBlock() instanceof nl.melonstudios.create.block.fluid.BlockGlassFluidPipe) e.glass.add(p);
    }

    /** a non-pipe block that holds fluid, reached by moving in direction 'dir' */
    private boolean endpoint(BlockPos p, EnumFacing dir, Ends e) {
        IBlockState s = this.world.getBlockState(p);
        if (s.getBlock() instanceof IPipe) return false;
        if (s.getBlock() == Blocks.WATER && s.getValue(net.minecraft.block.BlockLiquid.LEVEL) == 0) { e.water = true; return true; }
        TileEntity te = this.world.getTileEntity(p);
        if (te == null || !te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, dir.getOpposite())) return s.getBlock() != Blocks.AIR;
        IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, dir.getOpposite());
        if (h != null && !e.handlers.contains(h)) e.handlers.add(h);
        return true;
    }
}
