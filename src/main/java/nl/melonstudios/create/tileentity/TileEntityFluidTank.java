package nl.melonstudios.create.tileentity;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** One block of a fluid tank column. The capability works on the whole column: fill bottom-up, drain top-down. */
public class TileEntityFluidTank extends TileEntity {
    public static final int CAPACITY = 8000;
    public final FluidTank tank = new FluidTank(CAPACITY) {
        @Override
        protected void onContentsChanged() { TileEntityFluidTank.this.changed(); }
    };
    private final IFluidHandler column = new ColumnHandler();

    private void changed() {
        this.markDirty();
        if (this.world != null && !this.world.isRemote) {
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }
    }

    public int comparator() {
        int amt = 0, cap = 0;
        for (TileEntityFluidTank t : this.columnTanks()) { amt += t.tank.getFluidAmount(); cap += CAPACITY; }
        return amt == 0 ? 0 : 1 + (int) (14F * amt / cap);
    }

    /** the tanks of this column, bottom first */
    public List<TileEntityFluidTank> columnTanks() {
        List<TileEntityFluidTank> l = new ArrayList<>();
        BlockPos p = this.pos;
        while (this.world.getTileEntity(p.down()) instanceof TileEntityFluidTank) p = p.down();
        TileEntity te;
        while ((te = this.world.getTileEntity(p)) instanceof TileEntityFluidTank && l.size() < 64) { l.add((TileEntityFluidTank) te); p = p.up(); }
        return l;
    }

    private class ColumnHandler implements IFluidHandler {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            List<TileEntityFluidTank> l = columnTanks();
            FluidStack contents = null; int amt = 0;
            for (TileEntityFluidTank t : l) if (t.tank.getFluid() != null) { if (contents == null) contents = t.tank.getFluid().copy(); amt += t.tank.getFluidAmount(); }
            if (contents != null) contents.amount = amt;
            return new IFluidTankProperties[]{new FluidTankProperties(contents, CAPACITY * l.size())};
        }

        @Override
        public int fill(FluidStack res, boolean doFill) {
            if (res == null || res.amount <= 0) return 0;
            List<TileEntityFluidTank> l = columnTanks();
            for (TileEntityFluidTank t : l)                                  // one fluid per column
                if (t.tank.getFluid() != null && !t.tank.getFluid().isFluidEqual(res)) return 0;
            int left = res.amount;
            for (TileEntityFluidTank t : l) {
                if (left <= 0) break;
                FluidStack part = res.copy(); part.amount = left;
                left -= t.tank.fill(part, doFill);
            }
            return res.amount - left;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack res, boolean doDrain) {
            if (res == null) return null;
            List<TileEntityFluidTank> l = columnTanks();
            for (TileEntityFluidTank t : l) if (t.tank.getFluid() != null && !t.tank.getFluid().isFluidEqual(res)) return null;
            return this.drain(res.amount, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int max, boolean doDrain) {
            List<TileEntityFluidTank> l = columnTanks();
            FluidStack out = null;
            for (int i = l.size() - 1; i >= 0 && max > 0; i--) {
                FluidStack d = l.get(i).tank.drain(max, doDrain);
                if (d == null) continue;
                if (out == null) out = d; else out.amount += d.amount;
                max -= d.amount;
            }
            return out;
        }
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing facing) {
        return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, facing);
    }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing facing) {
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return (T) this.column;
        return super.getCapability(cap, facing);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt); this.tank.readFromNBT(nbt.getCompoundTag("Tank"));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound()));
        return nbt;
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos); }
}
