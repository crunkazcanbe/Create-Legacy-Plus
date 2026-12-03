package nl.melonstudios.create.loconautics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.joml.Vector3d;
import org.lwjgl.opengl.GL11;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;

/**
 * Brake hoses between coupled physics cars (Loconautics' hose strands, as a look only: the brake pipe itself already
 * runs through every coupling). Each car hangs its own rubber hose from beside its coupler; the two meet at the
 * gladhands in the middle and sag with the gap. Drawn in the world after everything else, client only.
 */
final class PhysHoses {
    private PhysHoses() { }

    static void render(float pt) {
        Minecraft mc = Minecraft.getMinecraft();
        World w = mc.world;
        Entity cam = mc.getRenderViewEntity();
        if (w == null || cam == null || LocoPhys.CLIENT_HUBS.isEmpty()) return;
        double cx = cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * pt, cy = cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * pt,
                cz = cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * pt;
        Tessellator tes = Tessellator.getInstance();
        BufferBuilder buf = tes.getBuffer();
        boolean began = false;
        for (Map.Entry<UUID, WeakReference<PhysBogey.TE>> en : LocoPhys.CLIENT_HUBS.entrySet()) {
            PhysBogey.TE hub = en.getValue().get();
            if (hub == null || hub.isInvalid() || hub.hoseMine.length == 0) continue;
            ShipTransform t = renderTransform(w, hub.getPos());
            if (t == null) continue;
            for (int i = 0; i < hub.hoseMine.length; i++) {
                WeakReference<PhysBogey.TE> or = LocoPhys.CLIENT_HUBS.get(hub.hoseOther[i]);
                PhysBogey.TE other = or == null ? null : or.get();
                if (other == null || other.isInvalid()) continue;
                ShipTransform ot = renderTransform(w, other.getPos());
                if (ot == null) continue;
                Vector3d a = root(w, t, BlockPos.fromLong(hub.hoseMine[i])), b = root(w, ot, BlockPos.fromLong(hub.hoseTheirs[i]));
                if (a.distanceSquared(cx, cy, cz) > 96 * 96 || a.distance(b) > 4) continue;
                if (!began) {
                    GlStateManager.pushMatrix();
                    GlStateManager.disableTexture2D();
                    GlStateManager.disableLighting();
                    GlStateManager.disableCull();
                    buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
                    began = true;
                }
                Vector3d m = new Vector3d(a).add(b).mul(0.5);
                hose(buf, a, m, cx, cy, cz);
            }
        }
        if (!began) return;
        tes.draw();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.popMatrix();
    }

    private static ShipTransform renderTransform(World w, BlockPos inShip) {
        PhysicsObject s = LocoPhys.ship(w, inShip);
        return s == null ? null : s.getShipTransformationManager().getRenderTransform();
    }

    /** the hose hangs from under the coupler head, a little to its left */
    private static Vector3d root(World w, ShipTransform t, BlockPos coupler) {
        EnumFacing f = LocoPhys.facingOf(w, coupler);
        EnumFacing left = f.rotateYCCW();
        Vector3d p = new Vector3d(coupler.getX() + 0.5 + f.getFrontOffsetX() * 0.35 + left.getFrontOffsetX() * 0.3, coupler.getY() + 0.3,
                coupler.getZ() + 0.5 + f.getFrontOffsetZ() * 0.35 + left.getFrontOffsetZ() * 0.3);
        t.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
        return p;
    }

    /** a sagging rubber hose from a to the gladhand at m: two crossed ribbons per segment, red gladhand at the end */
    private static void hose(BufferBuilder buf, Vector3d a, Vector3d m, double cx, double cy, double cz) {
        int segs = 8;
        double sag = 0.35 + 0.15 * a.distance(m);
        Vector3d prev = null;
        for (int k = 0; k <= segs; k++) {
            double s = k / (double) segs;
            Vector3d p = new Vector3d(a).lerp(m, s);
            p.y -= sag * Math.sin(Math.PI * 0.5 * s) * (1.15 - 0.4 * s);   // drops from the root, flattens into the gladhand
            if (prev != null) {
                boolean gland = k == segs;
                int r = gland ? 170 : 26, g = gland ? 34 : 26, bl = gland ? 30 : 28;
                double wd = gland ? 0.06 : 0.035;
                quad(buf, prev, p, wd, 0, r, g, bl, cx, cy, cz);
                quad(buf, prev, p, 0, wd, r, g, bl, cx, cy, cz);
            }
            prev = p;
        }
    }

    private static void quad(BufferBuilder buf, Vector3d p, Vector3d q, double side, double up, int r, int g, int b, double cx, double cy, double cz) {
        Vector3d d = new Vector3d(q).sub(p);
        Vector3d o = side != 0 ? new Vector3d(-d.z, 0, d.x) : new Vector3d(0, 1, 0);
        if (o.lengthSquared() < 1e-9) o.set(1, 0, 0);
        o.normalize().mul(side != 0 ? side : up);
        buf.pos(p.x - o.x - cx, p.y - o.y - cy, p.z - o.z - cz).color(r, g, b, 255).endVertex();
        buf.pos(p.x + o.x - cx, p.y + o.y - cy, p.z + o.z - cz).color(r, g, b, 255).endVertex();
        buf.pos(q.x + o.x - cx, q.y + o.y - cy, q.z + o.z - cz).color(r, g, b, 255).endVertex();
        buf.pos(q.x - o.x - cx, q.y - o.y - cy, q.z - o.z - cz).color(r, g, b, 255).endVertex();
    }
}
