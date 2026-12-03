package nl.melonstudios.create.gui.style;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.List;

/**
 * Create-style GUI drawing for 1.12 (requested feature). Textures are our own
 * pixel art (Create's are All Rights Reserved) laid out at Create's AllGuiTextures coordinates, see tools/gen_create_gui.py.
 */
@SideOnly(Side.CLIENT)
public final class CreateGui {
    public static final ResourceLocation SEQUENCER = tex("sequencer"), WIDGETS = tex("widgets"), ICONS = tex("icons");
    /** Stock Keeper request screen sheet, laid out at Create's STOCK_KEEPER_* coordinates (own art) */
    public static final ResourceLocation STOCK_KEEPER = tex("stock_keeper");

    /** Create's title colour on brass bars */
    public static final int TITLE = 0x592424;
    /** Create's label colour on grey plates */
    public static final int LABEL = 0xFFFFEE;

    // icon indexes in icons.png (see icons.txt)
    public static final int I_CONFIRM = 0, I_ADD = 1, I_TRASH = 2, I_LEFT = 3, I_RIGHT = 4, I_UP = 5, I_DOWN = 6,
            I_PLAY = 7, I_PAUSE = 8, I_CYCLE = 9, I_CLOSE = 10, I_DUPLICATE = 11;
    /** Create's I_PRIORITY_VERY_HIGH / I_PRIORITY_LOW (schedule reset / skip) */
    public static final int I_PRIORITY_VERY_HIGH = 12, I_PRIORITY_LOW = 13;

    /** Train Schedule sheets at Create's SCHEDULE_* / SCHEDULE_EDITOR coordinates (own art) */
    public static final ResourceLocation SCHEDULE = tex("schedule"), SCHEDULE_2 = tex("schedule_2");
    /** Create's title colour on grey bars (schedule, editor) */
    public static final int TITLE_GREY = 0x505050;

    /** Create's UIRenderHelper.drawStretched: stretch the (u, v, uw, vh) region over (x, y, w, h) */
    public static void stretch(ResourceLocation t, int x, int y, int w, int h, int u, int v, int uw, int vh) {
        if (w <= 0 || h <= 0) return;
        Minecraft.getMinecraft().getTextureManager().bindTexture(t);
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.enableBlend();
        Gui.drawScaledCustomSizeModalRect(x, y, u, v, uw, vh, w, h, 256, 256);
    }

    private CreateGui() { }

    public static ResourceLocation tex(String name) { return new ResourceLocation("create", "textures/gui/" + name + ".png"); }

    public static void blit(ResourceLocation t, int x, int y, int u, int v, int w, int h) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(t);
        GlStateManager.color(1F, 1F, 1F, 1F);
        GlStateManager.enableBlend();
        Gui.drawModalRectWithCustomSizedTexture(x, y, u, v, w, h, 256, 256);
    }

    public static void icon(int index, int x, int y) { blit(ICONS, x, y, (index % 16) * 16, (index / 16) * 16, 16, 16); }

    /** Create's 18x18 icon button: state 0 normal, 1 hover, 2 pressed, 3 locked, 4 green */
    public static void button(int state, int x, int y) { blit(WIDGETS, x, y, state * 18, 0, 18, 18); }

    /** a big 3D item beside a window, like Create's GuiGameElement at scale 5 */
    public static void bigItem(ItemStack stack, int x, int y, float scale) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 100);
        GlStateManager.scale(scale, scale, scale);
        RenderHelper.enableGUIStandardItemLighting();
        Minecraft.getMinecraft().getRenderItem().renderItemAndEffectIntoGUI(stack, 0, 0);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }

    /** Create-style tooltip: first line title (white), then the rest */
    public static void tooltip(GuiScreen screen, List<String> lines, int mx, int my) {
        if (lines.isEmpty()) return;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        net.minecraftforge.fml.client.config.GuiUtils.drawHoveringText(lines, mx, my, screen.width, screen.height, -1,
                Minecraft.getMinecraft().fontRenderer);
        GlStateManager.popMatrix();
        GlStateManager.disableLighting();
    }

    // ---- Ponder screen (ponder.png icons, see tools/gen_create_gui.py gen_ponder) ----
    public static final ResourceLocation PONDER = tex("ponder");
    public static final int P_IDENTIFY = 0, P_LEFT = 1, P_CLOSE = 2, P_RIGHT = 3, P_REPLAY = 4, P_SLOW = 5;

    /** 16x16 icon from any 16-wide icon sheet, with alpha (for fading UIs) */
    public static void icon(ResourceLocation sheet, int index, int x, int y, float alpha) {
        Minecraft.getMinecraft().getTextureManager().bindTexture(sheet);
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, alpha);
        Gui.drawModalRectWithCustomSizedTexture(x, y, (index % 16) * 16, (index / 16) * 16, 16, 16, 256, 256);
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    // ---- Linked Controller / Filter screens (own art at Create's AllGuiTextures coordinates, tools/gen_create_gui.py) ----
    /** LINKED_CONTROLLER (0,0 179x109) */
    public static final ResourceLocation LINKED_CONTROLLER = tex("linked_controller");
    /** FILTER (0,0 214x99) and ATTRIBUTE_FILTER (0,99 241x85) */
    public static final ResourceLocation FILTERS = tex("filters");
    /** Create's PLAYER_INVENTORY panel (176x108): slots at (8,18), hotbar at y 76 */
    public static final ResourceLocation PLAYER_INVENTORY = tex("player_inventory");
    public static final int I_WHITELIST = 15, I_BLACKLIST = 16, I_RESPECT_NBT = 17, I_IGNORE_NBT = 18,
            I_WHITELIST_OR = 19, I_WHITELIST_AND = 20, I_WHITELIST_NOT = 21, I_ADD_INVERTED = 22;
    /** factory gauge screen: Create's I_MOVE_GAUGE and I_3x3 (own pixels) */
    public static final int I_MOVE_GAUGE = 23, I_3X3 = 24;
}
