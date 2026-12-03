package nl.melonstudios.create.schematics;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.SlotItemHandler;

/**
 * Create's SchematicTableMenu / SchematicannonMenu (MIT, simibubi/Create): the block's slots at Create's coordinates
 * plus the player's inventory. Schematicannon option buttons arrive as vanilla enchant-button clicks.
 */
public class ContainerSchematic extends Container {
    public final TileEntity te;
    public final int machineSlots;

    public ContainerSchematic(EntityPlayer player, TileEntity te) {
        this.te = te;
        int invX, invY;
        if (te instanceof TileEntitySchematicannon) {
            IItemHandler h = ((TileEntitySchematicannon) te).inventory;
            addSlotToContainer(new SlotItemHandler(h, 0, 15, 65));
            addSlotToContainer(new SlotItemHandler(h, 1, 171, 65));
            addSlotToContainer(new SlotItemHandler(h, 2, 134, 19));
            addSlotToContainer(new SlotItemHandler(h, 3, 174, 19));
            addSlotToContainer(new SlotItemHandler(h, 4, 15, 19));
            invX = 37; invY = 161;
        } else {
            IItemHandler h = ((TileEntitySchematicTable) te).inventory;
            addSlotToContainer(new SlotItemHandler(h, 0, 21, 59));
            addSlotToContainer(new SlotItemHandler(h, 1, 166, 59));
            invX = 38; invY = 107;
        }
        machineSlots = inventorySlots.size();
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                addSlotToContainer(new Slot(player.inventory, col + row * 9 + 9, invX + col * 18, invY + row * 18));
        for (int col = 0; col < 9; col++) addSlotToContainer(new Slot(player.inventory, col, invX + col * 18, invY + 58));
    }

    /** Create's MenuBase.canWrite for the table: an empty schematic in, nothing waiting in the output */
    public boolean canWrite() {
        return te instanceof TileEntitySchematicTable && getSlot(0).getHasStack() && !getSlot(1).getHasStack();
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return !te.isInvalid() && player.getDistanceSq(te.getPos().getX() + .5, te.getPos().getY() + .5, te.getPos().getZ() + .5) <= 64;
    }

    @Override
    public boolean enchantItem(EntityPlayer player, int id) {
        if (te instanceof TileEntitySchematicannon) ((TileEntitySchematicannon) te).configure(id, player.capabilities.isCreativeMode);
        return true;
    }

    @Override
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = inventorySlots.get(index);
        if (slot == null || !slot.getHasStack()) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack(), copy = stack.copy();
        if (index < machineSlots) {
            if (!mergeItemStack(stack, machineSlots, inventorySlots.size(), true)) return ItemStack.EMPTY;
        } else {
            boolean moved = false;
            for (int i = 0; i < machineSlots && !moved; i++)
                if (getSlot(i).isItemValid(stack)) moved = mergeItemStack(stack, i, i + 1, false);
            if (!moved) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.putStack(ItemStack.EMPTY);
        else slot.onSlotChanged();
        return copy;
    }
}
