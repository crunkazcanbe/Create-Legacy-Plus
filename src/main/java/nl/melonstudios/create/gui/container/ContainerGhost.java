package nl.melonstudios.create.gui.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Create's GhostItemMenu + HeldItemGhostItemMenu (MIT, simibubi/Create) for 1.12: the player's inventory (slots 0-35)
 * plus ghost slots (36+) that hold a 1-item copy of whatever you click into them. The item that opened the screen is
 * locked in the hotbar. Option buttons arrive through vanilla's enchant-button packet ({@link #enchantItem}), so the
 * screens need no packets of their own. Panel layout: background (bgW x bgH) above Create's 176x108 inventory panel.
 */
public abstract class ContainerGhost extends Container {
    public static final int INV_W = 176, INV_H = 108;
    /** button id 0 = Create's clear packet */
    public static final int CLEAR = 0;

    public final EntityPlayer player;
    public final ItemStack holder;
    public ItemStackHandler ghost;

    protected ContainerGhost(EntityPlayer player, ItemStack holder, int bgW, int bgH) {
        this.player = player;
        this.holder = holder;
        this.read(holder);
        int x = (Math.max(bgW, INV_W) - INV_W) / 2 + 8, y = bgH + 4 + 18;
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) this.addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, x + col * 18, y + row * 18));
        for (int i = 0; i < 9; i++) this.addSlotToContainer(new Slot(player.inventory, i, x + i * 18, y + 58));
        this.addGhostSlots();
    }

    /** fill {@link #ghost} and the options from the item */
    protected abstract void read(ItemStack holder);
    protected abstract void addGhostSlots();
    /** write {@link #ghost} and the options back into the item */
    protected abstract void save(ItemStack holder);
    protected boolean allowRepeats() { return false; }
    protected boolean isGhostEditable(int slot) { return true; }

    protected void ghostSlot(int index, int x, int y) { this.addSlotToContainer(new SlotItemHandler(this.ghost, index, x, y)); }

    public void clearContents() {
        for (int i = 0; i < this.ghost.getSlots(); i++) if (this.isGhostEditable(i)) this.ghost.setStackInSlot(i, ItemStack.EMPTY);
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (id == CLEAR) this.clearContents();
        return true;
    }

    private boolean isLockedSlot(int slotId) { return slotId == 27 + this.player.inventory.currentItem; }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType type, EntityPlayer player) {
        if (slotId < 36) {
            if (slotId >= 0 && this.isLockedSlot(slotId) && type != ClickType.THROW) return ItemStack.EMPTY;
            if (type == ClickType.SWAP && dragType == player.inventory.currentItem) return ItemStack.EMPTY;
            return super.slotClick(slotId, dragType, type, player);
        }
        int slot = slotId - 36;
        if (type == ClickType.THROW || type == ClickType.QUICK_CRAFT || type == ClickType.PICKUP_ALL) return ItemStack.EMPTY;
        ItemStack held = player.inventory.getItemStack();
        if (type == ClickType.CLONE) {
            if (player.capabilities.isCreativeMode && held.isEmpty()) {
                ItemStack copy = this.ghost.getStackInSlot(slot).copy();
                copy.setCount(copy.getMaxStackSize());
                player.inventory.setItemStack(copy);
            }
            return ItemStack.EMPTY;
        }
        if (!this.isGhostEditable(slot)) return ItemStack.EMPTY;
        if (type == ClickType.QUICK_MOVE) held = ItemStack.EMPTY;                       // shift-click a ghost slot clears it
        if (type == ClickType.SWAP) held = player.inventory.getStackInSlot(dragType);   // number key: copy that hotbar item
        ItemStack insert = held.copy();
        if (!insert.isEmpty()) insert.setCount(1);
        this.ghost.setStackInSlot(slot, insert);
        return ItemStack.EMPTY;
    }

    /** Create: shift-click from the inventory puts a copy in the first free ghost slot */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index >= 36) return ItemStack.EMPTY;
        ItemStack insert = this.inventorySlots.get(index).getStack();
        if (insert.isEmpty()) return ItemStack.EMPTY;
        for (int i = 0; i < this.ghost.getSlots(); i++) {
            if (!this.isGhostEditable(i)) continue;
            ItemStack in = this.ghost.getStackInSlot(i);
            if (!this.allowRepeats() && ItemStack.areItemsEqual(in, insert) && ItemStack.areItemStackTagsEqual(in, insert)) break;
            if (in.isEmpty()) {
                ItemStack copy = insert.copy();
                copy.setCount(1);
                this.ghost.setStackInSlot(i, copy);
                break;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canMergeSlot(ItemStack stack, Slot slot) { return slot.slotNumber < 36; }

    @Override
    public boolean canDragIntoSlot(Slot slot) { return slot.slotNumber < 36; }

    /** server: close when the item leaves the main hand */
    @Override
    public boolean canInteractWith(EntityPlayer player) { return player.getHeldItemMainhand() == this.holder; }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        this.save(this.holder);
        nl.melonstudios.create.util.filter.FilterHelper.cleanup(this.holder);
    }
}
