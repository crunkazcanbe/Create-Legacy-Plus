package nl.melonstudios.create.tesr;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockNixieTube;
import nl.melonstudios.create.tileentity.TileEntityNixieTube;
import nl.melonstudios.create.util.EntityLauncher;

/** Create's NixieTubeRenderer.drawTube on 1.12: flickering orange glyph + dark shadow, mirrored on the back, full bright. */
@SideOnly(Side.CLIENT)
public class TESRNixieTube extends TileEntitySpecialRenderer<TileEntityNixieTube> {
    private static final int BRIGHT = 0xFFC56A, DARK = 0x9A3B16;

    @Override
    public void render(TileEntityNixieTube te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockNixieTube)) return;
        String[] shown = te.shown();
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        float flicker = te.getWorld().rand.nextFloat();
        int glow = te.color == 0 ? BRIGHT : nl.melonstudios.create.bitsnbobs.Nixie.glow(te.color);
        int dark = te.color == 0 ? DARK : mix(glow, 0, 0.55F);
        int bright = mix(glow, dark, flicker / 4);

        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
        GlStateManager.rotate(EntityLauncher.horizontalAngle(s.getValue(BlockHorizontal.FACING)) - 90, 0, 1, 0);
        GlStateManager.disableLighting();
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        for (int i = 0; i < 2; i++) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(i == 0 ? -4 / 16F : 4 / 16F, 0, 0);
            GlStateManager.scale(1 / 20F, -1 / 20F, 1 / 20F);
            tube(font, shown[i], bright, dark);
            GlStateManager.popMatrix();
        }
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    private static void tube(FontRenderer font, String c, int bright, int dark) {
        float w = font.getStringWidth(c), sh = 0.5F, height = 3;
        GlStateManager.pushMatrix();
        GlStateManager.translate((w - sh) / -2F, -height, 0);
        font.drawString(c, 0, 0, bright);
        GlStateManager.translate(sh, sh, -1 / 16F);
        font.drawString(c, 0, 0, dark);
        GlStateManager.popMatrix();
        GlStateManager.pushMatrix();
        GlStateManager.scale(-1, 1, 1);
        GlStateManager.translate((w - sh) / -2F, -height, 0);
        font.drawString(c, 0, 0, dark);
        GlStateManager.translate(-sh, sh, -1 / 16F);
        font.drawString(c, 0, 0, mix(dark, 0, .35F));
        GlStateManager.popMatrix();
    }

    private static int mix(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t), g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t),
                bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
