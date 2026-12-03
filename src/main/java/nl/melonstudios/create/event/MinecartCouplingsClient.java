package nl.melonstudios.create.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.ColorHandlerEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import nl.melonstudios.create.block.redstone.BlockControllerRail;
import nl.melonstudios.create.init.BlockInit;

/**
 * Client side of the Minecart Coupling (Create's CouplingRenderer, MIT; drawn our own way: a dark iron bar with brass
 * clamps between the two carts) and the Controller Rail's redstone tint (Create colours it like redstone dust).
 */
@Mod.EventBusSubscriber(modid = "create", value = Side.CLIENT)
public final class MinecartCouplingsClient {
    /** entity id pairs from CPacketCouplings */
    public static volatile int[] pairs = new int[0];

    private MinecartCouplingsClient() { }

    @SubscribeEvent
    public static void blockColors(ColorHandlerEvent.Block event) {
        event.getBlockColors().registerBlockColorHandler((state, world, pos, tint) -> {
            if (tint != 0) return -1;
            int power = world != null && pos != null ? BlockControllerRail.getPower(world, pos) : 0;
            return redstoneColor(power);
        }, BlockInit.CONTROLLER_RAIL);
    }

    /** vanilla BlockRedstoneWire.colorMultiplier */
    public static int redstoneColor(int power) {
        float f = power / 15F;
        float r = f * 0.6F + 0.4F;
        if (power == 0) r = 0.3F;
        float g = Math.max(0F, f * f * 0.7F - 0.5F);
        float b = Math.max(0F, f * f * 0.6F - 0.7F);
        return 0xFF000000 | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    @SubscribeEvent
    public static void render(RenderWorldLastEvent event) {
        int[] ids = pairs;
        Minecraft mc = Minecraft.getMinecraft();
        World world = mc.world;
        Entity view = mc.getRenderViewEntity();
        if (ids.length == 0 || world == null || view == null) return;
        float pt = event.getPartialTicks();
        double cx = view.lastTickPosX + (view.posX - view.lastTickPosX) * pt;
        double cy = view.lastTickPosY + (view.posY - view.lastTickPosY) * pt;
        double cz = view.lastTickPosZ + (view.posZ - view.lastTickPosZ) * pt;
        GlStateManager.pushMatrix();
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();
        buf.begin(7, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i + 1 < ids.length; i += 2) {
            Entity a = world.getEntityByID(ids[i]), b = world.getEntityByID(ids[i + 1]);
            if (!(a instanceof EntityMinecart) || !(b instanceof EntityMinecart)) continue;
            Vec3d pa = lerp(a, pt).subtract(cx, cy, cz).addVector(0, 0.45, 0), pb = lerp(b, pt).subtract(cx, cy, cz).addVector(0, 0.45, 0);
            Vec3d d = pb.subtract(pa);
            double len = d.lengthVector();
            if (len < 1e-3 || len > 40) continue;
            Vec3d dir = d.scale(1 / len);
            Vec3d ca = pa.add(dir.scale(0.55)), cb = pb.subtract(dir.scale(0.55));     // start at the cart ends
            bar(buf, ca, cb, 0.045, 0x3A3D42);
            bar(buf, ca, ca.add(dir.scale(0.18)), 0.08, 0xC9A14B);                     // brass clamps
            bar(buf, cb.subtract(dir.scale(0.18)), cb, 0.08, 0xC9A14B);
        }
        tess.draw();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    private static Vec3d lerp(Entity e, float pt) {
        return new Vec3d(e.lastTickPosX + (e.posX - e.lastTickPosX) * pt, e.lastTickPosY + (e.posY - e.lastTickPosY) * pt,
                e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * pt);
    }

    /** a square bar of half-width r from a to b, top faces lighter */
    private static void bar(BufferBuilder buf, Vec3d a, Vec3d b, double r, int rgb) {
        Vec3d dir = b.subtract(a).normalize();
        Vec3d side = dir.crossProduct(new Vec3d(0, 1, 0));
        if (side.lengthSquared() < 1e-6) side = new Vec3d(1, 0, 0);
        side = side.normalize().scale(r);
        Vec3d up = side.crossProduct(dir).normalize().scale(r);
        if (up.y < 0) up = up.scale(-1);
        Vec3d[] c = {side.add(up), side.subtract(up), side.scale(-1).subtract(up), side.scale(-1).add(up)};
        float[] shade = {0.8F, 0.6F, 0.8F, 1F};
        for (int k = 0; k < 4; k++) {
            Vec3d p = c[k], q = c[(k + 1) % 4];
            float s = shade[k];
            int rr = (int) (((rgb >> 16) & 255) * s), gg = (int) (((rgb >> 8) & 255) * s), bb = (int) ((rgb & 255) * s);
            buf.pos(a.x + p.x, a.y + p.y, a.z + p.z).color(rr, gg, bb, 255).endVertex();
            buf.pos(b.x + p.x, b.y + p.y, b.z + p.z).color(rr, gg, bb, 255).endVertex();
            buf.pos(b.x + q.x, b.y + q.y, b.z + q.z).color(rr, gg, bb, 255).endVertex();
            buf.pos(a.x + q.x, a.y + q.y, a.z + q.z).color(rr, gg, bb, 255).endVertex();
        }
    }
}
