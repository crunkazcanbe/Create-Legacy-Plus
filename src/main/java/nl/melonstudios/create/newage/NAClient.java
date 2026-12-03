package nl.melonstudios.create.newage;

import com.melonstudios.melonlib.recipe.RecipeRegistry;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.util.EnumRenderPart;
import org.lwjgl.opengl.GL11;

import java.util.Map;

/**
 * Create: New Age client: item models, the kinetic renderers (spinning coil, brushes rotor, motor half shaft, energiser
 * shaft + charging beam, stirling engine flywheel) and ElectricalConnectorRenderer's sagging wires (+ the wire you are
 * holding). Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class NAClient {
    private NAClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (Item i : NAInit.items()) CreateLegacy.proxy.setItemModel(i);
        ClientRegistry.bindTileEntitySpecialRenderer(NATiles.CoilTE.class, new CoilRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(NATiles.BrushesTE.class, new BrushesRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(NATiles.MotorTE.class, new MotorRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(NATiles.EnergiserTE.class, new EnergiserRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(NATiles.StirlingTE.class, new StirlingRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(Electric.ConnectorTE.class, new WireRenderer());
        RecipeRegistry.registerClient(Energising.TYPE, Energising.Client.instance);
    }

    static void toAxis(EnumFacing.Axis axis) {   // model drawn along Y -> axis, about the block centre
        if (axis == EnumFacing.Axis.Y) return;
        GlStateManager.translate(0.5, 0.5, 0.5);
        if (axis == EnumFacing.Axis.X) GlStateManager.rotate(90, 0, 0, 1);
        else GlStateManager.rotate(90, 1, 0, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    // ------------------------------------------------------------------------------------------------ kinetics
    static class CoilRenderer extends TESRKineticBase<NATiles.CoilTE> {
        @Override
        protected void render(NATiles.CoilTE te, float pt, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof NABlocks.GeneratorCoil)) return;
            EnumFacing.Axis axis = s.getValue(NABlocks.GeneratorCoil.AXIS);
            this.spinModel(te, pt, axis, this.mc.getBlockRendererDispatcher().getModelForState(s), s, 1.0F);
        }
    }

    static class BrushesRenderer extends TESRKineticBase<NATiles.BrushesTE> {
        @Override
        protected void render(NATiles.BrushesTE te, float pt, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof NABlocks.CarbonBrushes)) return;
            EnumFacing.Axis axis = s.getValue(NABlocks.CarbonBrushes.FACING).getAxis();
            this.spinShaft(te, pt, axis);
            IBlockState coil = NAInit.RENDER.getDefaultState().withProperty(NABlocks.Render.PART, NABlocks.Render.Part.BRUSH_COIL);
            GlStateManager.pushMatrix();
            this.glRotate(this.calculateAngle(te, axis, pt, 1.0F, true), axis);
            toAxis(axis);
            this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(coil), coil);
            GlStateManager.popMatrix();
        }
    }

    static class MotorRenderer extends TESRKineticBase<NATiles.MotorTE> {
        @Override
        protected void render(NATiles.MotorTE te, float pt, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (s.getBlock() instanceof NABlocks.Motor) this.spinHalfShaft(te, te.getSpeed(), s.getValue(NABlocks.Motor.FACING), pt);
        }
    }

    static class StirlingRenderer extends TESRKineticBase<NATiles.StirlingTE> {
        @Override
        protected void render(NATiles.StirlingTE te, float pt, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof NABlocks.Stirling)) return;
            EnumFacing.Axis axis = s.getValue(NABlocks.Stirling.AXIS);
            this.spinShaft(te, pt, axis);
            // StirlingEngineRenderer: Create's flywheel at 0.2 scale on the shaft
            IBlockState wheel = BlockRender.byEnum(EnumRenderPart.FLYWHEEL);
            GlStateManager.pushMatrix();
            this.glRotate(this.calculateAngle(te, axis, pt, 1.0F, false), axis);
            toAxis(axis);
            GlStateManager.translate(0.5, 0.5, 0.5);
            GlStateManager.scale(0.2, 0.2, 0.2);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(wheel), wheel);
            GlStateManager.popMatrix();
        }
    }

    /** EnergiserRenderer: shaft + a glowing column into the item while it charges */
    static class EnergiserRenderer extends TESRKineticBase<NATiles.EnergiserTE> {
        @Override
        protected void render(NATiles.EnergiserTE te, float pt, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof NABlocks.Energiser)) return;
            this.spinShaft(te, pt, s.getValue(NABlocks.Energiser.FACING).getAxis());
            float size = te.prevSize + (te.size - te.prevSize) * pt;
            if (size <= 0.01F) return;
            float w = size * 0.12F, c = (1 - w) * 0.5F;
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            GlStateManager.depthMask(false);
            float r = 100 / 255F, g = 150 / 255F, b = 200 / 255F, a = 200 / 255F;
            BufferBuilder buf = Tessellator.getInstance().getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            box(buf, c, -1.2F, c, c + w, 0.1F, c + w, r, g, b, a);
            Tessellator.getInstance().draw();
            GlStateManager.depthMask(true);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
        }

        static void box(BufferBuilder b, float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float bl, float a) {
            float[][] q = {
                    {x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0}, {x0, y0, z1, x0, y1, z1, x1, y1, z1, x1, y0, z1},
                    {x0, y0, z0, x0, y1, z0, x0, y1, z1, x0, y0, z1}, {x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0},
                    {x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1}, {x0, y0, z0, x0, y0, z1, x1, y0, z1, x1, y0, z0}};
            for (float[] f : q) for (int i = 0; i < 12; i += 3) b.pos(f[i], f[i + 1], f[i + 2]).color(r, g, bl, a).endVertex();
        }
    }

    // ------------------------------------------------------------------------------------------------ wires
    static ResourceLocation wireTex(String name) { return new ResourceLocation("create", "textures/newage_wire/" + name + ".png"); }

    /** ElectricalConnectorRenderer + Wire: one connector per pair draws the sagging wire; plus the held wire's preview */
    static class WireRenderer extends TileEntitySpecialRenderer<Electric.ConnectorTE> {
        @Override
        public void render(Electric.ConnectorTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            World w = te.getWorld();
            BlockPos pos = te.getPos();
            double ox = x - pos.getX(), oy = y - pos.getY(), oz = z - pos.getZ();
            for (Map.Entry<BlockPos, Electric.WireType> e : te.connections.entrySet()) {
                if (pos.compareTo(e.getKey()) >= 0) continue;
                TileEntity other = w.getTileEntity(e.getKey());
                Vec3d end = other instanceof Electric.ConnectorTE ? ((Electric.ConnectorTE) other).connectionPoint() : new Vec3d(0.5, 0.5, 0.5);
                Vec3d a = te.connectionPoint().add(new Vec3d(pos)), b = end.add(new Vec3d(e.getKey()));
                this.bindTexture(wireTex(e.getValue().texture()));
                drawWire(w, a, b, ox, oy, oz);
            }
            this.hand(te, pt, ox, oy, oz);
        }

        private void hand(Electric.ConnectorTE te, float pt, double ox, double oy, double oz) {
            Minecraft mc = Minecraft.getMinecraft();
            EntityPlayer p = mc.player;
            if (p == null || mc.gameSettings.thirdPersonView != 0) return;
            ItemStack held = p.getHeldItem(EnumHand.MAIN_HAND);
            if (!(held.getItem() instanceof Electric.WireItem)) held = p.getHeldItem(EnumHand.OFF_HAND);
            if (!(held.getItem() instanceof Electric.WireItem) || !te.getPos().equals(Electric.WireItem.bound(held))) return;
            Vec3d eye = p.getPositionEyes(pt), look = p.getLook(pt);
            double reach = mc.playerController.getBlockReachDistance();
            Vec3d end = eye.add(look.scale(reach));
            Vec3d start = te.connectionPoint().add(new Vec3d(te.getPos()));
            RayTraceResult hit = mc.objectMouseOver;
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) {
                TileEntity looked = te.getWorld().getTileEntity(hit.getBlockPos());
                if (looked == te) return;
                if (looked instanceof Electric.ConnectorTE) {
                    if (((Electric.ConnectorTE) looked).isConnected(te.getPos())) return;
                    end = ((Electric.ConnectorTE) looked).connectionPoint().add(new Vec3d(hit.getBlockPos()));
                } else {
                    Vec3d v = hit.hitVec.subtract(look.scale(0.1));
                    if (eye.squareDistanceTo(end) > eye.squareDistanceTo(v)) end = v;
                }
            }
            double d2 = end.squareDistanceTo(start);
            int max = NAConfig.maxWireLength;
            if (d2 > max * max * 4) return;
            this.bindTexture(wireTex(d2 >= max * max ? "red" : ((Electric.WireItem) held.getItem()).type.texture()));
            drawWire(te.getWorld(), start, end, ox, oy, oz);
        }

        @Override
        public boolean isGlobalRenderer(Electric.ConnectorTE te) { return !te.connections.isEmpty(); }
    }

    /** Wire#render: crossed ribbons along a catenary that sags more the longer the wire */
    static void drawWire(World w, Vec3d a, Vec3d b, double ox, double oy, double oz) {
        Vec3d diff = b.subtract(a);
        double len = diff.lengthVector();
        if (len < 1e-4) return;
        Vec3d dir = diff.scale(1 / len);
        Vec3d right = dir.crossProduct(new Vec3d(0, 1, 0));
        Vec3d up = right.lengthSquared() < 1e-4 ? new Vec3d(1, 0, 0) : right.crossProduct(dir).normalize();
        right = right.lengthSquared() < 1e-4 ? new Vec3d(0, 0, 1) : right.normalize();
        int maxLen = NAConfig.maxWireLength;
        float spm = NAConfig.wireSectionsPerMeter;
        int n = Math.max(1, Math.min(MathHelper.ceil(len * spm), MathHelper.ceil(maxLen * Math.sqrt(3) * spm * 2)));
        double sagA = len / maxLen * 0.9 * Math.abs(up.y);
        double ht = NAConfig.wireThickness / 2;
        Vec3d[] cross = {right.scale(ht).add(up.scale(ht)), right.scale(-ht).add(up.scale(-ht)), right.scale(ht).add(up.scale(-ht)), right.scale(-ht).add(up.scale(ht))};

        GlStateManager.disableCull();
        GlStateManager.disableLighting();
        GlStateManager.color(1, 1, 1, 1);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_LMAP_COLOR);
        Vec3d prev = a;
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n;
            double x = t * 2 - 1;
            double sag = (Math.cosh(x) - Math.cosh(1.0)) * sagA;
            Vec3d cur = a.add(diff.scale(t)).add(up.scale(sag));
            int light = w.getCombinedLight(new BlockPos(cur), 0);
            int sky = light >> 16 & 65535, block = light & 65535;
            float v = (i & 1) == 0 ? 0.5F : 0F;
            for (int k = 0; k < 4; k += 2) {
                Vec3d c1 = cross[k], c2 = cross[k + 1];
                vtx(buf, prev.add(c1), ox, oy, oz, 0, 0.5F + v, sky, block);
                vtx(buf, prev.add(c2), ox, oy, oz, 0, v, sky, block);
                vtx(buf, cur.add(c2), ox, oy, oz, 1, v, sky, block);
                vtx(buf, cur.add(c1), ox, oy, oz, 1, 0.5F + v, sky, block);
            }
            prev = cur;
        }
        Tessellator.getInstance().draw();
        GlStateManager.enableLighting();
        GlStateManager.enableCull();
    }

    private static void vtx(BufferBuilder b, Vec3d p, double ox, double oy, double oz, float u, float v, int sky, int block) {
        b.pos(p.x + ox, p.y + oy, p.z + oz).tex(u, v).lightmap(sky, block).color(1F, 1F, 1F, 1F).endVertex();
    }
}
