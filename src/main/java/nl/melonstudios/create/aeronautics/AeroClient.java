package nl.melonstudios.create.aeronautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tesr.TESRKineticBase;
import org.joml.Vector3d;
import org.lwjgl.opengl.GL11;
import org.valkyrienskies.mod.client.VSKeyHandler;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Aeronautics port, client: item models, propeller / winch / wheel renderers, the hot-air shimmer, the helm HUD and
 * key tooltip, and the ship tile-entity render refresh. Only touches AeroContent / VS when VS is there.
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class AeroClient {
    private AeroClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        if (AeroInit.enabled()) Models.register();
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && AeroInit.enabled()) Refresh.tick();
    }

    @SubscribeEvent
    public static void hud(RenderGameOverlayEvent.Text event) {
        if (AeroInit.enabled()) Hud.draw(event.getResolution());
    }

    // ---- called from common code, only ever on the client
    static void shimmer(World world, double x, double y, double z) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new Shimmer(world, x, y, z));
    }

    static void helmTick(AeroBlocks.HelmTE helm) {
        Entity me = Minecraft.getMinecraft().player;
        if (me != null && me.getUniqueID().equals(helm.pilot)) Hud.helm = new WeakReference<>(helm);
    }

    static void helmTooltip(List<String> tooltip) {
        tooltip.add(I18n.format("create.aeronautics.helm_tip"));
        tooltip.add(keysLine());
        tooltip.add(I18n.format("create.aeronautics.helm_tip_rebind"));
    }

    static String key(KeyBinding k) { return k == null ? "?" : k.getDisplayName(); }

    static String keysLine() {
        return I18n.format("create.aeronautics.helm_keys",
                key(VSKeyHandler.airshipForward) + "/" + key(VSKeyHandler.airshipBackward),
                key(VSKeyHandler.airshipLeft) + "/" + key(VSKeyHandler.airshipRight),
                key(VSKeyHandler.airshipUp), key(VSKeyHandler.airshipDown), key(VSKeyHandler.airshipSpriting),
                key(Minecraft.getMinecraft().gameSettings.keyBindSneak));
    }

    @SideOnly(Side.CLIENT)
    static final class Models {
        static void register() {
            for (Item i : AeroContent.ITEMS) {
                if (i == Item.getItemFromBlock(AeroContent.ENVELOPE) || i == AeroContent.TIRE || i == Item.getItemFromBlock(AeroContent.DYED_SAIL)) continue;
                CreateLegacy.proxy.setItemModel(i);
            }
            for (int m = 0; m < AeroParts.TIRE_NAMES.length; m++) CreateLegacy.proxy.setItemModel(AeroContent.TIRE, m, "tire_" + AeroParts.TIRE_NAMES[m]);
            ClientRegistry.bindTileEntitySpecialRenderer(AeroJoints.SpringTE.class, new SpringRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroMore.TransmissionTE.class, new nl.melonstudios.create.tesr.TESRSplitShaft<>());
            net.minecraftforge.fml.client.registry.RenderingRegistry.registerEntityRenderingHandler(AeroJoints.HoneyGlueEntity.class, HoneyRenderer::new);
            Item env = Item.getItemFromBlock(AeroContent.ENVELOPE);
            for (EnumDyeColor c : EnumDyeColor.values()) CreateLegacy.proxy.setItemModel(env, c.getMetadata(), c.getName() + "_envelope");
            Item sail = Item.getItemFromBlock(AeroContent.DYED_SAIL);
            for (EnumDyeColor c : EnumDyeColor.values()) CreateLegacy.proxy.setItemModel(sail, c.getMetadata(), c.getName() + "_symmetric_sail");
            ClientRegistry.bindTileEntitySpecialRenderer(AeroBlocks.PropellerTE.class, new PropellerRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroParts.WinchTE.class, new WinchRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroParts.WheelTE.class, new WheelRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroBlocks.HelmTE.class, new HelmRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroParts.SensorTE.class, new PilotLinkRenderer());
            AeroFinishClient.register();
            ClientRegistry.bindTileEntitySpecialRenderer(AeroLinkage.HeadTE.class, new LinkRenderer<>());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroLinkage.JointTE.class, new LinkRenderer<>());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroLinkage.RegulatorTE.class, new RegulatorRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AeroLinkage.ConverterTE.class, new ConverterRenderer());
            AeroLinearClient.register();
        }
    }

    /** draw a render-part model (block atlas) with the tile's light, in the current GL frame */
    static void drawPart(IBlockState part, TileEntity te) {
        Minecraft mc = Minecraft.getMinecraft();
        mc.getTextureManager().bindTexture(net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE);
        int light = te.getWorld().getCombinedLight(te.getPos(), 0);
        net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
        mc.getBlockRendererDispatcher().getBlockModelRenderer()
                .renderModelBrightnessColor(mc.getBlockRendererDispatcher().getModelForState(part), 1F, 1F, 1F, 1F);
    }

    /** the helm's wheel (model drawn facing north) turns with the pilot's A/D, for everyone watching */
    @SideOnly(Side.CLIENT)
    static final class HelmRenderer extends net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<AeroBlocks.HelmTE> {
        @Override
        public void render(AeroBlocks.HelmTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof AeroBlocks.Helm)) return;
            float a = te.prevWheel + (te.wheel - te.prevWheel) * pt;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y, z + 0.5);
            GlStateManager.rotate(-((s.getValue(AeroBlocks.HFACING).getHorizontalAngle() + 180) % 360), 0, 1, 0);   // = the blockstate's y
            GlStateManager.translate(0, 10 / 16F, 9.75 / 16F - 0.5);
            GlStateManager.rotate(a, 0, 0, 1);
            GlStateManager.translate(-0.5, -10 / 16F, -9.75 / 16F);
            drawPart(AeroContent.HELM_WHEEL.getDefaultState(), te);
            GlStateManager.popMatrix();
        }
    }

    /** Pilot Link: the arrow on its dial lights up (brighter = stronger) while the chosen key / throttle is on */
    @SideOnly(Side.CLIENT)
    static final class PilotLinkRenderer extends net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<AeroParts.SensorTE> {
        @Override
        public void render(AeroParts.SensorTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.power <= 0 || te.getWorld().getBlockState(te.getPos()).getBlock() != AeroContent.PILOT_LINK) return;
            float k = 0.45F + 0.55F * te.power / 15F;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y + 6.02 / 16, z);
            GlStateManager.disableCull();
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, 240, 240);
            BufferBuilder b = Tessellator.getInstance().getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            // the arrow of the dial texture (pixels): head (5..10, 3..7), stem (7..8, 7..11) - plus a soft glow around it
            quad(b, 4.5F, 2.5F, 10.5F, 11.5F, 1F, 0.35F, 0.1F, 0.35F * k);
            quad(b, 7F, 7F, 8F, 11F, 1F, 0.45F, 0.15F, k);
            b.pos(7 / 16.0, 0, 3 / 16.0).color(1F, 0.45F, 0.15F, k).endVertex();
            b.pos(5 / 16.0, 0, 7 / 16.0).color(1F, 0.45F, 0.15F, k).endVertex();
            b.pos(10 / 16.0, 0, 7 / 16.0).color(1F, 0.45F, 0.15F, k).endVertex();
            b.pos(7.5 / 16.0, 0, 3 / 16.0).color(1F, 0.45F, 0.15F, k).endVertex();
            Tessellator.getInstance().draw();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.enableCull();
            GlStateManager.popMatrix();
        }

        /** a flat quad facing up, counter-clockwise from above (pixels) */
        private static void quad(BufferBuilder b, float x0, float z0, float x1, float z1, float r, float g, float bl, float a) {
            b.pos(x0 / 16, 0, z0 / 16).color(r, g, bl, a).endVertex();
            b.pos(x0 / 16, 0, z1 / 16).color(r, g, bl, a).endVertex();
            b.pos(x1 / 16, 0, z1 / 16).color(r, g, bl, a).endVertex();
            b.pos(x1 / 16, 0, z0 / 16).color(r, g, bl, a).endVertex();
        }
    }

    @SideOnly(Side.CLIENT)
    static final class PropellerRenderer extends TESRKineticBase<AeroBlocks.PropellerTE> {
        @Override
        protected void render(AeroBlocks.PropellerTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroBlocks.Propeller)) return;
            AeroBlocks.PropKind kind = ((AeroBlocks.Propeller) s.getBlock()).kind;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            net.minecraft.block.Block part = kind == AeroBlocks.PropKind.WOODEN ? AeroContent.WOODEN_BLADES
                    : kind == AeroBlocks.PropKind.SMART ? AeroContent.SMART_BLADES
                    : kind == AeroBlocks.PropKind.AUGER ? AeroContent.AUGER_BLADES : AeroContent.PROPELLER_BLADES;
            IBlockState blades = part.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f);
            IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(blades);
            GlStateManager.pushMatrix();
            if (te.tilt != 0) {
                EnumFacing a = AeroBlocks.tiltAxis(f);
                GlStateManager.translate(0.5, 0.5, 0.5);
                GlStateManager.rotate((float) Math.toDegrees(-te.tilt), a.getFrontOffsetX(), a.getFrontOffsetY(), a.getFrontOffsetZ());
                GlStateManager.translate(-0.5, -0.5, -0.5);
            }
            this.spinModel(te, pt, f.getAxis(), model, blades, 1.0F);
            GlStateManager.popMatrix();
        }
    }

    /** the drum turns with the shaft; the rope is drawn from the drum to wherever the connector is right now */
    @SideOnly(Side.CLIENT)
    static final class WinchRenderer extends TESRKineticBase<AeroParts.WinchTE> {
        @Override
        public boolean isGlobalRenderer(AeroParts.WinchTE te) { return true; }

        @Override
        protected void render(AeroParts.WinchTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroParts.Winch)) return;
            EnumFacing f = s.getValue(AeroParts.Winch.FACING);
            IBlockState drum = AeroContent.WINCH_DRUM.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f);
            this.spinModel(te, pt, f.getAxis(), this.mc.getBlockRendererDispatcher().getModelForState(drum), drum, 1.0F);
            World w = te.getWorld();
            AeroParts.ConnectorTE c = AeroParts.live(AeroParts.CONNECTORS, w, te.rope);
            if (c == null) return;
            BlockPos t = c.getPos();
            Vector3d end = new Vector3d(t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5);
            PhysicsObject other = AeroContent.ship(w, t), mine = AeroContent.ship(w, te.getPos());
            if (other != null) other.getShipTransformationManager().getRenderTransform().transformPosition(end, TransformType.SUBSPACE_TO_GLOBAL);
            if (mine != null) mine.getShipTransformationManager().getRenderTransform().transformPosition(end, TransformType.GLOBAL_TO_SUBSPACE);
            BlockPos p = te.getPos();
            double sx = 0.5, sy = 0.1, sz = 0.5;
            double ex = end.x - p.getX(), ey = end.y - p.getY(), ez = end.z - p.getZ();
            rope(sx, sy, sz, ex, ey, ez);
        }

        /** a 2-pixel brown rope as a thin box strip along the line, with a slight sag */
        private static void rope(double sx, double sy, double sz, double ex, double ey, double ez) {
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            Tessellator tes = Tessellator.getInstance();
            BufferBuilder b = tes.getBuffer();
            int seg = 16;
            double len = Math.sqrt((ex - sx) * (ex - sx) + (ey - sy) * (ey - sy) + (ez - sz) * (ez - sz));
            double sag = Math.min(0.5, len * 0.03);
            for (int pass = 0; pass < 2; pass++) {
                b.begin(GL11.GL_QUAD_STRIP, DefaultVertexFormats.POSITION_COLOR);
                double w = 1 / 16.0;
                for (int i = 0; i <= seg; i++) {
                    double u = i / (double) seg;
                    double x = sx + (ex - sx) * u, y = sy + (ey - sy) * u - sag * 4 * u * (1 - u), z = sz + (ez - sz) * u;
                    float shade = (i & 1) == 0 ? 1F : 0.8F;
                    int r = (int) (122 * shade), g = (int) (86 * shade), bl = (int) (52 * shade);
                    if (pass == 0) { b.pos(x - w, y, z).color(r, g, bl, 255).endVertex(); b.pos(x + w, y, z).color(r, g, bl, 255).endVertex(); }
                    else { b.pos(x, y, z - w).color(r, g, bl, 255).endVertex(); b.pos(x, y, z + w).color(r, g, bl, 255).endVertex(); }
                }
                tes.draw();
            }
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
        }
    }

    /** tyre: steered about the vertical, rolling about its axle with the shaft */
    @SideOnly(Side.CLIENT)
    static final class WheelRenderer extends TESRKineticBase<AeroParts.WheelTE> {
        @Override
        protected void render(AeroParts.WheelTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroParts.Wheel)) return;
            EnumFacing f = s.getValue(AeroParts.Wheel.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            IBlockState tire = AeroContent.WHEEL_TIRE.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.5, 0.5);
            if (te.steer != 0) GlStateManager.rotate((float) Math.toDegrees(te.steer), 0, 1, 0);
            float k = (float) (te.radius() / 0.5);                     // the model is the normal tyre: scale to the fitted one
            if (k != 1) {
                GlStateManager.translate(f.getFrontOffsetX() * 0.5 * (k - 1) * 0.5, 0, f.getFrontOffsetZ() * 0.5 * (k - 1) * 0.5);
                GlStateManager.scale(k, k, k);
            }
            GlStateManager.translate(-0.5, -0.5, -0.5);
            this.spinModel(te, pt, f.getAxis(), this.mc.getBlockRendererDispatcher().getModelForState(tire), tire, 1.0F);
            GlStateManager.popMatrix();
        }
    }

    /** a coil between two linked springs, drawn from this end to wherever the other end is now (either may fly) */
    @SideOnly(Side.CLIENT)
    static final class SpringRenderer extends net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<AeroJoints.SpringTE> {
        @Override
        public boolean isGlobalRenderer(AeroJoints.SpringTE te) { return true; }

        @Override
        public void render(AeroJoints.SpringTE te, double x, double y, double z, float pt, int destroy, float alpha) {
            AeroJoints.SpringTE o = te.partner();
            if (o == null || te.self.compareTo(o.self) > 0) return;          // one end draws it
            World w = te.getWorld();
            Vector3d a = te.attach(), b = o.attach();
            PhysicsObject sa = AeroContent.ship(w, te.getPos()), sb = AeroContent.ship(w, o.getPos());
            if (sb != null) sb.getShipTransformationManager().getRenderTransform().transformPosition(b, TransformType.SUBSPACE_TO_GLOBAL);
            if (sa != null) sa.getShipTransformationManager().getRenderTransform().transformPosition(b, TransformType.GLOBAL_TO_SUBSPACE);
            BlockPos p = te.getPos();
            double sx = a.x - p.getX(), sy = a.y - p.getY(), sz = a.z - p.getZ(), ex = b.x - p.getX(), ey = b.y - p.getY(), ez = b.z - p.getZ();
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.glLineWidth(3.0F);
            Tessellator tes = Tessellator.getInstance();
            BufferBuilder buf = tes.getBuffer();
            buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
            Vector3d d = new Vector3d(ex - sx, ey - sy, ez - sz);
            Vector3d u = new Vector3d(d).cross(0, 1, 0);
            if (u.lengthSquared() < 1e-4) u.set(1, 0, 0);
            u.normalize(0.18);
            Vector3d v = new Vector3d(d).cross(u).normalize(0.18);
            int turns = Math.max(6, (int) (d.length() * 3)), seg = turns * 8;
            for (int i = 0; i <= seg; i++) {
                double t = i / (double) seg, ang = t * turns * Math.PI * 2;
                double px = sx + d.x * t + u.x * Math.cos(ang) + v.x * Math.sin(ang);
                double py = sy + d.y * t + u.y * Math.cos(ang) + v.y * Math.sin(ang);
                double pz = sz + d.z * t + u.z * Math.cos(ang) + v.z * Math.sin(ang);
                buf.pos(px, py, pz).color(168, 172, 180, 255).endVertex();
            }
            tes.draw();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }
    }

    /** honey glue box: an amber outline, brighter while you hold honey glue */
    @SideOnly(Side.CLIENT)
    static final class HoneyRenderer extends net.minecraft.client.renderer.entity.Render<AeroJoints.HoneyGlueEntity> {
        HoneyRenderer(net.minecraft.client.renderer.entity.RenderManager m) { super(m); }

        @Override
        public boolean shouldRender(AeroJoints.HoneyGlueEntity e, net.minecraft.client.renderer.culling.ICamera c, double x, double y, double z) { return true; }

        @Override
        public void doRender(AeroJoints.HoneyGlueEntity e, double x, double y, double z, float yaw, float pt) {
            Minecraft mc = Minecraft.getMinecraft();
            boolean holding = mc.player != null && (mc.player.getHeldItemMainhand().getItem() == AeroContent.HONEY_GLUE || mc.player.getHeldItemOffhand().getItem() == AeroContent.HONEY_GLUE);
            net.minecraft.util.math.AxisAlignedBB r = e.region().offset(-e.posX + x, -e.posY + y, -e.posZ + z).grow(0.01);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.glLineWidth(holding ? 3.0F : 1.5F);
            net.minecraft.client.renderer.RenderGlobal.drawSelectionBoundingBox(r, 0.98F, 0.72F, 0.12F, holding ? 1.0F : 0.45F);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
        }

        @Override
        protected net.minecraft.util.ResourceLocation getEntityTexture(AeroJoints.HoneyGlueEntity e) { return net.minecraft.client.renderer.texture.TextureMap.LOCATION_BLOCKS_TEXTURE; }
    }

    /** faint rising heat haze above a burning burner (our own particle on the vanilla sheet) */
    @SideOnly(Side.CLIENT)
    static final class Shimmer extends Particle {
        Shimmer(World w, double x, double y, double z) {
            super(w, x, y, z, 0, 0, 0);
            this.motionX = (this.rand.nextDouble() - 0.5) * 0.01;
            this.motionY = 0.04 + this.rand.nextDouble() * 0.03;
            this.motionZ = (this.rand.nextDouble() - 0.5) * 0.01;
            this.particleMaxAge = 30 + this.rand.nextInt(20);
            this.particleScale = 2.5F + this.rand.nextFloat() * 1.5F;
            this.particleRed = 1.0F; this.particleGreen = 0.93F; this.particleBlue = 0.82F;
            this.particleAlpha = 0.0F;
            this.canCollide = false;
            this.setParticleTextureIndex(1);                 // a soft puff from the vanilla sheet
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            float life = this.particleAge / (float) this.particleMaxAge;
            this.particleAlpha = 0.16F * (float) Math.sin(Math.PI * life);
            this.motionX += (this.rand.nextDouble() - 0.5) * 0.006;   // wobble
            this.motionZ += (this.rand.nextDouble() - 0.5) * 0.006;
            this.motionY *= 1.01;
        }

        @Override
        public int getFXLayer() { return 0; }

        @Override
        public boolean shouldDisableDepth() { return false; }
    }

    /** while piloting one of our helms: the keys, throttle and altitude in the corner */
    @SideOnly(Side.CLIENT)
    static final class Hud {
        static WeakReference<AeroBlocks.HelmTE> helm = new WeakReference<>(null);

        private static Vector3d lastAt;
        private static long lastTick;
        private static double speed, climb;

        /** Aviator's Goggles: altitude (and above sea level), ground speed, climb rate, heading */
        static void goggles(ScaledResolution res) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.player == null || mc.player.getItemStackFromSlot(net.minecraft.inventory.EntityEquipmentSlot.HEAD).getItem() != AeroContent.AVIATOR_GOGGLES) return;
            Vector3d at = new Vector3d(mc.player.posX, mc.player.posY, mc.player.posZ);
            long t = mc.world.getTotalWorldTime();
            if (lastAt != null && t - lastTick >= 5) {
                double dt = (t - lastTick) / 20.0;
                speed = Math.hypot(at.x - lastAt.x, at.z - lastAt.z) / dt;
                climb = (at.y - lastAt.y) / dt;
                lastAt = at; lastTick = t;
            } else if (lastAt == null) { lastAt = at; lastTick = t; }
            FontRenderer fr = mc.fontRenderer;
            int x = res.getScaledWidth() - 118, y = 6;
            net.minecraft.client.gui.Gui.drawRect(x - 4, y - 3, x + 114, y + 46, 0x66000000);
            fr.drawStringWithShadow(I18n.format("create.aeronautics.goggles_alt", Math.round(at.y), String.format("%+d", Math.round(at.y - mc.world.getSeaLevel()))), x, y, 0xC6A0E8);
            fr.drawStringWithShadow(I18n.format("create.aeronautics.goggles_speed", String.format("%.1f", speed), String.format("%+.1f", climb)), x, y + 11, 0xF7CB6C);
            float yaw = net.minecraft.util.math.MathHelper.wrapDegrees(mc.player.rotationYaw + 180);
            String[] dirs = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
            fr.drawStringWithShadow(I18n.format("create.aeronautics.goggles_heading", Math.round((yaw + 360) % 360), dirs[(int) Math.floor(((yaw + 360) % 360 + 22.5) / 45) % 8]), x, y + 22, 0xFFFFFF);
            fr.drawStringWithShadow(I18n.format("create.aeronautics.goggles_fps", net.minecraft.client.Minecraft.getDebugFPS()), x, y + 33, 0xAAAAAA);
        }

        static void draw(ScaledResolution res) {
            Minecraft mc = Minecraft.getMinecraft();
            goggles(res);
            AeroBlocks.HelmTE h = helm.get();
            if (h == null || mc.player == null || h.isInvalid() || !mc.player.getUniqueID().equals(h.pilot) || !mc.player.isRiding()) return;
            FontRenderer fr = mc.fontRenderer;
            int x = 6, y = res.getScaledHeight() / 2 - 20;
            fr.drawStringWithShadow(I18n.format("create.aeronautics.hud_title"), x, y, 0xF7CB6C);
            fr.drawStringWithShadow(keysLine(), x, y + 11, 0xFFFFFF);
            fr.drawStringWithShadow(I18n.format("create.aeronautics.helm_tip_rebind"), x, y + 22, 0xAAAAAA);
            Vector3d at = new Vector3d(h.getPos().getX() + 0.5, h.getPos().getY(), h.getPos().getZ() + 0.5);
            PhysicsObject ship = AeroContent.ship(h.getWorld(), h.getPos());
            if (ship != null) ship.getShipTransformationManager().getRenderTransform().transformPosition(at, TransformType.SUBSPACE_TO_GLOBAL);
            fr.drawStringWithShadow(I18n.format("create.aeronautics.hud_alt", Math.round(at.y)), x, y + 33, 0xC6A0E8);
            fr.drawStringWithShadow(I18n.format("create.aeronautics.hud_cruise", Math.round(h.cruise * 100)), x, y + 44, 0x9FD3A0);
            if (h.liftPct >= 0) {
                int c = h.liftPct >= 115 ? 0x9FD3A0 : h.liftPct >= 100 ? 0xF7CB6C : 0xFF6060;
                fr.drawStringWithShadow(I18n.format("create.aeronautics.hud_lift", h.liftPct), x, y + 55, c);
                if (h.liftPct < 110) fr.drawStringWithShadow(I18n.format("create.aeronautics.hud_heavy"), x, y + 66, c);
            }
        }
    }

    /**
     * A contraption entity in a ship's block space (a bearing's rotor on an airship): GL goes from the camera-relative
     * world (what the contraption render pass set up) into the ship's frame, and the entity's position is shifted next
     * to the ship's render origin for its own transform - small numbers, so the far-away shipyard costs no precision.
     */
    @SideOnly(Side.CLIENT)
    static final class ShipRender {
        private static final double[] SAVED = new double[6];

        static boolean begin(Entity e, float pt) {
            PhysicsObject ship = AeroContent.ship(e.world, new BlockPos(e.posX, e.posY, e.posZ));
            if (ship == null || ship.getShipRenderer() == null) return false;
            BlockPos off = ship.getShipRenderer().offsetPos;
            Entity view = Minecraft.getMinecraft().getRenderViewEntity();
            if (view == null || off == null) return false;
            float vpt = Minecraft.getMinecraft().getRenderPartialTicks();
            GlStateManager.translate(view.lastTickPosX + (view.posX - view.lastTickPosX) * vpt,
                    view.lastTickPosY + (view.posY - view.lastTickPosY) * vpt,
                    view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * vpt);
            ship.getShipRenderer().applyRenderTransform(vpt);
            SAVED[0] = e.posX; SAVED[1] = e.posY; SAVED[2] = e.posZ; SAVED[3] = e.prevPosX; SAVED[4] = e.prevPosY; SAVED[5] = e.prevPosZ;
            e.posX -= off.getX(); e.posY -= off.getY(); e.posZ -= off.getZ();
            e.prevPosX -= off.getX(); e.prevPosY -= off.getY(); e.prevPosZ -= off.getZ();
            return true;
        }

        static void end(Entity e) {
            e.posX = SAVED[0]; e.posY = SAVED[1]; e.posZ = SAVED[2]; e.prevPosX = SAVED[3]; e.prevPosY = SAVED[4]; e.prevPosZ = SAVED[5];
        }
    }

    /**
     * Valkyrien Skies collects a ship chunk's tile entities for rendering only when a render chunk is rebuilt; a
     * kinetic tile placed onto a ship that is already flying could be missed (no spinning shaft / blades until a
     * reload). Every second, hand every renderable tile of every loaded ship to the render list again (a set, so
     * re-adding is free) and drop the ones that are gone.
     */
    @SideOnly(Side.CLIENT)
    static final class Refresh {
        private static final Set<TileEntity> ADDED = new HashSet<>();

        static void tick() {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc.world == null || mc.renderGlobal == null) { ADDED.clear(); return; }
            if (mc.world.getTotalWorldTime() % 20 != 0) return;
            List<TileEntity> add = new ArrayList<>(), gone = new ArrayList<>();
            for (TileEntity te : ADDED) if (te.isInvalid() || te.getWorld() != mc.world) gone.add(te);
            ADDED.removeAll(gone);
            Iterable<PhysicsObject> ships = ValkyrienUtils.getPhysosLoadedInWorld(mc.world);
            if (ships != null) for (PhysicsObject ship : ships) {
                if (ship.getClaimedChunkCache() == null) continue;
                for (Chunk c : ship.getClaimedChunkCache()) {
                    if (c == null) continue;
                    for (TileEntity te : c.getTileEntityMap().values())
                        if (!te.isInvalid() && TileEntityRendererDispatcher.instance.getRenderer(te) != null && ADDED.add(te)) add.add(te);
                }
            }
            if (!add.isEmpty() || !gone.isEmpty()) mc.renderGlobal.updateTileEntities(gone, add);
        }
    }

    /**
     * Transmission & Linkage: the rod between two linked heads, built like upstream's renderers (HydraulicConnectionHead-
     * / UniversalJointRenderer): every piece is anchored at the heads' block CENTRES (the pivot inside each head's socket),
     * so it reaches into both heads at any length or angle.
     * Pneumatic: a hinge sleeve in each head, the fixed cylinder (scaled 0.85) leaving this head and the thin piston core
     * stretched centre to centre. Joint: a sleeve in each head (lugs turned onto that head's spinning yoke), the thin core
     * stretched between the sleeves and the fixed brass / andesite link in the middle, all spinning with the shaft.
     */
    @SideOnly(Side.CLIENT)
    static final class LinkRenderer<T extends TileEntity & AeroLinkage.Linked> extends net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer<T> {
        private static final double CORE_LEN = 24 / 16.0, ROD_SCALE = 0.85, ROD_OFFSET = 0.125, SLEEVE_LEN = 4 / 16.0;

        @Override
        public boolean isGlobalRenderer(T te) { return true; }

        @Override
        public void render(T te, double x, double y, double z, float pt, int destroy, float alpha) {
            if (te instanceof AeroLinkage.JointTE) JOINT_SHAFT.render((AeroLinkage.JointTE) te, x, y, z, pt, destroy, alpha);
            AeroLinkage.Linked o = AeroLinkage.live(te.getWorld(), te.partner());
            if (o == null || te.self().compareTo(o.self()) > 0) return;                  // one end draws it
            World w = te.getWorld();
            BlockPos p = te.getPos();
            PhysicsObject sa = AeroContent.ship(w, p), sb = AeroContent.ship(w, o.pos());
            Vector3d a = centre(p), b = toOwnSpace(centre(o.pos()), sa, sb, false);
            Vector3d d = new Vector3d(b).sub(a);
            double len = d.length();
            if (len < 1e-3) return;
            d.div(len);
            int rod = te.rod();
            GlStateManager.pushMatrix();
            GlStateManager.translate(x - p.getX(), y - p.getY(), z - p.getZ());        // world-local block coords from here
            if (rod == AeroLinkage.ROD_PNEUMATIC || rod == AeroLinkage.ROD_CREATIVE) {
                piece(AeroContent.TL_ROD_SLEEVE, te, a, d, 0, 1);
                piece(AeroContent.TL_ROD_SLEEVE, te, b, new Vector3d(d).negate(), 0, 1);
                piece(rod == AeroLinkage.ROD_CREATIVE ? AeroContent.TL_CREATIVE_ROD : AeroContent.TL_ROD, te,
                        new Vector3d(d).mul(ROD_OFFSET).add(a), d, 0, ROD_SCALE);
                piece(AeroContent.TL_THIN_CORE, te, a, d, 0, len / CORE_LEN);
            } else {
                AeroLinkage.JointTE j = (AeroLinkage.JointTE) te, jo = (AeroLinkage.JointTE) o;
                float spin = JOINT_SHAFT.angle(j, pt);
                EnumFacing fa = j.getState().getValue(BlockKineticDirectionalBase.FACING);
                // the spin is about the head's facing; seen along the rod it may run the other way
                float coreSpin = axisVec(fa.getAxis()).dot(d) >= 0 ? spin : -spin;
                piece(AeroContent.TL_JOINT_SLEEVE, te, a, d, roll(d, yokeRef(j, pt), 0), 1);
                Vector3d nd = new Vector3d(d).negate();
                piece(AeroContent.TL_JOINT_SLEEVE, te, b, nd, roll(nd, toOwnSpace(yokeRef(jo, pt), sa, sb, true), 0), 1);
                double core = len - 2 * SLEEVE_LEN;
                if (core > 0) piece(AeroContent.TL_THIN_CORE, te, new Vector3d(d).mul(SLEEVE_LEN).add(a), d, coreSpin, core / CORE_LEN);
                piece(rod == AeroLinkage.ROD_ANDESITE ? AeroContent.TL_ANDESITE_LINK : AeroContent.TL_JOINT_LINK, te,
                        new Vector3d(d).mul(len / 2 - CORE_LEN / 2).add(a), d, coreSpin, 1);
            }
            GlStateManager.popMatrix();
        }

        private static Vector3d centre(BlockPos p) { return new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

        private static Vector3d axisVec(EnumFacing.Axis ax) { return new Vector3d(ax == EnumFacing.Axis.X ? 1 : 0, ax == EnumFacing.Axis.Y ? 1 : 0, ax == EnumFacing.Axis.Z ? 1 : 0); }

        /** the partner's point / direction (in its own ship space) into this head's ship space */
        private static Vector3d toOwnSpace(Vector3d v, @javax.annotation.Nullable PhysicsObject sa, @javax.annotation.Nullable PhysicsObject sb, boolean dir) {
            if (sb != null) {
                if (dir) sb.getShipTransformationManager().getRenderTransform().transformDirection(v, TransformType.SUBSPACE_TO_GLOBAL);
                else sb.getShipTransformationManager().getRenderTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
            }
            if (sa != null) {
                if (dir) sa.getShipTransformationManager().getRenderTransform().transformDirection(v, TransformType.GLOBAL_TO_SUBSPACE);
                else sa.getShipTransformationManager().getRenderTransform().transformPosition(v, TransformType.GLOBAL_TO_SUBSPACE);
            }
            return v;
        }

        /** the yoke's prong axis: the model's +X through the blockstate's y-turn, then spun with the shaft */
        private static Vector3d yokeRef(AeroLinkage.JointTE j, float pt) {
            EnumFacing f = j.getState().getValue(BlockKineticDirectionalBase.FACING);
            Vector3d r = f == EnumFacing.EAST ? new Vector3d(0, 0, 1) : f == EnumFacing.SOUTH ? new Vector3d(-1, 0, 0)
                    : f == EnumFacing.WEST ? new Vector3d(0, 0, -1) : new Vector3d(1, 0, 0);
            new org.joml.Quaterniond().rotateAxis(Math.toRadians(JOINT_SHAFT.angle(j, pt)), axisVec(f.getAxis())).transform(r);
            return r;
        }

        /** roll (degrees about the rod) that turns the sleeve's +X lugs onto ref, after +Y was turned onto d */
        private static float roll(Vector3d d, Vector3d ref, float fallback) {
            Vector3d cur = align(d).transform(new Vector3d(1, 0, 0));
            Vector3d t = new Vector3d(ref).sub(new Vector3d(d).mul(ref.dot(d)));
            cur.sub(new Vector3d(d).mul(cur.dot(d)));
            if (t.lengthSquared() < 1e-6 || cur.lengthSquared() < 1e-6) return fallback;
            t.normalize(); cur.normalize();
            return (float) Math.toDegrees(Math.atan2(new Vector3d(cur).cross(t).dot(d), cur.dot(t)));
        }

        private static org.joml.Quaterniond align(Vector3d d) { return new org.joml.Quaterniond().rotationTo(0, 1, 0, d.x, d.y, d.z); }

        /** one model piece: its origin at `at`, +Y turned onto d, rolled about d, stretched along d */
        private static void piece(net.minecraft.block.Block part, TileEntity te, Vector3d at, Vector3d d, float rollDeg, double scaleY) {
            org.joml.Quaterniond q = align(d);
            double ang = 2 * Math.acos(Math.max(-1, Math.min(1, q.w))), s = Math.sqrt(Math.max(0, 1 - q.w * q.w));
            GlStateManager.pushMatrix();
            GlStateManager.translate(at.x, at.y, at.z);
            if (s > 1e-6) GlStateManager.rotate((float) Math.toDegrees(ang), (float) (q.x / s), (float) (q.y / s), (float) (q.z / s));
            if (rollDeg != 0) GlStateManager.rotate(rollDeg, 0, 1, 0);
            GlStateManager.scale(1, scaleY, 1);
            drawPart(part.getDefaultState(), te);
            GlStateManager.popMatrix();
        }
    }

    @SideOnly(Side.CLIENT)
    static final class JointShaft extends TESRKineticBase<AeroLinkage.JointTE> {
        @Override
        protected void render(AeroLinkage.JointTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroLinkage.JointHead)) return;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            // upstream's spinning brass yoke on the head's front: the joint sleeve sits in its prongs at the block centre
            IBlockState yoke = AeroContent.TL_JOINT_YOKE.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f);
            this.rotateModel(this.angle(te, pt), f.getAxis(), this.mc.getBlockRendererDispatcher().getModelForState(yoke), yoke, 1.0F);
        }

        float angle(AeroLinkage.JointTE te, float pt) { return this.calculateAngle(te, te.getState().getValue(BlockKineticDirectionalBase.FACING).getAxis(), pt, te.getSpeed()); }
    }

    static final JointShaft JOINT_SHAFT = new JointShaft();

    @SideOnly(Side.CLIENT)
    static final class RegulatorRenderer extends TESRKineticBase<AeroLinkage.RegulatorTE> {
        @Override
        protected void render(AeroLinkage.RegulatorTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroLinkage.Regulator)) return;
            this.spinShaft(te, pt, ((AeroLinkage.Regulator) s.getBlock()).getRotationAxis(s));
        }
    }

    @SideOnly(Side.CLIENT)
    static final class ConverterRenderer extends TESRKineticBase<AeroLinkage.ConverterTE> {
        @Override
        protected void render(AeroLinkage.ConverterTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof AeroLinkage.Converter)) return;
            this.spinHalfShaft(te, te.getSpeed(), s.getValue(BlockKineticDirectionalBase.FACING), pt);
        }
    }
}
