package nl.melonstudios.create.loconautics;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.statemap.StateMap;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.client.registry.RenderingRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.CreateLegacy;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** client side of the boilerworks + rest-of-Loconautics blocks: item models, tints, TESRs (wheels, firebox, beams, hoses) */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class LocoClient2 {
    private LocoClient2() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (Item i : LocoExtras.ITEMS) CreateLegacy.proxy.setItemModel(i);
        if (LocoPhysInit.enabled()) ClientRegistry.bindTileEntitySpecialRenderer(BoilerBogey.TE.class, new BoilerBogey.Renderer());
        ClientRegistry.bindTileEntitySpecialRenderer(Boilers.FireboxTE.class, new BoilerBogey.FireboxRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(LocoExtras.LightTE.class, new BeamRenderer());
        ModelLoader.setCustomStateMapper(LocoExtras.CERISENE_FLUID, new StateMap.Builder().ignore(BlockFluidBase.LEVEL).build());
        RenderingRegistry.registerEntityRenderingHandler(LocoExtras.BallEntity.class, BallRenderer::new);
        RenderingRegistry.registerEntityRenderingHandler(GondolaSwivel.Gondola.class, nl.melonstudios.create.entity.RenderNone::new);
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new PonderCommand());
    }

    /** client: /ponder [item id] - opens the Ponder of the held item (or the named one), for players without a W key bind */
    static class PonderCommand extends net.minecraft.command.CommandBase {
        @Override public String getName() { return "ponder"; }
        @Override public String getUsage(net.minecraft.command.ICommandSender s) { return "/ponder [item id]"; }
        @Override public int getRequiredPermissionLevel() { return 0; }
        @Override public boolean checkPermission(net.minecraft.server.MinecraftServer srv, net.minecraft.command.ICommandSender s) { return true; }
        @Override
        public void execute(net.minecraft.server.MinecraftServer srv, net.minecraft.command.ICommandSender s, String[] args) {
            Minecraft mc = Minecraft.getMinecraft();
            net.minecraft.item.ItemStack st = mc.player.getHeldItemMainhand();
            if (args.length > 0) { Item i = Item.getByNameOrId(args[0]); if (i != null) st = new net.minecraft.item.ItemStack(i); }
            final net.minecraft.item.ItemStack open = st;
            mc.addScheduledTask(() -> mc.addScheduledTask(() -> nl.melonstudios.ponder.scene.GuiPonder.open(open)));
        }
    }

    static List<Block> painted() {
        List<Block> l = new ArrayList<>();
        for (Block b : LocoExtras.BLOCKS) if (b instanceof Boilers.Painted) l.add(b);
        return l;
    }

    @SubscribeEvent
    public static void blockColors(ColorHandlerEvent.Block event) {
        event.getBlockColors().registerBlockColorHandler((s, w, p, tint) -> tint == 0 ? Boilers.rgb(((Boilers.Painted) s.getBlock()).color()) : -1,
                painted().toArray(new Block[0]));
    }

    @SubscribeEvent
    public static void itemColors(ColorHandlerEvent.Item event) {
        java.util.List<Item> pieces = new java.util.ArrayList<>();   // bogey pieces + coloured wheels: greyscale icon tinted by colour
        for (java.util.Map<String, BogeyPieces.PieceItem> m : BogeyPieces.ITEMS.values()) pieces.addAll(m.values());
        pieces.addAll(BogeyPieces.WHEEL_ITEMS.values());
        event.getItemColors().registerItemColorHandler((st, tint) -> tint == 0 ? BogeyPieces.tint(((BogeyPieces.PieceItem) st.getItem()).color) : -1, pieces.toArray(new Item[0]));
        event.getItemColors().registerItemColorHandler((st, tint) -> tint == 0 && st.getItem() instanceof ItemBlock ? Boilers.rgb(((Boilers.Painted) ((ItemBlock) st.getItem()).getBlock()).color()) : -1,
                painted().toArray(new Block[0]));
    }

    /** headlight beam: an additive cone of quads, 12 blocks long, tinted by the lens */
    static class BeamRenderer extends TileEntitySpecialRenderer<LocoExtras.LightTE> {
        @Override
        public void render(LocoExtras.LightTE te, double x, double y, double z, float pt, int ds, float a) {
            IBlockState s = te.getWorld().getBlockState(te.getPos());
            if (!(s.getBlock() instanceof LocoExtras.Headlight) || !s.getValue(LocoExtras.Headlight.LIT)) return;
            LocoExtras.Headlight h = (LocoExtras.Headlight) s.getBlock();
            EnumFacing f = s.getValue(LocoExtras.Headlight.FACING);
            int c = h.lens == net.minecraft.item.EnumDyeColor.WHITE ? 0xFFF4D6 : h.lens.getColorValue();
            float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
            float r0 = h.size.equals("small") ? 0.18f : h.size.equals("medium") ? 0.25f : 0.38f, r1 = r0 * 6, len = 12;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
            switch (f) {   // beam along +z of model space
                case NORTH: GlStateManager.rotate(180, 0, 1, 0); break;
                case EAST: GlStateManager.rotate(90, 0, 1, 0); break;
                case WEST: GlStateManager.rotate(-90, 0, 1, 0); break;
                case UP: GlStateManager.rotate(-90, 1, 0, 0); break;
                case DOWN: GlStateManager.rotate(90, 1, 0, 0); break;
                default:
            }
            // the beam is a translucent part model stretched 4x along its axis, full bright, additive
            float len4 = h.size.equals("small") ? 3f : 4f, wide = 0.55f + r0;
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.disableLighting(); GlStateManager.disableCull(); GlStateManager.depthMask(false);
            GlStateManager.enableBlend(); GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, 240, 240);
            GlStateManager.scale(wide, wide, len4);
            GlStateManager.translate(-0.5, -0.5, 0.02);
            BoilerBogey.draw(BoilerBogey.Part.BEAM, r, g, b);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend(); GlStateManager.depthMask(true); GlStateManager.enableCull(); GlStateManager.enableLighting();
            GlStateManager.popMatrix();
        }

        @Override public boolean isGlobalRenderer(LocoExtras.LightTE te) { return true; }
    }

    /** hoses in world space (both ends may ride different physics cars): a sagging rubber line, owner end to partner */
    @SubscribeEvent
    public static void hoses(net.minecraftforge.client.event.RenderWorldLastEvent e) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || LocoExtras.CLIENT_HOSES.isEmpty()) return;
        net.minecraft.entity.Entity cam = mc.getRenderViewEntity();
        float pt = e.getPartialTicks();
        double cx = cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * pt, cy = cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * pt, cz = cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * pt;
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D(); GlStateManager.disableCull(); GlStateManager.disableLighting();
        Tessellator t = Tessellator.getInstance(); BufferBuilder bb = t.getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (LocoExtras.HoseTE h : new ArrayList<>(LocoExtras.CLIENT_HOSES)) {
            if (h.isInvalid() || h.getWorld() != mc.world || h.link == null || !h.owner) continue;
            net.minecraft.util.math.Vec3d a = LocoPhysInit.worldPos(mc.world, h.getPos(), true), b = LocoPhysInit.worldPos(mc.world, h.link, true);
            double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double sag = Math.min(2.5, dist * 0.18), w = 0.06;
            int n = 16;
            for (int i = 0; i < n; i++) {
                double u0 = i / (double) n, u1 = (i + 1) / (double) n;
                double x0 = a.x + dx * u0 - cx, y0 = a.y + dy * u0 - sag * 4 * u0 * (1 - u0) - cy, z0 = a.z + dz * u0 - cz;
                double x1 = a.x + dx * u1 - cx, y1 = a.y + dy * u1 - sag * 4 * u1 * (1 - u1) - cy, z1 = a.z + dz * u1 - cz;
                float sh = i % 2 == 0 ? 0.16f : 0.2f;
                bb.pos(x0 - w, y0, z0).color(sh, sh, sh, 1f).endVertex(); bb.pos(x0 + w, y0, z0).color(sh, sh, sh, 1f).endVertex();
                bb.pos(x1 + w, y1, z1).color(sh, sh, sh, 1f).endVertex(); bb.pos(x1 - w, y1, z1).color(sh, sh, sh, 1f).endVertex();
                bb.pos(x0, y0, z0 - w).color(sh, sh, sh, 1f).endVertex(); bb.pos(x0, y0, z0 + w).color(sh, sh, sh, 1f).endVertex();
                bb.pos(x1, y1, z1 + w).color(sh, sh, sh, 1f).endVertex(); bb.pos(x1, y1, z1 - w).color(sh, sh, sh, 1f).endVertex();
                bb.pos(x0, y0 + w, z0).color(sh, sh, sh, 1f).endVertex(); bb.pos(x0, y0 - w, z0).color(sh, sh, sh, 1f).endVertex();
                bb.pos(x1, y1 - w, z1).color(sh, sh, sh, 1f).endVertex(); bb.pos(x1, y1 + w, z1).color(sh, sh, sh, 1f).endVertex();
            }
        }
        t.draw();
        GlStateManager.enableLighting(); GlStateManager.enableCull(); GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    static class BallRenderer extends Render<LocoExtras.BallEntity> {
        BallRenderer(RenderManager m) { super(m); this.shadowSize = 0.35f; }

        @Override
        public void doRender(LocoExtras.BallEntity e, double x, double y, double z, float yaw, float pt) {
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y + 0.375, z);
            GlStateManager.rotate((float) Math.toDegrees(Math.atan2(e.motionX, e.motionZ)), 0, 1, 0);
            GlStateManager.rotate(e.prevSpin + (e.spin - e.prevSpin) * pt, 1, 0, 0);
            GlStateManager.translate(-0.5, -0.375, -0.5);
            IBlockState s = LocoExtras.BALL.getDefaultState();
            Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                    .renderModelBrightnessColor(s, Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(s), 1, 1, 1, 1);
            GlStateManager.popMatrix();
        }

        @Nullable @Override protected ResourceLocation getEntityTexture(LocoExtras.BallEntity e) { return TextureMap.LOCATION_BLOCKS_TEXTURE; }
    }
}
