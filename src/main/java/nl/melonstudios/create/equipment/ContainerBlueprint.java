package nl.melonstudios.create.equipment;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import nl.melonstudios.create.gui.container.ContainerGhost;
import nl.melonstudios.create.util.filter.FilterHelper;

/**
 * Create's BlueprintMenu (MIT, simibubi/Create): 3x3 ghost grid at (29, 21), the result at (123, 40) - filled in
 * from the recipe the grid makes ("Inferred from recipe") unless set by hand - and a secondary display slot at
 * (135, 57). Background 179x109 above the inventory.
 */
public class ContainerBlueprint extends ContainerGhost {
    public static final int BG_W = 179, BG_H = 109;
    public final EntityBlueprint entity;
    public boolean inferred;

    public ContainerBlueprint(EntityPlayer player, EntityBlueprint entity) {
        super(player, entity.holder().copy(), BG_W, BG_H);
        this.entity = entity;
    }

    @Override
    protected void read(ItemStack holder) {
        this.ghost = FilterHelper.items(holder, 11);
        this.inferred = holder.hasTagCompound() && holder.getTagCompound().getBoolean("InferredIcon");
    }

    @Override
    protected void addGhostSlots() {
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 3; col++) this.ghostSlot(col + row * 3, 29 + col * 18, 21 + row * 18);
        this.ghostSlot(9, 123, 40);
        this.ghostSlot(10, 135, 57);
    }

    @Override
    protected boolean allowRepeats() { return true; }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType type, EntityPlayer player) {
        ItemStack r = super.slotClick(slotId, dragType, type, player);
        if (slotId == 36 + 9) this.inferred = false;
        else if (slotId >= 36 && slotId < 45 || slotId < 36 && type == ClickType.QUICK_MOVE) this.infer();
        return r;
    }

    @Override
    public void clearContents() {
        super.clearContents();
        this.inferred = false;
    }

    /** Create's onCraftMatrixChanged */
    private void infer() {
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override public boolean canInteractWith(EntityPlayer p) { return false; }
        }, 3, 3);
        for (int i = 0; i < 9; i++) grid.setInventorySlotContents(i, this.ghost.getStackInSlot(i).copy());
        ItemStack result = CraftingManager.findMatchingResult(grid, this.player.world);
        if (result.isEmpty()) {
            if (this.inferred && !this.ghost.getStackInSlot(9).isEmpty()) this.ghost.setStackInSlot(9, ItemStack.EMPTY);
            this.inferred = false;
            return;
        }
        this.ghost.setStackInSlot(9, result.copy());
        this.inferred = true;
    }

    @Override
    protected void save(ItemStack holder) {
        FilterHelper.saveItems(holder, this.ghost);
        if (this.inferred) FilterHelper.tag(holder).setBoolean("InferredIcon", true);
        else if (holder.hasTagCompound()) holder.getTagCompound().removeTag("InferredIcon");
        FilterHelper.cleanup(holder);
        if (!this.player.world.isRemote) this.entity.setHolder(holder);
    }

    @Override
    public boolean canInteractWith(EntityPlayer player) {
        return this.entity.isEntityAlive() && player.getDistanceSq(this.entity) < 64;
    }
}
