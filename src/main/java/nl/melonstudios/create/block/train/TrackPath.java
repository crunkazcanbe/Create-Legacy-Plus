package nl.melonstudios.create.block.train;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurve;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurveEnd;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** How a train gets from the centre of one track cell to the next: straight on, or around a quarter curve. */
public final class TrackPath {
    public static final int RADIUS = 3, ARC_STEPS = 12;

    public static final class Step {
        public final List<Vec3d> points; public final BlockPos cell; public final EnumFacing heading;
        Step(List<Vec3d> p, BlockPos c, EnumFacing h) { this.points = p; this.cell = c; this.heading = h; }
    }

    private TrackPath() {}

    public static Vec3d centre(BlockPos p) { return new Vec3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    public static EnumFacing turnOf(IBlockState curve) {
        EnumFacing d1 = curve.getValue(BlockTrackCurve.FACING);
        return curve.getValue(BlockTrackCurve.TURN) == BlockTrackCurve.Turn.RIGHT ? d1.rotateY() : d1.rotateYCCW();
    }

    /** radius-3 curve (old fixed pieces; kept for add-ons) */
    public static BlockPos endOf(BlockPos curve, IBlockState s) { return endOf(curve, s, RADIUS); }

    public static BlockPos endOf(BlockPos curve, IBlockState s, int r) {
        return curve.offset(s.getValue(BlockTrackCurve.FACING), r).offset(turnOf(s), r);
    }

    public static BlockPos endOf(IBlockAccess w, BlockPos curve, IBlockState s) { return endOf(curve, s, radiusOf(w, curve)); }

    /** curves laid with the track item can be any radius (Create's curve placement); stored in the curve's tile entity */
    public static int radiusOf(IBlockAccess w, BlockPos curve) {
        TileEntity te = w.getTileEntity(curve);
        return te instanceof TileEntityTrackCurve ? ((TileEntityTrackCurve) te).radius : RADIUS;
    }

    public static List<Vec3d> arc(BlockPos curve, IBlockState s) { return arc(curve, s, RADIUS); }

    public static List<Vec3d> arc(IBlockAccess w, BlockPos curve, IBlockState s) { return arc(curve, s, radiusOf(w, curve)); }

    /** arc points from the curve's centre (exclusive) to its end cell centre (inclusive) */
    public static List<Vec3d> arc(BlockPos curve, IBlockState s, int r) {
        return arc(centre(curve), s.getValue(BlockTrackCurve.FACING), turnOf(s), r);
    }

    public static List<Vec3d> arc(Vec3d c, EnumFacing d1, EnumFacing d2, int r) {
        List<Vec3d> out = new ArrayList<>();
        int steps = Math.max(ARC_STEPS, r * 4);
        for (int i = 1; i <= steps; i++) {
            double phi = Math.PI / 2 * i / steps, a = r * (1 - Math.cos(phi)), b = r * Math.sin(phi);
            out.add(c.addVector(d2.getFrontOffsetX() * a + d1.getFrontOffsetX() * b, 0, d2.getFrontOffsetZ() * a + d1.getFrontOffsetZ() * b));
        }
        return out;
    }

    /** standing at the centre of 'cell' heading 'heading': what comes next? null = end of the line */
    @Nullable
    public static Step next(World w, BlockPos cell, EnumFacing heading) { return next(w, cell, heading, null); }

    /** every way a train could go from here (two at a switch); used by schedule route planning */
    public static List<Step> options(World w, BlockPos cell, EnumFacing heading) {
        List<Step> out = new ArrayList<>();
        BlockPos n = cell.offset(heading);
        IBlockState s = w.getBlockState(n);
        if (s.getBlock() instanceof BlockTrackCurve && s.getValue(BlockTrackCurve.FACING) == heading) {
            Step a = next(w, cell, heading, true), b = next(w, cell, heading, false);
            if (a != null) out.add(a);
            if (b != null) out.add(b);
            return out;
        }
        Step one = next(w, cell, heading, null);
        if (one != null) out.add(one);
        return out;
    }

    /** the switch a train is about to enter from its front, if any */
    @Nullable
    public static BlockPos switchAhead(World w, BlockPos cell, EnumFacing heading) {
        BlockPos n = cell.offset(heading);
        IBlockState s = w.getBlockState(n);
        return s.getBlock() instanceof BlockTrackCurve && s.getValue(BlockTrackCurve.FACING) == heading ? n : null;
    }

    /** forceStraight: null = obey redstone at switches, true/false = a scheduled train's own choice */
    @Nullable
    public static Step next(World w, BlockPos cell, EnumFacing heading, @Nullable Boolean forceStraight) {
        Step s = nextAnyGauge(w, cell, heading, forceStraight);
        return s == null || gaugeAt(w, s.cell) == gaugeAt(w, cell) ? s : null;   // never roll onto another gauge
    }

    /** Create Legacy+ hook: gauge of the track in this cell (0 = Create's standard; see ITrackGauge) */
    public static int gaugeAt(World w, BlockPos p) {
        IBlockState s = w.getBlockState(p);
        if (s.getBlock() instanceof BlockTrackCurveEnd) {
            TileEntity te = w.getTileEntity(p);
            BlockPos c = te instanceof TileEntityTrackCurveEnd ? ((TileEntityTrackCurveEnd) te).curve : null;
            if (c != null) s = w.getBlockState(c);
        } else if (!isTrackCell(w, p)) s = w.getBlockState(p.down());     // the cell above a slope
        return s.getBlock() instanceof ITrackGauge ? ((ITrackGauge) s.getBlock()).trackGauge(s) : 0;
    }

    @Nullable
    private static Step nextAnyGauge(World w, BlockPos cell, EnumFacing heading, @Nullable Boolean forceStraight) {
        BlockPos n = cell.offset(heading);
        IBlockState s = w.getBlockState(n);
        List<Vec3d> pts = new ArrayList<>();
        if (s.getBlock() instanceof BlockTrack && ((BlockTrack) s.getBlock()).runsAlong(s, heading.getAxis())) {
            pts.add(centre(n));
            return new Step(pts, n, heading);
        }
        if (s.getBlock() instanceof BlockTrackSlope && s.getValue(BlockTrackSlope.FACING) == heading) {   // climb
            Vec3d c = centre(n);
            pts.add(c.addVector(-heading.getFrontOffsetX() * 0.5, 0, -heading.getFrontOffsetZ() * 0.5));
            pts.add(c.addVector(0, 0.5, 0));
            pts.add(c.addVector(heading.getFrontOffsetX() * 0.5, 1, heading.getFrontOffsetZ() * 0.5));
            return new Step(pts, n.up(), heading);
        }
        IBlockState below = w.getBlockState(n.down());
        if (below.getBlock() instanceof BlockTrackSlope && below.getValue(BlockTrackSlope.FACING) == heading.getOpposite()) {   // descend
            Vec3d c = centre(n.down());
            pts.add(c.addVector(-heading.getFrontOffsetX() * 0.5, 1, -heading.getFrontOffsetZ() * 0.5));
            pts.add(c.addVector(0, 0.5, 0));
            pts.add(c.addVector(heading.getFrontOffsetX() * 0.5, 0, heading.getFrontOffsetZ() * 0.5));
            return new Step(pts, n.down(), heading);
        }
        if (s.getBlock() instanceof BlockTrackCurve && s.getValue(BlockTrackCurve.FACING).getAxis() == heading.getAxis()) {
            // a curve is also a switch: straight through when powered (and the track goes on), or when entered from behind
            boolean wantStraight = forceStraight != null ? forceStraight : w.isBlockPowered(n);
            boolean straight = s.getValue(BlockTrackCurve.FACING) != heading
                    || (wantStraight && isTrackCell(w, n.offset(heading)));
            if (forceStraight != null && forceStraight && !straight) return null;
            if (straight) { pts.add(centre(n)); return new Step(pts, n, heading); }
        }
        if (s.getBlock() instanceof BlockTrackCurve && s.getValue(BlockTrackCurve.FACING) == heading) {
            pts.add(centre(n));
            pts.addAll(arc(w, n, s));
            return new Step(pts, endOf(w, n, s), turnOf(s));
        }
        if (s.getBlock() instanceof BlockTrackCurveEnd) {
            TileEntity te = w.getTileEntity(n);
            BlockPos c = te instanceof TileEntityTrackCurveEnd ? ((TileEntityTrackCurveEnd) te).curve : null;
            if (c == null) return null;
            IBlockState cs = w.getBlockState(c);
            if (!(cs.getBlock() instanceof BlockTrackCurve) || turnOf(cs) != heading.getOpposite()) return null;
            List<Vec3d> a = arc(w, c, cs);
            pts.add(centre(n));
            for (int i = a.size() - 2; i >= 0; i--) pts.add(a.get(i));
            pts.add(centre(c));
            return new Step(pts, c, cs.getValue(BlockTrackCurve.FACING).getOpposite());
        }
        return null;
    }

    /** is this cell part of the track network (for stations, bogey checks)? */
    public static boolean isTrackCell(World w, BlockPos p) {
        IBlockState s = w.getBlockState(p);
        return s.getBlock() instanceof BlockTrack || s.getBlock() instanceof BlockTrackCurve || s.getBlock() instanceof BlockTrackCurveEnd || s.getBlock() instanceof BlockTrackSlope;
    }
}
