package nl.melonstudios.create.bitsnbobs;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Chain drive maths: placement validation, the path finder that picks which way the chain wraps round each cog,
 * and the geometry builder that turns that into a closed polyline (straight runs + arcs round each cog).
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): PlacingCogwheelChain#validateConnection,
 * CogwheelChainPathfinder and CogwheelChainGeometryBuilder, ported to 1.12 Vec3d / Java 8.
 */
public final class ChainGeometry {
    private ChainGeometry() { }

    private static final double EPSILON = 1e-6;
    public static int maxNodes() { return BnbConfig.cogwheelMaxNodeCount; }

    public static int maxBounds() { return BnbConfig.cogwheelMaxBounds; }

    // ------------------------------------------------------------------ vector helpers
    public static Vec3d axisVec(EnumFacing.Axis a) {
        return new Vec3d(a == EnumFacing.Axis.X ? 1 : 0, a == EnumFacing.Axis.Y ? 1 : 0, a == EnumFacing.Axis.Z ? 1 : 0);
    }

    public static int comp(Vec3i v, EnumFacing.Axis a) {
        return a == EnumFacing.Axis.X ? v.getX() : a == EnumFacing.Axis.Y ? v.getY() : v.getZ();
    }

    static Vec3d mul(Vec3d a, Vec3d b) { return new Vec3d(a.x * b.x, a.y * b.y, a.z * b.z); }

    static Vec3d norm(Vec3d v) {
        double l = v.lengthVector();
        return l < 1e-12 ? Vec3d.ZERO : new Vec3d(v.x / l, v.y / l, v.z / l);
    }

    static Vec3d projectDirToAxisPlane(Vec3d v, Vec3d axis) { return v.subtract(mul(axis, v)); }

    static double clamp(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }

    static Vec3d lerp(Vec3d a, Vec3d b, double t) { return new Vec3d(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t); }

    // ------------------------------------------------------------------ placement validation
    /** PlacingCogwheelChain#validateConnection */
    public static void validateConnection(ChainNode from, ChainNode to, @Nullable ChainNode previous, ChainType type) throws ChainException {
        EnumFacing.Axis axis = to.axis;
        boolean sameAxis = axis == from.axis;
        BlockPos diff = to.pos.subtract(from.pos);
        boolean flat = comp(diff, to.axis) == 0;
        double totalRadius = to.radius() + from.radius();
        boolean adjacent = to.pos.distanceSq(from.pos) <= totalRadius * totalRadius;
        boolean validFlat = flat && sameAxis && !adjacent;
        boolean validAxisChange = type.permitsAxisChange && isValidLargeCogAxisConnection(from, to.pos, axis, to.large);

        if (!(validFlat || validAxisChange)) {
            if (!sameAxis && !type.permitsAxisChange) throw new ChainException("axis_change_forbidden_by_type");
            if (adjacent) throw new ChainException("cogwheels_cannot_touch");
            if (!sameAxis) throw new ChainException("not_valid_axis_change");
            throw new ChainException("not_flat_connection");
        }

        List<Integer> back = getValidPathSteps(from, to);
        if (back.isEmpty()) throw new ChainException("no_cogwheel_connection");
        if (previous != null) {
            boolean pathBack = false;
            for (int s : back)
                pathBack = pathBack || isValidPathStep(previous, 1, from, s) || isValidPathStep(previous, -1, from, s);
            if (!pathBack) throw new ChainException("no_path_to_cogwheel");
        }
    }

    static boolean isValidLargeCogAxisConnection(ChainNode last, BlockPos newPos, EnumFacing.Axis axis, boolean large) {
        if (!last.large || !large) return false;
        BlockPos diff = newPos.subtract(last.pos);
        int safe = 0x7 & ~(1 << axis.ordinal()) & ~(1 << last.axis.ordinal());
        int[] c = {diff.getX(), diff.getY(), diff.getZ()};
        for (int i = 0; i < 3; i++) {
            if ((1 << i) == safe) { if (Math.abs(c[i]) < 1) return false; }
            else if (Math.abs(c[i]) != 1) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ path finder
    private static final class Frontier {
        final List<ChainNode> traversed;
        final double distance;
        final int intersections;

        Frontier(List<ChainNode> traversed, double distance, int intersections) {
            this.traversed = traversed;
            this.distance = distance;
            this.intersections = intersections;
        }

        Frontier compare(Frontier o) {
            if (this.intersections != o.intersections) return this.intersections < o.intersections ? this : o;
            return this.distance > o.distance ? this : o;
        }

        Frontier extend(ChainNode next, double addDistance, int addIntersections) {
            List<ChainNode> l = new ArrayList<>(this.traversed);
            l.add(next);
            return new Frontier(l, this.distance + addDistance, this.intersections + addIntersections);
        }
    }

    /**
     * CogwheelChainPathfinder#buildChainPath: layer-by-layer flood over (cog, side) pairs, preferring the fewest
     * self-crossings, then the longest wrap. Input = the placed cogs in world space (loop not repeated); output =
     * the same cogs with sides, positions relative to the first cog.
     */
    public static List<ChainNode> buildChainPath(List<ChainNode> worldNodes) throws ChainException {
        BlockPos origin = worldNodes.get(0).pos;
        List<ChainNode> nodes = new ArrayList<>();
        for (ChainNode n : worldNodes) nodes.add(n.at(n.pos.subtract(origin)).withSide(0));
        int size = nodes.size();

        Frontier left = new Frontier(Collections.singletonList(nodes.get(0).withSide(1)), 0, 0);
        Frontier right = new Frontier(Collections.singletonList(nodes.get(0).withSide(-1)), 0, 0);

        ChainNode prev = nodes.get(0);
        for (int i = 1; i < size * 2; i++) {
            ChainNode next = nodes.get(i % size);
            ChainNode nextNext = nodes.get((i + 1) % size);
            Frontier nextLeft = null, nextRight = null;
            for (int fromSide = 1; fromSide >= -1; fromSide -= 2) {
                Frontier fromPath = fromSide == 1 ? left : right;
                if (fromPath == null) continue;
                for (int toSide = 1; toSide >= -1; toSide -= 2) {
                    if (!isValidPathStep(prev, fromSide, next, toSide)) continue;
                    Frontier ext = extended(prev, next, fromSide, toSide, fromPath, nextNext);
                    if (toSide == 1) nextLeft = nextLeft == null ? ext : nextLeft.compare(ext);
                    else nextRight = nextRight == null ? ext : nextRight.compare(ext);
                }
            }
            left = nextLeft;
            right = nextRight;
            if (left == null && right == null) throw new ChainException("pathfinding_failed_at_node");
            prev = next;
        }
        Frontier fin = left != null && right != null ? left.compare(right) : left != null ? left : right;
        if (fin == null) throw new ChainException("pathfinding_failed");
        List<ChainNode> out = new ArrayList<>(fin.traversed);
        out.remove(out.size() - 1);
        for (int i = 0; i < size - 1; i++) out.remove(0);
        return out;
    }

    private static Frontier extended(ChainNode prev, ChainNode next, int fromSide, int toSide, Frontier fromPath, ChainNode nextNext) {
        Vec3d fromPos = prev.center().add(getPathingTangentOnCog(next, prev, -fromSide));
        Vec3d toPos = next.center().add(getPathingTangentOnCog(prev, next, toSide));
        List<ChainNode> tr = fromPath.traversed;
        int n = tr.size();
        double distance = fromPos.distanceTo(toPos) + getArcDistanceOnCog(prev.withSide(fromSide), next.withSide(toSide),
                nextNext.withSide(isValidPathStep(next, toSide, nextNext, toSide) ? toSide : -toSide)) * 10.0;
        int crossings = nextNext == prev ? (toSide != fromSide ? 1 : 0)
                : (n < 2 ? 0 : getSelfIntersection(tr.get(n - 2), tr.get(n - 1), next, toSide));
        return fromPath.extend(next.withSide(toSide), distance, crossings);
    }

    private static double getArcDistanceOnCog(ChainNode prev, ChainNode cur, ChainNode next) {
        Vec3d fromT = getTangentPointOnCircle(prev, cur, true);
        Vec3d toT = getTangentPointOnCircle(next, cur, false);
        Vec3d incoming = cur.center().subtract(prev.center());
        if (toT.squareDistanceTo(fromT) < 1e-4) return 0;
        if (norm(incoming).dotProduct(toT.subtract(fromT)) < 0) return 0;
        double angle = Math.acos(clamp(norm(fromT).dotProduct(norm(toT)), -1, 1));
        return angle * cur.radius();
    }

    static int getSelfIntersection(ChainNode from, ChainNode middle, ChainNode to, int side) {
        if (from.axis != to.axis || middle.axis != to.axis) return 0;
        Vec3d prevFrom = getPathingTangentOnCog(middle, from, -from.side).add(from.center());
        Vec3d prevTo = getPathingTangentOnCog(from, middle, middle.side).add(middle.center());
        Vec3d nextFrom = getPathingTangentOnCog(to, middle, -middle.side).add(middle.center());
        Vec3d nextTo = getPathingTangentOnCog(middle, to, side).add(to.center());
        Vec3d c = middle.center();
        return linesIntersectOnPlane(middle.axisVec(), prevFrom.subtract(c), prevTo.subtract(c), nextFrom.subtract(c), nextTo.subtract(c)) ? 1 : 0;
    }

    private static boolean linesIntersectOnPlane(Vec3d normal, Vec3d fromStart, Vec3d fromEnd, Vec3d toStart, Vec3d toEnd) {
        Vec3d fromDir = fromEnd.subtract(fromStart);
        Vec3d toDir = toEnd.subtract(toStart);
        Vec3d diff = toStart.subtract(fromStart);
        double denom = normal.dotProduct(fromDir.crossProduct(toDir));
        if (Math.abs(denom) < 1e-7) return false;
        double t = normal.dotProduct(diff.crossProduct(toDir)) / denom;
        double u = normal.dotProduct(diff.crossProduct(fromDir)) / denom;
        return t >= 0 && t <= 1 && u >= 0 && u <= 1;
    }

    /** can a chain leave {@code from} on fromSide and arrive on {@code to} on toSide */
    public static boolean isValidPathStep(ChainNode from, int fromSide, ChainNode to, int toSide) {
        if (from.axis == to.axis) return comp(from.pos, from.axis) == comp(to.pos, to.axis);
        if (!from.large || !to.large) return false;
        Vec3d diff = to.center().subtract(from.center());
        Vec3d sideAxis = to.axisVec(), upAxis = from.axisVec();
        Vec3d fromTan = getPathingTangentOnCog(to, from, -fromSide);
        Vec3d toTan = getPathingTangentOnCog(from, to, toSide);
        return Math.abs(mul(sideAxis, diff).dotProduct(fromTan) - 1) < EPSILON
                && Math.abs(mul(upAxis, diff).dotProduct(toTan) + 1) < EPSILON;
    }

    public static List<Integer> getValidPathSteps(ChainNode last, ChainNode next) {
        List<Integer> l = new ArrayList<>();
        for (int s = 1; s >= -1; s -= 2)
            if (isValidPathStep(last, s, next, 1) || isValidPathStep(last, s, next, -1)) l.add(s);
        return l;
    }

    public static Vec3d getPathingTangentOnCog(ChainNode from, ChainNode to, int toSide) {
        Vec3d diff = to.center().subtract(from.center());
        Vec3d toAxis = to.axisVec(), fromAxis = from.axisVec();
        if (!fromAxis.equals(toAxis)) diff = projectDirToAxisPlane(projectDirToAxisPlane(diff, toAxis), fromAxis);
        return norm(toAxis.crossProduct(diff)).scale(toSide * to.radius());
    }

    // ------------------------------------------------------------------ geometry (CogwheelChainGeometryBuilder)
    /** a point on the chain's centre line: cog position (relative to the controller) + offset from that cog's centre */
    public static final class PathPoint {
        public final BlockPos rel;
        public final Vec3d offset;
        public final Vec3d axis;

        PathPoint(BlockPos rel, Vec3d offset, Vec3d axis) {
            this.rel = rel;
            this.offset = offset;
            this.axis = axis;
        }

        public Vec3d position() { return new Vec3d(this.rel.getX() + 0.5 + this.offset.x, this.rel.getY() + 0.5 + this.offset.y, this.rel.getZ() + 0.5 + this.offset.z); }
    }

    public static List<PathPoint> buildFullChain(List<ChainNode> nodes) {
        List<PathPoint> out = new ArrayList<>();
        int n = nodes.size();
        Vec3d[][] offs = new Vec3d[n][];
        for (int i = 0; i < n; i++) {
            ChainNode p = nodes.get((n + i - 1) % n), c = nodes.get(i), x = nodes.get((i + 1) % n);
            offs[i] = new Vec3d[]{getTangentPointOnCircle(p, c, true), getTangentPointOnCircle(x, c, false)};
        }
        for (int i = 0; i < n; i++) {
            ChainNode p = nodes.get((n + i - 1) % n), c = nodes.get(i), x = nodes.get((i + 1) % n);
            Vec3d[] po = offs[(i - 1 + n) % n], co = offs[i], no = offs[(i + 1) % n];
            out.add(new PathPoint(c.pos, co[0], c.axisVec()));
            out.addAll(wrappedArc(c, po[1].add(p.center()), co[0].add(c.center()), co[1].add(c.center()), no[0].add(x.center())));
            out.add(new PathPoint(c.pos, co[1], c.axisVec()));
        }
        return out;
    }

    private static List<PathPoint> wrappedArc(ChainNode cur, Vec3d outPrevW, Vec3d inCurW, Vec3d outCurW, Vec3d inNextW) {
        Vec3d center = cur.center();
        Vec3d prevL = outPrevW.subtract(center), startL = inCurW.subtract(center), endL = outCurW.subtract(center), nextL = inNextW.subtract(center);
        double r = startL.lengthVector();
        if (r <= 1e-9) return Collections.emptyList();

        Vec3d inDir = startL.subtract(prevL);
        if (inDir.lengthVector() < 1e-9) inDir = nextL.subtract(startL);
        inDir = norm(inDir);

        Vec3d axis = norm(cur.axisVec());
        Vec3d u = norm(startL), w = norm(endL);
        double crossDot = axis.dotProduct(u.crossProduct(w));
        double dot = clamp(u.dotProduct(w), -1, 1);
        double signed = Math.atan2(crossDot, dot);

        Vec3d tan = axis.crossProduct(startL);
        double tanLen = tan.lengthVector();
        double tanDot;
        if (tanLen > 1e-9) tanDot = inDir.dotProduct(tan.scale(1.0 / tanLen));
        else tanDot = inDir.dotProduct(u) > 0 ? 1 : -1;

        if (Math.abs(tanDot) > 1e-9) {
            double angleSign = Math.signum(signed), desired = tanDot > 0 ? 1 : -1;
            if (angleSign == 0) signed = dot > 0.999999 ? 0 : desired * Math.PI;
            else if (angleSign != desired) signed = signed - Math.signum(signed) * 2 * Math.PI;
        }

        int segments = Math.max(1, (int) (Math.ceil(r * Math.abs(signed)) * 3));
        List<PathPoint> out = new ArrayList<>();
        for (int i = 1; i < segments; i++)
            out.add(new PathPoint(cur.pos, rotateAroundAxis(startL, axis, signed * i / segments), cur.axisVec()));
        return out;
    }

    static Vec3d rotateAroundAxis(Vec3d v, Vec3d axis, double angle) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        return v.scale(cos).add(axis.crossProduct(v).scale(sin)).add(axis.scale(axis.dotProduct(v) * (1 - cos)));
    }

    private static Vec3d connectionDirection(ChainNode prev, ChainNode cur) {
        Vec3d d = cur.center().subtract(prev.center());
        if (prev.axis != cur.axis) {
            Vec3d pa = prev.axisVec();
            d = d.subtract(pa.scale(d.dotProduct(pa)));
        }
        Vec3d a = cur.axisVec();
        return d.subtract(a.scale(a.dotProduct(d)));
    }

    static Vec3d getTangentPointOnCircle(ChainNode prev, ChainNode cur, boolean incomingSide) {
        Vec3d axis = cur.axisVec();
        Vec3d incoming = incomingSide ? connectionDirection(prev, cur) : connectionDirection(cur, prev);
        double prevR = prev.large ? 1.0 : 0.5 + (prev.smallOffset ? 1 / 8.0 : 0);
        double curR = cur.large ? 1.0 : 0.5 + (cur.smallOffset ? 1 / 8.0 : 0);

        if (prev.axis != cur.axis) return prev.axisVec().scale(comp(prev.pos.subtract(cur.pos), prev.axis));
        if (prev.side == cur.side) return norm(incoming).crossProduct(axis).scale(-curR * cur.side);

        double factor = prevR / (prevR + curR);
        Vec3d tangentOrigin = incoming.scale(factor);
        double distance = (incomingSide ? 1 : -1) * tangentOrigin.lengthVector();
        double sin = prevR / distance;
        double cos = Math.sqrt(Math.max(0, 1 - sin * sin));
        Vec3d n = norm(incoming);
        return n.crossProduct(axis).scale(-cos * curR * cur.side).add(n.scale(-sin * curR));
    }
}
