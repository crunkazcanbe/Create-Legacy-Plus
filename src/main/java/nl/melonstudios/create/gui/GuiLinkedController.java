package nl.melonstudios.create.gui;

import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.inventory.Slot;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.container.ContainerLinkedController;
import nl.melonstudios.create.gui.style.CreateGui;

import java.util.List;

/** Create's LinkedControllerScreen (MIT): 6 keys x 2 frequency slots, controller drawn big at the bottom right */
@SideOnly(Side.CLIENT)
public class GuiLinkedController extends GuiGhost<ContainerLinkedController> {
    public GuiLinkedController(ContainerLinkedController menu) {
        super(menu, CreateGui.LINKED_CONTROLLER, 0, 0, ContainerLinkedController.BG_W, ContainerLinkedController.BG_H, 1, 0);
    }

    private KeyBinding[] controls() {
        GameSettings g = this.mc.gameSettings;
        return new KeyBinding[]{g.keyBindForward, g.keyBindLeft, g.keyBindBack, g.keyBindRight, g.keyBindJump, g.keyBindSneak};
    }

    @Override
    protected void drawTitle(String title) {
        this.fontRenderer.drawString(title, this.guiLeft + 15, this.guiTop + 4, CreateGui.TITLE);
    }

    /** the key each column answers to, on the key caps of the sheet (Create draws fixed key glyphs there) */
    @Override
    protected void drawExtra(int mx, int my) {
        KeyBinding[] c = this.controls();
        for (int i = 0; i < 6; i++) {
            Slot s = this.menu.inventorySlots.get(36 + i * 2);
            String k = GameSettings.getKeyDisplayString(c[i].getKeyCode());
            if (this.fontRenderer.getStringWidth(k) > 18) k = this.fontRenderer.trimStringToWidth(k, 16);
            this.fontRenderer.drawString(k, this.guiLeft + s.xPos + 8 - this.fontRenderer.getStringWidth(k) / 2, this.guiTop + s.yPos - 11, 0x303030);
        }
    }

    @Override
    protected void drawBigItem() {
        CreateGui.bigItem(this.menu.holder, this.guiLeft + this.bgW - 4, this.guiTop + this.bgH - 56, 5F);
    }

    /** Create's addToTooltip: which key and which of its two frequency items */
    @Override
    public List<String> getItemToolTip(net.minecraft.item.ItemStack stack) {
        List<String> l = super.getItemToolTip(stack);
        Slot s = this.getSlotUnderMouse();
        if (s != null && s.slotNumber >= 36) {
            int i = s.slotNumber - 36;
            l.add(TextFormatting.GOLD + "Frequency #" + (i % 2 + 1) + " of the " + GameSettings.getKeyDisplayString(this.controls()[i / 2].getKeyCode()) + " button");
        }
        return l;
    }

    @Override
    protected void renderHoveredToolTip(int mx, int my) {
        Slot s = this.getSlotUnderMouse();
        if (this.mc.player.inventory.getItemStack().isEmpty() && s != null && s.slotNumber >= 36 && !s.getHasStack()) {
            int i = s.slotNumber - 36;
            CreateGui.tooltip(this, java.util.Collections.singletonList(TextFormatting.GOLD + "Frequency #" + (i % 2 + 1) + " of the "
                    + GameSettings.getKeyDisplayString(this.controls()[i / 2].getKeyCode()) + " button"), mx, my);
            return;
        }
        super.renderHoveredToolTip(mx, my);
    }
}
