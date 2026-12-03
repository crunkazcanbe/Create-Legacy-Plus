package nl.melonstudios.create.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;
import nl.melonstudios.create.tileentity.train.TileEntityTrainStation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static nl.melonstudios.create.entity.EntityContraptionTrain.*;

/**
 * Train Schedule, ported from Create's ScheduleScreen (MIT, simibubi): 256x226 board of entry cards (travel strip,
 * station chip, wait strip, condition chip, remove / duplicate / move buttons), dotted rail between cards, the "+" card
 * at the end, smooth scrolling, progress pointer, cyclic / reset / skip / confirm buttons, and the Instruction /
 * Condition editor overlay (type selector, data boxes, station-name suggestions). Art is ours (tools/gen_create_gui.py).
 * Data stays the old item format "NAME|cond:value>NAME|cond:value" so old schedules and trains keep working:
 * one condition per stop, always cyclic.
 */
public class GuiSchedule extends GuiScreen {
    private static final int W = 256, H = 226, CARD_HEADER = 22, CARD_WIDTH = 195, CARD_H = CARD_HEADER + 24 + 18;
    /** the item packet holds 360 chars: 10 stops x (24 name + "|delay:3600" + ">") fits */
    private static final int MAX_ENTRIES = 10;
    private static final int TEXT = 0xF2F2EE;

    // Create's condition type order, limited to the ones our trains understand
    private static final int[] COND_ORDER = {C_DELAY, C_TIME, C_FULL, C_EMPTY, C_PLAYER, C_IDLE, C_POWERED};
    private static final List<String> COND_NAMES = Arrays.asList("Scheduled Delay", "Time of Day", "Cargo Full",
            "Cargo Empty", "Players Seated", "Cargo Inactivity", "Station Powered");
    private static final List<String> UNITS = Arrays.asList("Seconds", "Minutes");

    private static final class Entry {
        String station; int cond, value;
        Entry(String s, int c, int v) { this.station = s; this.cond = c; this.value = v; }
        Entry copy() { return new Entry(this.station, this.cond, this.value); }
    }

    private final EnumHand hand;
    private final ItemStack scheduleStack;
    private final ItemStack stationStack = new ItemStack(BlockInit.TRACK_STATION);
    private final List<Entry> entries = new ArrayList<>();
    private int left, top;
    private float scroll, scrollPrev, scrollTarget;
    private boolean sent;

    // ---- editor state (Create's editingDestination / editingCondition) ----
    private Entry editing;
    private boolean editingInstruction, editorDeletable;
    private Runnable onConfirm;
    private ScrollInput typeInput;
    private final List<ScrollInput> subInputs = new ArrayList<>();
    private final List<int[]> subBoxes = new ArrayList<>();       // {x, width} data-area boxes
    private int unit;                                              // 0 seconds, 1 minutes (timed conditions)
    private GuiTextField destBox;
    private final List<String> stations = new ArrayList<>();
    private List<String> suggestions = Collections.emptyList();
    private int suggestionSel;

    private GuiSchedule(EnumHand hand, String initial) {
        this.hand = hand;
        this.scheduleStack = Minecraft.getMinecraft().player.getHeldItem(hand).copy();
        for (String tok : initial.split(">")) {
            String n = EntityContraptionTrain.stopName(tok);
            if (n.isEmpty()) continue;
            int[] w = EntityContraptionTrain.parseWait(tok);
            this.entries.add(new Entry(n, w[0], w[1]));
        }
    }

    public static void open(EnumHand hand, String stops) { Minecraft.getMinecraft().displayGuiScreen(new GuiSchedule(hand, stops)); }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
        if (this.editing != null) this.buildEditorWidgets();
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    // =====================================================================================================
    // data <-> text
    // =====================================================================================================

    private String encode() {
        List<String> out = new ArrayList<>();
        for (Entry e : this.entries) {
            String n = e.station.replace(">", "").replace("|", "").trim();
            if (!n.isEmpty()) out.add(n + "|" + CONDITIONS[e.cond] + ":" + e.value);
        }
        return String.join(">", out);
    }

    private static boolean timed(int c) { return c == C_DELAY || c == C_IDLE; }

    private static String compact(int seconds) { return seconds >= 60 && seconds % 60 == 0 ? seconds / 60 + "min" : seconds + "s"; }

    private static String longTime(int seconds) {
        return seconds >= 60 && seconds % 60 == 0 ? seconds / 60 + " Minutes" : seconds + " Seconds";
    }

    /** Create's TimeOfDayCondition.getDigitalDisplay (minutes are always :00 here) */
    private static String digital(int hour, boolean twoDigits) {
        int h12 = hour % 12 == 0 ? 12 : hour % 12;
        return (twoDigits && h12 < 10 ? "0" : "") + h12 + ":00 " + (hour > 11 ? "pm" : "am");
    }

    private static String summary(Entry e) {
        switch (e.cond) {
            case C_DELAY: return "Wait: " + compact(e.value);
            case C_IDLE: return "Cargo Idle: " + compact(e.value);
            case C_TIME: return digital(e.value, false);
            case C_POWERED: return "Station Powered";
            case C_FULL: return "Cargo Full";
            case C_EMPTY: return "Cargo Empty";
            case C_PLAYER: return "1 Player";
            default: return "?";
        }
    }

    private static ItemStack summaryItem(Entry e) { return e.cond == C_PLAYER ? new ItemStack(Items.SADDLE) : ItemStack.EMPTY; }

    private static List<String> conditionTitle(Entry e) {
        String aqua = TextFormatting.DARK_AQUA.toString(), gray = TextFormatting.GRAY.toString();
        switch (e.cond) {
            case C_DELAY: return Arrays.asList("Scheduled Delay", aqua + "for " + longTime(e.value));
            case C_IDLE: return Arrays.asList("Cargo Inactivity", aqua + "for " + longTime(e.value));
            case C_TIME: return Arrays.asList("Scheduled Time:", aqua + digital(e.value, false) + TextFormatting.DARK_GRAY + " -> " + gray + "Every Day");
            case C_FULL: return Arrays.asList("Cargo Full", gray + "every storage slot is full");
            case C_EMPTY: return Arrays.asList("Cargo Empty", gray + "every storage slot is empty");
            case C_PLAYER: return Arrays.asList(aqua + "1" + TextFormatting.RESET + " Player seated", gray + "or above");
            default: return Collections.singletonList("Station Powered");
        }
    }

    private int fieldSize(int minSize, String text, boolean hasItem) {
        return Math.max(this.fontRenderer.getStringWidth(text) + (hasItem ? 20 : 0) + 16, minSize);
    }

    private int conditionWidth(Entry e) { return this.fieldSize(32, summary(e), e.cond == C_TIME || !summaryItem(e).isEmpty()); }

    // =====================================================================================================
    // board rendering (Create's renderSchedule / renderScheduleEntry / renderScheduleConditions / renderInput)
    // =====================================================================================================

    private void sprite(int x, int y, int u, int v, int w, int h) { CreateGui.blit(CreateGui.SCHEDULE, x, y, u, v, w, h); }

    private void fill1(int x, int y, int w, int h, int u, int v) { CreateGui.stretch(CreateGui.SCHEDULE, x, y, w, h, u, v, 1, 1); }

    private float scrollValue(float pt) { return this.scrollPrev + (this.scroll - this.scrollPrev) * pt; }

    private void renderSchedule(float pt) {
        CreateGui.stretch(CreateGui.SCHEDULE, this.left + 33, this.top + 16, 3, 173, 5, 235, 3, 1);   // STRIP_DARK
        float scrollOffset = -this.scrollValue(pt);
        int yOffset = 25, n = this.entries.size();
        this.scissor(this.left + 16, this.top + 16, 220, 173);
        for (int i = 0; i <= n; i++) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, scrollOffset, 0);
            if (i == 0 || n == 0) CreateGui.stretch(CreateGui.SCHEDULE, this.left + 33, this.top + 16, 3, 10, 5, 237, 3, 1);
            if (i == n) {
                if (i > 0) yOffset += 9;
                this.sprite(this.left + 29, this.top + yOffset, 34, 239, 11, 16);                    // STRIP_END
                this.sprite(this.left + 43, this.top + yOffset, 79, 239, 16, 16);                    // CARD_NEW
                GlStateManager.popMatrix();
                break;
            }
            int cardY = yOffset;
            this.renderEntry(i, cardY);
            yOffset += CARD_H;
            if (i + 1 < n) {
                this.sprite(this.left + 29, this.top + yOffset - 3, 23, 239, 11, 16);                // STRIP_DOTTED
                yOffset += 10;
            }
            Entry e = this.entries.get(i);
            this.renderInput(summary(e), summaryItem(e), e.cond == C_TIME ? e.value : -1, this.left + 25 + 26, this.top + cardY + 29, this.conditionWidth(e));
            GlStateManager.popMatrix();
        }
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        this.zLevel = 300;
        this.drawGradientRect(this.left + 16, this.top + 16, this.left + 236, this.top + 26, 0x77000000, 0x00000000);
        this.drawGradientRect(this.left + 16, this.top + 179, this.left + 236, this.top + 189, 0x00000000, 0x77000000);
        this.zLevel = 0;

        if (n > 0) {   // progress pointer (the train keeps its own progress, so the item always shows the first stop)
            float expected = scrollOffset + 25 + 4;
            float actual = MathHelper.clamp(expected, 18, 170);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, actual, 0);
            if (expected == actual) this.sprite(this.left, this.top, 185, 239, 21, 16);
            else this.sprite(this.left, this.top, 171, 239, 13, 16);
            GlStateManager.popMatrix();
        }
    }

    private void renderEntry(int i, int yOffset) {
        int x = this.left + 25, y = this.top + yOffset, w = CARD_WIDTH, h = CARD_H;
        this.fill1(x, y + 1, w, h - 2, 7, 233);                    // light
        this.fill1(x + 1, y, w - 2, h, 7, 233);
        this.fill1(x + 1, y + 1, w - 2, h - 2, 5, 233);            // dark
        this.fill1(x + 2, y + 2, w - 4, h - 4, 6, 233);            // medium
        this.fill1(x + 2, y + 2, w - 4, CARD_HEADER, 7, 233);      // header
        this.sprite(x + w - 14, y + 2, 51, 243, 12, 12);           // CARD_REMOVE
        this.sprite(x + w - 14, y + h - 14, 65, 243, 12, 12);      // CARD_DUPLICATE
        if (i > 0) this.sprite(x + w, y + CARD_HEADER - 14, 51, 230, 12, 12);
        if (i < this.entries.size() - 1) this.sprite(x + w, y + CARD_HEADER, 65, 230, 12, 12);
        CreateGui.stretch(CreateGui.SCHEDULE, x + 8, y, 3, h + 10, 5, 237, 3, 1);    // STRIP_LIGHT
        this.sprite(x + 4, y + 6, 12, 239, 11, 16);                // STRIP_TRAVEL
        this.sprite(x + 4, y + 28, 1, 239, 11, 16);                // STRIP_WAIT
        this.renderInput(this.entries.get(i).station, this.stationStack, -1, x + 26, y + 5, 100);
    }

    /** Create's renderInput: a chip with an optional item slot; clockHour >= 0 draws the clock special icon */
    private void renderInput(String text, ItemStack item, int clockHour, int x, int y, int minSize) {
        boolean hasItem = clockHour >= 0 || !item.isEmpty();
        int size = Math.min(this.fieldSize(minSize, text, hasItem), 150);
        CreateGui.stretch(CreateGui.SCHEDULE, x, y, size, 16, 123, 239, 1, 16);   // MIDDLE
        this.sprite(x - 3, y, 116, 239, 6, 16);                                    // LEFT
        this.sprite(x + size - 2, y, 144, 239, 2, 16);                             // RIGHT
        if (hasItem) this.sprite(x + 3, y, 125, 239, 18, 16);                      // ITEM
        if (!item.isEmpty()) this.item(item, x + 4, y);
        if (clockHour >= 0) this.clock(clockHour, x + 4, y);
        this.fontRenderer.drawStringWithShadow(this.fontRenderer.trimStringToWidth(text, 120), x + (hasItem ? 28 : 8), y + 4, TEXT);
    }

    private void item(ItemStack s, int x, int y) {
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(s, x, y);
        RenderHelper.disableStandardItemLighting();
    }

    /** Create's TimeOfDayCondition.renderSpecialIcon: the vanilla clock frame for that hour */
    private void clock(int hour, int x, int y) {
        int frame = MathHelper.clamp((int) (((hour + 12) % 24) * 60F / (24 * 60) * 64), 0, 63);
        this.mc.getTextureManager().bindTexture(new ResourceLocation("minecraft", String.format("textures/items/clock_%02d.png", frame)));
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.enableBlend();
        drawModalRectWithCustomSizedTexture(x, y, 0, 0, 16, 16, 16, 16);
    }

    private void scissor(int x, int y, int w, int h) {
        int f = new ScaledResolution(this.mc).getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x * f, this.mc.displayHeight - (y + h) * f, w * f, h * f);
    }

    // =====================================================================================================
    // Create's action(): hover tooltips + clicks on the board
    // =====================================================================================================

    private static final String LMB_EDIT = TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Left-Click to Edit";

    /** @return tooltip lines when hovering something actionable (click -1 = hover only) */
    private List<String> action(int mx, int my, int click) {
        if (this.editing != null) return null;
        int x = mx - this.left - 25, y = my - this.top - 25;
        if (x < 0 || x >= 205 || y < 0 || y >= 173) return null;
        y += (int) this.scroll;
        int n = this.entries.size();
        for (int i = 0; i < n; i++) {
            final Entry entry = this.entries.get(i);
            if (y >= CARD_H + 5) {
                y -= CARD_H + 10;
                if (y < 0) return null;
                continue;
            }
            int fieldSize = this.fieldSize(100, entry.station, true);
            if (x > 25 && x <= 25 + fieldSize && y > 4 && y <= 20) {
                if (click == 0) {
                    this.startEditing(entry.copy(), true, false, () -> entry.station = this.editing.station);
                }
                return Arrays.asList(TextFormatting.GOLD + "Next Stop:", "\"" + entry.station + "\"", "", LMB_EDIT);
            }
            if (x > 180 && x <= 192) {
                if (y > 0 && y <= 14) {
                    if (click == 0) this.entries.remove(entry);
                    return Collections.singletonList("Remove Action");
                }
                if (y > CARD_H - 14) {
                    if (n >= MAX_ENTRIES) return Arrays.asList("Duplicate", TextFormatting.RED + "Schedule is full (" + MAX_ENTRIES + " stops)");
                    if (click == 0) this.entries.add(i, entry.copy());
                    return Collections.singletonList("Duplicate");
                }
            }
            if (x > 194) {
                if (y > 7 && y <= 20 && i > 0) {
                    if (click == 0) { this.entries.remove(i); this.entries.add(i - 1, entry); }
                    return Collections.singletonList("Move up");
                }
                if (y > 20 && y <= 33 && i < n - 1) {
                    if (click == 0) { this.entries.remove(i); this.entries.add(i + 1, entry); }
                    return Collections.singletonList("Move down");
                }
            }
            x -= 18 + 8;
            y -= 28;
            if (x < 0 || y < 0 || x > 160 - 8 || x >= this.conditionWidth(entry) || y >= 18) return null;
            if (click == 0) {
                this.startEditing(entry.copy(), false, false, () -> { entry.cond = this.editing.cond; entry.value = this.editing.value; });
            }
            List<String> tip = new ArrayList<>();
            tip.add(TextFormatting.GRAY + "Continue if/after:");
            tip.addAll(conditionTitle(entry));
            tip.add("");
            tip.add(LMB_EDIT);
            return tip;
        }
        if (x < 18 || x > 33 || y < 0 || y > 14) return null;
        if (n >= MAX_ENTRIES) return Arrays.asList("Add Action", TextFormatting.RED + "Schedule is full (" + MAX_ENTRIES + " stops)");
        if (click == 0) {
            this.startEditing(new Entry("", C_DELAY, 5), true, true, () -> {
                if (!this.editing.station.trim().isEmpty()) this.entries.add(new Entry(this.editing.station.trim(), C_DELAY, 5));
            });
        }
        return Collections.singletonList("Add Action");
    }

    // =====================================================================================================
    // editor (Create's startEditing / stopEditing / updateEditorSubwidgets)
    // =====================================================================================================

    private void startEditing(Entry working, boolean instruction, boolean deletable, Runnable confirm) {
        this.editing = working;
        this.editingInstruction = instruction;
        this.editorDeletable = deletable;
        this.onConfirm = confirm;
        this.unit = timed(working.cond) && working.value >= 60 && working.value % 60 == 0 ? 1 : 0;
        this.stations.clear();
        if (instruction) this.collectStations();
        this.buildEditorWidgets();
    }

    private void stopEditing(boolean confirmed) {
        if (confirmed && this.onConfirm != null) {
            if (this.destBox != null) this.editing.station = this.destBox.getText();
            this.onConfirm.run();
        }
        this.editing = null;
        this.onConfirm = null;
        this.typeInput = null;
        this.destBox = null;
        this.subInputs.clear();
        this.subBoxes.clear();
        this.suggestions = Collections.emptyList();
    }

    /** viable stations = every named station loaded on this client, nearest first (Create's getViableStations) */
    private void collectStations() {
        List<Object[]> found = new ArrayList<>();
        for (TileEntity te : this.mc.world.loadedTileEntityList) {
            if (!(te instanceof TileEntityTrainStation)) continue;
            String name = EntityContraptionTrain.stationName(this.mc.world, te.getPos());
            if (name.isEmpty()) continue;
            boolean dup = false;
            for (Object[] o : found) if (((String) o[0]).equals(name)) dup = true;
            if (!dup) found.add(new Object[]{name, te.getPos().distanceSq(this.mc.player.getPosition())});
        }
        found.sort((a, b) -> Double.compare((Double) a[1], (Double) b[1]));
        for (Object[] o : found) this.stations.add((String) o[0]);
    }

    private void buildEditorWidgets() {
        int x0 = this.left + 77, iy = this.top + 88;
        this.subInputs.clear();
        this.subBoxes.clear();
        this.typeInput = new ScrollInput(this.left + 56, this.top + 65, 143, 16);
        if (this.editingInstruction) {
            this.typeInput.options(Collections.singletonList("Travel to Station")).titled("Next Action:");
            String text = this.destBox != null ? this.destBox.getText() : this.editing.station;
            this.destBox = new GuiTextField(0, this.fontRenderer, x0 + 5, this.top + 92, 121 - 9, 8);
            this.destBox.setEnableBackgroundDrawing(false);
            this.destBox.setTextColor(0xFFFFFF);
            this.destBox.setMaxStringLength(24);
            this.destBox.setValidator(s -> s != null && !s.contains(">") && !s.contains("|"));
            this.destBox.setText(text);
            this.destBox.setFocused(true);
            this.subBoxes.add(new int[]{x0, 121});
            this.updateSuggestions();
            return;
        }
        int idx = 0;
        for (int k = 0; k < COND_ORDER.length; k++) if (COND_ORDER[k] == this.editing.cond) idx = k;
        this.typeInput.options(COND_NAMES).titled("Continue if/after:").setState(idx).calling(s -> {
            this.editing.cond = COND_ORDER[s];
            this.editing.value = this.editing.cond == C_TIME ? 8 : timed(this.editing.cond) ? 5 : 0;
            this.unit = 0;
            this.buildEditorWidgets();
        });
        if (timed(this.editing.cond)) {
            int shown = this.unit == 1 ? this.editing.value / 60 : this.editing.value;
            ScrollInput value = new ScrollInput(x0, iy, 31, 18).range(0, this.unit == 1 ? 60 : Math.max(120, shown))
                    .titled("Duration").shiftStep(15).setState(shown)
                    .calling(s -> this.editing.value = this.unit == 1 ? s * 60 : s);
            ScrollInput unitIn = new ScrollInput(x0 + 36, iy, 85, 18).options(UNITS).titled("Time Unit").setState(this.unit)
                    .calling(s -> {
                        int v = this.unit == 1 ? this.editing.value / 60 : this.editing.value;   // like Create: keep the number, change the unit
                        this.unit = s;
                        this.editing.value = s == 1 ? Math.min(v, 60) * 60 : v;
                        this.buildEditorWidgets();
                    });
            this.subInputs.add(value); this.subInputs.add(unitIn);
            this.subBoxes.add(new int[]{x0, 31}); this.subBoxes.add(new int[]{x0 + 36, 85});
        } else if (this.editing.cond == C_TIME) {
            this.subInputs.add(new ScrollInput(x0, iy, 16, 18).range(0, 23).titled("Hour").shiftStep(6)
                    .setState(this.editing.value).calling(s -> this.editing.value = s));
            this.subBoxes.add(new int[]{x0, 52});
        }
    }

    private void updateSuggestions() {
        if (this.destBox == null) { this.suggestions = Collections.emptyList(); return; }
        String text = this.destBox.getText();
        String typed = text.substring(0, Math.min(text.length(), this.destBox.getCursorPosition())).toLowerCase();
        List<String> out = new ArrayList<>();
        for (String s : this.stations) if (!s.equals(text) && s.toLowerCase().startsWith(typed)) out.add(s);
        this.suggestions = out.size() > 7 ? out.subList(0, 7) : out;
        this.suggestionSel = Math.min(this.suggestionSel, Math.max(0, this.suggestions.size() - 1));
    }

    private void acceptSuggestion(int i) {
        if (i < 0 || i >= this.suggestions.size()) return;
        this.destBox.setText(this.suggestions.get(i));
        this.destBox.setCursorPositionEnd();
        this.suggestionSel = 0;
        this.updateSuggestions();
    }

    private int suggestionAt(int mx, int my) {
        int sx = this.left + 77, sy = this.top + 106;
        int w = this.suggestionWidth();
        if (mx < sx || mx >= sx + w || my < sy) return -1;
        int i = (my - sy) / 12;
        return i < this.suggestions.size() ? i : -1;
    }

    private int suggestionWidth() {
        int w = 121;
        for (String s : this.suggestions) w = Math.max(w, this.fontRenderer.getStringWidth(s) + 8);
        return w;
    }

    private void renderEditor(int mx, int my) {
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        this.drawGradientRect(0, 0, this.width, this.height, 0xC0101010, 0xD0101010);
        CreateGui.blit(CreateGui.SCHEDULE_2, this.left - 2, this.top + 40, 0, 0, 256, 89);
        String title = this.editingInstruction ? "Instruction Editor" : "Condition Editor";
        int center = this.left + (W - 8) / 2;
        this.fontRenderer.drawString(title, center - this.fontRenderer.getStringWidth(title) / 2, this.top + 44, CreateGui.TITLE_GREY);

        // slot: summary item / special icon / second-line icon / inactive slot
        int c = this.editing.cond;
        if (this.editingInstruction) this.item(this.stationStack, this.left + 54, this.top + 88);
        else if (c == C_TIME) this.clock(this.editing.value, this.left + 54, this.top + 88);
        else if (c == C_PLAYER) this.item(new ItemStack(Items.SADDLE), this.left + 54, this.top + 88);
        else if (timed(c)) this.item(new ItemStack(Items.REPEATER), this.left + 54, this.top + 88);
        else CreateGui.blit(CreateGui.SCHEDULE_2, this.left + 53, this.top + 87, 0, 91, 18, 18);

        // data areas (Create's ModularGuiLine boxes; the first one is a speech bubble pointing at the slot)
        boolean first = true;
        for (int[] b : this.subBoxes) {
            CreateGui.stretch(CreateGui.SCHEDULE_2, b[0], this.top + 87, b[1], 18, 3, 112, 1, 18);
            if (first) CreateGui.blit(CreateGui.SCHEDULE_2, b[0] - 3, this.top + 87, 8, 112, 5, 18);
            else CreateGui.blit(CreateGui.SCHEDULE_2, b[0], this.top + 87, 0, 112, 2, 18);
            CreateGui.blit(CreateGui.SCHEDULE_2, b[0] + b[1] - 2, this.top + 87, 5, 112, 2, 18);
            first = false;
        }

        // labels
        this.fontRenderer.drawStringWithShadow(this.editingInstruction ? "Travel to Station" : COND_NAMES.get(this.typeInput.getState()),
                this.left + 59, this.top + 69, 0xFFFFFF);
        if (!this.editingInstruction && timed(c) && this.subInputs.size() >= 2) {   // only condition editors have these boxes
            this.fontRenderer.drawStringWithShadow(String.valueOf(this.subInputs.get(0).getState()), this.subInputs.get(0).x + 5, this.top + 92, 0xFFFFFF);
            this.fontRenderer.drawStringWithShadow(UNITS.get(this.unit), this.subInputs.get(1).x + 5, this.top + 92, 0xFFFFFF);
        } else if (c == C_TIME && !this.editingInstruction) {
            this.fontRenderer.drawStringWithShadow(digital(this.editing.value, true), this.left + 77 + 5, this.top + 92, 0xFFFFFF);
        }
        if (this.destBox != null) this.destBox.drawTextBox();

        // confirm / delete
        this.iconButton(this.left + 224, this.top + 87, CreateGui.I_CONFIRM, false, false, mx, my);
        if (this.editorDeletable) this.iconButton(this.left + 11, this.top + 87, CreateGui.I_TRASH, false, false, mx, my);

        // station suggestions (Create's DestinationSuggestions)
        if (this.destBox != null && this.destBox.isFocused() && !this.suggestions.isEmpty()) {
            int sx = this.left + 77, sy = this.top + 106, w = this.suggestionWidth(), hov = this.suggestionAt(mx, my);
            drawRect(sx, sy, sx + w, sy + this.suggestions.size() * 12, 0xEE303030);
            for (int i = 0; i < this.suggestions.size(); i++) {
                boolean sel = i == (hov >= 0 ? hov : this.suggestionSel);
                this.fontRenderer.drawStringWithShadow(this.suggestions.get(i), sx + 2, sy + 2 + i * 12, sel ? 0xFFFF00 : 0xAAAAAA);
            }
        }

        // tooltips
        ScrollInput[] all = new ScrollInput[this.subInputs.size() + 1];
        all[0] = this.typeInput;
        for (int i = 0; i < this.subInputs.size(); i++) all[i + 1] = this.subInputs.get(i);
        for (ScrollInput in : all)
            if (in.isHovered(mx, my)) {
                drawRect(in.x, in.y, in.x + in.w, in.y + 1, 0x60FFFFFF);
                CreateGui.tooltip(this, in.tooltip(), mx, my);
                return;
            }
        if (timed(c) && !this.editingInstruction && over(mx, my, this.left + 53, this.top + 87, 18, 18))
            CreateGui.tooltip(this, Collections.singletonList("Duration"), mx, my);
    }

    // =====================================================================================================
    // screen
    // =====================================================================================================

    private static boolean over(int mx, int my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    /** Create's IconButton: grey, blue on hover, pressed while held, green when toggled on, striped when inactive */
    private boolean iconButton(int x, int y, int icon, boolean green, boolean inactive, int mx, int my) {
        boolean hov = over(mx, my, x, y, 18, 18);
        int state = inactive ? 3 : hov ? (Mouse.isButtonDown(0) ? 2 : 1) : green ? 4 : 0;
        CreateGui.button(state, x, y);
        CreateGui.icon(icon, x + 1, y + 1);
        return hov;
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        CreateGui.blit(CreateGui.SCHEDULE, this.left, this.top, 0, 0, W, H);
        String title = this.scheduleStack.getDisplayName();
        int center = this.left + (W - 8) / 2;
        this.fontRenderer.drawString(title, center - this.fontRenderer.getStringWidth(title) / 2, this.top + 4, CreateGui.TITLE_GREY);
        this.renderSchedule(pt);

        List<String> tip = null;
        if (this.editing == null) {
            this.iconButton(this.left + W - 42, this.top + H - 30, CreateGui.I_CONFIRM, false, false, mx, my);
            if (this.iconButton(this.left + 21, this.top + 196, CreateGui.I_CYCLE, true, false, mx, my))
                tip = Arrays.asList("Loop Forever", TextFormatting.DARK_GREEN + "Currently Enabled", TextFormatting.GRAY + "Schedule starts over",
                        TextFormatting.GRAY + "when completed", TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "Trains here always loop");
            if (this.iconButton(this.left + 45, this.top + 196, CreateGui.I_PRIORITY_VERY_HIGH, false, true, mx, my))
                tip = Arrays.asList("Reset Progress", TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "The train keeps its own progress");
            if (this.iconButton(this.left + 63, this.top + 196, CreateGui.I_PRIORITY_LOW, false, true, mx, my))
                tip = Arrays.asList("Skip current Stop", TextFormatting.DARK_GRAY.toString() + TextFormatting.ITALIC + "The train keeps its own progress");
        }

        CreateGui.bigItem(this.scheduleStack, this.left + W, this.top + H - 56, 3F);

        if (this.editing != null) {
            this.renderEditor(mx, my);
            return;
        }
        if (tip == null) tip = this.action(mx, my, -1);
        if (tip != null) CreateGui.tooltip(this, tip, mx, my);
    }

    @Override
    public void updateScreen() {
        float max = Math.max(0, this.maxScroll());
        this.scrollTarget = MathHelper.clamp(this.scrollTarget, 0, max);
        this.scrollPrev = this.scroll;
        this.scroll += (this.scrollTarget - this.scroll) * 0.7F;         // Create's LerpedFloat Chaser.EXP, speed 0.7
        if (Math.abs(this.scrollTarget - this.scroll) < 0.05F) this.scroll = this.scrollTarget;
        if (this.destBox != null) this.destBox.updateCursorCounter();
    }

    private float maxScroll() { return 40 - 173 + this.entries.size() * (CARD_H + 10); }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (this.editing != null) {
            if (this.typeInput.scroll(mx, my, wheel, isShiftKeyDown())) return;
            for (ScrollInput in : new ArrayList<>(this.subInputs)) if (in.scroll(mx, my, wheel, isShiftKeyDown())) return;
            return;
        }
        float max = this.maxScroll();
        this.scrollTarget = max > 0 ? MathHelper.clamp(this.scrollTarget - Math.signum(wheel) * 12, 0, max) : 0;
    }

    private void click() { this.mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1F)); }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (this.editing != null) {
            if (this.destBox != null && this.destBox.isFocused() && button == 0) {
                int s = this.suggestionAt(mx, my);
                if (s >= 0) { this.acceptSuggestion(s); return; }
            }
            if (button == 0 && over(mx, my, this.left + 224, this.top + 87, 18, 18)) { this.click(); this.stopEditing(true); return; }
            if (button == 0 && this.editorDeletable && over(mx, my, this.left + 11, this.top + 87, 18, 18)) { this.click(); this.stopEditing(false); return; }
            if (this.destBox != null) { this.destBox.mouseClicked(mx, my, button); this.updateSuggestions(); }
            return;
        }
        if (button == 0) {
            if (over(mx, my, this.left + W - 42, this.top + H - 30, 18, 18)) { this.click(); this.mc.displayGuiScreen(null); return; }
            if (over(mx, my, this.left + 21, this.top + 196, 18, 18)) { this.click(); return; }
        }
        if (this.action(mx, my, button) != null) return;
        super.mouseClicked(mx, my, button);
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (this.editing == null) {
            if (key == this.mc.gameSettings.keyBindInventory.getKeyCode()) { this.mc.displayGuiScreen(null); return; }
            super.keyTyped(c, key);
            return;
        }
        if (key == Keyboard.KEY_ESCAPE) { this.stopEditing(false); return; }
        if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) { this.stopEditing(true); return; }
        if (this.destBox == null) return;
        if (this.destBox.isFocused() && !this.suggestions.isEmpty()) {
            if (key == Keyboard.KEY_TAB) { this.acceptSuggestion(this.suggestionSel); return; }
            if (key == Keyboard.KEY_DOWN) { this.suggestionSel = (this.suggestionSel + 1) % this.suggestions.size(); return; }
            if (key == Keyboard.KEY_UP) { this.suggestionSel = (this.suggestionSel + this.suggestions.size() - 1) % this.suggestions.size(); return; }
        }
        if (this.destBox.textboxKeyTyped(c, key)) this.updateSuggestions();
    }

    /** like Create: the schedule is written to the item when the screen closes, however it closes */
    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        if (this.sent) return;
        this.sent = true;
        CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.SCHEDULE_EDIT.create(this.hand, this.encode()));
    }
}
