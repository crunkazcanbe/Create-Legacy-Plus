package nl.melonstudios.create.equipment;

import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.GuiGhost;
import nl.melonstudios.create.gui.style.CreateGui;

import java.util.ArrayList;
import java.util.List;

/**
 * Create's BlueprintScreen (MIT): 179x109 blueprint sheet, white title, reset + confirm, slot hints ("Ingredient
 * Slot", "Display Slot: Inferred from recipe / Manually assigned"), the blueprint drawn beside it.
 * Art: tools/gen_create_gui.py gen_blueprint.
 */
@SideOnly(Side.CLIENT)
public class GuiBlueprint extends GuiGhost<ContainerBlueprint> {
    public GuiBlueprint(ContainerBlueprint menu) {
        super(menu, CreateGui.tex("blueprint"), 0, 0, ContainerBlueprint.BG_W, ContainerBlueprint.BG_H, 1, 0);
    }

    @Override
    protected void drawTitle(String title) {
        this.fontRenderer.drawString("Crafting Blueprint", this.guiLeft + 15, this.guiTop + 4, 0xFFFFFF);
    }

    @Override
    protected void drawBigItem() {
        CreateGui.bigItem(new ItemStack(EquipmentInit.CRAFTING_BLUEPRINT), this.guiLeft + this.bgW + 12, this.guiTop + this.bgH - 40, 2.5F);
    }

    /** GuiGhost closes when the held item changes; this screen belongs to the entity, so only its distance matters */
    @Override
    public void updateScreen() {
        if (!this.menu.canInteractWith(this.mc.player)) this.mc.player.closeScreen();
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        super.drawScreen(mx, my, pt);
        net.minecraft.inventory.Slot s = this.getSlotUnderMouse();
        if (s == null || s.slotNumber < 36 || s.getHasStack()) return;
        List<String> tip = new ArrayList<>();
        int i = s.slotNumber - 36;
        if (i < 9) tip.add("Ingredient Slot");
        else if (i == 9) {
            tip.add("Display Slot");
            tip.add(TextFormatting.GRAY + (this.menu.inferred ? "Inferred from recipe" : "Manually assigned"));
        } else tip.add("Secondary Display Slot");
        tip.add(TextFormatting.GRAY + "Advanced filter items are viable");
        CreateGui.tooltip(this, tip, mx, my);
    }
}
