package nl.melonstudios.create.engines;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockFlywheel;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.block.BlockShaft;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What is built around one crank line: a small version of the original's EngineScanner / PortTracer. Nothing is a fixed
 * multiblock: throws carry cylinders on their four sides, heads close them, pipes lead from the heads' free faces to openings.
 */
final class EngineScan {
    static final class Cyl {
        BlockPos pos, head, throwPos, lobePos;
        EnumFacing bore;
        int throwIndex, lobe = -1, camLine = -1, intake = -1, exhaust = -1;
        double bank, tdc, lobeAngle;
        /** its throw's kind (EngBlocks.Crank.kind); share = the part of the throw's split angle its rod's pin is set round by (+-0.5 or 0) */
        int crankKind;
        double share;
        boolean precBore, precHead, forged, precInjector, plug;
        /** why it cannot work, or null */
        @Nullable String fault;
    }
    /** one run of intake or exhaust pipes */
    static final class Net {
        final boolean exhaust;
        final Set<BlockPos> members = new HashSet<>();
        final List<BlockPos> turbos = new ArrayList<>(), mouths = new ArrayList<>();
        /** open mouths; ones touching another count half, as in the original */
        double openings; int heads; boolean intercooler, anyOpening;
        Net(boolean exhaust) { this.exhaust = exhaust; }
    }

    final EnumFacing.Axis axis;
    final List<BlockPos> segments = new ArrayList<>(), throwsPos = new ArrayList<>(), heads = new ArrayList<>(), starters = new ArrayList<>();
    final List<Double> throwWeight = new ArrayList<>();
    final List<Cyl> cylinders = new ArrayList<>();
    final List<Net> nets = new ArrayList<>();
    /** cam lobes that work a cylinder, and for each the camshaft line (its lowest block) it is on */
    final List<BlockPos> lobes = new ArrayList<>(), camLines = new ArrayList<>();
    final List<List<BlockPos>> camBlocks = new ArrayList<>();
    double flywheelInertia, throwInertia, throwFriction;
    boolean battery;
    String signature;

    private EngineScan(EnumFacing.Axis axis) { this.axis = axis; }

    /** the renderer's view of a split pin: the share (+-0.5 / 0) of the split angle for the cylinder on face {@code mine} of the throw */
    static double share(World w, BlockPos throwPos, EnumFacing.Axis axis, EnumFacing mine) {
        List<EnumFacing> on = new ArrayList<>();
        for (EnumFacing f : EnumFacing.VALUES) {
            IBlockState cs = w.getBlockState(throwPos.offset(f));
            if (f.getAxis() != axis && cs.getBlock() instanceof EngBlocks.Cylinder && cs.getValue(EngBlocks.FACING) == f) on.add(f);
        }
        if (on.size() != 2 || !on.contains(mine)) return 0;
        EnumFacing other = on.get(0) == mine ? on.get(1) : on.get(0);
        double ahead = ((EngTiles.bankAngle(axis, mine) - EngTiles.bankAngle(axis, other)) % 360 + 360) % 360;
        return ahead > 1e-6 && ahead < 180 - 1e-6 ? 0.5 : ahead > 180 + 1e-6 && ahead < 360 - 1e-6 ? -0.5 : 0;
    }

    static EngineScan scan(World w, BlockPos primary) {
        IBlockState ps = w.getBlockState(primary);
        EngineScan s = new EngineScan(ps.getValue(BlockKineticRotatedPillarBase.AXIS));
        EnumFacing fwd = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, s.axis);
        StringBuilder sig = new StringBuilder();
        BlockPos p = primary;
        for (int i = 0; i < 64; i++, p = p.offset(fwd)) {
            IBlockState st = w.getBlockState(p);
            if (!(st.getBlock() instanceof EngBlocks.Crank) || st.getValue(BlockKineticRotatedPillarBase.AXIS) != s.axis) break;
            s.segments.add(p);
            int kind = ((EngBlocks.Crank) st.getBlock()).kind;
            sig.append(kind);
            if (kind > 0) {
                TileEntity te = w.getTileEntity(p);
                int angle = te instanceof EngTiles.CrankTE ? ((EngTiles.CrankTE) te).throwAngle : 0;
                sig.append('@').append(angle);
                s.throwsPos.add(p);
                // the original's CrankType: lightweight = half the inertia, less friction; heavy-duty = twice the inertia, more friction;
                // balanced = a little more inertia, counterweights cancel 30% of its cylinders' ripple
                s.throwWeight.add(kind == 2 ? 0.5 : kind == 3 ? 2.0 : kind == 4 ? 1.15 : 1.0);
                int first = s.cylinders.size();
                for (EnumFacing f : EnumFacing.VALUES) if (f.getAxis() != s.axis) s.cylinder(w, p, f, angle, sig);
                for (int ci = first; ci < s.cylinders.size(); ci++) s.cylinders.get(ci).crankKind = kind;
                // Split Pin (upstream SplitPins.share): of exactly two cylinders, the one whose bank is ahead rides the pin half the split angle ahead
                if (te instanceof EngTiles.CrankTE && ((EngTiles.CrankTE) te).splitPin && s.cylinders.size() - first == 2) {
                    int split = ((EngTiles.CrankTE) te).splitAngle;
                    sig.append('s').append(split);
                    for (int ci = first; ci < first + 2; ci++) {
                        Cyl c = s.cylinders.get(ci), o = s.cylinders.get(first + first + 1 - ci);
                        double ahead = ((c.bank - o.bank) % 360 + 360) % 360;
                        c.share = ahead > 1e-6 && ahead < 180 - 1e-6 ? 0.5 : ahead > 180 + 1e-6 && ahead < 360 - 1e-6 ? -0.5 : 0;
                        c.tdc -= c.share * split;
                    }
                }
            }
            for (EnumFacing f : EnumFacing.VALUES) {
                IBlockState n = w.getBlockState(p.offset(f));
                if (n.getBlock() == Engines.STARTER && n.getValue(nl.melonstudios.create.block.BlockKineticDirectionalBase.FACING) == f.getOpposite()) s.starters.add(p.offset(f));
                if (n.getBlock() == Engines.BATTERY) s.battery = true;
            }
        }
        for (BlockPos h : s.heads) for (EnumFacing f : EnumFacing.VALUES) if (w.getBlockState(h.offset(f)).getBlock() == Engines.BATTERY) s.battery = true;
        // flywheels on the crank's own shaft line, either end
        for (int dir = -1; dir <= 1; dir += 2) {
            EnumFacing d = dir < 0 ? fwd.getOpposite() : fwd;
            BlockPos q = (dir < 0 ? primary : s.segments.get(s.segments.size() - 1)).offset(d);
            for (int i = 0; i < 8; i++, q = q.offset(d)) {
                IBlockState st = w.getBlockState(q);
                Block b = st.getBlock();
                boolean fly = b == Engines.CAST_FLYWHEEL || b instanceof BlockFlywheel;
                if (!fly && !(b instanceof BlockShaft)) break;
                if (st.getValue(BlockKineticRotatedPillarBase.AXIS) != s.axis) break;
                if (fly) s.flywheelInertia += b == Engines.CAST_FLYWHEEL ? 1.6 : 2.5;   // castFlywheelInertia / flywheelInertia
            }
        }
        for (Net n : s.nets) sig.append(n.exhaust ? 'x' : 'i').append(n.openings).append(n.heads).append(n.intercooler).append(n.turbos.size());
        sig.append(s.flywheelInertia).append(s.battery).append(s.starters.size());
        s.signature = sig.toString();
        return s;
    }

    private void cylinder(World w, BlockPos throwPos, EnumFacing f, int throwAngle, StringBuilder sig) {
        BlockPos cp = throwPos.offset(f);
        IBlockState cs = w.getBlockState(cp);
        if (!(cs.getBlock() instanceof EngBlocks.Cylinder) || cs.getValue(EngBlocks.FACING) != f) return;
        Cyl c = new Cyl();
        c.pos = cp; c.throwPos = throwPos; c.bore = f; c.throwIndex = this.throwsPos.size() - 1;
        c.bank = EngTiles.bankAngle(this.axis, f);
        c.tdc = c.bank - throwAngle;
        c.precBore = ((EngBlocks.Cylinder) cs.getBlock()).precision;
        TileEntity ct = w.getTileEntity(cp);
        EngTiles.CylTE cyl = ct instanceof EngTiles.CylTE ? (EngTiles.CylTE) ct : null;
        if (cyl == null || cyl.piston == 0) c.fault = "No piston installed";
        else if (!cyl.rod) c.fault = "No connecting rod installed";
        c.forged = cyl != null && cyl.piston == 2;
        BlockPos hp = cp.offset(f);
        IBlockState hs = w.getBlockState(hp);
        if (hs.getBlock() instanceof EngBlocks.Head && hs.getValue(EngBlocks.FACING) == f) {
            c.head = hp;
            this.heads.add(hp);
            c.precHead = ((EngBlocks.Head) hs.getBlock()).precision;
            TileEntity ht = w.getTileEntity(hp);
            EngTiles.HeadTE head = ht instanceof EngTiles.HeadTE ? (EngTiles.HeadTE) ht : null;
            if (c.fault == null && (head == null || head.injector == 0)) c.fault = "Head has no fuel injector";
            c.precInjector = head != null && head.injector == 2;
            c.plug = head != null && head.plug;
            // a cam lobe touching the head, or the cylinder below it
            for (BlockPos base : new BlockPos[] {hp, cp}) for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos lp = base.offset(d);
                if (c.lobePos == null && w.getBlockState(lp).getBlock() == Engines.CAM_LOBE) this.lobe(w, c, lp);
            }
            if (c.fault == null && c.lobePos == null) c.fault = "No cam lobe touching the head or the cylinder";
            // the head's free faces: an intake and an exhaust
            for (EnumFacing d : EnumFacing.VALUES) {
                if (d.getAxis() == f.getAxis()) continue;
                BlockPos np = hp.offset(d);
                IBlockState ns = w.getBlockState(np);
                Block nb = ns.getBlock();
                boolean pipe = nb instanceof EngBlocks.Manifold, open = nb instanceof EngBlocks.Opening && ns.getValue(EngBlocks.FACING) == d;
                if (!pipe && !open) continue;
                boolean exhaust = pipe ? ((EngBlocks.Manifold) nb).exhaust : ((EngBlocks.Opening) nb).exhaust;
                if ((exhaust ? c.exhaust : c.intake) >= 0) continue;
                int net = this.net(w, np, exhaust);
                this.nets.get(net).heads++;
                if (exhaust) c.exhaust = net; else c.intake = net;
            }
            if (c.fault == null) {
                if (c.intake < 0) c.fault = "Head has no intake";
                else if (c.exhaust < 0) c.fault = "Head has no exhaust";
                else if (!this.nets.get(c.intake).anyOpening) c.fault = "Intake has no open air intake";
                else if (!this.nets.get(c.exhaust).anyOpening) c.fault = "Exhaust has no open outlet";
            }
        } else if (c.fault == null) c.fault = "No cylinder head";
        sig.append('c').append(f.getIndex()).append(c.fault == null ? "ok" : c.fault).append(c.precBore).append(c.precHead).append(c.forged)
                .append(c.precInjector).append(c.plug).append(c.lobe).append('/').append(c.lobeAngle).append('/').append(c.camLine);
        this.cylinders.add(c);
    }

    private void lobe(World w, Cyl c, BlockPos lp) {
        TileEntity te = w.getTileEntity(lp);
        if (!(te instanceof EngTiles.CamTE)) return;
        c.lobePos = lp;
        c.lobeAngle = ((EngTiles.CamTE) te).lobeAngle;
        c.lobe = this.lobes.indexOf(lp);
        if (c.lobe < 0) { this.lobes.add(lp); c.lobe = this.lobes.size() - 1; }
        // its camshaft line: every Camshaft / Cam Lobe block in one unbroken row
        EnumFacing.Axis a = w.getBlockState(lp).getValue(BlockKineticRotatedPillarBase.AXIS);
        EnumFacing back = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, a);
        BlockPos first = lp;
        for (int i = 0; i < 64 && cam(w, first.offset(back), a); i++) first = first.offset(back);
        c.camLine = this.camLines.indexOf(first);
        if (c.camLine < 0) {
            this.camLines.add(first);
            List<BlockPos> blocks = new ArrayList<>();
            for (BlockPos q = first; blocks.size() < 64 && cam(w, q, a); q = q.offset(back.getOpposite())) blocks.add(q);
            this.camBlocks.add(blocks);
            c.camLine = this.camLines.size() - 1;
        }
    }
    private static boolean cam(World w, BlockPos p, EnumFacing.Axis a) {
        IBlockState s = w.getBlockState(p);
        return s.getBlock() instanceof EngBlocks.Cam && s.getValue(BlockKineticRotatedPillarBase.AXIS) == a;
    }

    /** the pipe run (or the lone opening) at {@code start}, traced once */
    private int net(World w, BlockPos start, boolean exhaust) {
        for (int i = 0; i < this.nets.size(); i++) if (this.nets.get(i).exhaust == exhaust && this.nets.get(i).members.contains(start)) return i;
        Net n = new Net(exhaust);
        Map<BlockPos, Boolean> mouths = new HashMap<>();   // opening or turbocharger -> open
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        n.members.add(start); todo.add(start);
        while (!todo.isEmpty() && n.members.size() < 256) {
            BlockPos p = todo.poll();
            IBlockState st = w.getBlockState(p);
            Block b = st.getBlock();
            if (b instanceof EngBlocks.Opening) { mouths.put(p, EngBlocks.Opening.clear(w, p, st)); continue; }
            if (b instanceof EngBlocks.Turbo) {
                // the turbine end lets exhaust out, the compressor end draws air in: through an opening on that end, or straight to the air
                EnumFacing end = exhaust ? st.getValue(EngBlocks.FACING).getOpposite() : st.getValue(EngBlocks.FACING);
                IBlockState es = w.getBlockState(p.offset(end));
                boolean open = es.getBlock() instanceof EngBlocks.Opening ? ((EngBlocks.Opening) es.getBlock()).exhaust == exhaust && es.getValue(EngBlocks.FACING) == end
                        && EngBlocks.Opening.clear(w, p.offset(end), es) : !es.isFullCube() && !es.getMaterial().isLiquid();
                mouths.put(p, open);
                n.turbos.add(p);
                continue;
            }
            if (b instanceof EngBlocks.Intercooler) n.intercooler = true;
            for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos q = p.offset(d);
                Block nb = w.getBlockState(q).getBlock();
                boolean joins = b instanceof EngBlocks.Intercooler ? nb instanceof EngBlocks.Manifold && !((EngBlocks.Manifold) nb).exhaust
                        : EngBlocks.Manifold.connects(w, p, d, exhaust) && !(nb instanceof EngBlocks.Head);
                if (joins && n.members.add(q)) todo.add(q);
            }
        }
        for (Map.Entry<BlockPos, Boolean> e : mouths.entrySet()) {
            if (!e.getValue()) continue;
            n.anyOpening = true;
            n.mouths.add(e.getKey());
            boolean crowded = false;
            for (EnumFacing d : EnumFacing.VALUES) if (Boolean.TRUE.equals(mouths.get(e.getKey().offset(d)))) crowded = true;
            n.openings += crowded ? 0.5 : 1;
        }
        this.nets.add(n);
        return this.nets.size() - 1;
    }
}
