package nl.melonstudios.create.tesr;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockFlapDisplay;
import nl.melonstudios.create.tileentity.TileEntityFlapDisplay;
import org.lwjgl.opengl.GL11;

/**
 * Split-flap board face (z = 3/16 in the north-facing model): 2 rows per block of Create-size flaps (7/16 block wide, running on across the row). Every character sits on its
 * own dark flap (lighter top leaf, darker bottom leaf, hinge line across the middle, cream lettering drawn small and
 * crisp); a changing flap shows its top leaf falling over the hinge. Neighbouring boards line their flaps up edge to
 * edge, so a wall of boards reads as one big departure board.
 */
@SideOnly(Side.CLIENT)
public class TESRFlapDisplay extends TESRKineticBase<TileEntityFlapDisplay> {
    /** board units per block (1 unit = 1/96 block) */
    private static final float U = 96;
    /** Create's flap: 7/16 of a block wide (FlapDisplaySection.MONOSPACE), two lines per block */
    private static final float CELL = U * TileEntityFlapDisplay.MONOSPACE / 16F, ROW = U / 2;
    private static final float FLAP_W = CELL - 2, FLAP_H = ROW - 6;
    /** font pixels -> board units: Create draws the 7px font at one board pixel per font pixel (6 units here) */
    private static final float TEXT_X = 5.2F, TEXT_Y = 5.2F;

    @Override
    protected void render(TileEntityFlapDisplay te, float pt, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockFlapDisplay)) return;
        // Create's shaftless cogwheel inside the frame, turning on the facing axis (teeth show at the edges)
        this.spinShaftlessCog(te, te.getSpeed(), s.getValue(BlockHorizontal.FACING).getAxis(), pt);
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int light = te.getWorld().getCombinedLight(te.getPos().offset(s.getValue(BlockHorizontal.FACING)), 0);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5, 0.5, 0.5);
        // model faces north unrotated; blockstate y-rotations are clockwise, GL is counter-clockwise
        GlStateManager.rotate(-s.getValue(BlockHorizontal.FACING).getHorizontalAngle() + 180, 0, 1, 0);
        GlStateManager.translate(-0.5, 0.5, -0.5 + 3 / 16.0 - 0.002);
        GlStateManager.scale(1 / U, -1 / U, 1 / U);
        GlStateManager.rotate(180, 0, 1, 0);
        GlStateManager.translate(-U, 0, 0);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);

        int flaps = te.flapCount();
        float flip = Math.min(1, (te.getWorld().getTotalWorldTime() - te.flipTime) + pt);
        // flap leaves (untextured quads)
        GlStateManager.disableTexture2D();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int line = 0; line < 2; line++) for (int c = 0; c < flaps; c++) {
            float x0 = this.flapX(te, c), y0 = line * ROW + 3, x1 = x0 + FLAP_W, y1 = y0 + FLAP_H, mid = (y0 + y1) / 2;
            quad(b, x0 - 0.5F, y0 - 0.5F, x1 + 0.5F, y1 + 0.5F, 0, 10, 10, 10);         // shadow gap around the flap
            quad(b, x0, y0, x1, mid, 0.05F, 58, 58, 56);                                    // top leaf
            quad(b, x0, mid, x1, y1, 0.05F, 46, 46, 44);                                    // bottom leaf
            quad(b, x0, y0, x1, y0 + 0.8F, 0.08F, 78, 78, 74);                             // top edge highlight
            if (te.shown[line][c] != te.committed[line][c] || te.was[line][c] != te.shown[line][c]) {
                // the old top leaf falling over the hinge: squashed towards it, darker as it turns away
                float k = (float) Math.cos(flip * Math.PI);
                float h = (mid - y0) * Math.abs(k);
                int g = (int) (36 + 22 * Math.abs(k));
                if (k > 0) quad(b, x0, mid - h, x1, mid, 0.1F, g, g, g - 2);      // behind the letters (z 0.15)
                else quad(b, x0, mid, x1, mid + h, 0.1F, g, g, g - 2);
            }
        }
        tess.draw();
        GlStateManager.enableTexture2D();

        // lettering, then the hinge line drawn over it (the split through every character)
        for (int line = 0; line < 2; line++) for (int c = 0; c < flaps; c++) {
            char ch = te.shown[line][c];
            if (ch == ' ') continue;
            String str = String.valueOf(ch);
            if (te.glow[line]) OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            else OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            int col = te.lineColour(line);
            if (ch != te.committed[line][c]) col = (col >> 1) & 0x7F7F7F | 0x404040;      // mid-flip: dimmer
            float cx = this.flapX(te, c) + FLAP_W / 2, cy = line * ROW + 3 + FLAP_H / 2;
            GlStateManager.pushMatrix();
            GlStateManager.translate(cx, cy, 0.15F);
            GlStateManager.scale(TEXT_X, TEXT_Y, 1);
            font.drawString(str, -font.getStringWidth(str) / 2F + 0.5F, -3.5F, col, false);
            GlStateManager.popMatrix();
        }
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
        GlStateManager.disableTexture2D();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int line = 0; line < 2; line++) for (int c = 0; c < flaps; c++) {
            float x0 = this.flapX(te, c), mid = line * ROW + 3 + FLAP_H / 2;
            quad(b, x0, mid - 0.45F, x0 + FLAP_W, mid + 0.45F, 0.25F, 14, 14, 14);
        }
        tess.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
        this.rebindTex();
    }

    /** left edge (board units, this block's space) of this block's c-th flap; the row's flaps run on across blocks */
    private float flapX(TileEntityFlapDisplay te, int c) {
        return (TileEntityFlapDisplay.firstFlap(te.rowIndex) + c) * CELL - te.rowIndex * U + 1;
    }

    /** a flat quad in board space; z > 0 is towards the viewer */
    private static void quad(BufferBuilder b, float x0, float y0, float x1, float y1, float z, int r, int g, int bl) {
        b.pos(x0, y0, z).color(r, g, bl, 255).endVertex();
        b.pos(x0, y1, z).color(r, g, bl, 255).endVertex();
        b.pos(x1, y1, z).color(r, g, bl, 255).endVertex();
        b.pos(x1, y0, z).color(r, g, bl, 255).endVertex();
    }
}
