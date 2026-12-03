package nl.melonstudios.create.equipment;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.List;

/**
 * Create's RadialToolboxMenu (MIT, simibubi/Create): hold the Toolbelt key, point at a compartment (or scroll / press
 * 1-8), let go to equip it into the selected hotbar slot. Right of the ring: return everything to the box. Centre
 * (slot already linked): unequip. Several boxes in range: pick one first (R-click goes back). Linked box out of range:
 * "Stop tracking and keep item". Art: toolbelt.png (tools/gen_create_gui.py gen_toolbelt).
 */
@SideOnly(Side.CLIENT)
public class GuiToolboxRadial extends GuiScreen {
    public enum State { SELECT_BOX, SELECT_ITEM, SELECT_ITEM_UNEQUIP, DETACH }

    private static final ResourceLocation TEX = CreateGui.tex("toolbelt");
    private static final int UNEQUIP = -5, DEPOSIT = -7;
    private final List<TileEntityToolbox> boxes;
    private State state;
    private TileEntityToolbox selected;
    private int ticksOpen, hovered = -1, scrollSlot;
    private boolean scrollMode, closing;

    public GuiToolboxRadial(List<TileEntityToolbox> boxes, State state, TileEntityToolbox selected) {
        this.boxes = boxes;
        this.state = state;
        this.selected = selected;
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void updateScreen() {
        this.ticksOpen++;
        int key = EquipmentClient.TOOLBELT.getKeyCode();
        if (!(key < 0 ? Mouse.isButtonDown(key + 100) : Keyboard.isKeyDown(key))) this.close();
    }

    private static void slot(int u, int x, int y, int size) { CreateGui.blit(TEX, x, y, u, 0, size, size); }

    private boolean usable(int c) {
        return this.selected != null && !this.selected.filters[c].isEmpty() && this.selected.count(c) > 0;
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        float fade = MathHelper.clamp((this.ticksOpen + pt) / 10F, 1 / 512F, 1);
        int bg = (int) (Math.min(1, (this.ticksOpen + pt) / 20F) * 0x50) << 24;
        drawGradientRect(0, 0, this.width, this.height, bg, bg);
        float hx = mx - this.width / 2F, hy = my - this.height / 2F, dist = hx * hx + hy * hy;
        this.hovered = -1;
        if (dist > 25 && dist < 10000)
            this.hovered = (MathHelper.floor(Math.toDegrees(MathHelper.atan2(hy, hx)) + 360 + 180 - 22.5F) % 360) / 45;
        boolean center = this.state == State.SELECT_ITEM_UNEQUIP;
        if (this.scrollMode && dist > 150) this.scrollMode = false;
        if (center && dist <= 150) this.hovered = UNEQUIP;
        int cx = this.width / 2, cy = this.height / 2;
        String tip = null;
        GlStateManager.enableBlend();

        if (this.state == State.DETACH) {
            tip = "Toolbox of held item not in Range";
            if (hx > -20 && hx < 20 && hy > -80 && hy < -20) this.hovered = UNEQUIP;
            slot(72, cx - 12, cy - 12, 22);
            this.item(new ItemStack(EquipmentInit.TOOLBOX_ITEMS[net.minecraft.item.EnumDyeColor.BROWN.getMetadata()]), cx - 9, cy - 9);
            int y = cy - 40 + (int) (10 * (1 - fade) * (1 - fade));
            slot(0, cx - 12, y - 12, 22);
            CreateGui.blit(TEX, cx - 9, y - 9, 16, 24, 16, 16);
            if (!this.scrollMode && this.hovered == UNEQUIP) {
                slot(24, cx - 13, y - 13, 24);
                tip = TextFormatting.GOLD + "Stop tracking and keep item";
            }
        } else {
            if (hx > 60 && hx < 100 && hy > -20 && hy < 20) this.hovered = DEPOSIT;
            int dx = cx + 80 + (int) (-5 * (1 - fade) * (1 - fade));
            slot(0, dx - 12, cy - 12, 22);
            CreateGui.blit(TEX, dx - 9, cy - 9, 0, 24, 16, 16);
            if (!this.scrollMode && this.hovered == DEPOSIT) {
                slot(24, dx - 13, cy - 13, 24);
                tip = TextFormatting.GOLD + (this.state == State.SELECT_BOX ? "Return items to nearby Toolboxes" : "Return items to Toolbox");
            }
            int sel = this.scrollMode ? this.scrollSlot : this.hovered;
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45 - 45);
                double r = 40 - 10 * (1 - fade) * (1 - fade);
                int sx = cx + (int) Math.round(Math.sin(a) * r) - 12, sy = cy - (int) Math.round(Math.cos(a) * r) - 12;
                if (this.state == State.SELECT_BOX) {
                    if (i < this.boxes.size()) {
                        slot(0, sx, sy, 22);
                        TileEntityToolbox b = this.boxes.get(i);
                        this.item(new ItemStack(EquipmentInit.TOOLBOX_ITEMS[b.getColor().getMetadata()]), sx + 3, sy + 3);
                        if (i == sel) { slot(24, sx - 1, sy - 1, 24); tip = b.boxName(); }
                    } else slot(48, sx, sy, 22);
                    continue;
                }
                ItemStack f = this.selected.filters[i];
                if (f.isEmpty()) { slot(48, sx, sy, 22); continue; }
                boolean empty = this.selected.count(i) == 0;
                slot(empty ? 72 : 0, sx, sy, 22);
                this.item(f, sx + 3, sy + 3);
                if (i == sel && !empty) { slot(24, sx - 1, sy - 1, 24); tip = f.getDisplayName(); }
            }
            if (center) {
                slot(0, cx - 12, cy - 12, 22);
                CreateGui.blit(TEX, cx - 9, cy - 9, 32, 24, 16, 16);
                if (!this.scrollMode && this.hovered == UNEQUIP) {
                    slot(24, cx - 13, cy - 13, 24);
                    tip = TextFormatting.GOLD + "Unequip: " + this.mc.player.getHeldItemMainhand().getDisplayName();
                }
            }
        }
        if (tip != null) {
            int alpha = Math.min(255, (int) (fade * 255));
            if (alpha > 8) this.fontRenderer.drawString(tip, cx - this.fontRenderer.getStringWidth(tip) / 2, this.height - 72, 0xFFFFFF | alpha << 24);
        }
        GlStateManager.color(1, 1, 1, 1);
    }

    private void item(ItemStack s, int x, int y) {
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(s, x, y);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.enableBlend();
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        float hx = mx - this.width / 2F, hy = my - this.height / 2F;
        if (hx * hx + hy * hy > 150) return;
        this.scrollMode = true;
        int dir = wheel > 0 ? 1 : -1;
        this.scrollSlot = Math.floorMod(this.scrollSlot - dir, 8);
        for (int i = 0; i < 10; i++) {
            if ((this.state == State.SELECT_ITEM || this.state == State.SELECT_ITEM_UNEQUIP) && this.usable(this.scrollSlot)) break;
            if (this.state == State.SELECT_BOX && this.scrollSlot < this.boxes.size()) break;
            if (this.state == State.DETACH) break;
            this.scrollSlot = Math.floorMod(this.scrollSlot - dir, 8);
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        int sel = this.scrollMode ? this.scrollSlot : this.hovered;
        if (button == 0) {
            if (sel == DEPOSIT) { this.close(); return; }
            if (this.state == State.SELECT_BOX && sel >= 0 && sel < this.boxes.size()) {
                this.state = State.SELECT_ITEM;
                this.selected = this.boxes.get(sel);
                return;
            }
            if (this.state != State.SELECT_BOX && (sel == UNEQUIP || sel >= 0)) { this.close(); return; }
        }
        if (button == 1) {
            if (this.state == State.SELECT_ITEM && this.boxes.size() > 1) { this.state = State.SELECT_BOX; return; }
            if (this.state == State.SELECT_ITEM_UNEQUIP && sel == UNEQUIP) {
                CreateLegacyPacketManager.sendToServer(EquipmentPackets.TOOLBOX_EQUIP.create(this.selected.getPos(), sel, this.mc.player.inventory.currentItem));
                if (this.boxes.size() > 1) { this.state = State.SELECT_BOX; return; }
                this.closing = true;     // already sent
                this.close();
            }
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        for (int i = 0; i < 8; i++) {
            if (key != this.mc.gameSettings.keyBindsHotbar[i].getKeyCode()) continue;
            if ((this.state == State.SELECT_ITEM || this.state == State.SELECT_ITEM_UNEQUIP) && !this.usable(i)) return;
            if (this.state == State.SELECT_BOX && i >= this.boxes.size()) return;
            this.scrollMode = true;
            this.scrollSlot = i;
            this.mouseClicked(0, 0, 0);
            return;
        }
        super.keyTyped(c, key);
    }

    private void close() {
        this.act();
        if (this.mc.currentScreen == this) this.mc.displayGuiScreen(null);
    }

    /** Esc or another screen closing it acts the same */
    @Override
    public void onGuiClosed() { this.act(); }

    /** Create's removed(): act on whatever is selected as the menu closes (once) */
    private void act() {
        if (this.closing) return;
        this.closing = true;
        int sel = this.scrollMode ? this.scrollSlot : this.hovered;
        int hotbar = this.mc.player.inventory.currentItem;
        if (sel == DEPOSIT) {
            if (this.state == State.DETACH) return;
            if (this.state == State.SELECT_BOX) for (TileEntityToolbox b : this.boxes) CreateLegacyPacketManager.sendToServer(EquipmentPackets.TOOLBOX_DISPOSE.create(b.getPos()));
            else CreateLegacyPacketManager.sendToServer(EquipmentPackets.TOOLBOX_DISPOSE.create(this.selected.getPos()));
            return;
        }
        if (this.state == State.SELECT_BOX) return;
        if (this.state == State.DETACH) {
            if (sel == UNEQUIP) CreateLegacyPacketManager.sendToServer(EquipmentPackets.TOOLBOX_EQUIP.create(null, sel, hotbar));
            return;
        }
        if (sel == UNEQUIP) CreateLegacyPacketManager.sendToServer(EquipmentPackets.TOOLBOX_EQUIP.create(this.selected.getPos(), sel, hotbar));
        if (sel < 0 || !this.usable(sel)) return;
        CreateLegacyPacketManager.sendToServer(EquipmentPackets.TOOLBOX_EQUIP.create(this.selected.getPos(), sel, hotbar));
    }
}
