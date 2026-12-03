package nl.melonstudios.create.schematics.client;

import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.Container;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Create's AbstractSimiContainerScreen with IconButton / Indicator widgets (MIT, simibubi/Create), for the Schematic
 * Table and Schematicannon. Sheets are our own art at Create's AllGuiTextures sizes (tools/gen_create_gui.py).
 */
@SideOnly(Side.CLIENT)
public abstract class GuiSchematicBase extends GuiContainer {
    public static final ResourceLocation SHEET = CreateGui.tex("schematics"), SHEET_2 = CreateGui.tex("schematics_2");
    /** schematic_icons.png (own art): Create's I_TOOL_* and schematicannon option icons */
    public static final int I_DEPLOY = 0, I_MOVE = 1, I_MOVE_Y = 2, I_ROTATE = 3, I_MIRROR = 4, I_PRINT = 5,
            I_DONT_REPLACE = 6, I_REPLACE_SOLID = 7, I_REPLACE_ANY = 8, I_REPLACE_EMPTY = 9, I_SKIP_MISSING = 10,
            I_SKIP_BLOCK_ENTITIES = 11, I_STOP = 12, I_PLACEMENT_SETTINGS = 13, I_OPEN_FOLDER = 14, I_REFRESH = 15, I_CREATIVE = 16;

    protected final List<IconButton> buttons = new ArrayList<>();
    protected final int bgW, bgH, offX, offY;

    /** Create's IconButton (18x18); sheetIcon = from schematic_icons.png, else from the kit's icons.png */
    protected class IconButton {
        final int rx, ry, icon;
        final boolean sheetIcon;
        String name;
        List<String> desc = Collections.emptyList();
        Runnable action = () -> { };
        boolean active = true, green, visible = true;
        /** Create's Indicator above the button: -1 none, else widgets.png bar 0 off .. 4 red */
        int indicator = -1;

        IconButton(int rx, int ry, int icon, boolean sheetIcon, String name) {
            this.rx = rx; this.ry = ry; this.icon = icon; this.sheetIcon = sheetIcon; this.name = name;
            buttons.add(this);
        }

        IconButton on(Runnable r) { this.action = r; return this; }
        IconButton desc(List<String> d) { this.desc = d; return this; }
        int x() { return guiLeft + rx; }
        int y() { return guiTop + ry; }
        boolean hovered(int mx, int my) { return visible && mx >= x() && my >= y() && mx < x() + 18 && my < y() + 18; }
    }

    protected GuiSchematicBase(Container c, int bgW, int bgH, int offX, int offY) {
        super(c);
        this.bgW = bgW; this.bgH = bgH; this.offX = offX; this.offY = offY;
    }

    protected abstract int invPanelX();
    protected abstract int invPanelY();

    @Override
    public void initGui() {
        this.xSize = bgW;
        this.ySize = invPanelY() + 108;
        super.initGui();
        this.guiLeft += offX;
        this.guiTop += offY;
        buttons.clear();
        addWidgets();
    }

    protected abstract void addWidgets();

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        super.drawScreen(mx, my, pt);
        renderHoveredToolTip(mx, my);
        for (IconButton b : buttons) {
            if (!b.hovered(mx, my) || b.name == null) continue;
            List<String> l = new ArrayList<>();
            l.add(b.name);
            if (!b.desc.isEmpty()) {
                if (isShiftKeyDown()) l.addAll(b.desc);
                else l.add(TextFormatting.DARK_GRAY + "Hold [" + TextFormatting.GRAY + "Shift" + TextFormatting.DARK_GRAY + "]");
            }
            CreateGui.tooltip(this, l, mx, my);
        }
        drawForeground(mx, my);
    }

    protected void drawForeground(int mx, int my) { }

    @Override
    protected void drawGuiContainerBackgroundLayer(float pt, int mx, int my) {
        int ix = guiLeft + invPanelX(), iy = guiTop + invPanelY();
        CreateGui.blit(CreateGui.PLAYER_INVENTORY, ix, iy, 0, 0, 176, 108);
        fontRenderer.drawString(I18n.format("container.inventory"), ix + 8, iy + 6, 0x404040);
        drawBackground(mx, my, pt);
        for (IconButton b : buttons) {
            if (!b.visible) continue;
            if (b.indicator >= 0) CreateGui.blit(CreateGui.WIDGETS, b.x(), b.y() - 6, b.indicator * 18, 18, 18, 6);
            int state = !b.active ? 3 : b.green ? 4 : b.hovered(mx, my) ? (Mouse.isButtonDown(0) ? 2 : 1) : 0;
            CreateGui.button(state, b.x(), b.y());
            if (b.sheetIcon) CreateGui.icon(SchematicHandler.ICONS, b.icon, b.x() + 1, b.y() + 1, 1F);
            else CreateGui.icon(b.icon, b.x() + 1, b.y() + 1);
        }
        GlStateManager.color(1, 1, 1, 1);
    }

    protected abstract void drawBackground(int mx, int my, float pt);

    /** draw part of a sheet: width cut to progress (Create's progress bars) */
    protected static void bar(ResourceLocation sheet, int x, int y, int u, int v, int w, int h, float progress) {
        int pw = (int) (w * Math.max(0, Math.min(1, progress)));
        if (pw > 0) CreateGui.blit(sheet, x, y, u, v, pw, h);
    }

    protected boolean in(int mx, int my, int rx, int ry, int w, int h) {
        return mx >= guiLeft + rx && my >= guiTop + ry && mx < guiLeft + rx + w && my < guiTop + ry + h;
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (button == 0) for (IconButton b : buttons) {
            if (!b.active || !b.hovered(mx, my)) continue;
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F));
            b.action.run();
            return;
        }
        super.mouseClicked(mx, my, button);
    }

    protected static void drawCenteredShadow(net.minecraft.client.gui.FontRenderer f, String s, int cx, int y, int color) {
        f.drawStringWithShadow(s, cx - f.getStringWidth(s) / 2F, y, color);
    }
}
