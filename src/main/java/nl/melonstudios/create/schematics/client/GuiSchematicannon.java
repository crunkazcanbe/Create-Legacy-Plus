package nl.melonstudios.create.schematics.client;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.schematics.ContainerSchematic;
import nl.melonstudios.create.schematics.TileEntitySchematicannon;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Create's SchematicannonScreen (MIT, simibubi/Create): play / pause / stop with indicators, printer settings
 * (replace mode, skip missing, protect block entities, + creative for creative-mode players), progress, fuel and
 * checklist-printer bars, status line with the missing block.
 */
@SideOnly(Side.CLIENT)
public class GuiSchematicannon extends GuiSchematicBase {
    /** schematics_2.png (own art at Create's sizes) */
    public static final int W = 213, TOP_H = 42, BOTTOM_H = 99;
    private final ContainerSchematic menu;
    private final TileEntitySchematicannon be;
    private IconButton play, pause, stop, settings;
    private final List<IconButton> settingButtons = new ArrayList<>();
    private boolean showSettings;

    public GuiSchematicannon(ContainerSchematic menu) {
        super(menu, W, TOP_H + BOTTOM_H, -11, 0);
        this.menu = menu;
        this.be = (TileEntitySchematicannon) menu.te;
    }

    @Override protected int invPanelX() { return 29; }
    @Override protected int invPanelY() { return TOP_H + BOTTOM_H + 2; }

    private void send(int option) {
        menu.enchantItem(mc.player, option);
        mc.playerController.sendEnchantPacket(menu.windowId, option);
    }

    @Override
    protected void addWidgets() {
        play = new IconButton(75, 85, CreateGui.I_PLAY, false, null).on(() -> send(6));
        pause = new IconButton(93, 85, CreateGui.I_PAUSE, false, null).on(() -> send(7));
        stop = new IconButton(111, 85, I_STOP, true, null).on(() -> send(8));
        new IconButton(180, 111, CreateGui.I_CONFIRM, false, null).on(() -> mc.player.closeScreen());
        settings = new IconButton(8, 111, I_PLACEMENT_SETTINGS, true, I18n.format("create.gui.schematicannon.showOptions")).on(() -> {
            showSettings = !showSettings;
            for (IconButton b : settingButtons) b.visible = showSettings && (b.icon != I_CREATIVE || mc.player.isCreative() || be.creative);
        });
        settingButtons.clear();
        optionTitles.clear();
        String[] keys = {"dontReplaceSolid", "replaceWithSolid", "replaceWithAny", "replaceWithEmpty"};
        int[] icons = {I_DONT_REPLACE, I_REPLACE_SOLID, I_REPLACE_ANY, I_REPLACE_EMPTY};
        for (int i = 0; i < 4; i++) {
            final int mode = i;
            settingButtons.add(option(33 + i * 18, icons[i], keys[i]).on(() -> { if (be.replaceMode != mode) send(mode); }));
        }
        settingButtons.add(option(111, I_SKIP_MISSING, "skipMissing").on(() -> send(4)));
        settingButtons.add(option(135, I_SKIP_BLOCK_ENTITIES, "skipBlockEntities").on(() -> send(5)));
        settingButtons.add(option(159, I_CREATIVE, "creative").on(() -> send(9)));
        for (IconButton b : settingButtons) b.visible = false;
        updateScreen();
    }

    /** tooltips of option buttons are drawn here (Create's handleTooltips/fillToolTip), not by the base */
    private final java.util.Map<IconButton, String> optionTitles = new java.util.HashMap<>();

    private IconButton option(int x, int icon, String key) {
        IconButton b = new IconButton(x, 111, icon, true, null);
        b.desc(wrap(I18n.format("create.gui.schematicannon.option." + key + ".description")));
        optionTitles.put(b, I18n.format("create.gui.schematicannon.option." + key));
        return b;
    }

    private List<String> wrap(String s) {
        List<String> l = new ArrayList<>();
        for (String line : fontRenderer.listFormattedStringToWidth(s, 180)) l.add(TextFormatting.GRAY + line);
        return l;
    }

    @Override
    public void updateScreen() {
        super.updateScreen();
        if (play == null) return;
        settings.green = showSettings;
        for (int i = 0; i < 4; i++) settingButtons.get(i).green = be.replaceMode == i;
        settingButtons.get(4).green = be.skipMissing;
        settingButtons.get(5).green = !be.replaceBlockEntities;
        settingButtons.get(6).green = be.creative;
        play.indicator = pause.indicator = stop.indicator = 0;
        switch (be.state) {
            case PAUSED: pause.indicator = 3; play.active = true; pause.active = false; stop.active = true; break;
            case RUNNING: play.indicator = 2; play.active = false; pause.active = true; stop.active = true; break;
            default: stop.indicator = 4; play.active = true; pause.active = false; stop.active = false; break;
        }
    }

    @Override
    protected void drawBackground(int mx, int my, float pt) {
        int x = guiLeft, y = guiTop;
        CreateGui.blit(SHEET_2, x, y, 0, 0, W, TOP_H);
        CreateGui.blit(SHEET_2, x, y + TOP_H, 0, 42, W, BOTTOM_H);
        CreateGui.blit(SHEET_2, x, y - 2, 0, 180, 205, 15);

        bar(SHEET_2, x + 44, y + 64, 0, 144, 114, 16, be.schematicProgress);
        if (be.isCreative()) CreateGui.blit(SHEET_2, x + 36, y + 19, 48, 162, 47, 16);
        else bar(SHEET_2, x + 36, y + 19, 0, 162, 47, 16, be.remainingFuel / (float) TileEntitySchematicannon.SHOTS_PER_GUNPOWDER);
        bar(SHEET_2, x + 154, y + 20, 116, 144, 16, 14, be.bookPrintingProgress);
        if (!menu.getSlot(0).getStack().isEmpty()) CreateGui.blit(SHEET_2, x + 10, y + 60, 134, 144, 26, 26);

        CreateGui.bigItem(new ItemStack(BlockInit.SCHEMATICANNON), x + W, y + TOP_H + BOTTOM_H - 48, 5F);
        String title = I18n.format("create.gui.schematicannon.title");
        fontRenderer.drawString(title, x + (W - 8 - fontRenderer.getStringWidth(title)) / 2, y + 2, 0x505050);

        String msg = I18n.format("create.schematicannon.status." + be.statusMsg);
        int sw = fontRenderer.getStringWidth(msg);
        if (!be.missingItem.isEmpty()) {
            sw += 16;
            GlStateManager.pushMatrix();
            RenderHelper.enableGUIStandardItemLighting();
            itemRender.renderItemAndEffectIntoGUI(be.missingItem, x + 128, y + 49);
            RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
        }
        fontRenderer.drawStringWithShadow(msg, x + 103 - sw / 2, y + 53, 0xDDEEFF);
    }

    @Override
    protected void drawForeground(int mx, int my) {
        if (in(mx, my, 36, 19, 47, 16)) CreateGui.tooltip(this, fuelTooltip(), mx, my);
        if (getSlotUnderMouse() != null && !getSlotUnderMouse().getHasStack()) {
            String key = getSlotUnderMouse().slotNumber == 0 ? "schematic" : getSlotUnderMouse().slotNumber == 2 ? "listPrinter" : getSlotUnderMouse().slotNumber == 4 ? "gunpowder" : null;
            if (key != null) CreateGui.tooltip(this, wrap(I18n.format("create.gui.schematicannon.slot." + key)), mx, my);
        }
        if (!be.missingItem.isEmpty() && in(mx, my, 128, 49, 16, 16)) renderToolTip(be.missingItem, mx, my);
        if (in(mx, my, 112, 19, 16, 16)) CreateGui.tooltip(this, Arrays.asList(I18n.format("create.gui.schematicannon.listPrinter")), mx, my);
        for (IconButton b : settingButtons)
            if (b.hovered(mx, my)) {
                List<String> l = new ArrayList<>();
                l.add(optionTitles.get(b));
                if (isShiftKeyDown()) {
                    l.add((b.green ? TextFormatting.DARK_GREEN : TextFormatting.RED) + I18n.format(b.green ? "create.gui.schematicannon.optionEnabled" : "create.gui.schematicannon.optionDisabled"));
                    l.addAll(b.desc);
                } else l.add(TextFormatting.DARK_GRAY + "Hold [" + TextFormatting.GRAY + "Shift" + TextFormatting.DARK_GRAY + "]");
                CreateGui.tooltip(this, l, mx, my);
            }
    }

    private List<String> fuelTooltip() {
        List<String> l = new ArrayList<>();
        if (be.isCreative()) {
            l.add(I18n.format("create.gui.schematicannon.gunpowderLevel", 100));
            l.add(TextFormatting.DARK_PURPLE + "(" + I18n.format("create.gui.schematicannon.option.creative") + ")");
            return l;
        }
        int shots = be.remainingFuel;
        int withItems = shots + menu.getSlot(4).getStack().getCount() * TileEntitySchematicannon.SHOTS_PER_GUNPOWDER;
        l.add(I18n.format("create.gui.schematicannon.gunpowderLevel", (int) (shots / (float) TileEntitySchematicannon.SHOTS_PER_GUNPOWDER * 100)));
        l.add(TextFormatting.GRAY + I18n.format("create.gui.schematicannon.shotsRemaining", TextFormatting.BLUE + Integer.toString(shots)));
        if (withItems != shots) l.add(TextFormatting.GRAY + I18n.format("create.gui.schematicannon.shotsRemainingWithBackup", TextFormatting.BLUE + Integer.toString(withItems)));
        return l;
    }
}
