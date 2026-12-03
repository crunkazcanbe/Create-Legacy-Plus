package nl.melonstudios.create.tileentity.fluid;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

import javax.annotation.Nullable;

/** Smart Fluid Pipe filter slot (Create's SmartFluidPipeBlockEntity, MIT): the fluid inside the filter item is the only one let through */
public class TileEntitySmartFluidPipe extends TileEntitySimpleSynced {
    public ItemStack filter = ItemStack.EMPTY;

    @Nullable
    public FluidStack getFilterFluid() {
        return this.filter.isEmpty() ? null : FluidUtil.getFluidContained(this.filter);
    }

    @Override
    protected void writeData(NBTTagCompound tag) {
        if (!this.filter.isEmpty()) tag.setTag("Filter", this.filter.writeToNBT(new NBTTagCompound()));
    }

    @Override
    protected void readData(NBTTagCompound tag) {
        this.filter = tag.hasKey("Filter") ? new ItemStack(tag.getCompoundTag("Filter")) : ItemStack.EMPTY;
    }
}
