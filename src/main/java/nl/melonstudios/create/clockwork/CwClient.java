package nl.melonstudios.create.clockwork;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3i;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tesr.TESRKineticBase;
import org.joml.Vector3d;
import org.lwjgl.opengl.GL11;

import java.util.List;

/** Clockwork port, client: item models and the renderers (flap / propeller bearing tops, blades, engine, wand links). */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
@SideOnly(Side.CLIENT)
public final class CwClient {
    private CwClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        if (!ClockworkInit.enabled()) return;
        for (Item i : CwContent.ITEMS) CreateLegacy.proxy.setItemModel(i);
        ClientRegistry.bindTileEntitySpecialRenderer(CwFlaps.FlapTE.class, new FlapRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwProp.PropTE.class, new PropRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwProp.BladeTE.class, new BladeRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwGimbal.GimbalTE.class, new GimbalRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwEngine.SterlingTE.class, new SterlingRenderer());
        RenderingRegistry.registerEntityRenderingHandler(CwWand.LinkEntity.class, LinkRenderer::new);
        ClientRegistry.bindTileEntitySpecialRenderer(CwGasBlocks.PumpTE.class, new PumpRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwGasBlocks.CompressorTE.class, new CompressorRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwDelivery.CannonTE.class, new CannonRenderer());
        // ---- phase 3: curiosities (the resistor's shafts: TESRSplitShaft via its Analog Transmission parent)
        ClientRegistry.bindTileEntitySpecialRenderer(CwPhysicalities.GyroTE.class, new GyroRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwPhysicalities.ReactionWheelTE.class, new ReactionWheelRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwPhysicalities.ClockTE.class, new ClockRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(CwPhysicalities.ExtendonTE.class, new ExtendonRenderer());
    }

    /** dyed wings / flaps: the canvas (tint 0) takes the dye colour */
    @SubscribeEvent
    public static void blockColors(net.minecraftforge.client.event.ColorHandlerEvent.Block event) {
        if (!ClockworkInit.enabled()) return;
        net.minecraft.client.renderer.color.IBlockColor c = (state, world, pos, tint) ->
                tint == 0 && state.getBlock() instanceof CwAero.Wing ? dye(((CwAero.Wing) state.getBlock()).color) : -1;
        event.getBlockColors().registerBlockColorHandler(c, CwContent.DYED_WINGS);
        event.getBlockColors().registerBlockColorHandler(c, CwContent.DYED_FLAPS);
    }

    @SubscribeEvent
    public static void itemColors(net.minecraftforge.client.event.ColorHandlerEvent.Item event) {
        if (!ClockworkInit.enabled()) return;
        net.minecraft.client.renderer.color.IItemColor c = (stack, tint) -> {
            net.minecraft.block.Block b = net.minecraft.block.Block.getBlockFromItem(stack.getItem());
            return tint == 0 && b instanceof CwAero.Wing ? dye(((CwAero.Wing) b).color) : -1;
        };
        event.getItemColors().registerItemColorHandler(c, CwContent.DYED_WINGS);
        event.getItemColors().registerItemColorHandler(c, CwContent.DYED_FLAPS);
    }

    /** dye colour, lifted a little so dark dyes still read as cloth */
    static int dye(int meta) {
        if (meta < 0) return -1;
        float[] f = net.minecraft.item.EnumDyeColor.byMetadata(meta).getColorComponentValues();
        int r = (int) (f[0] * 230 + 25), g = (int) (f[1] * 230 + 25), b = (int) (f[2] * 230 + 25);
        return r << 16 | g << 8 | b;
    }

    /** the pump duct's cog turns across the duct */
    static final class PumpRenderer extends TESRKineticBase<CwGasBlocks.PumpTE> {
        @Override
        protected void render(CwGasBlocks.PumpTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwGasBlocks.PumpDuct)) return;
            EnumFacing.Axis a = ((CwGasBlocks.PumpDuct) s.getBlock()).getRotationAxis(s);
            IBlockState cog = this.shaftlessCogs[a.ordinal()];
            this.spinModel(te, pt, a, this.mc.getBlockRendererDispatcher().getModelForState(cog), cog, 1.0F);
        }
    }

    static final class CompressorRenderer extends TESRKineticBase<CwGasBlocks.CompressorTE> {
        @Override
        protected void render(CwGasBlocks.CompressorTE te, float pt, float alpha) {
            this.spinHalfShaft(te, te.getSpeed(), EnumFacing.DOWN, pt);
        }
    }

    /** the cannon's shot: the stack flying in an arc from the barrel to the chute */
    static final class CannonRenderer extends TileEntitySpecialRenderer<CwDelivery.CannonTE> {
        @Override
        public void render(CwDelivery.CannonTE te, double x, double y, double z, float pt, int destroy, float alpha) {
            if (te.flightTicks <= 0 || te.shown.isEmpty() || te.flightAge >= te.flightTicks) return;
            float t = Math.min(1, (te.flightAge + pt) / te.flightTicks);
            net.minecraft.util.math.Vec3d a = te.from, b = te.to;
            double dist = a.distanceTo(b);
            double px = a.x + (b.x - a.x) * t, py = a.y + (b.y - a.y) * t + Math.sin(Math.PI * t) * Math.min(12, dist * 0.25), pz = a.z + (b.z - a.z) * t;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + px - te.getPos().getX(), y + py - te.getPos().getY(), z + pz - te.getPos().getZ());
            GlStateManager.rotate((te.flightAge + pt) * 25, 0, 1, 0);
            GlStateManager.scale(0.6F, 0.6F, 0.6F);
            net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
            Minecraft.getMinecraft().getRenderItem().renderItem(te.shown, net.minecraft.client.renderer.block.model.ItemCameraTransforms.TransformType.FIXED);
            net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
            GlStateManager.popMatrix();
        }

        @Override
        public boolean isGlobalRenderer(CwDelivery.CannonTE te) { return true; }
    }

    static IBlockState part(net.minecraft.block.Block b, EnumFacing f) {
        return b.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, f);
    }

    /** the flap bearing's moving top turns with the flap (it tilts, it does not spin) */
    static final class FlapRenderer extends TESRKineticBase<CwFlaps.FlapTE> {
        @Override
        protected void render(CwFlaps.FlapTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwFlaps.FlapBearing)) return;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            IBlockState top = part(CwContent.FLAP_BEARING_TOP, f);
            IBakedModel m = this.mc.getBlockRendererDispatcher().getModelForState(top);
            float a = (float) MathHelper.clampedLerp(te.angleOld, te.angle, pt);
            this.rotateModel(a, f.getAxis(), m, top, 1.0F);
        }
    }

    static final class PropRenderer extends TESRKineticBase<CwProp.PropTE> {
        @Override
        protected void render(CwProp.PropTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwProp.PropBearing)) return;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            IBlockState top = part(((CwProp.PropBearing) s.getBlock()).topPart(), f);
            IBakedModel m = this.mc.getBlockRendererDispatcher().getModelForState(top);
            float a = te.isAssembled() ? (float) MathHelper.clampedLerp(te.angleOld, te.angle, pt) : 0;
            this.rotateModel(a, f.getAxis(), m, top, 1.0F);
        }
    }

    static final class GimbalRenderer extends TESRKineticBase<CwGimbal.GimbalTE> {
        @Override
        protected void render(CwGimbal.GimbalTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwGimbal.GimbalBearing)) return;
            this.spinHalfShaft(te, te.getSpeed(), s.getValue(BlockKineticDirectionalBase.FACING).getOpposite(), pt);
        }
    }

    /** shafts out of both ends + the displacer piston bobbing with the shaft */
    static final class SterlingRenderer extends TESRKineticBase<CwEngine.SterlingTE> {
        @Override
        protected void render(CwEngine.SterlingTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwEngine.SterlingEngine)) return;
            EnumFacing f = s.getValue(BlockKineticDirectionalBase.FACING);
            this.spinHalfShaft(te, te.getSpeed(), f, pt);
            this.spinHalfShaft(te, te.getSpeed(), f.getOpposite(), pt);
            float ang = (float) Math.toRadians(this.calculateAngle(te, f.getAxis(), pt, te.getSpeed()));
            IBlockState piston = part(CwContent.STERLING_PISTON, f);
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, Math.sin(ang) * 2.5 / 16.0, 0);
            this.rotateModel(0, f.getAxis(), this.mc.getBlockRendererDispatcher().getModelForState(piston), piston, 1.0F);
            GlStateManager.popMatrix();
        }
    }

    /** Blade Controller: its blades, evenly round the hub, twisted to the pitch (the bearing's contraption spins them) */
    static final class BladeRenderer extends TileEntitySpecialRenderer<CwProp.BladeTE> {
        @Override
        public void render(CwProp.BladeTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            int n = CwProp.PropTE.bladeCount(te);
            if (n == 0) return;
            EnumFacing f = te.facing;
            Minecraft mc = Minecraft.getMinecraft();
            mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            GlStateManager.disableLighting();
            int i = 0;
            for (ItemStack s : te.blades) {
                if (s.isEmpty()) continue;
                boolean wide = ((CwProp.BladeItem) s.getItem()).wide;
                double len = CwProp.BladeItem.length(s);
                IBlockState seg = part(wide ? CwContent.WIDE_BLADE_SEGMENT : CwContent.BLADE_SEGMENT, EnumFacing.NORTH);   // north = unturned model
                IBakedModel m = mc.getBlockRendererDispatcher().getModelForState(seg);
                GlStateManager.pushMatrix();
                rotate(f.getAxis(), 360F * i / n);
                // the model runs along +Y; Clockwork's first blade points -Z for a vertical axis, else -Y
                if (f.getAxis() == EnumFacing.Axis.Y) GlStateManager.rotate(-90, 1, 0, 0);
                else rotate(f.getAxis(), 180F);
                GlStateManager.rotate(te.angle, 0, 1, 0);
                for (int k = 0; k < Math.ceil(len); k++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(-0.5, 0.25 + k, -0.5);
                    double part = Math.min(1, len - k);
                    if (part < 1) GlStateManager.scale(1, part, 1);
                    quads(m, seg);
                    GlStateManager.popMatrix();
                }
                GlStateManager.popMatrix();
                i++;
            }
            GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }

        @Override
        public boolean isGlobalRenderer(CwProp.BladeTE te) { return true; }
    }

    static void rotate(EnumFacing.Axis a, float deg) {
        GlStateManager.rotate(deg, a == EnumFacing.Axis.X ? 1 : 0, a == EnumFacing.Axis.Y ? 1 : 0, a == EnumFacing.Axis.Z ? 1 : 0);
    }

    static void quads(IBakedModel model, IBlockState state) {
        for (EnumFacing face : EnumFacing.VALUES) draw(model.getQuads(state, face, 0));
        draw(model.getQuads(state, null, 0));
    }

    private static void draw(List<BakedQuad> quads) {
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        for (BakedQuad q : quads) {
            b.begin(7, DefaultVertexFormats.ITEM);
            b.addVertexData(q.getVertexData());
            b.putColorRGB_F4(1, 1, 1);
            Vec3i v = q.getFace().getDirectionVec();
            b.putNormal(v.getX(), v.getY(), v.getZ());
            t.draw();
        }
    }

    /** a wand joint: rope (sagging line) or an attachment (brass rod with knobs) between its two ends */
    static final class LinkRenderer extends Render<CwWand.LinkEntity> {
        LinkRenderer(RenderManager m) { super(m); }

        @Override
        public boolean shouldRender(CwWand.LinkEntity e, ICamera c, double x, double y, double z) { return true; }

        @Override
        public void doRender(CwWand.LinkEntity e, double x, double y, double z, float yaw, float pt) {
            Vector3d a = e.endWorld(0), b = e.endWorld(1);
            if (a.lengthSquared() == 0 && b.lengthSquared() == 0) return;
            double ox = x - e.posX, oy = y - e.posY, oz = z - e.posZ;
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            Tessellator t = Tessellator.getInstance();
            BufferBuilder buf = t.getBuffer();
            boolean rope = e.isRope(), hose = e.isHose();
            GlStateManager.glLineWidth(hose ? 7.0F : rope ? 4.0F : 6.0F);
            buf.begin(GL11.GL_LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
            int segs = rope ? 16 : 1;
            double len = a.distance(b);
            double sag = rope ? Math.max(0, e.getDataManager().get(CwWand.LinkEntity.LENGTH) - len) * 0.5 : 0;
            for (int i = 0; i <= segs; i++) {
                double s = i / (double) segs;
                double px = a.x + (b.x - a.x) * s, py = a.y + (b.y - a.y) * s - sag * 4 * s * (1 - s), pz = a.z + (b.z - a.z) * s;
                float shade = rope ? (i % 2 == 0 ? 0.55F : 0.45F) : 1F;
                if (hose) buf.pos(px + ox, py + oy, pz + oz).color(0.16F + shade * 0.1F, 0.15F + shade * 0.1F, 0.14F + shade * 0.1F, 1F).endVertex();
                else if (rope) buf.pos(px + ox, py + oy, pz + oz).color(0.62F * shade * 1.6F, 0.46F * shade * 1.6F, 0.28F * shade * 1.6F, 1F).endVertex();
                else buf.pos(px + ox, py + oy, pz + oz).color(0.97F, 0.78F, 0.38F, 1F).endVertex();
            }
            t.draw();
            if (!rope) {                                                    // knobs at both ends
                GlStateManager.glLineWidth(2.0F);
                for (Vector3d p : new Vector3d[]{a, b}) {
                    net.minecraft.util.math.AxisAlignedBB box = new net.minecraft.util.math.AxisAlignedBB(p.x - 0.15, p.y - 0.15, p.z - 0.15, p.x + 0.15, p.y + 0.15, p.z + 0.15).offset(ox, oy, oz);
                    net.minecraft.client.renderer.RenderGlobal.drawSelectionBoundingBox(box, 0.72F, 0.45F, 0.20F, 1F);
                }
            }
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
        }

        @Override
        protected ResourceLocation getEntityTexture(CwWand.LinkEntity e) { return TextureMap.LOCATION_BLOCKS_TEXTURE; }
    }

    // ================================================================== phase 3: curiosities
    /** gyro: the shaft stub below and the gimballed core spinning twice as fast */
    static final class GyroRenderer extends TESRKineticBase<CwPhysicalities.GyroTE> {
        @Override
        protected void render(CwPhysicalities.GyroTE te, float pt, float alpha) {
            this.spinHalfShaft(te, te.getSpeed(), EnumFacing.DOWN, pt);
            IBlockState core = part(CwContent.GYRO_CORE, EnumFacing.UP);
            this.spinModel(te, pt, EnumFacing.Axis.Y, this.mc.getBlockRendererDispatcher().getModelForState(core), core, 2.0F);
        }
    }

    /** reaction wheel: the shaft through it and the heavy disc, which lags the shaft (its own spin) */
    static final class ReactionWheelRenderer extends TESRKineticBase<CwPhysicalities.ReactionWheelTE> {
        @Override
        protected void render(CwPhysicalities.ReactionWheelTE te, float pt, float alpha) {
            IBlockState s = te.getState();
            if (!(s.getBlock() instanceof CwPhysicalities.ReactionWheel)) return;
            EnumFacing.Axis a = s.getValue(nl.melonstudios.create.block.BlockKineticRotatedPillarBase.AXIS);
            this.spinShaft(te, pt, a);
            IBlockState disc = part(CwContent.REACTION_WHEEL_DISC, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, a));
            this.rotateModel(this.calculateAngle(te, a, pt, (float) te.realSpeed), a, this.mc.getBlockRendererDispatcher().getModelForState(disc), disc, 1.0F);
        }
    }

    /** clock: hour, minute and second hands over the dial (the model is drawn facing north, dial at z = 13/16) */
    static final class ClockRenderer extends TileEntitySpecialRenderer<CwPhysicalities.ClockTE> {
        @Override
        public void render(CwPhysicalities.ClockTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof CwPhysicalities.Clock)) return;
            EnumFacing f = s.getValue(CwPhysicalities.HFACING);
            double[] t = CwPhysicalities.ClockTE.time(te.getWorld());
            double sec = ((te.getWorld().getTotalWorldTime() + pt) / 20.0) % 60;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            GlStateManager.rotate(-f.getHorizontalAngle() + 180, 0, 1, 0);           // north = no turn
            GlStateManager.translate(0, 0, 12.85 / 16 - 0.5);
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            BufferBuilder b = Tessellator.getInstance().getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            hand(b, t[0] / 12 * 360 + t[1] / 2, 3.6 / 16, 0.9 / 16, 0.12F, 0.10F, 0.09F, 0.000);
            hand(b, t[1] * 6, 5.2 / 16, 0.6 / 16, 0.16F, 0.13F, 0.11F, -0.002);
            hand(b, sec * 6, 5.6 / 16, 0.25 / 16, 0.75F, 0.12F, 0.10F, -0.004);
            Tessellator.getInstance().draw();
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }

        /** a hand at `deg` clockwise from 12 as seen from the front (front = -z: the viewer's right is -x) */
        private static void hand(BufferBuilder b, double deg, double len, double w, float r, float g, float bl, double dz) {
            double a = Math.toRadians(deg);
            double dx = -Math.sin(a), dy = Math.cos(a);
            double px = -dy * w / 2, py = dx * w / 2;
            double back = len * 0.18;
            b.pos(-dx * back + px, -dy * back + py, dz).color(r, g, bl, 1F).endVertex();
            b.pos(dx * len + px, dy * len + py, dz).color(r, g, bl, 1F).endVertex();
            b.pos(dx * len - px, dy * len - py, dz).color(r, g, bl, 1F).endVertex();
            b.pos(-dx * back - px, -dy * back - py, dz).color(r, g, bl, 1F).endVertex();
        }
    }

    /** extendon: a brass ram between the two ends (drawn by the end with the smaller id) */
    static final class ExtendonRenderer extends TileEntitySpecialRenderer<CwPhysicalities.ExtendonTE> {
        @Override
        public boolean isGlobalRenderer(CwPhysicalities.ExtendonTE te) { return true; }

        @Override
        public void render(CwPhysicalities.ExtendonTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            CwPhysicalities.ExtendonTE o = te.partner();
            if (o == null || te.self.compareTo(o.self) > 0) return;
            Vector3d a = te.attach(), bEnd = o.attach();
            org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject ms = nl.melonstudios.create.aeronautics.AeroContent.ship(te.getWorld(), te.getPos()),
                    os = nl.melonstudios.create.aeronautics.AeroContent.ship(o.getWorld(), o.getPos());
            if (ms != os) {
                if (os != null) os.getShipTransformationManager().getRenderTransform().transformPosition(bEnd, valkyrienwarfare.api.TransformType.SUBSPACE_TO_GLOBAL);
                if (ms != null) ms.getShipTransformationManager().getRenderTransform().transformPosition(bEnd, valkyrienwarfare.api.TransformType.GLOBAL_TO_SUBSPACE);
            }
            double ox = x - te.getPos().getX(), oy = y - te.getPos().getY(), oz = z - te.getPos().getZ();
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            Tessellator t = Tessellator.getInstance();
            BufferBuilder buf = t.getBuffer();
            Vector3d mid = new Vector3d(a).lerp(bEnd, 0.5);
            GlStateManager.glLineWidth(9.0F);                                // the cylinder (copper) half from this end
            buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            buf.pos(a.x + ox, a.y + oy, a.z + oz).color(0.72F, 0.42F, 0.26F, 1F).endVertex();
            buf.pos(mid.x + ox, mid.y + oy, mid.z + oz).color(0.72F, 0.42F, 0.26F, 1F).endVertex();
            t.draw();
            GlStateManager.glLineWidth(5.0F);                                // the brass rod out of it
            buf.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
            buf.pos(mid.x + ox, mid.y + oy, mid.z + oz).color(0.97F, 0.78F, 0.38F, 1F).endVertex();
            buf.pos(bEnd.x + ox, bEnd.y + oy, bEnd.z + oz).color(0.97F, 0.78F, 0.38F, 1F).endVertex();
            t.draw();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
        }
    }
}
