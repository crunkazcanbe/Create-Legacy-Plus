package nl.melonstudios.create.bitsnbobs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityCogwheel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Draws a chain drive from its controller cog: every run between two path points becomes a 3/16 cross (chain) or a
 * square/flat strip (rope/belt), joints mitred so there are no gaps, texture scrolling with the cogs.
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): CogwheelChainBehaviourRenderer,
 * CogwheelChainRenderGeometryBuilder and ChainQuadBuilder (their "slower but without gaps" path), on 1.12 GL.
 */
@SideOnly(Side.CLIENT)
public final class ChainRenderer {
    private ChainRenderer() { }

    private static final int SUBDIVISIONS = 4;

    /** pre-built quads: per vertex x y z u vBase shade, light sampled at the run's two ends */
    static final class Mesh {
        final List<double[]> verts = new ArrayList<>();   // x, y, z, u, vBase, shade, t(0 = run start .. 1 = end), run index
        final List<Vec3d[]> runs = new ArrayList<>();     // light sample points (from, to), relative to the controller
        double total;
    }

    public static void render(TileEntityCogwheel te, float time) {
        CogChain chain = te.chain.chain();
        if (chain == null || chain.path.size() < 2) return;
        Mesh mesh = (Mesh) chain.renderCache();
        if (mesh == null) chain.renderCache(mesh = build(chain));
        if (mesh.total <= 1e-4) return;

        double squish = Math.ceil(mesh.total) / mesh.total;
        float perTick = te.chain.rotationFactor() * te.getSpeed() / (60 * 20);
        double anim = perTick == 0 ? 0 : (Math.PI * 2 * perTick * time) % mesh.total;

        World w = te.getWorld();
        BlockPos o = te.getPos();
        int[] light = new int[mesh.runs.size() * 2];
        for (int i = 0; i < mesh.runs.size(); i++) {
            Vec3d[] r = mesh.runs.get(i);
            light[i * 2] = w.getCombinedLight(new BlockPos(o.getX() + r[0].x, o.getY() + r[0].y, o.getZ() + r[0].z), 0);
            light[i * 2 + 1] = w.getCombinedLight(new BlockPos(o.getX() + r[1].x, o.getY() + r[1].y, o.getZ() + r[1].z), 0);
        }

        Minecraft.getMinecraft().getTextureManager().bindTexture(chain.type.texture);
        GlStateManager.disableCull();
        GlStateManager.disableLighting();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(516, 0.1F);
        GlStateManager.color(1F, 1F, 1F, 1F);
        BufferBuilder buf = Tessellator.getInstance().getBuffer();
        buf.begin(7, DefaultVertexFormats.BLOCK);
        for (double[] v : mesh.verts) {
            int run = (int) v[7];
            int a = light[run * 2], b = light[run * 2 + 1];
            double t = v[6];
            int block = (int) ((a & 0xFFFF) + ((b & 0xFFFF) - (a & 0xFFFF)) * t);
            int sky = (int) (((a >> 16) & 0xFFFF) + (((b >> 16) & 0xFFFF) - ((a >> 16) & 0xFFFF)) * t);
            float s = (float) v[5];
            buf.pos(v[0], v[1], v[2]).color(s, s, s, 1F).tex(v[3], (v[4] + anim) * squish).lightmap(sky, block).endVertex();
        }
        Tessellator.getInstance().draw();
        GlStateManager.enableCull();
        GlStateManager.enableLighting();
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
    }

    // ------------------------------------------------------------------ mesh
    static Mesh build(CogChain chain) {
        Mesh m = new Mesh();
        List<ChainGeometry.PathPoint> nodes = chain.path;
        int size = nodes.size();
        double uv = 0;
        double[] acc = identity();
        for (int i = 0; i < size; i++) {
            ChainGeometry.PathPoint n0 = nodes.get((size + i - 1) % size), n1 = nodes.get(i), n2 = nodes.get((i + 1) % size), n3 = nodes.get((i + 2) % size);
            Vec3d preFrom = n3.position(), from = n2.position(), to = n1.position(), postTo = n0.position();
            double length = from.distanceTo(to);

            List<Vec3d> dest = endPoints(from, to, postTo, chain.type, n1.axis, acc);
            if (n2.axis.dotProduct(n1.axis) < 0.99) {
                int sign = n2.axis.crossProduct(n1.axis).dotProduct(to.subtract(from)) > 0 ? 1 : -1;
                acc = mul(acc, new double[]{0, sign, 0, -sign, 0, 0, 0, 0, 1});
            }
            List<Vec3d> src = endPoints(preFrom, from, to, chain.type, n2.axis, acc);
            dest = closestOrder(dest, src);

            int run = m.runs.size();
            m.runs.add(new Vec3d[]{from, to});
            faces(m, dest, src, chain.type, uv, uv + length, chain.flipInsideOutside, run, from, to);
            uv += length;
        }
        m.total = uv;
        return m;
    }

    private static void faces(Mesh m, List<Vec3d> dest, List<Vec3d> src, ChainType type, double minV, double maxV, boolean flip, int run, Vec3d from, Vec3d to) {
        if (type.cross) {
            for (int f = 0; f < 2; f++) {
                double uOff = f % 2 == 1 ? 0 : 3 / 16.0;
                quad(m, dest.get((f + 2) % 4), src.get((f + 2) % 4), src.get(f), dest.get(f), uOff, uOff + 3 / 16.0, minV, maxV, run, from, to);
            }
            return;
        }
        double h = type.height / 16.0, w = type.width / 16.0;
        for (int f = 0; f < 4; f++) {
            int uf = flip ? (f + 2) % 4 : f;
            double u0, u1;
            if (uf == 0) { u0 = h; u1 = h + w; }
            else if (uf == 1) { u0 = 0; u1 = h; }
            else if (uf == 2) { u0 = h + w + h; u1 = h + w + h + w; }
            else { u0 = h + w; u1 = h + w + h; }
            quad(m, dest.get((f + 1) % 4), src.get((f + 1) % 4), src.get(f), dest.get(f), u0, u1, minV, maxV, run, from, to);
        }
    }

    /** ChainQuadBuilder#buildSubdividedQuad: strips so a twisted quad does not warp the texture */
    private static void quad(Mesh m, Vec3d tl, Vec3d bl, Vec3d br, Vec3d tr, double uL, double uR, double minV, double maxV, int run, Vec3d from, Vec3d to) {
        Vec3d seg = to.subtract(from);
        double segLenSq = seg.lengthSquared();
        for (int s = 0; s < SUBDIVISIONS; s++) {
            double t1 = (double) s / SUBDIVISIONS, t2 = (double) (s + 1) / SUBDIVISIONS;
            double vs = minV + (maxV - minV) * t1, ve = minV + (maxV - minV) * t2;
            Vec3d p1 = ChainGeometry.lerp(tl, bl, t1), p2 = ChainGeometry.lerp(tl, bl, t2), p3 = ChainGeometry.lerp(tr, br, t2), p4 = ChainGeometry.lerp(tr, br, t1);
            Vec3d n = p2.subtract(p1).crossProduct(p4.subtract(p1));
            n = n.lengthSquared() < 1e-7 ? new Vec3d(0, 1, 0) : n.normalize();
            // vanilla block face shading, both sides alike (culling is off)
            double shade = Math.abs(n.y) * (n.y > 0 ? 1.0 : 0.5) + Math.abs(n.z) * 0.8 + Math.abs(n.x) * 0.6;
            shade = Math.min(1, 0.45 + shade * 0.55);
            vert(m, p1, uL, vs, shade, run, from, seg, segLenSq);
            vert(m, p2, uL, ve, shade, run, from, seg, segLenSq);
            vert(m, p3, uR, ve, shade, run, from, seg, segLenSq);
            vert(m, p4, uR, vs, shade, run, from, seg, segLenSq);
        }
    }

    private static void vert(Mesh m, Vec3d p, double u, double v, double shade, int run, Vec3d from, Vec3d seg, double segLenSq) {
        double t = segLenSq > 1e-8 ? ChainGeometry.clamp(p.subtract(from).dotProduct(seg) / segLenSq, 0, 1) : 0;
        m.verts.add(new double[]{p.x, p.y, p.z, u, v, shade, t, run});
    }

    /** CogwheelChainRenderGeometryBuilder#getEndPointsForChainJoint: the 4 corners of the chain's cross-section at a joint */
    private static List<Vec3d> endPoints(Vec3d before, Vec3d point, Vec3d after, ChainType type, Vec3d axis, double[] acc) {
        double radius = (type.cross ? Math.sqrt(2) / 2 : 1) / 16.0;
        Vec3d avg = ChainGeometry.norm(ChainGeometry.norm(point.subtract(before)).add(ChainGeometry.norm(after.subtract(point))));
        if (avg.dotProduct(axis) > 1e-4) avg = ChainGeometry.norm(avg.subtract(ChainGeometry.mul(axis, avg)));
        if (avg.lengthSquared() < 1e-4) avg = axis.crossProduct(new Vec3d(1, 0, 0));
        if (avg.lengthSquared() < 1e-4) avg = axis.crossProduct(new Vec3d(0, 1, 0));
        Vec3d perp = axis.crossProduct(avg);
        double[] t = mul(new double[]{perp.x, perp.y, perp.z, axis.x, axis.y, axis.z, avg.x, avg.y, avg.z}, acc);
        Vec3d a1dir = ChainGeometry.norm(new Vec3d(t[0], t[1], t[2]));
        Vec3d a1 = a1dir.scale(type.height / 2.0);
        Vec3d a2 = ChainGeometry.norm(new Vec3d(t[3], t[4], t[5])).scale(type.width / 2.0);
        Vec3d shift = type.height < 3 ? a1dir.scale((3.0 - type.height) / (2 * 3 * 16)) : Vec3d.ZERO;
        return new ArrayList<>(Arrays.asList(
                point.add(a1.add(a2).scale(radius)).add(shift),
                point.add(a1.subtract(a2).scale(radius)).add(shift),
                point.add(a2.scale(-1).subtract(a1).scale(radius)).add(shift),
                point.add(a2.subtract(a1).scale(radius)).add(shift)));
    }

    /** CogwheelChainRenderGeometryBuilder#getPointsInClosestOrder: match corner order between the two ends of a run */
    private static List<Vec3d> closestOrder(List<Vec3d> dest, List<Vec3d> src) {
        double best = Double.POSITIVE_INFINITY;
        List<Vec3d> bestList = dest;
        for (int rev = 0; rev <= 1; rev++) {
            for (int shift = 0; shift < 4; shift++) {
                List<Vec3d> cand = new ArrayList<>(4);
                double score = 0;
                for (int i = 0; i < 4; i++) {
                    int j = rev == 0 ? (i + shift) & 3 : (shift - i + 4) & 3;
                    cand.add(dest.get(j));
                    score += src.get(i).squareDistanceTo(dest.get(j));
                }
                double edge = 0;
                for (int i = 0; i < 4; i++) {
                    Vec3d se = ChainGeometry.norm(src.get((i + 1) & 3).subtract(src.get(i)));
                    Vec3d de = ChainGeometry.norm(cand.get((i + 1) & 3).subtract(cand.get(i)));
                    edge += 1 - se.dotProduct(de);
                }
                double total = score + edge * 0.25 + (rev == 1 ? 1e-4 : 0);
                if (total < best) { best = total; bestList = cand; }
            }
        }
        return bestList;
    }

    // ------------------------------------------------------------------ 3x3 column-major (JOML Matrix3f layout)
    private static double[] identity() { return new double[]{1, 0, 0, 0, 1, 0, 0, 0, 1}; }

    private static double[] mul(double[] a, double[] b) {
        double[] r = new double[9];
        for (int c = 0; c < 3; c++)
            for (int row = 0; row < 3; row++)
                r[c * 3 + row] = a[row] * b[c * 3] + a[3 + row] * b[c * 3 + 1] + a[6 + row] * b[c * 3 + 2];
        return r;
    }
}
