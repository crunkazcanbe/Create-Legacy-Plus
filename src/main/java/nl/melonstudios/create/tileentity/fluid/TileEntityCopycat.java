package nl.melonstudios.create.tileentity.fluid;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import javax.annotation.Nullable;

/** Copycat panel / step contents (Create's CopycatBlockEntity, MIT): the copied block state and the item it came from */
public class TileEntityCopycat extends TileEntitySimpleSynced {
    @Nullable
    public IBlockState material;
    public ItemStack consumed = ItemStack.EMPTY;

    @Override
    protected void writeData(NBTTagCompound tag) {
        if (this.material == null) return;
        tag.setInteger("Material", Block.getStateId(this.material));
        if (!this.consumed.isEmpty()) tag.setTag("Item", this.consumed.writeToNBT(new NBTTagCompound()));
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void readData(NBTTagCompound tag) {
        this.material = tag.hasKey("Material") ? Block.getStateById(tag.getInteger("Material")) : null;
        if (this.material != null && this.material.getBlock() == net.minecraft.init.Blocks.AIR) this.material = null;
        this.consumed = tag.hasKey("Item") ? new ItemStack(tag.getCompoundTag("Item")) : ItemStack.EMPTY;
    }
}
