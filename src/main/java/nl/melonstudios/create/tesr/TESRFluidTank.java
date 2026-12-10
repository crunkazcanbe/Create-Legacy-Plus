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
        if (te.engines + te.whistles > 0) this.renderGauges(te, x, y, z, pt);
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
        // sides, except towards other blocks of a wide tank (the fluid runs on through them)
        net.minecraft.world.World w = te.getWorld();
        net.minecraft.util.math.BlockPos p = te.getPos();
        boolean wN = w.getTileEntity(p.north()) instanceof TileEntityFluidTank, wS = w.getTileEntity(p.south()) instanceof TileEntityFluidTank;
        boolean wW = w.getTileEntity(p.west()) instanceof TileEntityFluidTank, wE = w.getTileEntity(p.east()) instanceof TileEntityFluidTank;
        float x0 = wW ? 0 : a, x1 = wE ? 1 : b, z0 = wN ? 0 : a, z1 = wS ? 1 : b;
        if (!wN) quad(bb, x0, y0, z0, x1, y1, z0, u0, v0, u1, v1, r, g, bl);
        if (!wS) quad(bb, x1, y0, z1, x0, y1, z1, u0, v0, u1, v1, r, g, bl);
        if (!wW) quadX(bb, x0, y0, z1, x0, y1, z0, u0, v0, u1, v1, r, g, bl);
        if (!wE) quadX(bb, x1, y0, z0, x1, y1, z1, u0, v0, u1, v1, r, g, bl);
        // top surface
        float tu1 = sp.getMaxU(), tv1 = sp.getMaxV();
        bb.pos(x0, y1, z0).tex(u0, sp.getMinV()).color(r, g, bl, 1F).endVertex();
        bb.pos(x0, y1, z1).tex(u0, tv1).color(r, g, bl, 1F).endVertex();
        bb.pos(x1, y1, z1).tex(tu1, tv1).color(r, g, bl, 1F).endVertex();
        bb.pos(x1, y1, z0).tex(tu1, sp.getMinV()).color(r, g, bl, 1F).endVertex();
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

    /** Create's FluidTankRenderer.renderAsBoiler: a gauge on every open side of the boiler's controller, needle = boiler level */
    private void renderGauges(TileEntityFluidTank te, double x, double y, double z, float pt) {
        net.minecraft.client.renderer.BlockRendererDispatcher brd = Minecraft.getMinecraft().getBlockRendererDispatcher();
        net.minecraft.block.state.IBlockState gs = nl.melonstudios.create.block.BlockRender.byEnum(nl.melonstudios.create.util.EnumRenderPart.BOILER_GAUGE);
        net.minecraft.block.state.IBlockState ds = nl.melonstudios.create.block.BlockRender.byEnum(nl.melonstudios.create.util.EnumRenderPart.BOILER_GAUGE_DIAL);
        float progress = te.prevGauge + (te.gauge - te.prevGauge) * pt;
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.disableBlend();                                        // Create renders the gauge cutout:
        GlStateManager.enableAlpha();                                         // its glass pixels are see-through
        GlStateManager.alphaFunc(org.lwjgl.opengl.GL11.GL_GREATER, 0.1F);
        int width = TileEntityFluidTank.square(te.getWorld(), te.getPos())[0];   // the controller is the square's min corner
        for (net.minecraft.util.EnumFacing d : net.minecraft.util.EnumFacing.HORIZONTALS) {
            if (!this.faceOpen(te, d, width)) continue;   // Create hides gauges that would clip into something
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + width / 2F, y + 0.5, z + width / 2F);
            GlStateManager.rotate(-d.getHorizontalAngle() - 90, 0, 1, 0);
            GlStateManager.translate(-0.5 + width / 2F - 6 / 16F, -0.5, -0.5);
            brd.getBlockModelRenderer().renderModelBrightness(brd.getModelForState(gs), gs, 1.0F, true);
            GlStateManager.translate(0, 6 / 16F, 8 / 16F);
            GlStateManager.rotate(-145 * progress + 90, 1, 0, 0);
            GlStateManager.translate(0, -6 / 16F, -8 / 16F);
            brd.getBlockModelRenderer().renderModelBrightness(brd.getModelForState(ds), ds, 1.0F, true);
            GlStateManager.popMatrix();
        }
    }

    /** the blocks just outside this side of the boiler's bottom layer are all clear */
    private boolean faceOpen(TileEntityFluidTank te, net.minecraft.util.EnumFacing d, int width) {
        net.minecraft.util.math.BlockPos c = te.getPos();
        for (int i = 0; i < width; i++) {
            int along = i;
            net.minecraft.util.math.BlockPos edge = d.getAxis() == net.minecraft.util.EnumFacing.Axis.X
                    ? c.add(d == net.minecraft.util.EnumFacing.EAST ? width : -1, 0, along)
                    : c.add(along, 0, d == net.minecraft.util.EnumFacing.SOUTH ? width : -1);
            if (!te.getWorld().isAirBlock(edge)) return false;
        }
        return true;
    }
}
