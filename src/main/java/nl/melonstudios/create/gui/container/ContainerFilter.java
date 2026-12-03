package nl.melonstudios.create.gui.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import nl.melonstudios.create.util.filter.FilterHelper;

/** Create's FilterMenu (MIT): 18 ghost slots + allow/deny and respect/ignore data */
public class ContainerFilter extends ContainerGhost {
    public static final int BG_W = 214, BG_H = 99;
    public static final int WHITELIST = 1, BLACKLIST = 2, RESPECT_NBT = 3, IGNORE_NBT = 4;
    public boolean respectNBT, blacklist;

    public ContainerFilter(EntityPlayer player, ItemStack holder) { super(player, holder, BG_W, BG_H); }

    @Override
    protected void read(ItemStack holder) {
        this.ghost = FilterHelper.items(holder, 18);
        NBTTagCompound tag = holder.hasTagCompound() ? holder.getTagCompound() : new NBTTagCompound();
        this.respectNBT = tag.getBoolean(FilterHelper.RESPECT_NBT);
        this.blacklist = tag.getBoolean(FilterHelper.BLACKLIST);
    }

    @Override
    protected void addGhostSlots() {
        for (int row = 0; row < 2; row++)
            for (int col = 0; col < 9; col++) this.ghostSlot(col + row * 9, 23 + col * 18, 25 + row * 18);
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (id == WHITELIST) this.blacklist = false;
        if (id == BLACKLIST) this.blacklist = true;
        if (id == RESPECT_NBT) this.respectNBT = true;
        if (id == IGNORE_NBT) this.respectNBT = false;
        return super.enchantItem(player, id);
    }

    @Override
    protected void save(ItemStack holder) {
        FilterHelper.saveItems(holder, this.ghost);
        boolean any = holder.hasTagCompound() && holder.getTagCompound().hasKey(FilterHelper.ITEMS);
        NBTTagCompound tag = FilterHelper.tag(holder);
        if (any || this.respectNBT || this.blacklist) {
            tag.setBoolean(FilterHelper.RESPECT_NBT, this.respectNBT);
            tag.setBoolean(FilterHelper.BLACKLIST, this.blacklist);
        } else {
            tag.removeTag(FilterHelper.RESPECT_NBT);
            tag.removeTag(FilterHelper.BLACKLIST);
        }
    }
}
