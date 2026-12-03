package nl.melonstudios.create.equipment;

import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Create's ToolboxScreen (MIT): the 188x171 toolbox sheet 30 px right of Create's inventory panel, each compartment
 * drawn with its total count (a faded ghost when empty), confirm button, the toolbox drawn big beside it.
 * Art: tools/gen_create_gui.py gen_toolbox.
 */
@SideOnly(Side.CLIENT)
public class GuiToolbox extends GuiContainer {
    private static final ResourceLocation TEX = CreateGui.tex("toolbox");
    private static final int BG_W = 188, BG_H = 171;
    private final ContainerToolbox menu;

    public GuiToolbox(ContainerToolbox menu) {
        super(menu);
        this.menu = menu;
        this.xSize = 30 + BG_W;
        this.ySize = BG_H + 108 - 24;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.guiLeft -= 11;     // Create: setWindowOffset(-11, 0)
    }

    private int compartmentAt(int mx, int my) {
        for (int c = 0; c < 8; c++) {
            int x = this.guiLeft + ContainerToolbox.X[c], y = this.guiTop + ContainerToolbox.Y[c];
            if (mx >= x - 1 && my >= y - 1 && mx < x + 17 && my < y + 17) return c;
        }
        return -1;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        int c = this.compartmentAt(mx, my);
        if (c >= 0 && (button == 0 || button == 1)) {
            Slot slot = this.inventorySlots.getSlot(36 + c);
            this.handleMouseClick(slot, slot.slotNumber, button, isShiftKeyDown() ? ClickType.QUICK_MOVE : ClickType.PICKUP);
            return;
        }
        int bx = this.guiLeft + 30 + BG_W - 33, by = this.guiTop + BG_H - 24;
        if (button == 0 && mx >= bx && my >= by && mx < bx + 18 && my < by + 18) { this.mc.player.closeScreen(); return; }
        super.mouseClicked(mx, my, button);
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        super.drawScreen(mx, my, pt);
        int c = this.compartmentAt(mx, my);
        if (c >= 0 && this.mc.player.inventory.getItemStack().isEmpty() && !this.menu.te.filters[c].isEmpty()) {
            List<String> tip = new ArrayList<>(this.getItemToolTip(this.menu.te.filters[c]));
            tip.add(net.minecraft.util.text.TextFormatting.GRAY + "" + this.menu.te.count(c) + " stored");
            CreateGui.tooltip(this, tip, mx, my);
        } else this.renderHoveredToolTip(mx, my);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        int x = this.guiLeft + 30, y = this.guiTop;
        CreateGui.blit(TEX, x, y, 0, 0, BG_W, BG_H);
        this.fontRenderer.drawString(this.menu.te.boxName(), x + 15, y + 4, CreateGui.TITLE);
        int bx = x + BG_W - 33, by = y + BG_H - 24;
        CreateGui.button(mx >= bx && my >= by && mx < bx + 18 && my < by + 18 ? 1 : 0, bx, by);
        CreateGui.icon(CreateGui.I_CONFIRM, bx + 1, by + 1);
        int invY = this.guiTop + BG_H - 24;
        CreateGui.blit(CreateGui.PLAYER_INVENTORY, this.guiLeft, invY, 0, 0, 176, 108);
        this.fontRenderer.drawString("Inventory", this.guiLeft + 8, invY + 6, 0x404040);

        RenderHelper.enableGUIStandardItemLighting();
        for (int c = 0; c < 8; c++) {
            ItemStack f = this.menu.te.filters[c];
            if (f.isEmpty()) continue;
            int sx = this.guiLeft + ContainerToolbox.X[c], sy = this.guiTop + ContainerToolbox.Y[c];
            int count = this.menu.te.count(c);
            this.itemRender.renderItemAndEffectIntoGUI(f, sx, sy);
            if (count == 0) {           // ghost: wash the icon out
                GlStateManager.disableLighting();
                GlStateManager.disableDepth();
                drawRect(sx, sy, sx + 16, sy + 16, 0x998B8B8B);
                GlStateManager.enableDepth();
            } else this.itemRender.renderItemOverlayIntoGUI(this.fontRenderer, f, sx, sy, String.valueOf(count));
        }
        RenderHelper.disableStandardItemLighting();
        CreateGui.bigItem(new ItemStack(EquipmentInit.TOOLBOX_ITEMS[this.menu.te.getColor().getMetadata()]), x + BG_W + 8, y + BG_H - 60, 3.5F);
        GlStateManager.color(1, 1, 1, 1);
    }
}
