package nl.melonstudios.create.tesr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityFluidTank;

/** draws the fluid inside a tank block, as high as that block is full */
@SideOnly(Side.CLIENT)
public class TESRFluidTank extends TileEntitySpecialRenderer<TileEntityFluidTank> {
    @Override
    public void render(TileEntityFluidTank te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        FluidStack fs = te.tank.getFluid();
        if (fs == null || fs.amount <= 0) return;
        float fill = Math.min(1F, fs.amount / (float) TileEntityFluidTank.CAPACITY);
        boolean below = te.getWorld().getTileEntity(te.getPos().down()) instanceof TileEntityFluidTank;
        boolean above = te.getWorld().getTileEntity(te.getPos().up()) instanceof TileEntityFluidTank;
        float y0 = below ? 0F : 2.01F / 16F, top = above ? 1F : 13.99F / 16F;
        float y1 = y0 + (top - y0) * fill;
        float a = 1.01F / 16F, b = 14.99F / 16F;
        TextureAtlasSprite sp = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(fs.getFluid().getStill(fs).toString());
        int c = fs.getFluid().getColor(fs);
        float r = (c >> 16 & 255) / 255F, g = (c >> 8 & 255) / 255F, bl = (c & 255) / 255F;
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);   // registered without a dispatcher
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();          // draw the fluid from both sides (seen through the windows)
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder bb = t.getBuffer();
        bb.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
        float u0 = sp.getMinU(), u1 = sp.getMaxU(), v0 = sp.getMinV(), v1 = sp.getInterpolatedV(16 * (y1 - y0));
        // four sides
        quad(bb, a, y0, a, b, y1, a, u0, v0, u1, v1, r, g, bl);
        quad(bb, b, y0, b, a, y1, b, u0, v0, u1, v1, r, g, bl);
        quadX(bb, a, y0, b, a, y1, a, u0, v0, u1, v1, r, g, bl);
        quadX(bb, b, y0, a, b, y1, b, u0, v0, u1, v1, r, g, bl);
        // top surface
        float tu1 = sp.getMaxU(), tv1 = sp.getMaxV();
        bb.pos(a, y1, a).tex(u0, sp.getMinV()).color(r, g, bl, 1F).endVertex();
        bb.pos(a, y1, b).tex(u0, tv1).color(r, g, bl, 1F).endVertex();
        bb.pos(b, y1, b).tex(tu1, tv1).color(r, g, bl, 1F).endVertex();
        bb.pos(b, y1, a).tex(tu1, sp.getMinV()).color(r, g, bl, 1F).endVertex();
        t.draw();
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    /** a fluid-textured box in block-local coordinates (used by the spout: its tank and the falling stream) */
    public static void box(FluidStack fs, double x, double y, double z, float a, float y0, float c, float b, float y1, float d) {
        TextureAtlasSprite sp = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(fs.getFluid().getStill(fs).toString());
        int col = fs.getFluid().getColor(fs);
        float r = (col >> 16 & 255) / 255F, g = (col >> 8 & 255) / 255F, bl = (col & 255) / 255F;
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder bb = t.getBuffer();
        bb.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);
        float u0 = sp.getMinU(), u1 = sp.getInterpolatedU(Math.min(16, 16 * (b - a) + 0.01)), v0 = sp.getMinV(), v1 = sp.getInterpolatedV(Math.min(16, 16 * (y1 - y0)));
        quad(bb, a, y0, c, b, y1, c, u0, v0, u1, v1, r, g, bl);
        quad(bb, b, y0, d, a, y1, d, u0, v0, u1, v1, r, g, bl);
        quadX(bb, a, y0, d, a, y1, c, u0, v0, u1, v1, r, g, bl);
        quadX(bb, b, y0, c, b, y1, d, u0, v0, u1, v1, r, g, bl);
        float tv = sp.getInterpolatedV(Math.min(16, 16 * (d - c) + 0.01));
        for (float yy : new float[]{y0, y1}) {
            bb.pos(a, yy, c).tex(u0, v0).color(r, g, bl, 1F).endVertex();
            bb.pos(a, yy, d).tex(u0, tv).color(r, g, bl, 1F).endVertex();
            bb.pos(b, yy, d).tex(u1, tv).color(r, g, bl, 1F).endVertex();
            bb.pos(b, yy, c).tex(u1, v0).color(r, g, bl, 1F).endVertex();
        }
        t.draw();
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    /** side facing -z / +z: from (x0,y0,z) to (x1,y1,z) */
    private static void quad(BufferBuilder bb, float x0, float y0, float z, float x1, float y1, float zz, float u0, float v0, float u1, float v1, float r, float g, float b) {
        bb.pos(x0, y0, z).tex(u0, v1).color(r, g, b, 1F).endVertex();
        bb.pos(x0, y1, z).tex(u0, v0).color(r, g, b, 1F).endVertex();
        bb.pos(x1, y1, zz).tex(u1, v0).color(r, g, b, 1F).endVertex();
        bb.pos(x1, y0, zz).tex(u1, v1).color(r, g, b, 1F).endVertex();
    }

    /** side facing -x / +x: from (x,y0,z0) to (x,y1,z1) */
    private static void quadX(BufferBuilder bb, float x, float y0, float z0, float xx, float y1, float z1, float u0, float v0, float u1, float v1, float r, float g, float b) {
        bb.pos(x, y0, z0).tex(u0, v1).color(r, g, b, 1F).endVertex();
        bb.pos(x, y1, z0).tex(u0, v0).color(r, g, b, 1F).endVertex();
        bb.pos(xx, y1, z1).tex(u1, v0).color(r, g, b, 1F).endVertex();
        bb.pos(xx, y0, z1).tex(u1, v1).color(r, g, b, 1F).endVertex();
    }
}
