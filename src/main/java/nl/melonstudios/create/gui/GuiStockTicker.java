package nl.melonstudios.create.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.NoShadowFont;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.CreateLegacySPackets;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Stock Ticker order screen, ported from Create's StockKeeperRequestScreen (MIT, simibubi & contributors): window 226
 * wide and as tall as the screen allows (header 36 + n * 20 + footer 80), 9x? stock grid with Create's number font,
 * smooth-scrolling list with drag bar, search ("@mod", "#oredict"), 9-slot order shelf, address tag, Send arrow,
 * "Request Sent!" ribbon, and the stock keeper (a mob next to the ticker, or a blaze burner) drawn beside the window.
 * Art is our own (tools/gen_create_gui.py -> stock_keeper.png) at Create's AllGuiTextures coordinates.
 */
@SideOnly(Side.CLIENT)
public class GuiStockTicker extends GuiScreen {
    private static final ResourceLocation TEX = CreateGui.STOCK_KEEPER;
    private static final int HEADER_H = 36, BODY_H = 20, FOOTER_H = 80;
    private static final int COLS = 9, ROW_H = 20, COL_W = 20, W = 226;
    private static final Map<BlockPos, String> LAST_ADDRESS = new HashMap<>();

    private static final class Order {
        final ItemStack stack;
        int count;
        Order(ItemStack stack, int count) { this.stack = stack; this.count = count; }
    }

    private final BlockPos pos;
    private final String network;
    private List<ItemStack> stock;
    private final List<ItemStack> displayed = new ArrayList<>();
    private final List<Order> orders = new ArrayList<>();
    private GuiTextField search, address;
    private int left, top, H, itemsX, itemsY, orderY;
    private float scroll, prevScroll;
    private int scrollTarget;
    private boolean dragging;
    private int emptyTicks, successTicks;
    private WeakReference<EntityLivingBase> keeper = new WeakReference<>(null);
    private boolean blazeKeeper;

    private GuiStockTicker(BlockPos pos, String network, List<ItemStack> stock) {
        this.pos = pos; this.network = network; this.stock = stock;
        this.findKeeper();
    }

    public static void open(BlockPos pos, String network, List<ItemStack> stock) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen instanceof GuiStockTicker && ((GuiStockTicker) mc.currentScreen).pos.equals(pos)) {
            GuiStockTicker g = (GuiStockTicker) mc.currentScreen;
            g.stock = stock;
            g.refresh(false);
            g.revalidateOrders();
            return;
        }
        mc.displayGuiScreen(new GuiStockTicker(pos, network, stock));
    }

    /** Create looks for a mob seated beside the ticker (or one block lower), or a blaze burner beside it */
    private void findKeeper() {
        if (this.mc == null) this.mc = Minecraft.getMinecraft();
        if (this.mc.world == null) return;
        EntityLivingBase found = null;
        for (int yOffset = 0; yOffset <= 1; yOffset++) {
            for (EnumFacing side : EnumFacing.HORIZONTALS) {
                BlockPos seat = this.pos.down(yOffset).offset(side);
                for (EntityLivingBase e : this.mc.world.getEntitiesWithinAABB(EntityLivingBase.class, new AxisAlignedBB(seat))) {
                    if (e instanceof EntityPlayer || !e.isEntityAlive()) continue;
                    if (found == null || e.isRiding() && !found.isRiding()) found = e;   // seated keepers win, like Create
                }
                if (yOffset == 0 && this.mc.world.getBlockState(seat).getBlock() == BlockInit.BLAZE_BURNER) this.blazeKeeper = true;
            }
        }
        this.keeper = new WeakReference<>(found);
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        int h = this.height - 10;
        h -= Math.floorMod(h - HEADER_H - FOOTER_H, BODY_H);
        this.H = Math.max(HEADER_H + FOOTER_H + BODY_H * 2, Math.min(h, HEADER_H + FOOTER_H + BODY_H * 17));
        this.left = (this.width - W) / 2;
        this.top = (this.height - this.H) / 2;
        int x = this.left, y = this.top;
        this.itemsX = x + (W - COLS * COL_W) / 2 + 1;
        this.itemsY = y + 33;
        this.orderY = y + this.H - 72;

        boolean initial = this.search == null;
        String query = initial ? "" : this.search.getText();
        this.search = new GuiTextField(0, NoShadowFont.get(), x + 71, y + 22, 100, 9);
        this.search.setMaxStringLength(50);
        this.search.setEnableBackgroundDrawing(false);
        this.search.setTextColor(0x4A2D31);
        this.search.setText(query);

        String addr = initial ? LAST_ADDRESS.getOrDefault(this.pos, "") : this.address.getText();
        this.address = new GuiTextField(1, NoShadowFont.get(), x + 27, y + this.H - 36, 92, 10);
        this.address.setMaxStringLength(64);
        this.address.setEnableBackgroundDrawing(false);
        this.address.setTextColor(0x714A40);
        this.address.setText(addr);

        this.refresh(initial);
        if (initial) playUiSound(SoundEvents.BLOCK_WOOD_HIT, 0.5F, 1.5F);
    }

    @Override
    public void onGuiClosed() {
        Keyboard.enableRepeatEvents(false);
        LAST_ADDRESS.put(this.pos, this.address.getText());
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    // ---------------------------------------------------------------- data

    private void refresh(boolean scrollBackUp) {
        if (scrollBackUp) { this.scroll = this.prevScroll = 0; this.scrollTarget = 0; }
        this.displayed.clear();
        String q = this.search == null ? "" : this.search.getText();
        boolean mod = q.startsWith("@"), tag = q.startsWith("#");
        if (mod || tag) q = q.substring(1);
        String value = q.toLowerCase(Locale.ROOT);
        for (ItemStack s : this.stock) {
            if (value.trim().isEmpty() && !mod && !tag) { this.displayed.add(s); continue; }
            ResourceLocation id = s.getItem().getRegistryName();
            if (mod) { if (id != null && id.getResourceDomain().contains(value)) this.displayed.add(s); continue; }
            if (tag) {   // 1.12 has no item tags: the ore dictionary is the closest thing
                for (int oid : OreDictionary.getOreIDs(s))
                    if (OreDictionary.getOreName(oid).toLowerCase(Locale.ROOT).contains(value)) { this.displayed.add(s); break; }
                continue;
            }
            if (s.getDisplayName().toLowerCase(Locale.ROOT).contains(value) || id != null && id.getResourcePath().contains(value))
                this.displayed.add(s);
        }
        this.clampScroll();
    }

    private void revalidateOrders() {
        for (int i = this.orders.size() - 1; i >= 0; i--) {
            Order o = this.orders.get(i);
            o.count = Math.min(o.count, this.stockOf(o.stack));
            if (o.count <= 0) this.orders.remove(i);
        }
    }

    private static boolean same(ItemStack a, ItemStack b) { return ItemStack.areItemsEqual(a, b) && ItemStack.areItemStackTagsEqual(a, b); }

    private int stockOf(ItemStack stack) {
        for (ItemStack s : this.stock) if (same(s, stack)) return s.getCount();
        return 0;
    }

    private Order orderFor(ItemStack stack) {
        for (Order o : this.orders) if (same(o.stack, stack)) return o;
        return null;
    }

    private int maxScroll() {
        int visibleHeight = this.H - 84;
        int totalRows = 2;
        if (!this.displayed.isEmpty()) totalRows += 1 + (this.displayed.size() + COLS - 1) / COLS;
        return Math.max(0, (totalRows * ROW_H - visibleHeight + 50) / ROW_H);
    }

    private void clampScroll() {
        int max = this.maxScroll();
        if (this.scrollTarget > max) { this.scrollTarget = max; this.scroll = this.prevScroll = max; }
    }

    private boolean scrollSettled() { return Math.abs(this.scroll - this.scrollTarget) < 1 / 16F; }

    /** @return {-1, col} order shelf, {0, index} stock grid, or null */
    private int[] hoveredSlot(int mx, int my) {
        mx += 1;
        if (mx < this.itemsX || mx >= this.itemsX + COLS * COL_W) return null;
        int col = (mx - this.itemsX) / COL_W;
        if (my >= this.orderY && my < this.orderY + ROW_H)
            return col < this.orders.size() ? new int[]{-1, col} : null;
        if (my < this.top + 16 || my > this.top + this.H - 80 || !this.scrollSettled()) return null;
        int row = MathHelper.floor((my - this.itemsY - 4) / (float) ROW_H + this.scrollTarget);
        int slot = row * COLS + col;
        return slot >= 0 && slot < this.displayed.size() ? new int[]{0, slot} : null;
    }

    private boolean confirmHovered(int mx, int my) {
        int cx = this.left + 143, cy = this.top + this.H - 39;
        return mx >= cx && mx < cx + 78 && my >= cy && my < cy + 18;
    }

    // ---------------------------------------------------------------- render

    @Override
    public void updateScreen() {
        this.search.updateCursorCounter();
        this.address.updateCursorCounter();
        this.emptyTicks = this.displayed.isEmpty() ? this.emptyTicks + 1 : 0;
        this.successTicks = this.successTicks > 0 && this.orders.isEmpty() ? this.successTicks + 1 : 0;
        this.prevScroll = this.scroll;                       // Create: LerpedFloat chasing at 0.5, EXP
        this.scroll += (this.scrollTarget - this.scroll) * (this.dragging ? 0.8F : 0.5F);
        if (Math.abs(this.scroll - this.scrollTarget) < 1 / 16F) this.scroll = this.scrollTarget;
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        int x = this.left, y = this.top;
        float currentScroll = this.prevScroll + (this.scroll - this.prevScroll) * pt;
        int[] hovered = this.hoveredSlot(mx, my);

        // window: header, body slices, footer (drawn 15px left of the window like Create)
        int by = y;
        CreateGui.blit(TEX, x - 15, by, 0, 0, 256, HEADER_H);
        by += HEADER_H;
        for (int i = 0; i < (this.H - HEADER_H - FOOTER_H) / BODY_H; i++, by += BODY_H) CreateGui.blit(TEX, x - 15, by, 0, 48, 256, BODY_H);
        CreateGui.blit(TEX, x - 15, by, 0, 80, 256, FOOTER_H);

        if (this.address.getText().trim().isEmpty() && !this.address.isFocused())
            this.fontRenderer.drawString(TextFormatting.ITALIC + "Package Address", this.address.x, this.address.y, 0xCDBCA8);

        this.renderKeeper(mx, my);

        // ordered items on the shelf
        for (int i = 0; i < this.orders.size() && i < COLS; i++) {
            Order o = this.orders.get(i);
            this.renderItemEntry(o.stack, o.count, hovered != null && hovered[0] == -1 && hovered[1] == i, true, this.itemsX + i * COL_W, this.orderY);
        }

        boolean justSent = this.orders.isEmpty() && this.successTicks > 0;
        if (this.confirmHovered(mx, my) && !justSent) CreateGui.blit(TEX, x + W - 81, y + this.H - 41, 55, 200, 80, 20);

        String title = "Stock Keeper";
        this.fontRenderer.drawString(title, x + W / 2 - this.fontRenderer.getStringWidth(title) / 2, y + 4, 0x714A40);

        String send = "Send";
        int sendX = x + W - 42 - this.fontRenderer.getStringWidth(send) / 2, sendY = y + this.H - 35;
        if (justSent) {
            float a = MathHelper.clamp((this.successTicks + pt - 5F) / 5F, 0F, 1F);
            if (this.successTicks < 10) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(a * a * 50, 0, 0);
                drawFaded(send, sendX, sendY, 0x252525, 1 - a * a);
                GlStateManager.popMatrix();
            }
            String msg = "Request Sent!";
            float alpha = MathHelper.clamp((this.successTicks + pt - 10F) / 5F, 0F, 1F);
            int mw = this.fontRenderer.getStringWidth(msg);
            int msgX = x + W / 2 - (mw + 10) / 2, msgY = this.orderY + 5;
            if (alpha > 0) {
                CreateGui.blit(TEX, msgX - 8, msgY - 4, 64, 228, 8, 16);
                Gui.drawScaledCustomSizeModalRect(msgX, msgY - 4, 73, 228, 1, 16, mw + 14, 16, 256, 256);
                CreateGui.blit(TEX, msgX + mw + 10, msgY - 4, 75, 228, 8, 16);
                drawFaded(msg, msgX + 5, msgY, 0x8C5D4B, alpha);
            }
        } else this.fontRenderer.drawString(send, sendX, sendY, 0x252525);

        // scrolling item window
        int winX = x + 21, winX2 = winX + 184, winY = y + 17, winY2 = y + this.H - 80;
        this.scissor(winX - 5, winY, winX2 + 10, winY2);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, -currentScroll * ROW_H, 0);
        for (int sliceY = -2; sliceY < this.maxScroll() * ROW_H + this.H - 72; sliceY += 20) {
            if (sliceY - currentScroll * ROW_H < -20 || sliceY - currentScroll * ROW_H > this.H - 72) continue;
            CreateGui.blit(TEX, x + 22, y + sliceY + 18, 37, 48, 182, 20);
        }
        CreateGui.blit(TEX, x + 42, this.search.y - 5, 57, 17, 142, 18);
        this.search.drawTextBox();
        if (this.search.getText().trim().isEmpty() && !this.search.isFocused()) {
            String hint = "Search Items";
            this.fontRenderer.drawString(hint, x + W / 2 - this.fontRenderer.getStringWidth(hint) / 2, this.search.y, 0x4A2D31);
        }
        if (this.displayed.isEmpty()) {
            float alpha = MathHelper.clamp((this.emptyTicks - 10F) / 5F, 0F, 1F);
            String msg = this.stock.isEmpty() ? "Linked Inventories are Empty" : "No matching items found";
            List<String> split = this.fontRenderer.listFormattedStringToWidth(msg, 160);
            for (int i = 0; i < split.size(); i++) {
                String line = split.get(i);
                int lx = x + W / 2 - this.fontRenderer.getStringWidth(line) / 2, ly = this.itemsY + 20 + i * (this.fontRenderer.FONT_HEIGHT + 1);
                drawFaded(line, lx + 1, ly + 1, 0x4A2D31, alpha);
                drawFaded(line, lx, ly, 0xF8F8EC, alpha);
            }
        }
        for (int i = 0; i < this.displayed.size(); i++) {
            int pY = this.itemsY + 4 + (i / COLS) * ROW_H;
            float cullY = pY - currentScroll * ROW_H;
            if (cullY < y) continue;
            if (cullY > y + this.H - 72) break;
            ItemStack s = this.displayed.get(i);
            this.renderItemEntry(s, s.getCount(), hovered != null && hovered[0] == 0 && hovered[1] == i, false, this.itemsX + (i % COLS) * COL_W, pY);
        }
        GlStateManager.popMatrix();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);

        // scroll bar
        int windowH = this.H - 92, totalH = this.maxScroll() * ROW_H + windowH;
        int barSize = Math.max(5, MathHelper.floor((float) windowH / totalH * (windowH - 2)));
        if (barSize < windowH - 2) {
            int barX = this.itemsX + COLS * COL_W, barY = y + 15;
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, (currentScroll * ROW_H) / totalH * (windowH - 2), 0);
            this.mc.getTextureManager().bindTexture(TEX);
            Gui.drawScaledCustomSizeModalRect(barX, barY, 219, 196, 5, 1, 5, barSize, 256, 256);
            CreateGui.blit(TEX, barX, barY, 219, 192, 5, 4);
            if (barSize > 16) CreateGui.blit(TEX, barX, barY + barSize / 2 - 4, 219, 197, 5, 9);
            CreateGui.blit(TEX, barX, barY + barSize - 5, 219, 207, 5, 5);
            GlStateManager.popMatrix();
        }

        super.drawScreen(mx, my, pt);

        // tooltips
        if (hovered != null) {
            ItemStack s = hovered[0] == -1 ? this.orders.get(hovered[1]).stack : this.displayed.get(hovered[1]);
            this.renderToolTip(s, mx, my);
        } else if (this.address.getText().trim().isEmpty() && !this.address.isFocused() && this.overField(this.address, mx, my)) {
            CreateGui.tooltip(this, Arrays.asList(TextFormatting.BLUE + "Send items to...",
                    TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + "Left-Click to Edit"), mx, my);
        } else if (my >= y && my < y + 14 && Math.abs(mx - (x + W / 2)) < 40) {
            CreateGui.tooltip(this, Arrays.asList("Stock Network", TextFormatting.GRAY + this.network,
                    TextFormatting.DARK_GRAY + "" + TextFormatting.ITALIC + "Set by a sign on the Stock Ticker"), mx, my);
        }
    }

    private void drawFaded(String s, int x, int y, int rgb, float alpha) {
        int a = (int) (alpha * 255);
        if (a < 5) return;                    // FontRenderer treats alpha < 4 as opaque
        GlStateManager.enableBlend();
        this.fontRenderer.drawString(s, x, y, (a << 24) | (rgb & 0xFFFFFF));
    }

    private void renderKeeper(int mx, int my) {
        int x = this.left, y = this.top;
        EntityLivingBase k = this.keeper.get();
        if (k != null && k.isEntityAlive()) {
            int sizeOffset = (int) (Math.max(0, k.width - 1) * 50);
            int sizeOffsetY = (int) (Math.max(0, k.height - 1) * 25);
            int ex = x - 35 - sizeOffset, ey = y + this.H - 47 - sizeOffsetY;   // Create's entity centre
            int feet = ey + (int) (k.height * 25);
            int lookY = MathHelper.clamp(my, ey - 50, ey + 10);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, 0, 50);
            GuiInventory.drawEntityOnScreen(ex, feet, 50, ex - mx, feet - k.getEyeHeight() * 50 - lookY, k);
            GlStateManager.popMatrix();
        } else if (this.blazeKeeper) {
            CreateGui.bigItem(new ItemStack(BlockInit.BLAZE_BURNER), x - 35 - 24, y + this.H - 43 - 40, 3F);
        }
    }

    /** Create's renderItemEntry: slot, item (grows a little on hover), durability bar, count in the number font */
    private void renderItemEntry(ItemStack stack, int count, boolean hovered, boolean isOrder, int px, int py) {
        int custom = count;
        if (!isOrder) {
            Order o = this.orderFor(stack);
            if (o != null) custom -= o.count;
            custom = Math.max(0, custom);
            CreateGui.blit(TEX, px, py, 32, 200, 18, 18);
        }
        if (custom == 0) return;
        ItemStack shown = stack.copy();
        shown.setCount(1);
        GlStateManager.pushMatrix();
        float s = hovered ? 1.075F : 1F;
        GlStateManager.translate(px + 1 + 8, py + 1 + 8, 0);
        GlStateManager.scale(s, s, 1);
        GlStateManager.translate(-8, -8, 0);
        RenderHelper.enableGUIStandardItemLighting();
        this.itemRender.renderItemAndEffectIntoGUI(shown, 0, 0);
        this.itemRender.renderItemOverlayIntoGUI(this.fontRenderer, shown, 0, 0, "");
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        if (custom > 1) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(px, py, 200);
            this.drawItemCount(custom);
            GlStateManager.popMatrix();
        }
    }

    /** Create's drawItemCount with its NUMBERS strip: " 7", "64", "999", "1.5k", "12k", "3m" */
    private void drawItemCount(int count) {
        String text = count >= 1000000 ? (count / 1000000) + "m"
                : count >= 10000 ? (count / 1000) + "k"
                : count >= 1000 ? ((count * 10) / 1000) / 10F + "k"
                : count >= 100 ? count + "" : " " + count;
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        int x = (int) Math.floor(-text.length() * 2.5);
        for (char c : text.toCharArray()) {
            int xOffset = (c - '0') * 6, w = 5;
            switch (c) {
                case ' ': x += 4; continue;
                case '.': w = 3; xOffset = 60; break;
                case 'k': xOffset = 64; break;
                case 'm': w = 7; xOffset = 70; break;
                case '+': w = 9; xOffset = 84; break;
                default: break;
            }
            CreateGui.blit(TEX, 14 + x, 10, 48 + xOffset, 176, w, 8);
            x += w - 1;
        }
        GlStateManager.enableDepth();
    }

    private void scissor(int x1, int y1, int x2, int y2) {
        ScaledResolution sr = new ScaledResolution(this.mc);
        int f = sr.getScaleFactor();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x1 * f, this.mc.displayHeight - y2 * f, Math.max(0, x2 - x1) * f, Math.max(0, y2 - y1) * f);
    }

    private boolean overField(GuiTextField f, int mx, int my) { return mx >= f.x && mx < f.x + f.getWidth() && my >= f.y && my < f.y + 10; }

    // ---------------------------------------------------------------- input

    private static void playUiSound(SoundEvent sound, float volume, float pitch) {
        Minecraft.getMinecraft().getSoundHandler().playSound(new PositionedSoundRecord(sound.getSoundName(), SoundCategory.MASTER,
                volume, pitch, false, 0, ISound.AttenuationType.NONE, 0F, 0F, 0F));
    }

    private void addedSound() { playUiSound(SoundEvents.BLOCK_CLOTH_STEP, 0.75F, 1.2F); playUiSound(SoundEvents.BLOCK_WOOD_STEP, 0.75F, 0.8F); }

    private void removedSound() { playUiSound(SoundEvents.BLOCK_CLOTH_STEP, 0.75F, 1.8F); playUiSound(SoundEvents.BLOCK_WOOD_STEP, 0.75F, 1.8F); }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        boolean lmb = button == 0, rmb = button == 1;
        boolean searchUsable = this.scrollTarget == 0;

        if (rmb && searchUsable && this.overField(this.search, mx, my)) {     // right-click clears the search
            this.search.setText("");
            this.search.setFocused(true);
            this.refresh(true);
            return;
        }
        if (this.address.mouseClicked(mx, my, button) && this.address.isFocused()) { this.search.setFocused(false); return; }
        if (searchUsable && this.search.mouseClicked(mx, my, button) && this.search.isFocused()) return;
        this.search.setFocused(false);

        int barX = this.itemsX + COLS * COL_W - 1;
        if (this.maxScroll() > 0 && lmb && mx > barX && mx <= barX + 8 && my > this.top + 15 && my < this.top + this.H - 82) {
            this.dragging = true;
            return;
        }
        if (lmb && this.confirmHovered(mx, my)) {
            this.sendIt();
            playUiSound(SoundEvents.UI_BUTTON_CLICK, 1F, 1F);
            return;
        }

        int[] hovered = this.hoveredSlot(mx, my);
        if (hovered == null || !lmb && !rmb) { super.mouseClicked(mx, my, button); return; }

        boolean orderClicked = hovered[0] == -1;
        ItemStack stack = orderClicked ? this.orders.get(hovered[1]).stack : this.displayed.get(hovered[1]);
        int transfer = isShiftKeyDown() ? stack.getMaxStackSize() : isCtrlKeyDown() ? 10 : 1;
        Order existing = this.orderFor(stack);
        if (existing == null) {
            if (this.orders.size() >= COLS || rmb) return;
            this.orders.add(existing = new Order(stack.copy(), 0));
            this.addedSound();
        }
        int current = existing.count;
        if (rmb || orderClicked) {
            existing.count = current - transfer;
            if (existing.count <= 0) { this.orders.remove(existing); this.removedSound(); }
            return;
        }
        existing.count = current + Math.min(transfer, this.stockOf(stack) - current);
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long time) {
        if (button != 0 || !this.dragging) { super.mouseClickMove(mx, my, button, time); return; }
        int windowH = this.H - 92, totalH = this.maxScroll() * ROW_H + windowH;
        int barSize = Math.max(5, MathHelper.floor((float) windowH / totalH * (windowH - 2)));
        if (barSize >= windowH - 2) return;
        double target = (my - this.top - 15 - barSize / 2.0) * totalH / (windowH - 2) / ROW_H;
        this.scrollTarget = MathHelper.clamp((int) Math.round(target), 0, this.maxScroll());
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        if (state == 0) this.dragging = false;
        super.mouseReleased(mx, my, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth;
        int my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        int[] hovered = this.hoveredSlot(mx, my);
        int max = this.maxScroll();

        if (hovered == null || hovered[0] >= 0 && !isShiftKeyDown() && max != 0) {
            this.scrollTarget = MathHelper.clamp(this.scrollTarget + (wheel > 0 ? -1 : 1), 0, max);
            return;
        }
        boolean orderHovered = hovered[0] == -1;
        ItemStack stack = orderHovered ? this.orders.get(hovered[1]).stack : this.displayed.get(hovered[1]);
        boolean remove = wheel < 0;
        int transfer = isCtrlKeyDown() ? 10 : 1;
        Order existing = this.orderFor(stack);
        if (existing == null) {
            if (this.orders.size() >= COLS || remove) return;
            this.orders.add(existing = new Order(stack.copy(), 0));
            this.addedSound();
        }
        int current = existing.count;
        if (remove) {
            existing.count = current - transfer;
            if (existing.count <= 0) { this.orders.remove(existing); this.removedSound(); }
            else if (existing.count != current) playUiSound(SoundEvents.BLOCK_NOTE_HAT, 0.25F, 1.2F);
            return;
        }
        existing.count = current + Math.min(transfer, this.stockOf(stack) - current);
        if (existing.count != current && current != 0) playUiSound(SoundEvents.BLOCK_NOTE_HAT, 0.25F, 1.2F);
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (!this.address.isFocused() && !this.search.isFocused() && key == this.mc.gameSettings.keyBindChat.getKeyCode()) {
            this.search.setFocused(true);
            this.scrollTarget = 0;
            return;
        }
        if (key == Keyboard.KEY_RETURN && this.search.isFocused()) { this.search.setFocused(false); return; }
        if (key == Keyboard.KEY_RETURN && isShiftKeyDown()) { this.sendIt(); return; }
        if (this.address.isFocused() && this.address.textboxKeyTyped(c, key)) return;
        String before = this.search.getText();
        if (this.search.textboxKeyTyped(c, key)) {
            if (!before.equals(this.search.getText())) this.refresh(true);
            return;
        }
        if (key == Keyboard.KEY_ESCAPE || !this.search.isFocused() && !this.address.isFocused()) super.keyTyped(c, key);
    }

    private void sendIt() {
        this.revalidateOrders();
        if (this.orders.isEmpty()) return;
        List<ItemStack> order = new ArrayList<>();
        for (Order o : this.orders) { ItemStack s = o.stack.copy(); s.setCount(o.count); order.add(s); }
        String addr = this.address.getText().trim();
        LAST_ADDRESS.put(this.pos, addr);
        CreateLegacyPacketManager.sendToServer(CreateLegacySPackets.STOCK_ORDER.create(this.pos, addr, order));
        this.orders.clear();
        this.successTicks = 1;
    }
}
