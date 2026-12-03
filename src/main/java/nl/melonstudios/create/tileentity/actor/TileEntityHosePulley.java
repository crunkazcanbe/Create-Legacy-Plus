package nl.melonstudios.create.tileentity.actor;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.IFluidBlock;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fluids.capability.templates.EmptyFluidHandler;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.*;

/** Create's hose pulley, simplified: 1000 mB per lake block, lakes of INFINITE_SIZE+ blocks are bottomless. */
public class TileEntityHosePulley extends TileEntityKinetic {
    public static final int MAX_DEPTH = 64, INFINITE_SIZE = 10000, SEARCH = 2048;
    public float offset, prevOffset;          // how far the hose hangs down (blocks)
    private final FluidTank buffer = new FluidTank(1000);
    private Boolean infinite;                  // cached per lake, refreshed now and then
    private int infiniteAge;
    private final IFluidHandler handler = new Handler();

    @Nullable
    public BlockPos tip() { return this.offset < 1 ? null : this.pos.down(Math.round(this.offset)); }

    private static boolean isSource(IBlockState s) {
        Block b = s.getBlock();
        if (b instanceof BlockLiquid) return s.getValue(BlockLiquid.LEVEL) == 0;
        return b instanceof IFluidBlock && ((IFluidBlock) b).canDrain(null, null);
    }

    @Nullable
    private static Fluid fluidOf(IBlockState s) {
        Block b = s.getBlock();
        if (b instanceof IFluidBlock) return ((IFluidBlock) b).getFluid();
        return FluidRegistry.lookupFluidForBlock(b);
    }

    @Override
    public void tick() {
        super.tick();
        this.prevOffset = this.offset;
        float speed = this.getSpeed();
        if (speed == 0) return;
        float step = Math.min(1, Math.abs(speed) / 512F);
        if (speed > 0) {                                              // lower
            if (this.offset >= MAX_DEPTH) return;
            BlockPos next = this.pos.down((int) Math.floor(this.offset) + 1);
            IBlockState s = this.world.getBlockState(next);
            if (s.getMaterial().isLiquid()) { this.offset = (float) Math.floor(this.offset) + 1; this.infinite = null; this.changed(); return; }
            if (!this.world.isAirBlock(next) && !s.getBlock().isReplaceable(this.world, next)) return;
            this.offset = Math.min(MAX_DEPTH, this.offset + step);
        } else {                                                      // reel in
            if (this.offset <= 0) return;
            this.offset = Math.max(0, this.offset - step);
        }
        if (this.world.getTotalWorldTime() % 10 == 0) this.changed();
    }

    private void changed() { this.markDirty(); if (this.world != null && !this.world.isRemote) this.sync(); }

    /** the lake's source blocks, breadth-first from the tip (up to SEARCH; more means "big") */
    private List<BlockPos> lake(Fluid f) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos start = this.tip();
        if (start == null) return out;
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start); seen.add(start);
        while (!todo.isEmpty() && out.size() < SEARCH) {
            BlockPos p = todo.poll();
            IBlockState s = this.world.getBlockState(p);
            if (fluidOf(s) != f) continue;
            if (isSource(s)) out.add(p);
            for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos n = p.offset(d);
                if (n.getY() > start.getY() || !this.world.isBlockLoaded(n) || !seen.add(n)) continue;
                todo.add(n);
            }
        }
        return out;
    }

    private boolean isInfinite(Fluid f) {
        if (this.infinite == null || ++this.infiniteAge > 200) {
            this.infiniteAge = 0;
            // ponytail: counts up to SEARCH blocks and scales by depth below the tip; a true 10k flood fill per check is too slow
            List<BlockPos> l = this.lake(f);
            int deepest = 0;
            for (BlockPos p : l) deepest = Math.max(deepest, this.tip().getY() - p.getY() + 1);
            this.infinite = l.size() >= SEARCH && (long) l.size() * Math.max(1, deepest) >= INFINITE_SIZE;
        }
        return this.infinite;
    }

    /** take one lake block into the buffer (or pretend to, for a bottomless lake) */
    private void pull() {
        BlockPos t = this.tip();
        if (t == null || this.buffer.getFluidAmount() > 0) return;
        Fluid f = fluidOf(this.world.getBlockState(t));
        if (f == null) return;
        List<BlockPos> l = this.lake(f);
        if (l.isEmpty()) return;
        if (!this.isInfinite(f)) {
            BlockPos take = l.get(0);                                 // highest, then farthest from the hose
            for (BlockPos p : l) if (p.getY() > take.getY() || (p.getY() == take.getY() && p.distanceSq(t) > take.distanceSq(t))) take = p;
            this.world.setBlockToAir(take);
        }
        this.buffer.fill(new FluidStack(f, 1000), true);
    }

    /** put one block's worth of fluid back into the world near the tip */
    private boolean place(FluidStack fs) {
        BlockPos t = this.tip();
        Block block = fs.getFluid().getBlock();
        if (t == null || block == null) return false;
        BlockPos best = null;
        Deque<BlockPos> todo = new ArrayDeque<>(Collections.singleton(t));
        Set<BlockPos> seen = new HashSet<>(Collections.singleton(t));
        while (!todo.isEmpty() && seen.size() < 512) {
            BlockPos p = todo.poll();
            IBlockState s = this.world.getBlockState(p);
            boolean same = fluidOf(s) == fs.getFluid();
            if ((this.world.isAirBlock(p) || (same && !isSource(s)) || s.getBlock().isReplaceable(this.world, p) && !same) && (best == null || p.getY() < best.getY())) best = p;
            if (!same && !this.world.isAirBlock(p)) continue;
            for (EnumFacing d : EnumFacing.VALUES) { BlockPos n = p.offset(d); if (n.getY() <= t.getY() && seen.add(n)) todo.add(n); }
        }
        if (best == null) return false;
        this.world.setBlockState(best, block.getDefaultState());
        return true;
    }

    private class Handler implements IFluidHandler {
        public IFluidTankProperties[] getTankProperties() { return buffer.getTankProperties(); }

        public int fill(FluidStack resource, boolean doFill) {
            if (resource == null || tip() == null || resource.getFluid().getBlock() == null) return 0;
            int took = buffer.fill(resource, doFill);
            if (doFill && buffer.getFluidAmount() >= 1000 && place(buffer.getFluid())) buffer.drainInternal(1000, true);
            return took;
        }

        @Nullable
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            if (doDrain) pull();
            return buffer.drain(resource, doDrain);
        }

        @Nullable
        public FluidStack drain(int maxDrain, boolean doDrain) {
            if (doDrain) pull();
            else if (buffer.getFluidAmount() == 0) {                  // a pump asks "anything there?" first
                BlockPos t = tip();
                Fluid f = t == null ? null : fluidOf(world.getBlockState(t));
                return f == null ? null : new FluidStack(f, Math.min(maxDrain, 1000));
            }
            return buffer.drain(maxDrain, doDrain);
        }
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, side);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? (T) this.handler : super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setFloat("Offset", this.offset);
        nbt.setTag("Buffer", this.buffer.writeToNBT(new NBTTagCompound()));
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.offset = this.prevOffset = nbt.getFloat("Offset");
        this.buffer.readFromNBT(nbt.getCompoundTag("Buffer"));
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); buf.writeFloat(this.offset); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.offset = buf.readFloat(); }

    @Override
    protected AxisAlignedBB createRenderBoundingBox() { return new AxisAlignedBB(this.pos).expand(0, -MAX_DEPTH - 1, 0); }
}
