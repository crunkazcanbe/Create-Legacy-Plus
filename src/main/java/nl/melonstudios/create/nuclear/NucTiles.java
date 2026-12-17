package nl.melonstudios.create.nuclear;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import com.melonstudios.melonlib.network.TrackedByteBuf;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** tiles: reactor nozzle, control desk, steam turbine stage, turbine casing */
public final class NucTiles {
    private NucTiles() { }

    /** a stage at full steam: the original's turbine (240 mB/t of steam -> 366,667 SU) */
    public static final int STAGE_FLOW = 240;
    public static final double SU_PER_MB = 366667.0 / STAGE_FLOW;
    public static final float RPM = 256;

    abstract static class Synced extends TileEntity {
        void sync() { this.markDirty(); if (this.world != null) { IBlockState s = this.world.getBlockState(this.pos); this.world.notifyBlockUpdate(this.pos, s, s, 3); } }
        @Override public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }
        @Nullable @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }
        @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) { this.readFromNBT(p.getNbtCompound()); if (this.world != null) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos); }
        @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
    }

    // ------------------------------------------------------------------ nozzle
    public static class NozzleTE extends Synced {
        public int mode;
        public final FluidTank water = new FluidTank(32000) {
            @Override public boolean canFillFluidType(FluidStack f) { return f != null && f.getFluid() == FluidRegistry.WATER; }
        };

        @Nullable ReactorTE reactor() { return ReactorTE.at(this.world, this.pos); }

        /** hot leg: drains the vessel's steam directly (a pump can pull it too) */
        private final IFluidHandler hot = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() { ReactorTE r = reactor(); return new IFluidTankProperties[] {new FluidTankProperties(r == null ? null : new FluidStack(Nuclear.STEAM, (int) r.steam), r == null ? 0 : r.steamCap, false, true)}; }
            @Override public int fill(FluidStack r, boolean doFill) { return 0; }
            @Nullable @Override public FluidStack drain(FluidStack r, boolean doDrain) { return r != null && Nuclear.isSteam(r.getFluid()) ? this.drain(r.amount, doDrain) : null; }
            @Nullable @Override public FluidStack drain(int max, boolean doDrain) {
                ReactorTE r = reactor();
                if (r == null || r.steam < 1) return null;
                int n = (int) Math.min(max, r.steam);
                if (doDrain) r.steam -= n;
                return new FluidStack(Nuclear.STEAM, n);
            }
        };

        /** fuel nozzle: slot 0 takes fuel rods, slot 1 gives spent ones */
        private final IItemHandler items = new IItemHandler() {
            @Override public int getSlots() { return 2; }
            @Override public ItemStack getStackInSlot(int s) { ReactorTE r = reactor(); return s == 1 && r != null && r.spent > 0 ? new ItemStack(Nuclear.DEPLETED_ROD, Math.min(16, r.spent)) : ItemStack.EMPTY; }
            @Override public ItemStack insertItem(int s, ItemStack st, boolean sim) {
                ReactorTE r = reactor();
                if (s != 0 || r == null || st.getItem() != Nuclear.FUEL_ROD) return st;
                int freeSlots = r.channels.size() - r.loaded();
                int n = Math.min(st.getCount(), freeSlots);
                if (n <= 0) return st;
                if (!sim) r.loadFuel(n);
                ItemStack rest = st.copy(); rest.shrink(n);
                return rest;
            }
            @Override public ItemStack extractItem(int s, int amount, boolean sim) {
                ReactorTE r = reactor();
                if (s != 1 || r == null || r.spent <= 0) return ItemStack.EMPTY;
                int n = Math.min(Math.min(amount, 16), r.spent);
                if (!sim) { r.spent -= n; r.markDirty(); }
                return new ItemStack(Nuclear.DEPLETED_ROD, n);
            }
            @Override public int getSlotLimit(int s) { return 16; }
        };

        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return this.getCapability(c, f) != null || super.hasCapability(c, f); }
        @Nullable @Override
        public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) {
            if (c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && (this.mode == 0 || this.mode == 1))
                return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.mode == 0 ? this.water : this.hot);
            if (c == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && this.mode == 2) return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.items);
            return super.getCapability(c, f);
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setInteger("Mode", this.mode); t.setTag("Water", this.water.writeToNBT(new NBTTagCompound())); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.mode = t.getInteger("Mode") & 3; this.water.readFromNBT(t.getCompoundTag("Water")); }
    }

    // ------------------------------------------------------------------ control desk
    public static class DeskTE extends Synced {
        @Nullable public BlockPos link;
        void relink() {
            ReactorTE r = ReactorTE.nearest(this.world, this.pos, 24);
            BlockPos l = r == null ? null : r.getPos();
            if (r != null) r.event("Reactor linked");
            this.link = l; this.sync();
        }
        @Nullable ReactorTE reactor() {
            if (this.link == null) return null;
            TileEntity te = this.world.getTileEntity(this.link);
            return te instanceof ReactorTE ? (ReactorTE) te : null;
        }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); if (this.link != null) t.setLong("Link", this.link.toLong()); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.link = t.hasKey("Link") ? BlockPos.fromLong(t.getLong("Link")) : null; }
    }

    // ------------------------------------------------------------------ steam turbine
    public static class TurbineTE extends TileEntityKineticGeneratorBase {
        /** the first stage of a line holds the steam of the whole stack */
        final FluidTank tank = new FluidTank(4000) { @Override public boolean canFillFluidType(FluidStack f) { return f != null && Nuclear.isSteam(f.getFluid()); } };
        float rpm, cap;
        // shown on goggles (synced): this stage's steam share, the stack's flow / stages / steam
        public float share, flow; public int stages, steam;
        double flowAvg; int t;

        public EnumFacing.Axis axis() { IBlockState s = this.world.getBlockState(this.pos); return s.getBlock() instanceof NucBlocks.Turbine ? s.getValue(BlockKineticRotatedPillarBase.AXIS) : EnumFacing.Axis.Y; }

        TurbineTE master() {
            EnumFacing back = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, this.axis());
            TurbineTE m = this;
            for (int i = 0; i < 64; i++) {
                TileEntity te = this.world.getTileEntity(m.pos.offset(back));
                if (!(te instanceof TurbineTE) || ((TurbineTE) te).axis() != this.axis()) break;
                m = (TurbineTE) te;
            }
            return m;
        }
        List<TurbineTE> line() {
            List<TurbineTE> l = new ArrayList<>();
            EnumFacing fwd = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, this.axis());
            for (TileEntity te = this; te instanceof TurbineTE && ((TurbineTE) te).axis() == this.axis() && l.size() < 64; te = this.world.getTileEntity(te.getPos().offset(fwd))) l.add((TurbineTE) te);
            return l;
        }
        /** a working stage sits in a full 3x3 ring of casing */
        boolean ringed() {
            EnumFacing.Axis a = this.axis();
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                if (i == 0 && j == 0) continue;
                BlockPos p = a == EnumFacing.Axis.X ? this.pos.add(0, i, j) : a == EnumFacing.Axis.Y ? this.pos.add(i, 0, j) : this.pos.add(i, j, 0);
                if (this.world.getBlockState(p).getBlock() != Nuclear.TURBINE_CASING) return false;
            }
            return true;
        }

        @Override public float getGeneratedSpeed() { return this.rpm; }
        @Override public float calculateCapacity() { return this.lastCapacityProvided = this.cap; }

        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote) return;
            this.t++;
            TurbineTE m = this.master();
            if (m != this) { if (this.tank.getFluidAmount() > 0) m.tank.fill(this.tank.drain(4000, true), true); return; }
            List<TurbineTE> line = this.line();
            int n = 0;
            for (TurbineTE s : line) if (s.ringed()) n++;
            int drawn = 0;
            if (n > 0) { FluidStack d = this.tank.drain(n * STAGE_FLOW, true); drawn = d == null ? 0 : d.amount; }
            this.flowAvg += (drawn - this.flowAvg) * 0.1;
            if (this.flowAvg < 0.5 && drawn == 0) this.flowAvg = 0;
            if (this.t % 10 != 0) return;
            float each = n == 0 ? 0 : (float) (this.flowAvg / n);
            for (TurbineTE s : line) s.output(s.ringed() ? each : 0, (float) this.flowAvg, n, this.tank.getFluidAmount());
            if (drawn > 0 && this.world instanceof WorldServer) {   // used steam leaves through the top of the casing
                TurbineTE top = line.get(line.size() / 2);
                BlockPos p = top.pos.up(top.axis() == EnumFacing.Axis.Y ? line.size() - line.size() / 2 : 2);
                ((WorldServer) this.world).spawnParticle(EnumParticleTypes.CLOUD, p.getX() + 0.5, p.getY() + 0.3, p.getZ() + 0.5, 4 + Math.min(12, n * 2), 0.6, 0.1, 0.6, 0.05);
            }
        }

        void output(float share, float flow, int stages, int steam) {
            float r = share >= 6 ? RPM : 0;
            float c = r == 0 ? 0 : (float) (Math.round(share) * SU_PER_MB / RPM);
            boolean info = Math.round(share) != Math.round(this.share) || Math.round(flow) != Math.round(this.flow) || stages != this.stages || Math.abs(steam - this.steam) > 50;
            this.share = share; this.flow = flow; this.stages = stages; this.steam = steam;
            if (r != this.rpm) { this.rpm = r; this.cap = c; this.updateGeneratedRotation(); }
            else if (c != this.cap) { this.cap = c; if (this.hasNetwork()) this.getOrCreateNetwork().updateCapacityFor(this, this.calculateCapacity()); this.sync(); }
            else if (info) this.sync();
        }

        List<String> info() {
            List<String> l = new ArrayList<>();
            l.add(TextFormatting.GOLD + "Steam Turbine" + TextFormatting.GRAY + " (" + this.stages + " stage" + (this.stages == 1 ? "" : "s") + ")");
            l.add(TextFormatting.GRAY + " Steam: " + TextFormatting.WHITE + this.steam + " mB");
            l.add(TextFormatting.GRAY + " Steam flow: " + TextFormatting.WHITE + Math.round(this.flow) + " mB/t");
            float load = this.capacity > 0 ? Math.min(1, this.stress / this.capacity) : 0;
            l.add(TextFormatting.GRAY + " Load: " + TextFormatting.YELLOW + Math.round(load * 100) + " %");
            l.add(TextFormatting.GRAY + " Output: " + TextFormatting.AQUA + String.format("%,.0f", this.flow * SU_PER_MB) + " SU");
            return l;
        }

        @Override public void writePacket(TrackedByteBuf b) throws IOException { super.writePacket(b); b.writeFloat(this.share); b.writeFloat(this.flow); b.writeInt(this.stages); b.writeInt(this.steam); b.writeFloat(this.rpm); b.writeFloat(this.cap); }
        @Override public void readPacket(ByteBuf b) throws IOException { super.readPacket(b); this.share = b.readFloat(); this.flow = b.readFloat(); this.stages = b.readInt(); this.steam = b.readInt(); this.rpm = b.readFloat(); this.cap = b.readFloat(); }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setFloat("Rpm", this.rpm); t.setFloat("Cap", this.cap); t.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound())); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.rpm = t.getFloat("Rpm"); this.cap = t.getFloat("Cap"); this.tank.readFromNBT(t.getCompoundTag("Tank")); }
    }

    /** casing: steam piped into any casing goes to the stack's first stage */
    public static class CasingTE extends TileEntity {
        @Nullable
        static TurbineTE rotor(World w, BlockPos p) {
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                TileEntity te = w.getTileEntity(p.add(dx, dy, dz));
                if (!(te instanceof TurbineTE)) continue;
                EnumFacing.Axis a = ((TurbineTE) te).axis();
                if ((a == EnumFacing.Axis.X ? dx : a == EnumFacing.Axis.Y ? dy : dz) == 0) return ((TurbineTE) te).master();
            }
            return null;
        }
        private final IFluidHandler in = new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() { TurbineTE t = rotor(world, pos); return t == null ? new IFluidTankProperties[0] : t.tank.getTankProperties(); }
            @Override public int fill(FluidStack r, boolean doFill) { TurbineTE t = rotor(world, pos); return t == null ? 0 : t.tank.fill(r, doFill); }
            @Nullable @Override public FluidStack drain(FluidStack r, boolean doDrain) { return null; }
            @Nullable @Override public FluidStack drain(int max, boolean doDrain) { return null; }
        };
        @Override public boolean hasCapability(Capability<?> c, @Nullable EnumFacing f) { return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(c, f); }
        @Nullable @Override public <T> T getCapability(Capability<T> c, @Nullable EnumFacing f) {
            return c == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.in) : super.getCapability(c, f);
        }
    }
}
