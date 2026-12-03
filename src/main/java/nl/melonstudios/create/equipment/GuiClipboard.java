package nl.melonstudios.create.equipment;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.input.Keyboard;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Create's ClipboardScreen (MIT, simibubi/Create): a checklist notepad of up to 50 pages. Click a box to tick it,
 * click a line to write on it, Enter starts a new entry, Backspace on an empty one removes it, arrows move between
 * entries / pages. Saved to the held clipboard (or the placed one) when closed. Art: gen_create_gui.py gen_clipboard.
 */
@SideOnly(Side.CLIENT)
public class GuiClipboard extends GuiScreen {
    private static final ResourceLocation TEX = CreateGui.tex("clipboard");
    private static final int W = 166, H = 206, ROWS = 13, ROW_H = 12, TEXT_W = 118;

    static class Entry {
        boolean checked;
        String text;
        Entry(boolean c, String t) { this.checked = c; this.text = t; }
    }

    private final ItemStack stack;
    @Nullable private final BlockPos pos;
    private final int slot;
    private final List<List<Entry>> pages = new ArrayList<>();
    private int page, focus = -1, cursor, left, top, blink;

    public GuiClipboard(ItemStack stack, @Nullable BlockPos pos, int slot) {
        this.stack = stack;
        this.pos = pos;
        this.slot = slot;
        NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
        NBTTagList list = tag.getTagList("Pages", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            List<Entry> p = new ArrayList<>();
            NBTTagList entries = list.getCompoundTagAt(i).getTagList("Entries", 10);
            for (int j = 0; j < entries.tagCount(); j++)
                p.add(new Entry(entries.getCompoundTagAt(j).getBoolean("Checked"), entries.getCompoundTagAt(j).getString("Text")));
            this.pages.add(p);
        }
        if (this.pages.isEmpty()) this.pages.add(new ArrayList<>());
        this.page = Math.max(0, Math.min(this.pages.size() - 1, tag.getInteger("PreviousPage")));
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
    }

    private List<Entry> cur() { return this.pages.get(this.page); }

    @Override
    public void updateScreen() { this.blink++; }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        int x = this.left, y = this.top;
        CreateGui.blit(TEX, x, y, 0, 0, W, H);
        List<Entry> entries = this.cur();
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            int ry = y + 28 + i * ROW_H;
            CreateGui.blit(TEX, x + 16, ry, e.checked ? 10 : 0, 210, 8, 8);
            String t = e.checked ? TextFormatting.STRIKETHROUGH + e.text : e.text;
            this.fontRenderer.drawString(t, x + 28, ry, e.checked ? 0x8C8C8C : 0x303030);
            if (i == this.focus && this.blink / 6 % 2 == 0) {
                int cx = x + 28 + this.fontRenderer.getStringWidth(e.text.substring(0, Math.min(this.cursor, e.text.length())));
                drawRect(cx, ry - 1, cx + 1, ry + 9, 0xFF303030);
            }
        }
        if (entries.isEmpty() && this.focus < 0)
            this.fontRenderer.drawString(TextFormatting.ITALIC + "Click to write...", x + 28, y + 28, 0xA09A88);
        String p = "Page " + (this.page + 1) + "/" + this.pages.size();
        this.fontRenderer.drawString(p, x + (W - this.fontRenderer.getStringWidth(p)) / 2, y + 194, 0xF0E6D0);
        if (this.page > 0) this.arrow(CreateGui.I_LEFT, x + 22, y + 190, mx, my);
        if (this.page < this.pages.size() - 1 || !entries.isEmpty() && this.pages.size() < ItemClipboard.MAX_PAGES)
            this.arrow(CreateGui.I_RIGHT, x + W - 38, y + 190, mx, my);
        if (this.stack.hasTagCompound() && this.stack.getTagCompound().hasKey("CopiedValues")) {
            String c = "Settings: " + this.stack.getTagCompound().getCompoundTag("CopiedValues").getString("Source");
            this.fontRenderer.drawString(c, x + (W - this.fontRenderer.getStringWidth(c)) / 2, y + 14, 0x504838);
        }
        GlStateManager.color(1, 1, 1, 1);
        super.drawScreen(mx, my, pt);
    }

    private void arrow(int icon, int x, int y, int mx, int my) {
        boolean hover = mx >= x && my >= y && mx < x + 16 && my < y + 16;
        if (hover) drawRect(x, y, x + 16, y + 16, 0x40FFFFFF);
        CreateGui.icon(icon, x, y);
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        super.mouseClicked(mx, my, button);
        if (button != 0) return;
        int x = this.left, y = this.top;
        if (my >= y + 190 && my < y + 206) {
            if (mx >= x + 22 && mx < x + 38 && this.page > 0) { this.turn(-1); return; }
            if (mx >= x + W - 38 && mx < x + W - 22) { this.turn(1); return; }
        }
        if (mx < x + 12 || mx >= x + 152 || my < y + 26 || my >= y + 26 + ROWS * ROW_H) { this.focus = -1; return; }
        int row = (my - y - 26) / ROW_H;
        List<Entry> entries = this.cur();
        if (row >= entries.size()) {
            if (!entries.isEmpty() && entries.get(entries.size() - 1).text.isEmpty() && this.focus == entries.size() - 1) return;
            entries.add(new Entry(false, ""));
            this.focus = entries.size() - 1;
            this.cursor = 0;
            return;
        }
        if (mx < x + 26) {
            entries.get(row).checked = !entries.get(row).checked;
            this.mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1.4F));
            return;
        }
        this.focus = row;
        String t = entries.get(row).text;
        this.cursor = this.fontRenderer.trimStringToWidth(t, mx - x - 28).length();
    }

    private void turn(int dir) {
        this.dropTrailingEmpty();
        if (dir > 0 && this.page == this.pages.size() - 1) {
            if (this.cur().isEmpty() || this.pages.size() >= ItemClipboard.MAX_PAGES) return;
            this.pages.add(new ArrayList<>());
        }
        this.page = Math.max(0, Math.min(this.pages.size() - 1, this.page + dir));
        this.focus = -1;
    }

    private void dropTrailingEmpty() {
        List<Entry> e = this.cur();
        while (!e.isEmpty() && e.get(e.size() - 1).text.isEmpty() && !e.get(e.size() - 1).checked) e.remove(e.size() - 1);
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (key == Keyboard.KEY_ESCAPE || this.focus < 0) {
            if (key == Keyboard.KEY_PRIOR) this.turn(-1);
            else if (key == Keyboard.KEY_NEXT) this.turn(1);
            else super.keyTyped(c, key);
            return;
        }
        List<Entry> entries = this.cur();
        if (this.focus >= entries.size()) { this.focus = -1; return; }
        Entry e = entries.get(this.focus);
        this.cursor = Math.min(this.cursor, e.text.length());
        if (GuiScreen.isKeyComboCtrlV(key)) { this.insert(e, GuiScreen.getClipboardString()); return; }
        switch (key) {
            case Keyboard.KEY_RETURN:
            case Keyboard.KEY_NUMPADENTER:
                if (entries.size() >= ROWS) return;
                String rest = e.text.substring(this.cursor);
                e.text = e.text.substring(0, this.cursor);
                entries.add(this.focus + 1, new Entry(false, rest));
                this.focus++;
                this.cursor = 0;
                return;
            case Keyboard.KEY_BACK:
                if (this.cursor > 0) {
                    e.text = e.text.substring(0, this.cursor - 1) + e.text.substring(this.cursor);
                    this.cursor--;
                } else if (this.focus > 0) {              // join with the line above
                    Entry prev = entries.get(this.focus - 1);
                    if (this.fontRenderer.getStringWidth(prev.text + e.text) > TEXT_W) return;
                    this.cursor = prev.text.length();
                    prev.text += e.text;
                    entries.remove(this.focus);
                    this.focus--;
                } else if (e.text.isEmpty()) { entries.remove(0); this.focus = -1; }
                return;
            case Keyboard.KEY_DELETE:
                if (this.cursor < e.text.length()) e.text = e.text.substring(0, this.cursor) + e.text.substring(this.cursor + 1);
                return;
            case Keyboard.KEY_LEFT: this.cursor = Math.max(0, this.cursor - 1); return;
            case Keyboard.KEY_RIGHT: this.cursor = Math.min(e.text.length(), this.cursor + 1); return;
            case Keyboard.KEY_HOME: this.cursor = 0; return;
            case Keyboard.KEY_END: this.cursor = e.text.length(); return;
            case Keyboard.KEY_UP: if (this.focus > 0) this.focus--; return;
            case Keyboard.KEY_DOWN: if (this.focus < entries.size() - 1) this.focus++; return;
            default:
        }
        if (ChatAllowedCharacters.isAllowedCharacter(c)) this.insert(e, String.valueOf(c));
    }

    private void insert(Entry e, String s) {
        s = ChatAllowedCharacters.filterAllowedCharacters(s);
        String next = e.text.substring(0, this.cursor) + s + e.text.substring(this.cursor);
        if (this.fontRenderer.getStringWidth(next) > TEXT_W) return;
        e.text = next;
        this.cursor += s.length();
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        this.dropTrailingEmpty();
        while (this.pages.size() > 1 && this.pages.get(this.pages.size() - 1).isEmpty()) this.pages.remove(this.pages.size() - 1);
        NBTTagList list = new NBTTagList();
        for (List<Entry> p : this.pages) {
            NBTTagList entries = new NBTTagList();
            for (Entry e : p) {
                NBTTagCompound c = new NBTTagCompound();
                c.setBoolean("Checked", e.checked);
                c.setString("Text", e.text);
                entries.appendTag(c);
            }
            NBTTagCompound page = new NBTTagCompound();
            page.setTag("Entries", entries);
            list.appendTag(page);
        }
        boolean blank = this.pages.size() == 1 && this.pages.get(0).isEmpty();
        NBTTagCompound out = new NBTTagCompound();
        out.setTag("Pages", blank ? new NBTTagList() : list);
        out.setInteger("PreviousPage", Math.min(this.page, this.pages.size() - 1));
        if (!this.stack.hasTagCompound()) this.stack.setTagCompound(new NBTTagCompound());
        this.stack.getTagCompound().setTag("Pages", out.getTag("Pages"));
        this.stack.getTagCompound().setInteger("PreviousPage", out.getInteger("PreviousPage"));
        CreateLegacyPacketManager.sendToServer(EquipmentPackets.CLIPBOARD_EDIT.create(this.slot, this.pos, out));
    }
}
