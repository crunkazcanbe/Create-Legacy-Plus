package nl.melonstudios.create.tesr;

import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityItemVault;

/**
 * One lock wheel per vault end, like Create's large vault fronts: the controller draws a width x width wheel
 * (vault_wheel_1/2/3.png, our own art) just in front of both end faces; the block model's ends are the plain frame.
 */
@SideOnly(Side.CLIENT)
public class TESRItemVault extends TileEntitySpecialRenderer<TileEntityItemVault> {
    private static final ResourceLocation[] WHEEL = {
            new ResourceLocation("create", "textures/block/vault/vault_wheel_1.png"),
            new ResourceLocation("create", "textures/block/vault/vault_wheel_2.png"),
            new ResourceLocation("create", "textures/block/vault/vault_wheel_3.png")};
    private static final double OUT = 0.003;

    @Override
    public void render(TileEntityItemVault te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        TileEntityItemVault.Group g = te.group();
        if (g == null || !g.controller().equals(te.getPos())) return;
        BlockPos o = te.getPos();
        double ox = x - o.getX(), oy = y - o.getY(), oz = z - o.getZ();     // world -> camera offset
        net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(WHEEL[Math.min(3, g.width) - 1]);   // renderers.put: no dispatcher set
        GlStateManager.pushMatrix();
        GlStateManager.translate(ox, oy, oz);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.color(1, 1, 1, 1);
        double x0 = g.min.getX(), y0 = g.min.getY(), z0 = g.min.getZ();
        double x1 = g.max.getX() + 1, y1 = g.max.getY() + 1, z1 = g.max.getZ() + 1;
        switch (g.axis) {
            case X:
                this.face(te, new BlockPos(g.min.getX() - 1, (int) (y0 + y1) / 2, (int) (z0 + z1) / 2), 0.6F, new double[][]{
                        {x0 - OUT, y0, z0}, {x0 - OUT, y0, z1}, {x0 - OUT, y1, z1}, {x0 - OUT, y1, z0}});
                this.face(te, new BlockPos(g.max.getX() + 1, (int) (y0 + y1) / 2, (int) (z0 + z1) / 2), 0.6F, new double[][]{
                        {x1 + OUT, y0, z1}, {x1 + OUT, y0, z0}, {x1 + OUT, y1, z0}, {x1 + OUT, y1, z1}});
                break;
            case Y:
                this.face(te, new BlockPos((int) (x0 + x1) / 2, g.min.getY() - 1, (int) (z0 + z1) / 2), 0.5F, new double[][]{
                        {x0, y0 - OUT, z0}, {x1, y0 - OUT, z0}, {x1, y0 - OUT, z1}, {x0, y0 - OUT, z1}});
                this.face(te, new BlockPos((int) (x0 + x1) / 2, g.max.getY() + 1, (int) (z0 + z1) / 2), 1F, new double[][]{
                        {x0, y1 + OUT, z1}, {x1, y1 + OUT, z1}, {x1, y1 + OUT, z0}, {x0, y1 + OUT, z0}});
                break;
            default:
                this.face(te, new BlockPos((int) (x0 + x1) / 2, (int) (y0 + y1) / 2, g.min.getZ() - 1), 0.8F, new double[][]{
                        {x1, y0, z0 - OUT}, {x0, y0, z0 - OUT}, {x0, y1, z0 - OUT}, {x1, y1, z0 - OUT}});
                this.face(te, new BlockPos((int) (x0 + x1) / 2, (int) (y0 + y1) / 2, g.max.getZ() + 1), 0.8F, new double[][]{
                        {x0, y0, z1 + OUT}, {x1, y0, z1 + OUT}, {x1, y1, z1 + OUT}, {x0, y1, z1 + OUT}});
        }
        GlStateManager.disableBlend();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    /** one textured quad (corners bottom-left, bottom-right, top-right, top-left as seen from outside), lit like the air in front */
    private void face(TileEntityItemVault te, BlockPos lightAt, float shade, double[][] v) {
        int light = te.getWorld().getCombinedLight(lightAt, 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >>> 16);
        GlStateManager.color(shade, shade, shade, 1);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(7, DefaultVertexFormats.POSITION_TEX);
        b.pos(v[0][0], v[0][1], v[0][2]).tex(0, 1).endVertex();
        b.pos(v[1][0], v[1][1], v[1][2]).tex(1, 1).endVertex();
        b.pos(v[2][0], v[2][1], v[2][2]).tex(1, 0).endVertex();
        b.pos(v[3][0], v[3][1], v[3][2]).tex(0, 0).endVertex();
        t.draw();
    }
}
