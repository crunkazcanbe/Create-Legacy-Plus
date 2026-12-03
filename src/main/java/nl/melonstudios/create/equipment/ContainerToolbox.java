package nl.melonstudios.create.equipment;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Create's ToolboxMenu (MIT, simibubi/Create): one slot per compartment at Create's spots (x 79, y 37 + offsets),
 * showing the compartment's total. Clicking takes / puts whole compartments' worth of one item, shift-click moves
 * items in or out, clicking an empty compartment with an empty hand forgets its item. Player slots at (8, 165).
 */
public class ContainerToolbox extends Container {
    public static final int[] X = {79, 112, 145, 151, 145, 112, 79, 73}, Y = {37, 31, 37, 70, 103, 109, 103, 70};
    public final TileEntityToolbox te;
    public final EntityPlayer player;

    public ContainerToolbox(EntityPlayer player, TileEntityToolbox te) {
        this.te = te;
        this.player = player;
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++) this.addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, 8 + col * 18, 165 + row * 18));
        for (int i = 0; i < 9; i++) this.addSlotToContainer(new Slot(player.inventory, i, 8 + i * 18, 223));
        for (int c = 0; c < 8; c++)
            this.addSlotToContainer(new SlotItemHandler(te.inventory, c * TileEntityToolbox.STACKS_PER_COMPARTMENT, X[c], Y[c]) {
                /** GuiToolbox draws and clicks the compartments itself (totals, ghosts) */
                @Override
                @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
                public boolean isEnabled() { return false; }
            });
        if (!player.world.isRemote) te.startOpen(player);
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType type, EntityPlayer player) {
        if (slotId < 36) return super.slotClick(slotId, dragType, type, player);
        int c = slotId - 36;
        ItemStack carried = player.inventory.getItemStack();
        if (type == ClickType.PICKUP) {
            if (carried.isEmpty()) {
                int total = this.te.count(c);
                if (total == 0) { this.te.clearFilter(c); return ItemStack.EMPTY; }
                int max = this.te.filters[c].getMaxStackSize();
                int amount = dragType == 1 ? (Math.min(total, max) + 1) / 2 : Math.min(total, max);
                player.inventory.setItemStack(this.te.take(amount, c, false));
            } else {
                ItemStack put = carried.copy();
                if (dragType == 1) put.setCount(1);
                ItemStack rest = this.te.distribute(put, c, false);
                carried.shrink(put.getCount() - rest.getCount());
                player.inventory.setItemStack(carried.isEmpty() ? ItemStack.EMPTY : carried);
            }
            this.detectAndSendChanges();
            return ItemStack.EMPTY;
        }
        if (type == ClickType.QUICK_MOVE) {
            ItemStack all = this.te.take(this.te.count(c), c, true);
            if (all.isEmpty()) return ItemStack.EMPTY;
            ItemStack copy = all.copy();
            this.mergeItemStack(copy, 0, 36, true);
            int moved = all.getCount() - copy.getCount();
            if (moved > 0) this.te.take(moved, c, false);
            this.detectAndSendChanges();
        }
        return ItemStack.EMPTY;
    }

    /** shift-click from the inventory: into the compartment holding that item, else the first free one */
    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (index >= 36) return ItemStack.EMPTY;
        Slot slot = this.inventorySlots.get(index);
        ItemStack stack = slot.getStack();
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack rest = stack.copy();
        for (int pass = 0; pass < 2 && !rest.isEmpty(); pass++)
            for (int c = 0; c < 8 && !rest.isEmpty(); c++) {
                boolean match = !this.te.filters[c].isEmpty() && TileEntityToolbox.canShare(this.te.filters[c], rest);
                if (pass == 0 ? match : this.te.filters[c].isEmpty()) rest = this.te.distribute(rest, c, false);
            }
        slot.putStack(rest);
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !this.te.isInvalid() && player.getDistanceSq(this.te.getPos().getX() + .5, this.te.getPos().getY() + .5, this.te.getPos().getZ() + .5) < 64;
    }

    @Override
    public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (!player.world.isRemote) this.te.stopOpen(player);
    }
}
