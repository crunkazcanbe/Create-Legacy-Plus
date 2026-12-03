package nl.melonstudios.create.tileentity;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.block.BlockPortableStorageInterface;

import javax.annotation.Nullable;

/** The station half of a cargo transfer; the train calls transfer() while it stands next to us. */
public class TileEntityPortableStorageInterface extends TileEntity {
    public boolean unload = true;

    public EnumFacing facing() { return this.world.getBlockState(this.pos).getValue(BlockPortableStorageInterface.FACING); }

    @Nullable
    private IItemHandler chest() {
        EnumFacing f = this.facing();
        TileEntity te = this.world.getTileEntity(this.pos.offset(f.getOpposite()));
        return te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f)
                ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f) : null;
    }

    /** move up to 16 items between the train and the chest; true if anything moved */
    public boolean transfer(IItemHandler train) {
        IItemHandler chest = this.chest();
        if (chest == null) return false;
        IItemHandler from = this.unload ? train : chest, to = this.unload ? chest : train;
        for (int i = 0; i < from.getSlots(); i++) {
            ItemStack s = from.extractItem(i, 16, true);
            if (s.isEmpty()) continue;
            ItemStack left = ItemHandlerHelper.insertItemStacked(to, s, true);
            int moved = s.getCount() - left.getCount();
            if (moved <= 0) continue;
            ItemHandlerHelper.insertItemStacked(to, from.extractItem(i, moved, false), false);
            return true;
        }
        return false;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setBoolean("Unload", this.unload); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.unload = !nbt.hasKey("Unload") || nbt.getBoolean("Unload"); }
}
