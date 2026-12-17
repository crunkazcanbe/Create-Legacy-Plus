package nl.melonstudios.create.tileentity.fluid;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ITickable;
import net.minecraftforge.fluids.FluidStack;

import javax.annotation.Nullable;

/**
 * Glass Fluid Pipe contents (Create's TransparentStraightPipeRenderer idea, MIT): our pipes hold no fluid, so the pump
 * reports what it moves through and the glass shows it for a moment; it empties again when the flow stops.
 */
public class TileEntityGlassFluidPipe extends TileEntitySimpleSynced implements ITickable {
    @Nullable
    public FluidStack fluid;
    private int ttl;
    /** set by a fluid engine add-on: the fluid really stored in this pipe (amount = mB), kept until it changes */
    public boolean stored;

    /** add-on: show the real contents (null = empty); syncs when the fluid or its level visibly changes */
    public void setStored(@Nullable FluidStack fs) {
        this.stored = true;
        FluidStack old = this.fluid;
        boolean same = old == null ? fs == null : fs != null && old.isFluidEqual(fs) && Math.abs(old.amount - fs.amount) < 8;
        if (same) return;
        this.fluid = fs == null ? null : fs.copy();
        this.syncToClient();
    }

    public void show(FluidStack passed) {
        this.ttl = 12;
        if (this.fluid == null || !this.fluid.isFluidEqual(passed)) {
            this.fluid = new FluidStack(passed, 1000);
            this.syncToClient();
        }
    }

    @Override
    public void update() {
        if (this.world.isRemote || this.fluid == null || this.stored) return;
        if (--this.ttl <= 0) {
            this.fluid = null;
            this.syncToClient();
        }
    }

    @Override
    protected void writeData(NBTTagCompound tag) {
        if (this.fluid != null) tag.setTag("Fluid", this.fluid.writeToNBT(new NBTTagCompound()));
    }

    @Override
    protected void readData(NBTTagCompound tag) {
        this.fluid = tag.hasKey("Fluid") ? FluidStack.loadFluidStackFromNBT(tag.getCompoundTag("Fluid")) : null;
    }
}
