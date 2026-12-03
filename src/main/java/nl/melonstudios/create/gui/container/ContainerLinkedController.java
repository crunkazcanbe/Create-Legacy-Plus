package nl.melonstudios.create.gui.container;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import nl.melonstudios.create.item.ItemLinkedController;
import nl.melonstudios.create.util.filter.FilterHelper;

/** Create's LinkedControllerMenu (MIT): 12 frequency ghost slots, 6 columns of 2 (one column per key) */
public class ContainerLinkedController extends ContainerGhost {
    public static final int BG_W = 179, BG_H = 109;

    public ContainerLinkedController(EntityPlayer player, ItemStack holder) { super(player, holder, BG_W, BG_H); }

    @Override
    protected void read(ItemStack holder) { this.ghost = ItemLinkedController.frequencyItems(holder); }

    @Override
    protected void addGhostSlots() {
        int x = 12, slot = 0;
        for (int column = 0; column < 6; column++) {
            for (int row = 0; row < 2; row++) this.ghostSlot(slot++, x, 34 + row * 18);
            x += 24;
            if (column == 3) x += 11;
        }
    }

    @Override
    protected boolean allowRepeats() { return true; }

    @Override
    protected void save(ItemStack holder) {
        if (holder.hasTagCompound()) holder.getTagCompound().removeTag("Buttons");   // old WIP format
        FilterHelper.saveItems(holder, this.ghost);
    }
}
