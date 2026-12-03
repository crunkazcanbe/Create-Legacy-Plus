package nl.melonstudios.ponder.scene;

import com.melonstudios.melonlib.misc.Localizer;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.BlockRendererDispatcher;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.client.config.GuiUtils;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.ponder.PonderContainer;
import nl.melonstudios.ponder.PonderRegistry;
import nl.melonstudios.ponder.plan.IPonderAction;
import nl.melonstudios.ponder.plan.action.ActionAddTooltip;
import nl.melonstudios.ponder.plan.action.ActionSetSubject;
import nl.melonstudios.ponder.world.RenderWorldPonder;
import nl.melonstudios.ponder.world.WorldPonder;
import org.lwjgl.BufferUtils;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.vector.Matrix4f;
import org.lwjgl.util.vector.Vector3f;

import javax.annotation.ParametersAreNonnullByDefault;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * The Ponder scene viewer, laid out like Create's / Ponder's PonderUI (Ponder & Create are MIT, (c) the Create Team):
 * item box + "Pondering about..." header with streak, keyframed progress bar at y 63, the bottom row
 * [Q identify] [A prev] [E close] [D next] [S replay] + comfy reading, hover labels under the buttons, dark text windows
 * with a pointer line, fade in/out. Drawing is ours (code-drawn boxes, icons from tools/gen_create_gui.py gen_ponder).
 */
@SideOnly(Side.CLIENT)
public class GuiPonder extends GuiScreen {
    public static final boolean USE_RENDER_LISTS = true;

    // Ponder theme colours (catnip Theme, MIT)
    private static final int BG_TRANSPARENT = 0xdd000000, BG_FLAT = 0xff000000;
    private static final int IDLE_A = 0x40ffeedd, IDLE_B = 0x20ffeedd, HOVER_A = 0x70ffffff, HOVER_B = 0x30ffffff;
    private static final int BTN_IDLE_A = 0x60c0c0ff, BTN_IDLE_B = 0x30c0c0ff, BTN_HOVER_A = 0xf0c0c0ff, BTN_HOVER_B = 0xa0c0c0ff;
    private static final int BTN_CLICK_A = 0xffffffff, BTN_CLICK_B = 0xddffffff, BTN_OFF_A = 0x80909090, BTN_OFF_B = 0x20909090;
    private static final int PROGRESS_A = 0x80ffeedd, PROGRESS_B = 0x50ffeedd, WINDOW_A = 0x607a6000, WINDOW_B = 0x207a6000;
    private static final int TEXT = 0xeeeeee, TEXT_DARKER = 0xa3a3a3, STREAK = 0x101010;
    private static final int FADE_TICKS = 5;

    /** Ponder's "Comfy Reading": scene runs at half speed while text is shown (kept across ponders) */
    private static boolean comfyReading = false;

    private final Matrix4f matrix = new Matrix4f();
    private final FloatBuffer buf = BufferUtils.createFloatBuffer(16);
    private final Vector3f vec = new Vector3f();
    private final GuiScreen parent;
    private final WorldPonder ponder;
    private final ItemStack stack;

    private final List<Long> keyframes = new ArrayList<>();
    private final List<Long> chapters = new ArrayList<>();
    private long totalTime = 1;
    private final List<PButton> buttons = new ArrayList<>();
    private PButton identify, left, close, right, replay, slow;
    private boolean identifyMode;
    private float frozenPt = 1F;
    private int uiTicks, slowCounter;
    private long seekTicks;
    private BlockPos picked;

    public GuiPonder(GuiScreen parent, WorldPonder ponder) {
        this(parent, ponder, ItemStack.EMPTY);
    }

    public GuiPonder(GuiScreen parent, WorldPonder ponder, ItemStack stack) {
        this.parent = parent;
        this.ponder = Objects.requireNonNull(ponder);
        this.stack = stack;
        System.err.println("The continuous stream of OpenGL errors is suppressed while this GUI is open");
        TreeSet<Long> keys = new TreeSet<>(), chap = new TreeSet<>();
        long end = ponder.plan.lastPlanTimestamp;
        for (Map.Entry<Long, List<IPonderAction>> e : ponder.plan.timePlan.entrySet()) {
            for (IPonderAction a : e.getValue()) {
                if (a instanceof ActionAddTooltip) {
                    keys.add(e.getKey());
                    end = Math.max(end, ((ActionAddTooltip) a).getExpiresAt());
                }
                if (a instanceof ActionSetSubject && e.getKey() > 0) chap.add(e.getKey());
            }
        }
        this.keyframes.addAll(keys);
        this.chapters.add(0L);
        this.chapters.addAll(chap);
        this.totalTime = Math.max(1, end);
    }

    /** opens the ponder for a stack on top of the current screen (Hold [W] / the old W press) */
    public static void open(ItemStack stack) {
        PonderContainer container = PonderRegistry.getPonder(stack);
        if (container == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        mc.displayGuiScreen(new GuiPonder(mc.currentScreen, new WorldPonder(container, mc.mcProfiler), stack.copy()));
    }

    private long time() {
        return Math.max(0, this.ponder.getTotalWorldTime());
    }

    // region layout + input

    @Override
    public void initGui() {
        if (!this.initialized) {
            this.ponder.initialize();
            RenderWorldPonder.reserve(this.ponder);
            this.initialized = true;
            for (long i = 0; i < this.seekTicks; i++) this.tickScene();
            this.seekTicks = 0;
        }
        // PonderUI.init: bottom row centred on (width - 20) / 2, spacing 8
        GameSettings gs = this.mc.gameSettings;
        int spacing = 8, bY = this.height - 20 - 31, bX = (this.width - 20) / 2 - (70 + 2 * spacing);
        this.buttons.clear();
        this.identify = this.add(new PButton(bX, bY, CreateGui.P_IDENTIFY, gs.keyBindDrop, "ponder.ui.identify", this::toggleIdentify));
        bX += 50 + spacing;
        this.left = this.add(new PButton(bX, bY, CreateGui.P_LEFT, gs.keyBindLeft, "ponder.ui.previous", () -> this.chapter(-1)));
        bX += 20 + spacing;
        this.close = this.add(new PButton(bX, bY, CreateGui.P_CLOSE, gs.keyBindInventory, "ponder.ui.close", this::exit));
        bX += 20 + spacing;
        this.right = this.add(new PButton(bX, bY, CreateGui.P_RIGHT, gs.keyBindRight, "ponder.ui.next", () -> this.chapter(1)));
        bX += 50 + spacing;
        this.replay = this.add(new PButton(bX, bY, CreateGui.P_REPLAY, gs.keyBindBack, "ponder.ui.replay", () -> this.restart(0)));
        this.slow = this.add(new PButton(this.width - 20 - 31, bY, CreateGui.P_SLOW, null, "ponder.ui.slow_text",
                () -> comfyReading = !comfyReading));
    }

    private PButton add(PButton b) {
        this.buttons.add(b);
        return b;
    }

    private int chapterIndex() {
        int idx = 0;
        for (int i = 0; i < this.chapters.size(); i++) if (this.chapters.get(i) < this.time()) idx = i;
        return idx;
    }

    private void chapter(int dir) {
        int target = this.chapterIndex() + dir;
        if (target < 0 || target >= this.chapters.size()) return;
        long t = this.chapters.get(target);
        this.restart(t == 0 ? 0 : t + 1);
    }

    /** Ponder's replay / seek: a fresh scene fast-forwarded by {@code ticks} (actions at tick t apply on tick t + 1) */
    private void restart(long ticks) {
        GuiPonder next = new GuiPonder(this.parent, new WorldPonder(this.ponder.container, this.mc.mcProfiler), this.stack);
        next.seekTicks = ticks;
        this.mc.displayGuiScreen(next);
    }

    private void toggleIdentify() {
        this.identifyMode = !this.identifyMode;
        this.picked = null;
    }

    private void exit() {
        this.mc.displayGuiScreen(this.parent);
        if (this.mc.currentScreen == null) this.mc.setIngameFocus();
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int mouseButton) {
        if (mouseButton != 0) return;
        for (PButton b : this.buttons) {
            if (b.visible() && b.hovered(mouseX, mouseY)) {
                b.press();
                return;
            }
        }
        if (this.overProgress(mouseX, mouseY)) {
            int k = this.hoveredKeyframe(mouseX);
            this.restart(k < 0 ? 0 : this.keyframes.get(k) + 1);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            this.exit();
            return;
        }
        for (PButton b : this.buttons) {
            if (b.key != null && b.key.getKeyCode() == keyCode && b.visible()) {
                b.press();
                return;
            }
        }
    }

    @Override
    public void updateScreen() {
        this.uiTicks++;
        for (PButton b : this.buttons) if (b.flash > 0) b.flash--;
        if (this.identifyMode) return;
        if (comfyReading && !this.ponder.displayedTooltips.isEmpty() && ++this.slowCounter < 2) return;
        this.slowCounter = 0;
        this.tickScene();
    }

    /** one scene tick (Create's MixinGuiPonder ticks the contraptions after this) */
    public void tickScene() {
        this.ponder.tick();
    }

    @Override
    public void onGuiClosed() {
        RenderWorldPonder.delete();
        this.initialized = false;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    // endregion

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        float pt = partialTicks;
        if (this.identifyMode) pt = this.frozenPt;
        else if (comfyReading && !this.ponder.displayedTooltips.isEmpty()) pt = (this.slowCounter + partialTicks) / 2F;
        this.frozenPt = pt;
        float fade = MathHelper.clamp((this.uiTicks + partialTicks) / 8F, 0F, 1F);

        this.drawGradientRect(0, 0, this.width, this.height, BG_TRANSPARENT, BG_TRANSPARENT);
        if (!USE_RENDER_LISTS) return;
        this.renderScene(pt);
        this.matrix.load(this.buf);
        this.buf.clear();
        GlStateManager.depthFunc(GL11.GL_LEQUAL);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.color(1F, 1F, 1F, 1F);
        // scene fades in from black (PonderUI's transition)
        if (fade < 1F) drawRect(0, 0, this.width, this.height, ((int) ((1F - fade) * 255) << 24));

        this.picked = this.identifyMode ? this.pick(mouseX, mouseY) : null;
        this.renderTextWindows(partialTicks);
        this.renderHeader(fade);
        this.renderProgress(mouseX, mouseY, pt, fade);
        this.renderButtons(mouseX, mouseY, fade);
        this.renderIdentify(mouseX, mouseY);
    }

    private void renderScene(float partialTicks) {
        this.mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();

        //epic matrix transforms
        ScaledResolution resolution = new ScaledResolution(this.mc);
        GlStateManager.translate(resolution.getScaledWidth_double() * 0.5, resolution.getScaledHeight_double() * 0.5, -200.0);
        GlStateManager.rotate(180.0F, 1.0F, 0.0F, 0.0F);
        double scale = MathHelper.clampedLerp(this.ponder.scaleOld, this.ponder.scale, partialTicks) * 16.0;
        GlStateManager.scale(scale, scale, scale);
        GlStateManager.translate(this.ponder.offsetX - 0.5, this.ponder.offsetY - 0.5F, this.ponder.offsetZ - 0.5);
        float yaw = (float) MathHelper.clampedLerp(this.ponder.yawOld, this.ponder.yaw, partialTicks);
        float pitch = (float) MathHelper.clampedLerp(this.ponder.pitchOld, this.ponder.pitch, partialTicks);
        GlStateManager.rotate(pitch, 1, 0, 0);
        GlStateManager.rotate(yaw, 0, 1, 0);

        //matrix stealing
        GlStateManager.getFloat(GL11.GL_MODELVIEW_MATRIX, this.buf);

        //rendering
        GlStateManager.clear(GL11.GL_DEPTH_BITS);
        GlStateManager.depthFunc(GL11.GL_GREATER);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.shadeModel(7425);
        GlStateManager.color(1.0F, 1.0F, 1.0F);
        GlStateManager.enableDepth();
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.depthMask(true);
        GlStateManager.disableAlpha();
        this.renderBlocks(BlockRenderLayer.SOLID);
        GlStateManager.enableAlpha();
        this.renderBlocks(BlockRenderLayer.CUTOUT_MIPPED);
        this.renderBlocks(BlockRenderLayer.CUTOUT);
        GlStateManager.shadeModel(7424);
        GlStateManager.alphaFunc(516, 0.1F);
        GlStateManager.enableBlend();
        this.renderTEs(partialTicks);
        this.renderEntities(partialTicks);
        GlStateManager.depthMask(false);
        GlStateManager.shadeModel(7425);
        this.renderBlocks(BlockRenderLayer.TRANSLUCENT);
        GlStateManager.shadeModel(7424);
        GlStateManager.depthMask(true);

        if (this.picked != null) {      // identify mode: outline the hovered block (last frame's pick)
            GlStateManager.disableDepth();
            GlStateManager.disableTexture2D();
            GlStateManager.glLineWidth(2F);
            RenderGlobal.drawSelectionBoundingBox(new AxisAlignedBB(this.picked).grow(0.002), 1F, 1F, 1F, 0.7F);
            GlStateManager.enableTexture2D();
            GlStateManager.enableDepth();
        }

        GlStateManager.popMatrix();
    }

    // region overlay drawing

    private void project(float x, float y, float z) {
        this.vec.x = this.matrix.m00 * x + this.matrix.m10 * y + this.matrix.m20 * z + this.matrix.m30;
        this.vec.y = this.matrix.m01 * x + this.matrix.m11 * y + this.matrix.m21 * z + this.matrix.m31;
        this.vec.z = this.matrix.m02 * x + this.matrix.m12 * y + this.matrix.m22 * z + this.matrix.m32;
    }

    /**
     * block under the mouse: screen bounds of each block's projected corners; the scene draws with GL_GREATER so the
     * visible one is the smallest eye-space z.
     * ponytail: bounding-box test over-picks at block silhouettes; a real ray/AABB test if it ever matters.
     */
    private BlockPos pick(int mx, int my) {
        if (my < 51 || my > this.height - 55) return null;
        BlockPos best = null;
        float bestZ = Float.MAX_VALUE;
        for (Map.Entry<BlockPos, IBlockState> e : this.ponder.scene.blocks.entrySet()) {
            if (e.getValue().getBlock() == Blocks.AIR) continue;
            BlockPos p = e.getKey();
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE, z = 0;
            for (int c = 0; c < 8; c++) {
                this.project(p.getX() + (c & 1), p.getY() + ((c >> 1) & 1), p.getZ() + ((c >> 2) & 1));
                x0 = Math.min(x0, this.vec.x); x1 = Math.max(x1, this.vec.x);
                y0 = Math.min(y0, this.vec.y); y1 = Math.max(y1, this.vec.y);
                z += this.vec.z / 8F;
            }
            if (mx >= x0 && mx <= x1 && my >= y0 && my <= y1 && z < bestZ) {
                bestZ = z;
                best = p;
            }
        }
        return best;
    }

    /** Ponder's TextWindowElement: dark box with a gold-ish border, a 2px pointer line from the scene point */
    private void renderTextWindows(float partialTicks) {
        long now = this.time();
        for (PonderTooltip tooltip : this.ponder.displayedTooltips) {
            float f = 1F;
            if (tooltip.createdAt >= 0) {
                float age = now - tooltip.createdAt - 1 + partialTicks, left = tooltip.expiresAt - now + 1 - partialTicks;
                f = MathHelper.clamp(Math.min(age, left) / FADE_TICKS, 0F, 1F);
            }
            if (f <= 0.02F) continue;
            this.project(tooltip.x, tooltip.y, tooltip.z);
            int px = (int) this.vec.x, py = (int) this.vec.y;
            float yDiff = (this.height / 2F - py - 10) / 100F;
            int targetX = (int) (this.width * lerp(yDiff * yDiff, 6F / 8, 5F / 8));
            int textWidth = Math.max(40, Math.min(this.width - targetX, 180));
            List<String> lines = this.fontRenderer.listFormattedStringToWidth(tooltip.text, textWidth);
            int boxW = 0;
            for (String l : lines) boxW = Math.max(boxW, this.fontRenderer.getStringWidth(l));
            int boxH = lines.size() * 9 - 1;
            int tx = targetX - 10, ty = py + 3;

            int lineEnd = px + (int) ((targetX - px) * f);
            drawRect(Math.min(px, lineEnd), py, Math.max(px, lineEnd) + 1, py + 1, alpha(0xff000000 | TEXT, f));
            this.drawGradientRect(Math.min(px, lineEnd), py + 1, Math.max(px, lineEnd) + 1, py + 2,
                    alpha(0xff494949, f), alpha(0xff393939, f));
            this.box(tx - 3, ty - 3, tx + boxW + 3, ty + boxH + 3, alpha(BG_FLAT, f * 0.9F), alpha(WINDOW_A, f), alpha(WINDOW_B, f));
            for (int i = 0; i < lines.size(); i++) this.text(lines.get(i), tx, ty + 9 * i, TEXT, f, false);
        }
    }

    /** PonderUI.renderWidgets header: subject item in a box, streak, "Pondering about..." + title */
    private void renderHeader(float fade) {
        int x = 31 + 20 + 8, y = 31;
        String title = Localizer.translate(this.ponder.title);
        int wrapW = Math.max(60, this.left.x - 51);
        List<String> lines = this.fontRenderer.listFormattedStringToWidth(title, wrapW);
        int streakH = 35 - 9 + lines.size() * 9;
        this.streak(x - 4, y - 12 + streakH / 2, streakH, (int) (150 * fade), true);
        this.streak(x - 4, y - 12 + streakH / 2, streakH, (int) (30 * fade), false);
        this.box(21, 21, 51, 51, alpha(BG_FLAT, fade), alpha(IDLE_A, fade), alpha(IDLE_B, fade));
        if (!this.stack.isEmpty()) {
            GlStateManager.enableDepth();
            CreateGui.bigItem(this.stack, 20, 20, 2F);
            GlStateManager.disableDepth();
        }
        this.text(Localizer.translate("ponder.title"), x, y - 6, TEXT_DARKER, fade, false);
        for (int i = 0; i < lines.size(); i++) this.text(lines.get(i), x, y + 4 + 9 * i, TEXT, fade, false);
    }

    // PonderProgressBar at (21, 63, width - 42, 1)
    private int barX() { return 21; }
    private int barY() { return 63; }
    private int barW() { return this.width - 42; }

    private boolean overProgress(int mx, int my) {
        return mx >= this.barX() - 2 && mx <= this.barX() + this.barW() + 2 && my >= this.barY() - 4 && my <= this.barY() + 6;
    }

    /** Ponder's getHoveredKeyframeIndex: last keyframe at or before the mouse, -1 = scene start */
    private int hoveredKeyframe(int mx) {
        long at = (long) ((mx - this.barX()) / (double) (this.barW() + 4) * this.totalTime);
        int index = -1;
        for (int i = 0; i < this.keyframes.size(); i++) {
            if (this.keyframes.get(i) > at) break;
            index = i;
        }
        return index;
    }

    private void renderProgress(int mx, int my, float pt, float fade) {
        int x = this.barX(), y = this.barY(), w = this.barW();
        boolean hovered = this.overProgress(mx, my);
        this.box(x - 2, y - 2, x + w + 2, y + 3, alpha(BG_FLAT, fade), alpha(IDLE_A, fade), alpha(IDLE_B, fade));
        float progress = MathHelper.clamp((this.time() - 1 + pt) / this.totalTime, 0F, 1F);
        int fill = (int) ((w + 4) * progress);
        if (fill > 0) this.drawGradientRect(x - 2, y - 1, x - 2 + fill, y + 2, alpha(PROGRESS_A, fade), alpha(PROGRESS_B, fade));
        int hover = hovered ? this.hoveredKeyframe(mx) : -2;
        if (hover == -1) this.keyframe(x - 2, y, 0, true, fade);
        for (int i = 0; i < this.keyframes.size(); i++) {
            long t = this.keyframes.get(i);
            this.keyframe(x - 2 + (int) ((float) t / this.totalTime * (w + 4)), y, t, i == hover, fade);
        }
    }

    private void keyframe(int kx, int y, long t, boolean selected, float fade) {
        int a = selected ? HOVER_A : IDLE_A, b = selected ? HOVER_B : IDLE_B, h = selected ? 8 : 4;
        if (selected) {
            this.drawGradientRect(kx, y + 8, kx + 1, y + 8 + h, alpha(b, fade), alpha(a, fade));
            boolean ahead = this.time() <= t;
            String arrow = ahead ? ">" : "<";
            this.text(arrow, ahead ? kx - 1 - this.fontRenderer.getStringWidth(arrow) : kx + 3, y + 8, b & 0xffffff, fade, false);
        }
        this.drawGradientRect(kx, y - 3, kx + 1, y + h, alpha(a, fade), alpha(b, fade));
    }

    private void renderButtons(int mx, int my, float fade) {
        boolean chaptered = this.chapters.size() > 1;
        int chapter = this.chapterIndex();
        this.left.shown = chaptered && chapter > 0;
        this.right.shown = chaptered && chapter < this.chapters.size() - 1;
        this.identify.toggled = this.identifyMode;
        this.slow.toggled = comfyReading;
        boolean down = Mouse.isButtonDown(0);
        PButton hoveredButton = null;
        for (PButton b : this.buttons) {
            if (!b.visible()) continue;
            boolean hov = b.hovered(mx, my);
            if (hov) hoveredButton = b;
            int ca = BTN_IDLE_A, cb = BTN_IDLE_B;
            if (b.flash > 0 || (hov && down)) { ca = BTN_CLICK_A; cb = BTN_CLICK_B; }
            else if (hov || b.toggled) { ca = BTN_HOVER_A; cb = BTN_HOVER_B; }
            this.box(b.x, b.y, b.x + 20, b.y + 20, alpha(BG_TRANSPARENT, fade), alpha(ca, fade), alpha(cb, fade));
            CreateGui.icon(CreateGui.PONDER, b.icon, b.x + 2, b.y + 2, fade);
            if (b.key != null) {
                String k = GameSettings.getKeyDisplayString(b.key.getKeyCode());
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, 0, 50);
                this.text(k, b.x + 10 + 8 - this.fontRenderer.getStringWidth(k) / 2, b.y + 20 - 6, TEXT_DARKER, fade, true);
                GlStateManager.popMatrix();
            }
        }
        if (hoveredButton != null) {      // PonderUI: label centred under the hovered button
            String label = Localizer.translate(hoveredButton.label);
            this.text(label, hoveredButton.x + 10 - this.fontRenderer.getStringWidth(label) / 2, this.height - 16, TEXT_DARKER, fade, true);
        }
    }

    private void renderIdentify(int mx, int my) {
        if (!this.identifyMode) return;
        if (this.picked != null) {
            IBlockState state = this.ponder.getBlockState(this.picked);
            ItemStack s = state.getBlock().getItem(this.ponder, this.picked, state);
            if (!s.isEmpty()) this.renderToolTip(s, mx, my);
            else GuiUtils.drawHoveringText(Collections.singletonList(state.getBlock().getLocalizedName()), mx, my,
                    this.width, this.height, -1, this.fontRenderer);
        } else {
            String key = GameSettings.getKeyDisplayString(this.mc.gameSettings.keyBindDrop.getKeyCode());
            List<String> lines = new ArrayList<>();
            for (String l : Localizer.translate("ponder.ui.identify_mode", key).split("\\\\n|\n")) lines.add(TextFormatting.GRAY + l);
            GuiUtils.drawHoveringText(lines, mx, my, this.width, this.height, -1, this.fontRenderer);
        }
        GlStateManager.disableLighting();
    }

    /** catnip BoxElement / vanilla tooltip shape: bg with cut corners, 1px gradient border inside */
    private void box(int l, int t, int r, int b, int bg, int borderTop, int borderBottom) {
        drawRect(l, t, r, b, bg);
        drawRect(l, t - 1, r, t, bg);
        drawRect(l, b, r, b + 1, bg);
        drawRect(l - 1, t, l, b, bg);
        drawRect(r, t, r + 1, b, bg);
        this.drawGradientRect(l, t + 1, l + 1, b - 1, borderTop, borderBottom);
        this.drawGradientRect(r - 1, t + 1, r, b - 1, borderTop, borderBottom);
        drawRect(l, t, r, t + 1, borderTop);
        drawRect(l, b - 1, r, b, borderBottom);
    }

    /** UIRenderHelper.streak: horizontal band fading out over {@code length} (alpha .625 -> .5 -> .0625 -> 0) */
    private void streak(int x, int cy, int breadth, int length, boolean right) {
        if (length <= 0) return;
        int t = cy - breadth / 2, b = cy + breadth / 2, d = right ? 1 : -1;
        float[] stops = {0F, .5F, .75F, 1F}, alphas = {.625F, .5F, .0625F, 0F};
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder bb = tess.getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        float c = (STREAK & 0xff) / 255F;
        for (int i = 0; i < 3; i++) {
            double xa = x + d * stops[i] * length, xb = x + d * stops[i + 1] * length;
            double l = Math.min(xa, xb), r = Math.max(xa, xb);
            float al = right ? alphas[i] : alphas[i + 1], ar = right ? alphas[i + 1] : alphas[i];
            bb.pos(r, t, this.zLevel).color(c, c, c, ar).endVertex();
            bb.pos(l, t, this.zLevel).color(c, c, c, al).endVertex();
            bb.pos(l, b, this.zLevel).color(c, c, c, al).endVertex();
            bb.pos(r, b, this.zLevel).color(c, c, c, ar).endVertex();
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableTexture2D();
    }

    private void text(String s, int x, int y, int rgb, float alpha, boolean shadow) {
        int a = (int) (alpha * 255);
        if (a < 5) return;      // the font renderer treats alpha < 4 as opaque
        this.fontRenderer.drawString(s, x, y, (a << 24) | (rgb & 0xffffff), shadow);
    }

    private static int alpha(int argb, float f) {
        return ((int) ((argb >>> 24) * f) << 24) | (argb & 0xffffff);
    }

    private static float lerp(float t, float a, float b) {
        return a + (b - a) * t;
    }

    /** a PonderButton: 20x20 box, 16px icon, shortcut letter bottom-right, label under it when hovered */
    private static final class PButton {
        final int x, y, icon;
        final KeyBinding key;
        final String label;
        final Runnable action;
        boolean shown = true, toggled;
        int flash;

        PButton(int x, int y, int icon, KeyBinding key, String label, Runnable action) {
            this.x = x;
            this.y = y;
            this.icon = icon;
            this.key = key;
            this.label = label;
            this.action = action;
        }

        boolean visible() { return this.shown; }

        boolean hovered(int mx, int my) { return mx >= this.x - 1 && mx < this.x + 21 && my >= this.y - 1 && my < this.y + 21; }

        void press() {
            this.flash = 5;
            this.action.run();
        }
    }

    // endregion

    private boolean initialized = false;

    private void renderBlocks(BlockRenderLayer layer) {
        if (USE_RENDER_LISTS) {
            RenderWorldPonder.callList(layer);
        } else {
            BlockRendererDispatcher dispatcher = this.mc.getBlockRendererDispatcher();
            for (Map.Entry<BlockPos, IBlockState> entry : this.ponder.scene.blocks.entrySet()) {
                IBlockState state = entry.getValue();
                if (state.getBlock().canRenderInLayer(state, layer)) {
                    BlockPos pos = entry.getKey();
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(pos.getX(), pos.getY(), pos.getZ());
                    dispatcher.renderBlockBrightness(state, 1.0F);
                    GlStateManager.popMatrix();
                }
            }
        }
    }
    private void renderTEs(float pt) {
        TileEntityRendererDispatcher dispatcher = TileEntityRendererDispatcher.instance;
        for (TileEntity te : this.ponder.scene.tileEntities.values()) {
            TileEntitySpecialRenderer<TileEntity> tesr = dispatcher.getRenderer(te);
            if (tesr != null) tesr.render(te, te.getPos().getX(), te.getPos().getY(), te.getPos().getZ(), pt, -1, 1.0F);
        }
        for (TileEntity te : this.ponder.scene.nonTickingTileEntities.values()) {
            TileEntitySpecialRenderer<TileEntity> tesr = dispatcher.getRenderer(te);
            if (tesr != null) tesr.render(te, te.getPos().getX(), te.getPos().getY(), te.getPos().getZ(), pt, -1, 1.0F);
        }
    }
    @SuppressWarnings("unchecked")
    private void renderEntities(float pt) {
        for (Entity entity : this.ponder.scene.entityList) {
            Render<Entity> render = (Render<Entity>) this.mc.getRenderManager().entityRenderMap.get(entity.getClass());
            if (render.shouldRender(entity, FakeCam.FAKE_CAM, 0, 0, 0)) {
                render.doRender(entity, entity.posX, entity.posY, entity.posZ, entity.rotationYaw, pt);
            }
        }
        for (Entity entity : this.ponder.scene.renderOnlyEntityList) {
            Render<Entity> render = (Render<Entity>) this.mc.getRenderManager().entityRenderMap.get(entity.getClass());
            if (render.shouldRender(entity, FakeCam.FAKE_CAM, 0, 0, 0)) {
                render.doRender(entity, entity.posX, entity.posY, entity.posZ, entity.rotationYaw, pt);
            }
        }
        for (Entity entity : this.ponder.scene.nonTickingRenderOnlyEntityList) {
            Render<Entity> render = (Render<Entity>) this.mc.getRenderManager().entityRenderMap.get(entity.getClass());
            if (render.shouldRender(entity, FakeCam.FAKE_CAM, 0, 0, 0)) {
                render.doRender(entity, entity.posX, entity.posY, entity.posZ, entity.rotationYaw, pt);
            }
        }
    }

    @ParametersAreNonnullByDefault
    @MethodsReturnNonnullByDefault
    private static class FakeCam implements ICamera {
        private static final FakeCam FAKE_CAM = new FakeCam();

        @Override
        public boolean isBoundingBoxInFrustum(AxisAlignedBB aabb) {
            return true;
        }

        @Override
        public void setPosition(double xIn, double yIn, double zIn) {

        }
    }
}
