package nl.melonstudios.create.gui.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.util.filter.FilterHelper;
import nl.melonstudios.create.util.filter.ItemAttribute;

import java.util.ArrayList;
import java.util.List;

/**
 * Create's AttributeFilterMenu (MIT): slot 0 = reference item, slot 1 = the "selected attributes" name tag (display only).
 * Adding an attribute sends button {@link #ADD} + index * 2 + inverted; both sides build the reference item's
 * attribute list with {@link ItemAttribute#listFor}, so the index means the same thing on each.
 */
public class ContainerAttributeFilter extends ContainerGhost {
    public static final int BG_W = 241, BG_H = 85;
    public static final int MODE_DISJ = 1, MODE_CONJ = 2, MODE_BLACKLIST = 3, ADD = 10;
    /** the enchant-button packet carries a signed byte */
    public static final int MAX_OPTIONS = (127 - ADD) / 2;

    public int whitelistMode;
    public List<ItemAttribute> selected;
    public List<Boolean> inverted;

    public ContainerAttributeFilter(EntityPlayer player, ItemStack holder) { super(player, holder, BG_W, BG_H); }

    @Override
    protected void read(ItemStack holder) {
        this.ghost = new ItemStackHandler(2);
        ItemStack tagItem = new ItemStack(Items.NAME_TAG);
        tagItem.setStackDisplayName(TextFormatting.RESET + "" + TextFormatting.BLUE + "Selected Attributes");
        this.ghost.setStackInSlot(1, tagItem);
        this.selected = new ArrayList<>();
        this.inverted = new ArrayList<>();
        NBTTagCompound tag = holder.hasTagCompound() ? holder.getTagCompound() : new NBTTagCompound();
        this.whitelistMode = tag.getInteger(FilterHelper.MODE);
        NBTTagList l = tag.getTagList(FilterHelper.ATTRIBUTES, 10);
        for (int i = 0; i < l.tagCount(); i++) {
            this.selected.add(ItemAttribute.read(l.getCompoundTagAt(i)));
            this.inverted.add(l.getCompoundTagAt(i).getBoolean("Inverted"));
        }
    }

    @Override
    protected void addGhostSlots() {
        this.ghostSlot(0, 16, 27);
        this.ghostSlot(1, 16, 62);
    }

    @Override
    protected boolean isGhostEditable(int slot) { return slot == 0; }

    /** Create: shift-click from the inventory replaces the reference item */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index < 36 && !this.inventorySlots.get(index).getStack().isEmpty()) {
            ItemStack copy = this.inventorySlots.get(index).getStack().copy();
            copy.setCount(1);
            this.ghost.setStackInSlot(0, copy);
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void clearContents() { this.selected.clear(); this.inverted.clear(); }

    public static List<ItemAttribute> options(ItemStack reference) {
        List<ItemAttribute> l = ItemAttribute.listFor(reference);
        return l.size() > MAX_OPTIONS ? new ArrayList<>(l.subList(0, MAX_OPTIONS)) : l;
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (id == MODE_DISJ) this.whitelistMode = FilterHelper.WHITELIST_DISJ;
        if (id == MODE_CONJ) this.whitelistMode = FilterHelper.WHITELIST_CONJ;
        if (id == MODE_BLACKLIST) this.whitelistMode = FilterHelper.ATTR_BLACKLIST;
        if (id >= ADD) {
            List<ItemAttribute> opts = options(this.ghost.getStackInSlot(0));
            int index = (id - ADD) / 2;
            if (index < opts.size() && !this.selected.contains(opts.get(index))) {
                this.selected.add(opts.get(index));
                this.inverted.add((id - ADD) % 2 == 1);
            }
        }
        return super.enchantItem(player, id);
    }

    @Override
    protected void save(ItemStack holder) {
        NBTTagCompound tag = FilterHelper.tag(holder);
        if (this.selected.isEmpty() && this.whitelistMode == FilterHelper.WHITELIST_DISJ) {
            tag.removeTag(FilterHelper.ATTRIBUTES);
            tag.removeTag(FilterHelper.MODE);
            return;
        }
        NBTTagList l = new NBTTagList();
        for (int i = 0; i < this.selected.size(); i++) {
            NBTTagCompound c = this.selected.get(i).write(new NBTTagCompound());
            c.setBoolean("Inverted", this.inverted.get(i));
            l.appendTag(c);
        }
        tag.setTag(FilterHelper.ATTRIBUTES, l);
        tag.setInteger(FilterHelper.MODE, this.whitelistMode);
    }
}
