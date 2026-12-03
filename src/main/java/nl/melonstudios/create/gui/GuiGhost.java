package nl.melonstudios.create.gui;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.container.ContainerGhost;
import nl.melonstudios.create.gui.style.CreateGui;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Create's AbstractSimiContainerScreen + AbstractFilterScreen (MIT, simibubi/Create) for 1.12: a background sheet
 * above Create's player-inventory panel, trash + confirm buttons at Create's spots, the held item drawn big beside it,
 * and IconButtons whose tooltip shows a description while Shift is held.
 */
@SideOnly(Side.CLIENT)
public abstract class GuiGhost<C extends ContainerGhost> extends GuiContainer {
    protected final C menu;
    private final ResourceLocation tex;
    protected final int u, v, bgW, bgH;
    private final int offX, offY;
    protected final List<IconButton> buttons = new ArrayList<>();

    /** Create's IconButton: 18x18, green = the option that is on */
    protected class IconButton {
        final int rx, ry, icon;
        final String name;
        final List<String> desc;
        final Runnable action;
        boolean active = true, green;

        IconButton(int rx, int ry, int icon, String name, List<String> desc, Runnable action) {
            this.rx = rx; this.ry = ry; this.icon = icon; this.name = name; this.desc = desc; this.action = action;
            GuiGhost.this.buttons.add(this);
        }

        int x() { return guiLeft + this.rx; }
        int y() { return guiTop + this.ry; }
        boolean hovered(int mx, int my) { return mx >= this.x() && my >= this.y() && mx < this.x() + 18 && my < this.y() + 18; }
    }

    protected GuiGhost(C menu, ResourceLocation tex, int u, int v, int bgW, int bgH, int offX, int offY) {
        super(menu);
        this.menu = menu;
        this.tex = tex; this.u = u; this.v = v; this.bgW = bgW; this.bgH = bgH; this.offX = offX; this.offY = offY;
    }

    @Override
    public void initGui() {
        this.xSize = Math.max(this.bgW, ContainerGhost.INV_W);
        this.ySize = this.bgH + 4 + ContainerGhost.INV_H;
        super.initGui();
        this.guiLeft += this.offX;
        this.guiTop += this.offY;
        this.buttons.clear();
        new IconButton(this.bgW - 62, this.bgH - 24, CreateGui.I_TRASH, "Reset", Collections.<String>emptyList(), () -> {
            this.send(ContainerGhost.CLEAR);
            this.contentsCleared();
        });
        new IconButton(this.bgW - 33, this.bgH - 24, CreateGui.I_CONFIRM, "Confirm", Collections.<String>emptyList(), () -> this.mc.player.closeScreen());
        this.addButtons();
        this.updateIndicators();
    }

    protected void addButtons() { }
    protected void contentsCleared() { }
    /** Create's handleIndicators */
    protected void updateIndicators() { }
    protected int titleColor() { return CreateGui.TITLE; }
    protected abstract void drawTitle(String title);
    protected abstract void drawBigItem();

    /** an option button: change it here and on the server (vanilla enchant-button packet) */
    protected void send(int id) {
        this.menu.enchantItem(this.mc.player, id);
        this.mc.playerController.sendEnchantPacket(this.menu.windowId, id);
        this.updateIndicators();
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (!ItemStack.areItemStacksEqual(this.mc.player.getHeldItemMainhand(), this.menu.holder)) this.mc.player.closeScreen();
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        super.drawScreen(mx, my, pt);
        this.renderHoveredToolTip(mx, my);
        for (IconButton b : this.buttons) {
            if (!b.hovered(mx, my)) continue;
            List<String> l = new ArrayList<>();
            l.add(b.name);
            if (!b.desc.isEmpty()) {
                if (isShiftKeyDown()) for (String d : b.desc) l.add(TextFormatting.GRAY + d);
                else l.add(TextFormatting.DARK_GRAY + "Hold [" + TextFormatting.GRAY + "Shift" + TextFormatting.DARK_GRAY + "]");
            }
            CreateGui.tooltip(this, l, mx, my);
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        int invX = this.guiLeft + (this.xSize - ContainerGhost.INV_W) / 2, invY = this.guiTop + this.bgH + 4;
        CreateGui.blit(CreateGui.PLAYER_INVENTORY, invX, invY, 0, 0, ContainerGhost.INV_W, ContainerGhost.INV_H);
        this.fontRenderer.drawString("Inventory", invX + 8, invY + 6, 0x404040);
        CreateGui.blit(this.tex, this.guiLeft, this.guiTop, this.u, this.v, this.bgW, this.bgH);
        this.drawTitle(this.menu.holder.getDisplayName());
        this.drawExtra(mx, my);
        for (IconButton b : this.buttons) {
            int state = !b.active ? 3 : b.green ? 4 : b.hovered(mx, my) ? (Mouse.isButtonDown(0) ? 2 : 1) : 0;
            CreateGui.button(state, b.x(), b.y());
            CreateGui.icon(b.icon, b.x() + 1, b.y() + 1);
        }
        this.drawBigItem();
    }

    protected void drawExtra(int mx, int my) { }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (button == 0) for (IconButton b : this.buttons) {
            if (!b.active || !b.hovered(mx, my)) continue;
            this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F));
            b.action.run();
            return;
        }
        super.mouseClicked(mx, my, button);
    }
}
