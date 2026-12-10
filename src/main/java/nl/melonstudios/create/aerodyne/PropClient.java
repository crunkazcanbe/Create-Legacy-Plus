/*
 * Create Propulsion port for Create: Aerodyne Propulsion - item models + renderers (plumes, vector nozzle, optical
 * beam, shafts). Ported from Create Propulsion (MIT) / Create Propulsion: Simulated (GPL-3.0-or-later; the vector
 * nozzle model is CC BY-NC-SA 4.0 art); see META-INF/propulsion/.
 */
package nl.melonstudios.create.aerodyne;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tesr.TESRSplitShaft;
import org.lwjgl.opengl.GL11;

@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CreateAerodyne.MODID)
public final class PropClient {
    private PropClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        if (CreateAerodyne.enabled()) Impl.models();
    }

    @SubscribeEvent
    public static void bake(ModelBakeEvent event) {
        if (CreateAerodyne.enabled()) Impl.bake();
    }

    @SideOnly(Side.CLIENT)
    static final class Impl {
        static IBakedModel nozzle;

        static void models() {
            for (Item i : PropContent.ITEMS) {
                if (i.getRegistryName() == null) continue;
                if (i.getRegistryName().getResourcePath().equals("prop_envelope")) {
                    for (EnumDyeColor c : EnumDyeColor.values())
                        ModelLoader.setCustomModelResourceLocation(i, c.getMetadata(), new ModelResourceLocation(CreateAerodyne.MODID + ":prop_envelope_" + c.getName(), "inventory"));
                } else ModelLoader.setCustomModelResourceLocation(i, 0, new ModelResourceLocation(i.getRegistryName(), "inventory"));
            }
            ClientRegistry.bindTileEntitySpecialRenderer(PropTiles.ThrusterTE.class, new ThrusterRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(PropTiles.OpticalTE.class, new BeamRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(PropTiles.TiltTE.class, new TESRSplitShaft<>());
            ClientRegistry.bindTileEntitySpecialRenderer(PropTiles.StirlingTE.class, new StirlingRenderer());
        }

        static void bake() {
            try {
                IModel m = ModelLoaderRegistry.getModel(new ResourceLocation(CreateAerodyne.MODID, "block/propulsion/partial/vector_thruster_nozzle"));
                nozzle = m.bake(m.getDefaultState(), DefaultVertexFormats.ITEM, ModelLoader.defaultTextureGetter());
            } catch (Exception e) {
                CreateAerodyne.LOG.warn("vector thruster nozzle model", e);
                nozzle = null;
            }
        }
    }

    // ================================================================== thrusters: plumes + the vector nozzle
    @SideOnly(Side.CLIENT)
    static final class ThrusterRenderer extends TileEntitySpecialRenderer<PropTiles.ThrusterTE> {
        @Override
        public void render(PropTiles.ThrusterTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.getWorld() == null) return;
            IBlockState st = te.getWorld().getBlockState(te.getPos());
            if (!(st.getBlock() instanceof PropBlocks.Thruster)) return;
            EnumFacing f = st.getValue(AdBlocks.FACING);
            float s = Math.abs(AdClient.Draw.lerp(te.prevSpool, te.cSpool, pt));
            float ga = AdClient.Draw.lerp(te.prevGimA, te.cGimA, pt), gb = AdClient.Draw.lerp(te.prevGimB, te.cGimB, pt);
            AdClient.Draw.begin(x, y, z);
            boolean vec = te.kind == EngineTE.Kind.VECTOR_THRUSTER;
            double[] pv = AdClient.Draw.pivot(f, false, 8, 8, 4.5);
            if (vec && Impl.nozzle != null) {
                GlStateManager.pushMatrix();
                AdClient.Draw.gimbal(f, ga, gb, pv[0], pv[1], pv[2]);
                AdClient.Draw.faceNorthBased(f);
                GlStateManager.translate(0.5, 0, 0.5);
                GlStateManager.rotate(180, 0, 1, 0);    // the model's exhaust points south
                GlStateManager.translate(-0.5, 0, -0.5);
                AdClient.Draw.solid(Impl.nozzle);
                GlStateManager.popMatrix();
            }
            if (s > 0.03 && te.kind != EngineTE.Kind.RCS_THRUSTER) {
                GlStateManager.pushMatrix();
                if (vec) AdClient.Draw.gimbal(f, ga, gb, pv[0], pv[1], pv[2]);
                AdClient.Draw.faceNorthBased(f);
                switch (te.kind) {
                    case ION_THRUSTER:
                        AdClient.Draw.plume(AdBlocks.Part.PLUME_BEAM, 0.3F + 0.7F * s, 0.75F, 0x9A7BFF, 0.25F + 0.55F * s, true, 8, 8, -1);
                        break;
                    case CREATIVE_THRUSTER:
                        AdClient.Draw.plume(AdBlocks.Part.PLUME_JET, 0.4F + 0.8F * s, 0.7F, 0xFF70E0, 0.3F + 0.5F * s, true, 8, 8, 2);
                        break;
                    case SOLID_THRUSTER:
                        AdClient.Draw.plume(AdBlocks.Part.PLUME_ROCKET, 0.5F + 0.5F * s, 0.8F, 0xFFA040, 0.4F + 0.5F * s, true, 8, 8, -2);
                        break;
                    default:
                        AdClient.Draw.plume(AdBlocks.Part.PLUME_JET, 0.35F + 0.75F * s, 0.75F, 0xFF9A50, 0.25F + 0.6F * s, true, 8, 8, vec ? -2 : -4);
                        AdClient.Draw.plume(AdBlocks.Part.PLUME_JET, 0.2F + 0.4F * s, 0.4F, 0x9AC8FF, 0.3F * s, true, 8, 8, vec ? -2 : -4);
                }
                GlStateManager.popMatrix();
            }
            AdClient.Draw.end();
        }

        @Override
        public boolean isGlobalRenderer(PropTiles.ThrusterTE te) { return true; }
    }

    // ================================================================== optical sensor beam (Propulsion's laser line)
    @SideOnly(Side.CLIENT)
    static final class BeamRenderer extends TileEntitySpecialRenderer<PropTiles.OpticalTE> {
        @Override
        public void render(PropTiles.OpticalTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.getWorld() == null) return;
            IBlockState st = te.getWorld().getBlockState(te.getPos());
            if (!(st.getBlock() instanceof PropBlocks.Optical)) return;
            EnumFacing f = st.getValue(AdBlocks.FACING);
            float len = te.dist <= 0 ? te.effectiveRange() : te.dist;
            boolean on = te.signal > 0;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            switch (f) {   // beam built along -z (north)
                case SOUTH: GlStateManager.rotate(180, 0, 1, 0); break;
                case WEST: GlStateManager.rotate(90, 0, 1, 0); break;
                case EAST: GlStateManager.rotate(-90, 0, 1, 0); break;
                case UP: GlStateManager.rotate(90, 1, 0, 0); break;
                case DOWN: GlStateManager.rotate(-90, 1, 0, 0); break;
                default:
            }
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            GlStateManager.depthMask(false);
            float lx = OpenGlHelper.lastBrightnessX, ly = OpenGlHelper.lastBrightnessY;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            float r = on ? 1F : 0.9F, g = on ? 0.2F : 0.1F, b = on ? 0.15F : 0.1F, a = on ? 0.55F : 0.3F;
            double w = 0.03, z0 = -0.5 - 2 / 16.0, z1 = -0.5 - len;
            Tessellator t = Tessellator.getInstance();
            BufferBuilder buf = t.getBuffer();
            buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            buf.pos(-w, 0, z0).color(r, g, b, a).endVertex(); buf.pos(w, 0, z0).color(r, g, b, a).endVertex();
            buf.pos(w, 0, z1).color(r, g, b, a * 0.4F).endVertex(); buf.pos(-w, 0, z1).color(r, g, b, a * 0.4F).endVertex();
            buf.pos(0, -w, z0).color(r, g, b, a).endVertex(); buf.pos(0, w, z0).color(r, g, b, a).endVertex();
            buf.pos(0, w, z1).color(r, g, b, a * 0.4F).endVertex(); buf.pos(0, -w, z1).color(r, g, b, a * 0.4F).endVertex();
            t.draw();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
            GlStateManager.depthMask(true);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend();
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }

        @Override
        public boolean isGlobalRenderer(PropTiles.OpticalTE te) { return true; }
    }

    /** the Stirling engine's output shaft */
    @SideOnly(Side.CLIENT)
    static final class StirlingRenderer extends TESRKineticBase<PropTiles.StirlingTE> {
        @Override
        protected void render(PropTiles.StirlingTE te, float pt, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof PropBlocks.Stirling)) return;
            this.spinHalfShaft(te, te.getSpeed(), s.getValue(nl.melonstudios.create.block.BlockKineticDirectionalBase.FACING), pt);
        }
    }
}
