package nl.melonstudios.create.util.filter;

import com.melonstudios.melonlib.misc.StackUtil;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.oredict.OreDictionary;

public class ItemFilterExact implements IItemFilter {
    private final ItemStack example;

    public ItemFilterExact(ItemStack example) {
        this.example = example.copy();
        this.example.setCount(1);
    }

    @Override
    public boolean matches(ItemStack stack) {
        if (FilterHelper.isFilter(this.example)) return FilterHelper.test(this.example, stack);   // Filter / Attribute Filter in the slot
        return OreDictionary.itemMatches(this.example, stack, false);
    }

    @Override
    public NBTTagCompound serialize(NBTTagCompound nbt) {
        nbt.setByte("type", (byte)0);
        nbt.setTag("ExampleItem", this.example.writeToNBT(new NBTTagCompound()));
        return nbt;
    }

    @Override
    public void serialize(TrackedByteBuf buf) {
        buf.writeByte(0);
        StackUtil.writeItemStack(this.example, buf, false, true);
    }

    @Override
    public ItemStack getRenderItem() {
        return this.example;
    }

    @Override
    public boolean matches(FluidStack stack) {
        IFluidHandlerItem handler = FluidUtil.getFluidHandler(this.example);
        if (handler == null) return false;
        return handler.drain(stack, false) != null;
    }
}
