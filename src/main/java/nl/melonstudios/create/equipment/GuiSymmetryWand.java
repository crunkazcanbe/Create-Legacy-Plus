package nl.melonstudios.create.equipment;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.style.CreateGui;
import nl.melonstudios.create.gui.style.ScrollInput;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.Arrays;

/**
 * Create's SymmetryWandScreen (MIT): 188x101 window, "Mirror" and "Orientation" selection inputs at (45, 21) and
 * (45, 43) with white labels, a preview of the mirror on the left, confirm, the wand drawn big. Sent on close.
 * Art: tools/gen_create_gui.py gen_symmetry_wand.
 */
@SideOnly(Side.CLIENT)
public class GuiSymmetryWand extends GuiScreen {
    private static final int W = 188, H = 101;
    private final EnumHand hand;
    private final ItemStack wand;
    private final SymmetryMirror mirror;
    private ScrollInput type, align;
    private int left, top;

    public GuiSymmetryWand(EnumHand hand) {
        this.hand = hand;
        this.wand = net.minecraft.client.Minecraft.getMinecraft().player.getHeldItem(hand);
        SymmetryMirror m = ItemSymmetryWand.mirror(this.wand);
        if (m.type == SymmetryMirror.EMPTY) { m.type = SymmetryMirror.PLANE; m.orientation = 0; }
        this.mirror = m;
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void initGui() {
        this.left = (this.width - W) / 2;
        this.top = (this.height - H) / 2;
        this.type = new ScrollInput(this.left + 45, this.top + 21, 109, 18).options(Arrays.asList(SymmetryMirror.TYPE_NAMES))
                .titled("Mirror").setState(this.mirror.type).calling(s -> {
                    this.mirror.type = s;
                    this.mirror.orientation = 0;
                    this.buildAlign();
                });
        this.buildAlign();
    }

    private void buildAlign() {
        this.align = new ScrollInput(this.left + 45, this.top + 43, 109, 18).options(Arrays.asList(SymmetryMirror.orientationNames(this.mirror.type)))
                .titled("Orientation").setState(this.mirror.orientation).calling(s -> this.mirror.orientation = s);
    }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        this.drawDefaultBackground();
        int x = this.left, y = this.top;
        CreateGui.blit(CreateGui.tex("symmetry_wand"), x, y, 0, 0, W, H);
        String title = this.wand.getDisplayName();
        this.fontRenderer.drawString(title, x + (W - this.fontRenderer.getStringWidth(title)) / 2, y + 4, CreateGui.TITLE);
        this.fontRenderer.drawStringWithShadow(SymmetryMirror.TYPE_NAMES[this.mirror.type], x + 51, y + 26, 0xFFFFFF);
        this.fontRenderer.drawStringWithShadow(SymmetryMirror.orientationNames(this.mirror.type)[this.mirror.orientation], x + 51, y + 48, 0xFFFFFF);
        this.preview(x + 23, y + 40);
        int bx = x + W - 33, by = y + H - 24;
        CreateGui.button(mx >= bx && my >= by && mx < bx + 18 && my < by + 18 ? 1 : 0, bx, by);
        CreateGui.icon(CreateGui.I_CONFIRM, bx + 1, by + 1);
        CreateGui.bigItem(this.wand, x + W + 6, y + H - 56, 3.5F);
        super.drawScreen(mx, my, pt);
        for (ScrollInput in : new ScrollInput[]{this.type, this.align})
            if (in.isHovered(mx, my)) CreateGui.tooltip(this, in.tooltip(), mx, my);
    }

    /** top-down sketch of the mirror planes in the preview window */
    private void preview(int cx, int cy) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        GL11.glLineWidth(2F);
        b.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
        int[] angles = this.mirror.type == SymmetryMirror.PLANE ? new int[]{this.mirror.orientation == 0 ? 0 : 90}
                : this.mirror.type == SymmetryMirror.CROSS ? (this.mirror.orientation == 0 ? new int[]{0, 90} : new int[]{45, 135})
                : new int[]{0, 45, 90, 135};
        for (int a : angles) {
            double r = Math.toRadians(a), dx = Math.cos(r) * 12, dy = Math.sin(r) * 12;
            b.pos(cx - dx, cy - dy, 0).color(.6F, .9F, 1F, 1F).endVertex();
            b.pos(cx + dx, cy + dy, 0).color(.6F, .9F, 1F, 1F).endVertex();
        }
        t.draw();
        GL11.glLineWidth(1F);
        GlStateManager.enableTexture2D();
        drawRect(cx - 2, cy - 2, cx + 2, cy + 2, 0xFFFFFFFF);
        GlStateManager.color(1, 1, 1, 1);
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        int mx = Mouse.getEventX() * this.width / this.mc.displayWidth, my = this.height - Mouse.getEventY() * this.height / this.mc.displayHeight - 1;
        if (!this.type.scroll(mx, my, wheel, isShiftKeyDown())) this.align.scroll(mx, my, wheel, isShiftKeyDown());
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        int bx = this.left + W - 33, by = this.top + H - 24;
        if (button == 0 && mx >= bx && my >= by && mx < bx + 18 && my < by + 18) { this.mc.displayGuiScreen(null); return; }
        super.mouseClicked(mx, my, button);
    }

    @Override
    public void onGuiClosed() {
        ItemSymmetryWand.save(this.wand, this.mirror);
        CreateLegacyPacketManager.sendToServer(EquipmentPackets.SYMMETRY_CONFIG.create(this.hand, this.mirror.type, this.mirror.orientation));
    }
}
