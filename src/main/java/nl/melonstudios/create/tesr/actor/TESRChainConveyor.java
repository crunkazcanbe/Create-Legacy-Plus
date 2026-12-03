package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's ChainConveyorRenderer on 1.12 GL: spinning bullwheel, a guard per chain, crossed chain strips, hanging packages. */
@SideOnly(Side.CLIENT)
public class TESRChainConveyor extends TESRKineticBase<TileEntityChainConveyor> {
    private static final ResourceLocation CHAIN = new ResourceLocation("create", "textures/block/chain_link.png");

    @Override
    protected void render(TileEntityChainConveyor te, float pt, float alpha) {
        for (EnumRenderPart part : new EnumRenderPart[]{EnumRenderPart.CHAIN_CONVEYOR_WHEEL, EnumRenderPart.CHAIN_CONVEYOR_SHAFT}) {
            IBlockState s = BlockRender.byEnum(part);
            this.spinModel(te, pt, EnumFacing.Axis.Y, this.mc.getBlockRendererDispatcher().getModelForState(s), s, 1.0F);
        }
        IBlockState guard = BlockRender.byEnum(EnumRenderPart.CHAIN_CONVEYOR_GUARD);
        Vec3d origin = new Vec3d(te.getPos());
        for (BlockPos rel : new java.util.ArrayList<>(te.links)) {
            Vec3d a = te.chainStart(rel).subtract(origin), b = te.chainEnd(rel).subtract(origin);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0, 0.5);
            GlStateManager.rotate((float) Math.toDegrees(Math.atan2(b.x - a.x, b.z - a.z)), 0, 1, 0);
            GlStateManager.translate(-0.5, 0, -0.5);
            this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(guard), guard);
            GlStateManager.popMatrix();
        }

        float scroll = te.getSpeed() == 0 ? 0 : (this.getAdjustedTime(pt) * Math.abs(te.getSpeed()) / 360F) % 1F;
        this.bindTexture(CHAIN);
        GlStateManager.disableCull();
        GlStateManager.disableLighting();                      // the strips carry no normals: don't let GL light darken them
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(516, 0.1F);                   // see-through link holes
        GlStateManager.color(1F, 1F, 1F, 1F);
        int light = te.getWorld().getCombinedLight(te.getPos().up(), 0);   // world light at the chain, like the wheel
        net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
        for (BlockPos rel : new java.util.ArrayList<>(te.links)) {
            Vec3d a = te.chainStart(rel).subtract(origin), b = te.chainEnd(rel).subtract(origin);
            chain(a, b, -scroll);
        }
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        this.rebindTex();

        for (TileEntityChainConveyor.Box box : new java.util.ArrayList<>(te.boxes)) {
            Vec3d p; float yaw;
            if (box.chain != null && te.links.contains(box.chain)) {
                Vec3d a = te.chainStart(box.chain).subtract(origin), b = te.chainEnd(box.chain).subtract(origin);
                float len = (float) a.distanceTo(b), d = box.prevPos + (box.pos - box.prevPos) * pt;
                p = a.add(b.subtract(a).scale(Math.min(1, d / Math.max(0.01F, len))));
                yaw = (float) Math.toDegrees(Math.atan2(b.x - a.x, b.z - a.z));
            } else {
                float ang = box.prevPos + TileEntityChainConveyor.wrap(box.pos - box.prevPos) * pt;
                p = te.rimPoint(te.getPos(), ang).subtract(origin);
                yaw = ang + 90;
            }
            GlStateManager.pushMatrix();
            GlStateManager.translate(p.x, p.y - 0.55, p.z);
            GlStateManager.rotate(yaw, 0, 1, 0);
            GlStateManager.scale(1.5F, 1.5F, 1.5F);
            this.mc.getRenderItem().renderItem(box.stack, ItemCameraTransforms.TransformType.FIXED);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    /** two crossed 3px strips from a to b, like Create's chain renderer; v runs along the chain so the links scroll */
    private static void chain(Vec3d a, Vec3d b, float vOff) {
        Vec3d d = b.subtract(a);
        double len = d.lengthVector();
        if (len < 1e-3) return;
        Vec3d n = d.normalize();
        Vec3d s1 = n.crossProduct(new Vec3d(0, 1, 0));
        if (s1.lengthSquared() < 1e-4) s1 = new Vec3d(1, 0, 0);
        s1 = s1.normalize().scale(1.5 / 16);
        Vec3d s2 = n.crossProduct(s1).normalize().scale(1.5 / 16);
        double v0 = vOff, v1 = vOff + len;
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(7, DefaultVertexFormats.POSITION_TEX);
        strip(buf, a, b, s1, 0, 3 / 16.0, v0, v1);
        strip(buf, a, b, s2, 3 / 16.0, 6 / 16.0, v0, v1);
        Tessellator.getInstance().draw();
    }

    private static void strip(BufferBuilder buf, Vec3d a, Vec3d b, Vec3d s, double u0, double u1, double v0, double v1) {
        buf.pos(a.x - s.x, a.y - s.y, a.z - s.z).tex(u0, v0).endVertex();
        buf.pos(a.x + s.x, a.y + s.y, a.z + s.z).tex(u1, v0).endVertex();
        buf.pos(b.x + s.x, b.y + s.y, b.z + s.z).tex(u1, v1).endVertex();
        buf.pos(b.x - s.x, b.y - s.y, b.z - s.z).tex(u0, v1).endVertex();
    }
}
