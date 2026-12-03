package nl.melonstudios.create.aerodyne;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.Locale;

/**
 * Pilot HUD of the Flight Controller (AeroEngine's pilot-helmet idea, our own layout): throttle + lift bars, total
 * thrust, fuel / oxidizer, altitude, vertical speed, speed, heading, pitch / roll with a small artificial horizon,
 * nozzle angles, afterburners, boosters, heat. Shown while you sit in a Flight Controller (numbers come from the
 * controller tile, refreshed 4x a second). Plus the client command /ponder [item] that opens Ponder for the held (or
 * named) item - the same as hovering it and holding W.
 */
@Mod.EventBusSubscriber(value = Side.CLIENT, modid = CreateAerodyne.MODID)
public final class AdHud {
    private AdHud() { }

    private static WeakReference<AdTiles.ControllerTE> mine = new WeakReference<>(null);
    private static int scanIn;
    @Nullable
    private static ItemStack ponderNext;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !CreateAerodyne.enabled()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (ponderNext != null && mc.currentScreen == null) {
            ItemStack s = ponderNext;
            ponderNext = null;
            nl.melonstudios.ponder.scene.GuiPonder.open(s);
        }
        if (mc.world == null || mc.player == null || --scanIn > 0) return;
        scanIn = 20;
        AdTiles.ControllerTE found = null;
        if (mc.player.isRiding())
            for (TileEntity te : mc.world.loadedTileEntityList)
                if (te instanceof AdTiles.ControllerTE && mc.player.getUniqueID().equals(((AdTiles.ControllerTE) te).hud.pilot)) { found = (AdTiles.ControllerTE) te; break; }
        mine = new WeakReference<>(found);
    }

    @SubscribeEvent
    public static void draw(RenderGameOverlayEvent.Post e) {
        if (e.getType() != RenderGameOverlayEvent.ElementType.ALL || !CreateAerodyne.enabled()) return;
        Minecraft mc = Minecraft.getMinecraft();
        AdTiles.ControllerTE c = mine.get();
        if (c == null || c.isInvalid() || mc.player == null || !mc.player.isRiding() || mc.gameSettings.showDebugInfo) return;
        AdTiles.Hud h = c.hud;
        if (!mc.player.getUniqueID().equals(h.pilot)) return;
        FontRenderer f = mc.fontRenderer;
        int x = 6, y = 6, w = 196, lh = 11;
        int rows = 7 + (h.blocked > 0 ? 1 : 0);
        Gui.drawRect(x - 3, y - 3, x + w + 3, y + rows * lh + 2, 0x90101418);
        Gui.drawRect(x - 3, y - 3, x + w + 3, y - 2, 0xFFE0A030);
        f.drawStringWithShadow("§6§l" + new TextComponentTranslation("createaerodyne.hud.title").getUnformattedText(), x, y, 0xFFFFFF);
        String tags = (h.sas ? "§aSAS " : "§8SAS ") + (h.computer ? "§bCPU" : "");
        f.drawStringWithShadow(tags, x + w - f.getStringWidth(tags.replaceAll("§.", "")) - 2, y, 0xFFFFFF);
        y += lh;
        bar(f, x, y, "THR", h.throttle, h.throttle < 0 ? 0xFFE05050 : 0xFF50C0FF, String.format(Locale.ROOT, "%+.0f%%", h.throttle * 100));
        bar(f, x + 100, y, "LIFT", h.lift, 0xFF70E070, String.format(Locale.ROOT, "%.0f%%", h.lift * 100));
        y += lh;
        f.drawStringWithShadow(String.format(Locale.ROOT, "§7THRUST §f%.0f kN  §7ENG §f%d%s%s", h.thrustKn, h.engines,
                h.abTotal > 0 ? "  §7AB " + (h.abLit > 0 ? "§c" : "§f") + h.abLit + "/" + h.abTotal : "",
                h.boosters > 0 ? "  §6BOOST " + h.boosters : ""), x, y, 0xFFFFFF);
        y += lh;
        float fuel = h.fuelCap <= 0 ? 0 : h.fuel / h.fuelCap;
        bar(f, x, y, "FUEL", fuel, fuel < 0.15F ? 0xFFE05050 : 0xFFE0C050, String.format(Locale.ROOT, "%.1fB", h.fuel / 1000));
        if (h.oxCap > 0) bar(f, x + 100, y, "OX", h.ox / h.oxCap, 0xFF80B0FF, String.format(Locale.ROOT, "%.1fB", h.ox / 1000));
        y += lh;
        f.drawStringWithShadow(String.format(Locale.ROOT, "§7ALT §f%.0f  §7V/S %s%+.1f  §7SPD §f%.0f km/h", h.alt,
                h.vs < -3 ? "§c" : "§f", h.vs, h.speed * 3.6), x, y, 0xFFFFFF);
        y += lh;
        f.drawStringWithShadow(String.format(Locale.ROOT, "§7HDG §f%03.0f°  §7PITCH §f%+.0f°  §7ROLL §f%+.0f°",
                h.heading, h.pitch, h.roll), x, y, 0xFFFFFF);
        y += lh;
        f.drawStringWithShadow(String.format(Locale.ROOT, "§7NOZZLE §f%+.1f° %+.1f°", h.gimA, h.gimB), x, y, 0xFFFFFF);
        bar(f, x + 100, y, "HEAT", h.heat, h.hot ? 0xFFFF3030 : h.heat > 0.7F ? 0xFFFF9030 : 0xFFB0B0B0, h.hot ? "HOT" : String.format(Locale.ROOT, "%.0f%%", h.heat * 100));
        y += lh;
        if (h.blocked > 0) f.drawStringWithShadow("§c⚠ rocket bell blocked x" + h.blocked, x, y, 0xFFFFFF);
        horizon(x + w + 10, 6, 44, h.pitch, h.roll);
    }

    private static void bar(FontRenderer f, int x, int y, String label, float v, int color, String txt) {
        f.drawStringWithShadow("§7" + label, x, y, 0xFFFFFF);
        int bx = x + 26, bw = 40;
        Gui.drawRect(bx, y + 1, bx + bw, y + 8, 0xFF303438);
        int fill = Math.round(Math.max(0, Math.min(1, Math.abs(v))) * (bw - 2));
        Gui.drawRect(bx + 1, y + 2, bx + 1 + fill, y + 7, color);
        f.drawStringWithShadow(txt, bx + bw + 3, y, 0xFFFFFF);
    }

    /** a small artificial horizon: sky / ground split by roll, moved by pitch, fixed aircraft symbol */
    private static void horizon(int x, int y, int s, float pitch, float roll) {
        Gui.drawRect(x - 2, y - 2, x + s + 2, y + s + 2, 0x90101418);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        Minecraft mc = Minecraft.getMinecraft();
        int scale = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
        GL11.glScissor(x * scale, mc.displayHeight - (y + s) * scale, s * scale, s * scale);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + s / 2.0, y + s / 2.0, 0);
        GlStateManager.rotate(-roll, 0, 0, 1);
        GlStateManager.translate(0, pitch * s / 60.0, 0);
        GlStateManager.disableTexture2D();
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        int r = s * 2;
        b.pos(-r, -r, 0).color(70, 130, 200, 230).endVertex();
        b.pos(-r, 0, 0).color(70, 130, 200, 230).endVertex();
        b.pos(r, 0, 0).color(70, 130, 200, 230).endVertex();
        b.pos(r, -r, 0).color(70, 130, 200, 230).endVertex();
        b.pos(-r, 0, 0).color(130, 90, 50, 230).endVertex();
        b.pos(-r, r, 0).color(130, 90, 50, 230).endVertex();
        b.pos(r, r, 0).color(130, 90, 50, 230).endVertex();
        b.pos(r, 0, 0).color(130, 90, 50, 230).endVertex();
        t.draw();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        int cx = x + s / 2, cy = y + s / 2;
        Gui.drawRect(cx - 12, cy, cx - 4, cy + 1, 0xFFFFD040);
        Gui.drawRect(cx + 4, cy, cx + 12, cy + 1, 0xFFFFD040);
        Gui.drawRect(cx - 1, cy - 1, cx + 1, cy + 1, 0xFFFFD040);
    }

    // ------------------------------------------------------------------ /ponder [item]
    static final class PonderCommand extends CommandBase {
        @Override
        public String getName() { return "ponder"; }

        @Override
        public String getUsage(ICommandSender sender) { return "/ponder [item id] - Ponder scenes for the held or named item"; }

        @Override
        public int getRequiredPermissionLevel() { return 0; }

        @Override
        public boolean checkPermission(MinecraftServer server, ICommandSender sender) { return true; }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
            Minecraft mc = Minecraft.getMinecraft();
            ItemStack s;
            if (args.length > 0) {
                Item i = Item.REGISTRY.getObject(new ResourceLocation(args[0].contains(":") ? args[0] : CreateAerodyne.MODID + ":" + args[0]));
                if (i == null) i = Item.REGISTRY.getObject(new ResourceLocation(args[0]));
                s = i == null ? ItemStack.EMPTY : new ItemStack(i);
            } else s = mc.player == null ? ItemStack.EMPTY : mc.player.getHeldItemMainhand();
            if (s.isEmpty()) { sender.sendMessage(new TextComponentTranslation("createaerodyne.ponder.none", args.length > 0 ? args[0] : "-")); return; }
            ponderNext = s;   // the chat screen closes first; open next tick
        }
    }
}
