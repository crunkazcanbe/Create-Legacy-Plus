package nl.melonstudios.create.loconautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.event.MouseEvent;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.legacyplus.LPClient;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import org.lwjgl.opengl.GL11;

/**
 * Loconautics port, client: item models, the controller lever + gauge needle renderers, the driver's keys
 * (AnalogControllerClientHandler: W/S notch, space brake, sprint horn) and clicking couplers / handbrakes on moving
 * trains. Based on Create: Loconautics by Lycoris (MIT).
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = "create")
public final class LocoClient {
    private LocoClient() { }

    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (Item i : LocoInit.items()) {
            if (i == LocoInit.CONDUCTORS_HAT || i == LocoInit.CONDUCTORS_GOGGLES || i == Item.getItemFromBlock(LocoInit.BOLTED_CASING)) continue;
            CreateLegacy.proxy.setItemModel(i);
        }
        for (EnumDyeColor c : EnumDyeColor.values()) {
            CreateLegacy.proxy.setItemModel(LocoInit.CONDUCTORS_HAT, c.getMetadata(), c.getName() + "_conductors_hat");
            CreateLegacy.proxy.setItemModel(LocoInit.CONDUCTORS_GOGGLES, c.getMetadata(), c.getName() + "_conductors_goggles");
            CreateLegacy.proxy.setItemModel(Item.getItemFromBlock(LocoInit.BOLTED_CASING), c.getMetadata(), c.getName() + "_bolted_casing");
        }
        if (LocoPhysInit.enabled()) for (Item i : LocoPhys.ITEMS) CreateLegacy.proxy.setItemModel(i);   // part 2 (bogeys TESR: TileEntityBogey's)
        ClientRegistry.bindTileEntitySpecialRenderer(LocoBlocks.ControllerTE.class, new ControllerRenderer());
        ClientRegistry.bindTileEntitySpecialRenderer(LocoBlocks.GaugeTE.class, new GaugeRenderer());
    }

    @SubscribeEvent
    public static void hoses(net.minecraftforge.client.event.RenderWorldLastEvent event) {
        if (LocoPhysInit.enabled()) PhysHoses.render(event.getPartialTicks());
    }

    // ------------------------------------------------------------------ driving
    private static int lastKeys, lastTrain = -1, age;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) { clientTicks++; return; }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.player == null || mc.world == null || mc.isGamePaused()) return;
        // "use" bound to a keyboard key (or pressed by an input mod) never fires a MouseEvent: catch its press here
        boolean use = mc.gameSettings.keyBindUseItem.isKeyDown();
        if (use && !useWasDown && mc.currentScreen == null && clickedTick != clientTicks) clickCab();
        useWasDown = use;
        Entity seat = mc.player.getRidingEntity();
        EntityContraptionTrain train = null;
        if (seat != null)
            for (Entity e : mc.world.loadedEntityList)
                if (e instanceof EntityContraptionTrain && ((EntityContraptionTrain) e).isRiding(seat) && ((EntityContraptionTrain) e).loco.analog) { train = (EntityContraptionTrain) e; break; }
        if (train == null) { lastTrain = -1; lastKeys = 0; return; }
        int keys = (mc.gameSettings.keyBindForward.isKeyDown() ? LocoState.KEY_UP : 0) | (mc.gameSettings.keyBindBack.isKeyDown() ? LocoState.KEY_DOWN : 0)
                | (mc.gameSettings.keyBindJump.isKeyDown() ? LocoState.KEY_BRAKE : 0) | (mc.gameSettings.keyBindSprint.isKeyDown() ? LocoState.KEY_HORN : 0);
        age++;
        if (keys != lastKeys || train.getEntityId() != lastTrain || keys != 0 && age >= 5) {
            CreateLegacyPacketManager.sendToServer(LocoPackets.KEYS.create(train.getEntityId(), keys));
            lastKeys = keys; lastTrain = train.getEntityId(); age = 0;
        }
        LocoState s = train.loco;
        mc.player.sendStatusMessage(new net.minecraft.util.text.TextComponentString(String.format(java.util.Locale.ROOT,
                "§6Notch %s%d §7| §b%.1f km/h §7| %sBrake %.1f bar%s",
                s.notch > 0 ? "+" : "", s.notch, train.speed * 72, s.brake > 0.05 ? "§c" : "§7", s.brake * 3.8,
                s.handbrakesOn > 0 ? " §c| Handbrake" : "")), true);
    }

    /** right-click a coupler (let go) or a handbrake (flip) on a moving train */
    @SubscribeEvent
    public static void mouse(MouseEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.currentScreen != null || mc.player == null || !event.isButtonstate()
                || event.getButton() - 100 != mc.gameSettings.keyBindUseItem.getKeyCode()) return;
        if (clickCab()) event.setCanceled(true);
    }

    private static boolean useWasDown;
    private static long clickedTick = -1, clientTicks;

    /** the player clicked "use": a coupler or handbrake on a train under the crosshair? */
    private static boolean clickCab() {
        Minecraft mc = Minecraft.getMinecraft();
        LPClient.Hit hit = LPClient.pick(1F);
        if (hit == null || !(hit.entity instanceof EntityContraptionTrain)) return false;
        Contraption c = hit.entity.attachedContraption();
        IBlockState s = c == null ? null : c.blocks.get(hit.local);
        if (s == null || !(s.getBlock() instanceof LocoBlocks.Coupler || s.getBlock() instanceof LocoBlocks.Handbrake)) return false;
        CreateLegacyPacketManager.sendToServer(LocoPackets.CLICK.create(hit.entity.getEntityId(), hit.local));
        mc.player.swingArm(EnumHand.MAIN_HAND);
        clickedTick = clientTicks;
        return true;
    }

    // ------------------------------------------------------------------ renderers
    /** turn into the block's frame: models are drawn facing north, the blockstate turns them about the centre */
    private static void face(EnumFacing f) {
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(-((f.getHorizontalAngle() + 180) % 360), 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    static class ControllerRenderer extends TileEntitySpecialRenderer<LocoBlocks.ControllerTE> {
        @Override
        public void render(LocoBlocks.ControllerTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = LocoBlocks.stateOf(te, te.train);
            if (!(s.getBlock() instanceof LocoBlocks.AnalogController)) return;
            float notch = te.prevShown + (te.shown - te.prevShown) * pt;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            face(s.getValue(LocoBlocks.FACING));
            // lever pivots on the desk top (y 10, z 9): ahead (+) leans it away from the driver (north)
            GlStateManager.translate(0.5, 10 / 16F, 9 / 16F);
            GlStateManager.rotate(-notch / LocoState.MAX_NOTCH * 40F, 1, 0, 0);
            GlStateManager.translate(-0.5, -10 / 16F, -9 / 16F);
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            if (te.train == null) {
                int light = te.getWorld().getCombinedLight(te.getPos(), 0);
                OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            }
            Minecraft mc = Minecraft.getMinecraft();
            mc.getBlockRendererDispatcher().getBlockModelRenderer().renderModelBrightnessColor(
                    mc.getBlockRendererDispatcher().getModelForState(LocoInit.LEVER_MODEL.getDefaultState()), 1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
        }
    }

    static class GaugeRenderer extends TileEntitySpecialRenderer<LocoBlocks.GaugeTE> {
        @Override
        public void render(LocoBlocks.GaugeTE te, double x, double y, double z, float pt, int destroyStage, float alpha) {
            IBlockState s = LocoBlocks.stateOf(te, te.train);
            if (!(s.getBlock() instanceof LocoBlocks.GaugeBlock)) return;
            boolean dash = s.getBlock() instanceof LocoBlocks.Dashboard;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            face(s.getValue(LocoBlocks.FACING));
            GlStateManager.disableTexture2D();
            GlStateManager.disableLighting();
            GlStateManager.disableCull();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            int dials = dash ? 2 : 1;
            for (int i = 0; i < dials; i++) {
                float f = te.prevNeedle[i] + (te.needle[i] - te.prevNeedle[i]) * pt;
                // dial centres (pixels, north face): gauge (8, 8) at z 11.9, dashboard (4.5 / 11.5, 13) at z 8.9
                float cx = dash ? (i == 0 ? 11.5F : 4.5F) : 8F, cy = dash ? 13F : 8F, zf = dash ? 8.9F : 11.9F, len = dash ? 2.6F : 4.2F;
                needle(cx / 16, cy / 16, zf / 16, len / 16, f);
            }
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            GlStateManager.enableTexture2D();
            GlStateManager.popMatrix();
        }

        /** a red needle sweeping 270 degrees, 0 = lower left as seen from the front (north) */
        private static void needle(float cx, float cy, float z, float len, float frac) {
            double a = Math.toRadians(-135 + 270 * Math.max(0, Math.min(1, frac)));
            double dx = -Math.sin(a), dy = Math.cos(a), w = 0.45 / 16;
            double px = -dy * w, py = dx * w;
            BufferBuilder b = Tessellator.getInstance().getBuffer();
            b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
            b.pos(cx + px, cy + py, z).color(0.85F, 0.12F, 0.1F, 1F).endVertex();
            b.pos(cx - px, cy - py, z).color(0.85F, 0.12F, 0.1F, 1F).endVertex();
            b.pos(cx + dx * len - px * 0.3, cy + dy * len - py * 0.3, z).color(0.95F, 0.2F, 0.15F, 1F).endVertex();
            b.pos(cx + dx * len + px * 0.3, cy + dy * len + py * 0.3, z).color(0.95F, 0.2F, 0.15F, 1F).endVertex();
            // hub
            double h = 0.9 / 16;
            b.pos(cx - h, cy - h, z - 0.002).color(0.15F, 0.15F, 0.17F, 1F).endVertex();
            b.pos(cx + h, cy - h, z - 0.002).color(0.15F, 0.15F, 0.17F, 1F).endVertex();
            b.pos(cx + h, cy + h, z - 0.002).color(0.15F, 0.15F, 0.17F, 1F).endVertex();
            b.pos(cx - h, cy + h, z - 0.002).color(0.15F, 0.15F, 0.17F, 1F).endVertex();
            Tessellator.getInstance().draw();
        }
    }
}
