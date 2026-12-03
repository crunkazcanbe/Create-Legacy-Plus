package nl.melonstudios.create.loconautics;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.block.train.BlockTrackCurve;
import nl.melonstudios.create.block.train.BlockTrackCurveEnd;
import nl.melonstudios.create.block.train.TrackPath;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Loconautics part 2: the rail centre line around one physics bogey, in world coordinates at wheel-contact height
 * (TrackPath's path height + 0.5 = the top of the track block a bogey stands on). Built on the server thread by walking
 * our own track routing (TrackPath: straights, slopes, curves, switches by redstone) a few steps both ways from an
 * anchor cell; immutable, so the physics thread can project onto it without locks. Idea from Loconautics' RailFollower
 * / TrackAhead (MIT), rebuilt for our cell-based tracks.
 */
public final class RailLine {
    /** how many TrackPath steps are walked each way (a curve counts as one step of ~4.7 blocks) */
    static final int STEPS = 8;
    static final double LIFT = 0.5;

    final double[] x, y, z;
    /** unit direction of each segment and the smoothed tangent at each vertex */
    private final double[] sx, sy, sz, tx, ty, tz;
    final int n;
    /** true = the track really ends there (buffer stop / broken track), false = we only stopped walking */
    final boolean deadStart, deadEnd;
    /** anchor candidates: vertex -> (cell, heading along the line), null where the vertex is no plain track cell */
    private final BlockPos[] cell;
    private final EnumFacing[] heading;

    /** the walked vertices (cell centres etc.), kept for re-anchoring; the projection uses the smoothed line */
    private final double[] ox, oy, oz;

    private RailLine(List<double[]> raw, List<BlockPos> cells, List<EnumFacing> heads, boolean deadStart, boolean deadEnd) {
        this.ox = new double[raw.size()]; this.oy = new double[raw.size()]; this.oz = new double[raw.size()];
        for (int i = 0; i < raw.size(); i++) { this.ox[i] = raw.get(i)[0]; this.oy[i] = raw.get(i)[1]; this.oz[i] = raw.get(i)[2]; }
        List<double[]> pts = smooth(raw);
        this.n = pts.size();
        this.x = new double[this.n]; this.y = new double[this.n]; this.z = new double[this.n];
        this.cell = cells.toArray(new BlockPos[0]);
        this.heading = heads.toArray(new EnumFacing[0]);
        for (int i = 0; i < this.n; i++) { double[] p = pts.get(i); this.x[i] = p[0]; this.y[i] = p[1]; this.z[i] = p[2]; }
        int segs = Math.max(0, this.n - 1);
        this.sx = new double[segs]; this.sy = new double[segs]; this.sz = new double[segs];
        for (int i = 0; i < segs; i++) {
            double dx = this.x[i + 1] - this.x[i], dy = this.y[i + 1] - this.y[i], dz = this.z[i + 1] - this.z[i];
            double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
            this.sx[i] = dx / l; this.sy[i] = dy / l; this.sz[i] = dz / l;
        }
        this.tx = new double[this.n]; this.ty = new double[this.n]; this.tz = new double[this.n];
        for (int i = 0; i < this.n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(segs - 1, i);
            double vx = this.sx[a] + this.sx[b], vy = this.sy[a] + this.sy[b], vz = this.sz[a] + this.sz[b];
            double l = Math.sqrt(vx * vx + vy * vy + vz * vz);
            this.tx[i] = vx / l; this.ty[i] = vy / l; this.tz[i] = vz / l;
        }
        this.deadStart = deadStart;
        this.deadEnd = deadEnd;
    }

    /**
     * Our curves start at full curvature straight off the straight (no transition spiral), which would ask the car for
     * an instant jump in yaw rate. Resample every 0.25 block and run a moving average over ~1.5 blocks: the curvature
     * then ramps in over a block or two (an easement), slopes get rounded crests and sags, and the line moves at most a
     * few hundredths of a block.
     */
    static List<double[]> smooth(List<double[]> raw) {
        List<double[]> r = new ArrayList<>();
        r.add(raw.get(0).clone());
        for (int i = 1; i < raw.size(); i++) {
            double[] a = raw.get(i - 1), b = raw.get(i);
            double len = Math.sqrt((b[0] - a[0]) * (b[0] - a[0]) + (b[1] - a[1]) * (b[1] - a[1]) + (b[2] - a[2]) * (b[2] - a[2]));
            int k = Math.max(1, (int) Math.ceil(len / 0.25));
            for (int j = 1; j <= k; j++) {
                double u = j / (double) k;
                r.add(new double[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u});
            }
        }
        final int half = 3;
        for (int pass = 0; pass < 2; pass++) {
            List<double[]> o = new ArrayList<>(r.size());
            for (int i = 0; i < r.size(); i++) {
                int h = Math.min(half, Math.min(i, r.size() - 1 - i));   // shrink the window at the ends: ends stay put
                double[] m = new double[3];
                for (int j = i - h; j <= i + h; j++) { m[0] += r.get(j)[0]; m[1] += r.get(j)[1]; m[2] += r.get(j)[2]; }
                int c = 2 * h + 1;
                o.add(new double[]{m[0] / c, m[1] / c, m[2] / c});
            }
            r = o;
        }
        // grade changes get a longer vertical curve than the horizontal easement: Create's 45 degree ramps would
        // otherwise throw a car off the top at walking pace (vertical radius ~3 -> ~6 blocks; the line sits at most a
        // few tenths under a crest / over a sag)
        final int vhalf = 7;
        for (int pass = 0; pass < 2; pass++) {
            double[] ny = new double[r.size()];
            for (int i = 0; i < r.size(); i++) {
                int h = Math.min(vhalf, Math.min(i, r.size() - 1 - i));
                double m = 0;
                for (int j = i - h; j <= i + h; j++) m += r.get(j)[1];
                ny[i] = m / (2 * h + 1);
            }
            for (int i = 0; i < r.size(); i++) r.get(i)[1] = ny[i];
        }
        return r;
    }

    /**
     * a cell the line can be re-walked from both ways: a plain straight track block. Not the curve / curve-end cells
     * (their walk depends on the side entered) and not the virtual cells above / on slopes (TrackPath cannot walk back
     * down from those), so on a slope or in a curve the anchor stays on the last straight block.
     */
    static boolean anchorable(World w, BlockPos p) {
        return w.getBlockState(p).getBlock() instanceof BlockTrack;
    }

    /** walk STEPS both ways from (anchor, heading); null if the anchor is no track at all */
    @Nullable
    public static RailLine build(World w, BlockPos anchor, EnumFacing heading) {
        if (!TrackPath.isTrackCell(w, anchor) && !TrackPath.isTrackCell(w, anchor.down())) return null;
        List<double[]> back = new ArrayList<>();
        List<BlockPos> backCells = new ArrayList<>();
        List<EnumFacing> backHeads = new ArrayList<>();
        boolean deadStart = walk(w, anchor, heading.getOpposite(), back, backCells, backHeads, true);
        List<double[]> fwd = new ArrayList<>();
        List<BlockPos> fwdCells = new ArrayList<>();
        List<EnumFacing> fwdHeads = new ArrayList<>();
        boolean deadEnd = walk(w, anchor, heading, fwd, fwdCells, fwdHeads, false);
        List<double[]> pts = new ArrayList<>();
        List<BlockPos> cells = new ArrayList<>();
        List<EnumFacing> heads = new ArrayList<>();
        for (int i = back.size() - 1; i >= 0; i--) { pts.add(back.get(i)); cells.add(backCells.get(i)); heads.add(backHeads.get(i)); }
        Vec3d c = TrackPath.centre(anchor);
        pts.add(new double[]{c.x, c.y + LIFT, c.z}); cells.add(anchor); heads.add(heading);
        pts.addAll(fwd); cells.addAll(fwdCells); heads.addAll(fwdHeads);
        // drop repeated points (a step can start where the last ended)
        for (int i = pts.size() - 1; i > 0; i--) {
            double[] a = pts.get(i), b = pts.get(i - 1);
            if (Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]) < 1e-6) {
                if (cells.get(i - 1) == null) { cells.set(i - 1, cells.get(i)); heads.set(i - 1, heads.get(i)); }
                pts.remove(i); cells.remove(i); heads.remove(i);
            }
        }
        if (pts.size() < 2) {   // a single loose track block: still give it its own length
            EnumFacing.Axis ax = heading.getAxis();
            double hx = ax == EnumFacing.Axis.X ? 0.5 : 0, hz = ax == EnumFacing.Axis.Z ? 0.5 : 0;
            pts.clear(); cells.clear(); heads.clear();
            pts.add(new double[]{c.x - hx, c.y + LIFT, c.z - hz}); cells.add(null); heads.add(null);
            pts.add(new double[]{c.x + hx, c.y + LIFT, c.z + hz}); cells.add(null); heads.add(null);
            deadStart = deadEnd = true;
        }
        for (int i = 0; i < cells.size(); i++) if (cells.get(i) != null && !anchorable(w, cells.get(i))) { cells.set(i, null); heads.set(i, null); }
        return new RailLine(pts, cells, heads, deadStart, deadEnd);
    }

    /** true = ran into the end of the line within STEPS */
    private static boolean walk(World w, BlockPos from, EnumFacing h, List<double[]> out, List<BlockPos> cells, List<EnumFacing> heads, boolean reversed) {
        BlockPos cur = from;
        for (int i = 0; i < STEPS; i++) {
            TrackPath.Step s = TrackPath.next(w, cur, h);
            if (s == null) {
                // the last cell: its own half block still carries the wheels up to the end of the rails
                Vec3d c = TrackPath.centre(cur);
                IBlockState st = w.getBlockState(cur);
                if (st.getBlock() instanceof BlockTrack) {
                    out.add(new double[]{c.x + h.getFrontOffsetX() * 0.5, c.y + LIFT, c.z + h.getFrontOffsetZ() * 0.5});
                    cells.add(null); heads.add(null);
                }
                return true;
            }
            for (int k = 0; k < s.points.size(); k++) {
                Vec3d p = s.points.get(k);
                out.add(new double[]{p.x, p.y + LIFT, p.z});
                boolean last = k == s.points.size() - 1;
                cells.add(last ? s.cell : null);
                heads.add(last ? (reversed ? s.heading.getOpposite() : s.heading) : null);
            }
            cur = s.cell;
            h = s.heading;
        }
        return false;
    }

    // ------------------------------------------------------------------ projection (any thread)
    /** result of a projection: rail point, unit tangent (along the walk), distance, and how far past a dead end */
    public static final class Hit {
        public double qx, qy, qz, tx, ty, tz, dist, beyond;
        int vertex;
    }

    /** nearest point of the line to (px,py,pz); the tangent is blended between the vertex tangents (smooth curves) */
    public Hit project(double px, double py, double pz, Hit out) {
        double best = Double.MAX_VALUE;
        int bi = 0;
        double bu = 0;
        for (int i = 0; i < this.n - 1; i++) {
            double dx = this.x[i + 1] - this.x[i], dy = this.y[i + 1] - this.y[i], dz = this.z[i + 1] - this.z[i];
            double len2 = dx * dx + dy * dy + dz * dz;
            double u = len2 < 1e-12 ? 0 : ((px - this.x[i]) * dx + (py - this.y[i]) * dy + (pz - this.z[i]) * dz) / len2;
            double uc = Math.max(0, Math.min(1, u));
            double qx = this.x[i] + dx * uc - px, qy = this.y[i] + dy * uc - py, qz = this.z[i] + dz * uc - pz;
            double d2 = qx * qx + qy * qy + qz * qz;
            if (d2 < best) { best = d2; bi = i; bu = u; }
        }
        double uc = Math.max(0, Math.min(1, bu));
        double dx = this.x[bi + 1] - this.x[bi], dy = this.y[bi + 1] - this.y[bi], dz = this.z[bi + 1] - this.z[bi];
        out.qx = this.x[bi] + dx * uc; out.qy = this.y[bi] + dy * uc; out.qz = this.z[bi] + dz * uc;
        double ttx = this.tx[bi] + (this.tx[bi + 1] - this.tx[bi]) * uc, tty = this.ty[bi] + (this.ty[bi + 1] - this.ty[bi]) * uc,
                ttz = this.tz[bi] + (this.tz[bi + 1] - this.tz[bi]) * uc;
        double l = Math.sqrt(ttx * ttx + tty * tty + ttz * ttz);
        out.tx = ttx / l; out.ty = tty / l; out.tz = ttz / l;
        out.dist = Math.sqrt(best);
        double seg = Math.sqrt(dx * dx + dy * dy + dz * dz);
        out.beyond = 0;
        if (bi == 0 && bu < 0 && this.deadStart) out.beyond = -bu * seg;
        if (bi == this.n - 2 && bu > 1 && this.deadEnd) out.beyond = (bu - 1) * seg;
        // how far the hit is from either open (walk-limited) end: the server re-walks long before this matters
        out.vertex = uc < 0.5 ? bi : bi + 1;
        return out;
    }

    /** the plain track cell nearest to a projected hit (for re-anchoring), or null */
    @Nullable
    BlockPos anchorNear(Hit h) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (int i = 0; i < this.cell.length; i++) {
            if (this.cell[i] == null) continue;
            double dx = this.ox[i] - h.qx, dy = this.oy[i] - h.qy, dz = this.oz[i] - h.qz, d = dx * dx + dy * dy + dz * dz;
            if (d < bd) { bd = d; best = this.cell[i]; }
        }
        return best;
    }

    @Nullable
    EnumFacing headingAt(BlockPos c) {
        for (int i = 0; i < this.n; i++) if (c.equals(this.cell[i])) return this.heading[i];
        return null;
    }

    /** distance (along the line) from a hit to the nearer walk-limited end; small = time to re-walk */
    double slackToOpenEnd(Hit h) {
        double toStart = 0, toEnd = 0;
        for (int i = 0; i < h.vertex && i < this.n - 1; i++) toStart += dist(i);
        for (int i = h.vertex; i < this.n - 1; i++) toEnd += dist(i);
        double s = Double.MAX_VALUE;
        if (!this.deadStart) s = Math.min(s, toStart);
        if (!this.deadEnd) s = Math.min(s, toEnd);
        return s;
    }

    private double dist(int i) {
        double dx = this.x[i + 1] - this.x[i], dy = this.y[i + 1] - this.y[i], dz = this.z[i + 1] - this.z[i];
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** curvature radius around a hit (blocks, Double.MAX_VALUE on a straight), measured over ~1 block of the line */
    double radiusAt(Hit h) { return this.hRadius(h.vertex); }

    /** horizontal radius at vertex i: turn between the segments 2 back and 2 ahead (the 0.25 sampling is too noisy alone) */
    double hRadius(int i) {
        int a = i - 2, b = i + 1;
        if (a < 0 || b > this.n - 2) return Double.MAX_VALUE;
        double ax = this.sx[a], az = this.sz[a], bx = this.sx[b], bz = this.sz[b];
        double la = Math.sqrt(ax * ax + az * az), lb = Math.sqrt(bx * bx + bz * bz);
        if (la < 1e-6 || lb < 1e-6) return Double.MAX_VALUE;
        double ang = Math.acos(Math.max(-1, Math.min(1, (ax * bx + az * bz) / (la * lb))));
        if (ang < 1e-3) return Double.MAX_VALUE;
        double len = 0;
        for (int k = a; k <= b; k++) len += dist(k) * Math.sqrt(this.sx[k] * this.sx[k] + this.sz[k] * this.sz[k]);
        return 0.75 * len / ang;   // segment centres a..b are 3 segments apart
    }

    /** crest (convex) radius at vertex i, Double.MAX_VALUE on a sag or a constant grade; the same both ways along */
    double crestRadius(int i) {
        int a = i - 2, b = i + 1;
        if (a < 0 || b > this.n - 2) return Double.MAX_VALUE;
        double ta = Math.atan2(this.sy[a], Math.sqrt(this.sx[a] * this.sx[a] + this.sz[a] * this.sz[a]));
        double tb = Math.atan2(this.sy[b], Math.sqrt(this.sx[b] * this.sx[b] + this.sz[b] * this.sz[b]));
        double ang = ta - tb;   // grade falls away = crest
        if (ang < 1e-3) return Double.MAX_VALUE;
        double len = 0;
        for (int k = a; k <= b; k++) len += dist(k);
        return 0.75 * len / ang;
    }

    /** debug: the smoothed points around a hit, and whether either end is a real dead end */
    String debugAround(Hit h) {
        StringBuilder b = new StringBuilder("n=" + this.n + " v=" + h.vertex + " [");
        for (int i = Math.max(0, h.vertex - 8); i <= Math.min(this.n - 1, h.vertex + 8); i += 2)
            b.append(String.format(java.util.Locale.ROOT, "%.2f/%.2f/%.2f ", this.x[i], this.y[i], this.z[i]));
        return b.append("] dead ").append(this.deadStart).append('/').append(this.deadEnd).toString();
    }

    /** grade (sine of the slope) at vertex i along the walk direction */
    double grade(int i) { return this.sy[Math.max(0, Math.min(this.n - 2, i))]; }

    /**
     * the tightest horizontal curve and crest within `reach` blocks of a hit, walking `dir` (+1 / -1) along the line:
     * {curve radius, crest radius, steepest downgrade cosine at that crest}
     */
    double[] tightestAhead(Hit h, int dir, double reach) {
        double r = Double.MAX_VALUE, c = Double.MAX_VALUE, cos = 1, run = 0;
        for (int i = h.vertex; i > 0 && i < this.n - 1 && run <= reach; i += dir) {
            r = Math.min(r, this.hRadius(i));
            double cr = this.crestRadius(i);
            if (cr < c) {
                c = cr;
                double sa = Math.abs(this.sy[Math.max(0, Math.min(this.n - 2, i + 1))]), sb = Math.abs(this.sy[Math.max(0, i - 2)]);
                cos = Math.sqrt(Math.max(0, 1 - Math.max(sa, sb) * Math.max(sa, sb)));
            }
            run += dist(Math.min(i, this.n - 2));
        }
        return new double[]{r, c, cos};
    }
}
