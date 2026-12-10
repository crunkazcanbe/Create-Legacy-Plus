package nl.melonstudios.create.aerodyne;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3i;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tesr.TESRKineticBase;
import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.Random;

/** item models, fluid sprites and the TESRs (rotors, gimbals, petals, additive plumes). */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CreateAerodyne.MODID)
public final class AdClient {
    private AdClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        if (CreateAerodyne.enabled()) Impl.models();
    }

    @SubscribeEvent
    public static void sprites(TextureStitchEvent.Pre event) {
        if (CreateAerodyne.enabled()) Impl.sprites(event);
    }

    @SubscribeEvent
    public static void ponders(nl.melonstudios.ponder.event.RegisterPondersEvent event) {
        if (CreateAerodyne.enabled()) AdPonder.register(event.getRegistrar());
    }

    @SideOnly(Side.CLIENT)
    static final class Impl {
        static void models() {
            for (Item i : AdContent.ITEMS)
                ModelLoader.setCustomModelResourceLocation(i, 0, new ModelResourceLocation(i.getRegistryName(), "inventory"));
            ClientRegistry.bindTileEntitySpecialRenderer(EngineTE.class, new EngineRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(Airliner.AirlinerTE.class, new AirlinerRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AdTiles.FanPartTE.class, new FanRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AdTiles.BoosterTE.class, new BoosterRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AdTiles.ControllerTE.class, new ControllerRenderer());
            ClientRegistry.bindTileEntitySpecialRenderer(AdTiles.RcsTE.class, new ShaftRenderer<AdTiles.RcsTE>());
            ClientRegistry.bindTileEntitySpecialRenderer(AdTiles.LiquefierTE.class, new ShaftRenderer<AdTiles.LiquefierTE>());
            net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new AdHud.PonderCommand());
        }

        static void sprites(TextureStitchEvent.Pre event) {
            AdFx.SMOKE_SPRITE = event.getMap().registerSprite(new net.minecraft.util.ResourceLocation(CreateAerodyne.MODID, "particle/soft_smoke"));
            AdFx.FLAME_SPRITE = event.getMap().registerSprite(new net.minecraft.util.ResourceLocation(CreateAerodyne.MODID, "particle/soft_flame"));
            AdFx.SPARK_SPRITE = event.getMap().registerSprite(new net.minecraft.util.ResourceLocation(CreateAerodyne.MODID, "particle/soft_spark"));
            for (Fluid f : new Fluid[]{AdContent.kerosene, AdContent.liquidOxygen}) {
                if (f == null || !AdContent.ownsFluid(f)) continue;
                event.getMap().registerSprite(f.getStill());
                event.getMap().registerSprite(f.getFlowing());
            }
        }
    }

    // ================================================================== drawing helpers
    @SideOnly(Side.CLIENT)
    static final class Draw {
        private static final Random R = new Random();

        static IBakedModel part(AdBlocks.Part p) {
            IBlockState s = AdContent.RENDER_PART.getDefaultState().withProperty(AdBlocks.PART, p);
            return Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(s);
        }

        /** model space (exhaust NORTH) -> the block's facing */
        static void faceNorthBased(EnumFacing f) {
            GlStateManager.translate(0.5, 0.5, 0.5);
            switch (f) {
                case SOUTH: GlStateManager.rotate(180, 0, 1, 0); break;
                case WEST: GlStateManager.rotate(90, 0, 1, 0); break;
                case EAST: GlStateManager.rotate(-90, 0, 1, 0); break;
                case UP: GlStateManager.rotate(90, 1, 0, 0); break;
                case DOWN: GlStateManager.rotate(-90, 1, 0, 0); break;
                default:
            }
            GlStateManager.translate(-0.5, -0.5, -0.5);
        }

        /** model space (exhaust DOWN) -> the block's facing */
        static void faceDownBased(EnumFacing f) {
            GlStateManager.translate(0.5, 0.5, 0.5);
            switch (f) {
                case UP: GlStateManager.rotate(180, 1, 0, 0); break;
                case NORTH: GlStateManager.rotate(90, 1, 0, 0); break;
                case SOUTH: GlStateManager.rotate(-90, 1, 0, 0); break;
                case EAST: GlStateManager.rotate(90, 0, 0, 1); break;
                case WEST: GlStateManager.rotate(-90, 0, 0, 1); break;
                default:
            }
            GlStateManager.translate(-0.5, -0.5, -0.5);
        }

        /** gimbal rotations in block space about a pivot (block coords 0..1) */
        static void gimbal(EnumFacing f, float a, float b, double px, double py, double pz) {
            EnumFacing[] ax = EngineTE.gimbalAxes(f);
            GlStateManager.translate(px, py, pz);
            GlStateManager.rotate(a, ax[0].getFrontOffsetX(), ax[0].getFrontOffsetY(), ax[0].getFrontOffsetZ());
            GlStateManager.rotate(b, ax[1].getFrontOffsetX(), ax[1].getFrontOffsetY(), ax[1].getFrontOffsetZ());
            GlStateManager.translate(-px, -py, -pz);
        }

        /** where a model-space point (pixels, exhaust-north or -down base) lands in block space */
        static double[] pivot(EnumFacing f, boolean downBased, double mx, double my, double mz) {
            double x = mx / 16 - 0.5, y = my / 16 - 0.5, z = mz / 16 - 0.5;
            double rx = x, ry = y, rz = z;
            if (!downBased) {
                switch (f) {
                    case SOUTH: rx = -x; rz = -z; break;
                    case WEST: rx = z; rz = -x; break;      // rotY(+90): x' = x c + z s, z' = -x s + z c
                    case EAST: rx = -z; rz = x; break;
                    case UP: ry = -z; rz = y; break;         // rotX(+90): y' = y c - z s, z' = y s + z c
                    case DOWN: ry = z; rz = -y; break;
                    default:
                }
            } else {
                switch (f) {
                    case UP: ry = -y; rz = -z; break;
                    case NORTH: ry = -z; rz = y; break;
                    case SOUTH: ry = z; rz = -y; break;
                    case EAST: rx = -y; ry = x; break;       // rotZ(+90): x' = x c - y s, y' = x s + y c
                    case WEST: rx = y; ry = -x; break;
                    default:
                }
            }
            return new double[]{rx + 0.5, ry + 0.5, rz + 0.5};
        }

        static void model(IBakedModel m, int argb) {
            for (EnumFacing side : EnumFacing.VALUES) quads(m.getQuads(null, side, 0), argb);
            quads(m.getQuads(null, null, 0), argb);
        }

        static void quads(List<BakedQuad> qs, int argb) {
            Tessellator t = Tessellator.getInstance();
            BufferBuilder b = t.getBuffer();
            for (BakedQuad q : qs) {
                b.begin(GL11.GL_QUADS, DefaultVertexFormats.ITEM);
                b.addVertexData(q.getVertexData());
                b.putColor4(argb);
                Vec3i n = q.getFace().getDirectionVec();
                b.putNormal(n.getX(), n.getY(), n.getZ());
                t.draw();
            }
        }

        /** shaded solid part (rotor/nozzle) */
        static void solid(IBakedModel m) {
            GlStateManager.enableCull();
            model(m, 0xFFFFFFFF);
        }

        /**
         * additive glowing plume: model-space length scaled about the nozzle exit, full-bright, flickering. `axisZ`:
         * plume runs along -z (north-based models) else along -y.
         */
        static void plume(AdBlocks.Part p, float len, float width, int rgb, float alpha, boolean axisZ, double ex, double ey, double ez) {
            IBakedModel m = part(p);
            switch (p) {   // the plume models are 16 px long; stretch to the real length
                case PLUME_JET: len *= 1.6F; break;
                case PLUME_FAN: len *= 2.5F; break;
                case PLUME_ROCKET: len *= 2.75F; break;
                case PLUME_BEAM: len *= 2.5F; break;
                default:
            }
            GlStateManager.pushMatrix();
            float fl = 0.9F + R.nextFloat() * 0.2F;
            GlStateManager.translate(ex / 16, ey / 16, ez / 16);
            if (axisZ) GlStateManager.scale(width, width, len * fl);
            else GlStateManager.scale(width, len * fl, width);
            GlStateManager.translate(-ex / 16, -ey / 16, -ez / 16);
            GlStateManager.disableLighting();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            GlStateManager.depthMask(false);
            GlStateManager.disableCull();
            float lx = OpenGlHelper.lastBrightnessX, ly = OpenGlHelper.lastBrightnessY;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
            model(m, (a << 24) | (rgb & 0xFFFFFF));
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
            GlStateManager.enableCull();
            GlStateManager.depthMask(true);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend();
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }

        static void begin(double x, double y, double z) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.color(1, 1, 1, 1);
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
            GlStateManager.shadeModel(GL11.GL_SMOOTH);
        }

        static void end() {
            net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
            GlStateManager.popMatrix();
        }

        static float lerp(float a, float b, float t) { return a + (b - a) * t; }
    }

    // ================================================================== flight controller
    /** throttle + lift handles lean with the settings, the stick tilts with pitch (Space / X) and A/D, Ctrl presses its button */
    @SideOnly(Side.CLIENT)
    static final class ControllerRenderer extends TileEntitySpecialRenderer<AdTiles.ControllerTE> {
        @Override
        public void render(AdTiles.ControllerTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.getWorld() == null) return;
            IBlockState st = te.getWorld().getBlockState(te.getPos());
            if (st.getBlock() != AdContent.CONTROLLER) return;
            EnumFacing f = st.getValue(AdBlocks.HFACING);
            Draw.begin(x, y, z);
            GlStateManager.translate(0.5, 0, 0.5);
            GlStateManager.rotate(-((f.getHorizontalAngle() + 180) % 360), 0, 1, 0);       // = the blockstate's y (model faces north)
            GlStateManager.translate(-0.5, 0, -0.5);
            float[] handles = {Draw.lerp(te.prevThrShown, te.thrShown, pt), Draw.lerp(te.prevLiftShown, te.liftShown, pt)};
            for (int i = 0; i < 2; i++) {                                                      // throttle (left), lift (right)
                GlStateManager.pushMatrix();
                GlStateManager.translate((3.9 + i * 2.2) / 16, 9.5 / 16, 11.3 / 16);
                GlStateManager.rotate(10F - 40F * handles[i], 1, 0, 0);                        // forward = away from the pilot
                GlStateManager.translate(-3.9 / 16, -9.5 / 16, -11.3 / 16);
                Draw.solid(Draw.part(AdBlocks.Part.CONTROLLER_LEVER));
                GlStateManager.popMatrix();
            }
            GlStateManager.translate(11.5 / 16, 8 / 16.0, 11.5 / 16);
            GlStateManager.rotate(Draw.lerp(te.prevStickPitch, te.stickPitch, pt), 1, 0, 0);   // + = pulled back toward the pilot
            GlStateManager.rotate(Draw.lerp(te.prevStickRoll, te.stickRoll, pt), 0, 0, 1);     // + = to the pilot's left
            GlStateManager.translate(-11.5 / 16, -8 / 16.0, -11.5 / 16);
            Draw.solid(Draw.part(AdBlocks.Part.CONTROLLER_STICK));
            GlStateManager.translate(0, -0.9 / 16 * Draw.lerp(te.prevButton, te.button, pt), 0);
            Draw.solid(Draw.part(AdBlocks.Part.CONTROLLER_BUTTON));
            Draw.end();
        }
    }

    // ================================================================== engines
    @SideOnly(Side.CLIENT)
    static final class EngineRenderer extends TileEntitySpecialRenderer<EngineTE> {
        @Override
        public void render(EngineTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.getWorld() == null) return;
            IBlockState st = te.getWorld().getBlockState(te.getPos());
            if (!(st.getBlock() instanceof AdBlocks.Engine)) return;
            EnumFacing f = st.getValue(AdBlocks.FACING);
            float s = Math.abs(Draw.lerp(te.prevSpool, te.cSpool, pt));
            float ga = Draw.lerp(te.prevGimA, te.cGimA, pt), gb = Draw.lerp(te.prevGimB, te.cGimB, pt);
            float rot = te.rotor < te.prevRotor ? te.rotor + 360 : te.rotor;
            rot = Draw.lerp(te.prevRotor, rot, pt);
            boolean reverse = te.cSpool < 0;
            Draw.begin(x, y, z);
            switch (te.kind) {
                case TURBOJET: {
                    GlStateManager.pushMatrix();
                    Draw.faceNorthBased(f);
                    GlStateManager.translate(0.5, 0.5, 0.5);
                    GlStateManager.rotate(rot, 0, 0, 1);
                    GlStateManager.translate(-0.5, -0.5, -0.5);
                    Draw.solid(Draw.part(AdBlocks.Part.JET_ROTOR));
                    GlStateManager.popMatrix();
                    if (s > 0.03 && !reverse) {
                        GlStateManager.pushMatrix();
                        Draw.faceNorthBased(f);
                        Draw.plume((AdBlocks.Part.PLUME_JET), 0.35F + 0.75F * s, 0.8F + 0.25F * s, 0xFFB060, 0.25F + 0.6F * s, true, 8, 8, 0);
                        GlStateManager.popMatrix();
                    }
                    break;
                }
                case VECTOR:
                case AFTERBURNER: {
                    boolean vec = te.kind == EngineTE.Kind.VECTOR;
                    double[] pv = Draw.pivot(f, false, 8, 8, 6.5);
                    GlStateManager.pushMatrix();
                    if (vec) Draw.gimbal(f, ga, gb, pv[0], pv[1], pv[2]);
                    Draw.faceNorthBased(f);
                    if (vec) Draw.solid(Draw.part(AdBlocks.Part.VECTOR_GIMBAL));
                    else {
                        float open = te.abLit ? 1.1F : 0.94F;
                        GlStateManager.translate(0.5, 0.5, 0);
                        GlStateManager.scale(open, open, 1);
                        GlStateManager.translate(-0.5, -0.5, 0);
                        Draw.solid(Draw.part(AdBlocks.Part.AB_PETALS));
                    }
                    GlStateManager.popMatrix();
                    if (s > 0.03 && !reverse && te.formed) {
                        GlStateManager.pushMatrix();
                        if (vec) Draw.gimbal(f, ga, gb, pv[0], pv[1], pv[2]);
                        Draw.faceNorthBased(f);
                        double exitZ = vec ? -2 : -3;
                        if (te.abLit) {
                            Draw.plume((AdBlocks.Part.PLUME_FAN), 1.15F, 0.95F, 0xFF8A40, 0.6F, true, 8, 8, exitZ);
                            Draw.plume((AdBlocks.Part.PLUME_FAN), 0.7F, 0.55F, 0x8FB8FF, 0.5F, true, 8, 8, exitZ);   // blue core / diamonds
                        } else {
                            Draw.plume((AdBlocks.Part.PLUME_FAN), 0.25F + 0.55F * s, 0.75F + 0.2F * s, 0xFFB872, 0.2F + 0.45F * s, true, 8, 8, exitZ);
                        }
                        GlStateManager.popMatrix();
                    }
                    break;
                }
                case ROCKET: {
                    double[] pv = Draw.pivot(f, true, 8, 12.8, 8);
                    GlStateManager.pushMatrix();
                    Draw.gimbal(f, ga, gb, pv[0], pv[1], pv[2]);
                    Draw.faceDownBased(f);
                    Draw.solid(Draw.part(AdBlocks.Part.ROCKET_GIMBAL));
                    if (s > 0.03) {
                        GlStateManager.translate(0, -15.5 / 16, 0);
                        Draw.plume((AdBlocks.Part.PLUME_ROCKET), 0.4F + 0.7F * s, 0.85F + 0.15F * s, 0xFFA850, 0.3F + 0.65F * s, false, 8, 0, 8);
                        Draw.plume((AdBlocks.Part.PLUME_ROCKET), 0.3F + 0.4F * s, 0.45F, 0xFFF0D0, 0.5F * s, false, 8, 0, 8);
                    }
                    GlStateManager.popMatrix();
                    break;
                }
                case BEAM: {
                    if (s > 0.03) {
                        GlStateManager.pushMatrix();
                        Draw.faceNorthBased(f);
                        Draw.plume((AdBlocks.Part.PLUME_BEAM), 0.2F + 0.8F * s, 0.8F + 0.3F * s, 0x70D0FF, 0.3F + 0.6F * s, true, 8, 8, -0.6);
                        GlStateManager.popMatrix();
                    }
                    break;
                }
                default:
            }
            Draw.end();
        }

        @Override
        public boolean isGlobalRenderer(EngineTE te) { return true; }
    }

    @SideOnly(Side.CLIENT)
    static final class FanRenderer extends TileEntitySpecialRenderer<AdTiles.FanPartTE> {
        @Override
        public void render(AdTiles.FanPartTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.getWorld() == null) return;
            IBlockState st = te.getWorld().getBlockState(te.getPos());
            if (st.getBlock() != AdContent.FAN_INTAKE) return;
            EnumFacing f = st.getValue(AdBlocks.FACING);
            float rot = te.rotor < te.prevRotor ? te.rotor + 360 : te.rotor;
            rot = Draw.lerp(te.prevRotor, rot, pt);
            Draw.begin(x, y, z);
            Draw.faceNorthBased(f);
            GlStateManager.translate(0.5, 0.5, 0.5);
            GlStateManager.rotate(rot, 0, 0, 1);
            GlStateManager.translate(-0.5, -0.5, -0.5);
            Draw.solid(Draw.part(AdBlocks.Part.FAN_ROTOR));
            Draw.end();
        }
    }

    @SideOnly(Side.CLIENT)
    static final class BoosterRenderer extends TileEntitySpecialRenderer<AdTiles.BoosterTE> {
        @Override
        public void render(AdTiles.BoosterTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.getWorld() == null || te.cBurn < 0.05) return;
            IBlockState st = te.getWorld().getBlockState(te.getPos());
            if (st.getBlock() != AdContent.BOOSTER_NOZZLE) return;
            EnumFacing f = st.getValue(AdBlocks.FACING);
            float s = Math.min(1, te.cBurn / Math.max(1, te.casings));
            Draw.begin(x, y, z);
            Draw.faceDownBased(f);
            GlStateManager.translate(0, -3.0 / 16, 0);
            Draw.plume((AdBlocks.Part.PLUME_ROCKET), 0.6F + 0.5F * s, 0.62F, 0xFFC070, 0.9F, false, 8, 0, 8);
            Draw.end();
        }

        @Override
        public boolean isGlobalRenderer(AdTiles.BoosterTE te) { return true; }
    }

    /** RCS pod / Air Liquefier: the half shaft spinning into the base */
    @SideOnly(Side.CLIENT)
    static final class ShaftRenderer<T extends nl.melonstudios.create.tileentity.TileEntityKinetic> extends TESRKineticBase<T> {
        @Override
        protected void render(T te, float pt, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!s.getPropertyKeys().contains(nl.melonstudios.create.block.BlockKineticDirectionalBase.FACING)) return;
            EnumFacing f = s.getValue(nl.melonstudios.create.block.BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
        }
    }

    // ================================================================== airliner turbofan
    /**
     * The whole 3x3x5 nacelle is drawn here (the blocks are invisible): static cowl / core parts, the translating
     * reverser sleeve (slides 8 px aft and opens the cascades), 22 fan blades + the swirl spinner turning with N1,
     * the hot core glow (no flame: a high-bypass exhaust is only heat shimmer, see AdFx.airlinerTick). Model space = exhaust NORTH, parts shifted by Part.oz px.
     */
    @SideOnly(Side.CLIENT)
    static final class AirlinerRenderer extends TileEntitySpecialRenderer<Airliner.AirlinerTE> {
        static IBakedModel part(Airliner.Part p) {
            return Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(AdContent.AIRLINER_PART.getDefaultState().withProperty(Airliner.PART, p));
        }

        static void at(Airliner.Part p, double extraZ) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, 0, (p.oz + extraZ) / 16.0);
            Draw.solid(part(p));
            GlStateManager.popMatrix();
        }

        @Override
        public void render(Airliner.AirlinerTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            if (te.getWorld() == null) return;
            IBlockState st = te.getWorld().getBlockState(te.getPos());
            if (st.getBlock() != AdContent.AIRLINER) return;
            EnumFacing f = st.getValue(AdBlocks.FACING);
            float s = Math.abs(Draw.lerp(te.prevSpool, te.cSpool, pt));
            float rev = Draw.lerp(te.prevRev, te.cRev, pt);
            float rot = te.blade < te.prevBlade ? te.blade + 360 : te.blade;
            rot = Draw.lerp(te.prevBlade, rot, pt);
            Draw.begin(x, y, z);
            Draw.faceNorthBased(f);
            at(Airliner.Part.AL_FRONT, 0);
            at(Airliner.Part.AL_MID, 0);
            at(Airliner.Part.AL_CASCADE, 0);
            at(Airliner.Part.AL_TAIL, 0);
            at(Airliner.Part.AL_SLEEVE, -8 * rev);
            // fan: 22 blades + spinner about the engine axis (block centre in x/y)
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5, 0.5, 0);
            GlStateManager.rotate(rot, 0, 0, 1);
            GlStateManager.translate(-0.5, -0.5, 0);
            at(Airliner.Part.AL_SPINNER, 0);
            IBakedModel blade = part(Airliner.Part.AL_BLADE);
            for (int i = 0; i < 22; i++) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5, 0.5, Airliner.Part.AL_BLADE.oz / 16.0);
                GlStateManager.rotate(i * (360F / 22F), 0, 0, 1);
                GlStateManager.translate(-0.5, -0.5, 0);
                Draw.solid(blade);
                GlStateManager.popMatrix();
            }
            GlStateManager.popMatrix();
            if (s > 0.05) {
                // hot turbine glow + faint core / bypass plume (airliners do not flame: mostly shimmer)
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, 0, Airliner.Part.AL_GLOW.oz / 16.0);
                GlStateManager.disableLighting();
                GlStateManager.enableBlend();
                GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                GlStateManager.depthMask(false);
                float lx = OpenGlHelper.lastBrightnessX, ly = OpenGlHelper.lastBrightnessY;
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
                Draw.model(part(Airliner.Part.AL_GLOW), ((int) (40 + 150 * s) << 24) | 0xFFFFFF);   // turbine glow deep in the nozzle
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lx, ly);
                GlStateManager.depthMask(true);
                GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                GlStateManager.disableBlend();
                GlStateManager.enableLighting();
                GlStateManager.popMatrix();
            }
            Draw.end();
        }

        @Override
        public boolean isGlobalRenderer(Airliner.AirlinerTE te) { return true; }
    }
}
