package nl.melonstudios.create.engines;

import com.createengines.engine.sim.Breather;
import com.createengines.engine.sim.CamProfiles;
import com.createengines.engine.sim.Camshaft;
import com.createengines.engine.sim.CylinderModel;
import com.createengines.engine.sim.CylinderSpec;
import com.createengines.engine.sim.Dynamometer;
import com.createengines.engine.sim.EngineSimulation;
import com.createengines.engine.sim.FiringPlanner;
import com.createengines.engine.sim.FuelSpec;
import com.createengines.engine.sim.FuelSupply;
import com.createengines.engine.sim.IgnitionSource;
import com.createengines.engine.sim.Intercooler;
import com.createengines.engine.sim.PortFlow;
import com.createengines.engine.sim.Turbocharger;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidStack;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One running engine, hosted by the first block of its crank line: builds the original simulation from the scanned layout,
 * ticks it against the kinetic network's load, and publishes speed and stress capacity (the original's EngineController,
 * EngineRating and ShaftPublisher, much reduced: no oil, heat, wear, batteries' charge, brakes or governors).
 */
final class EngineCtl {
    private static final double RATING_MARGIN = 0.9, MAX_RPM = 256;
    private static final int SCAN_INTERVAL = 40, PUBLISH_INTERVAL = 10, RATING_INTERVAL = 100;

    final EngTiles.CrankTE primary;
    EngineScan lay;
    @Nullable EngineSimulation sim;
    private final List<CylinderModel> models = new ArrayList<>();
    private final List<Camshaft> cams = new ArrayList<>();
    private final Map<BlockPos, Turbocharger> turboAt = new LinkedHashMap<>();
    private double[] curve = new double[0], ripples = new double[0];
    @Nullable private Dynamometer.Measurement measuring;
    private int ticks, sinceSent = PUBLISH_INTERVAL, state;
    private boolean cranking, wasSustaining, lending;
    private int sustained;
    private double load, fuelAcc;
    @Nullable private String fuelName, ratedFuel;

    EngineCtl(EngTiles.CrankTE primary) { this.primary = primary; }

    /** every head's tank feeds every injector, so fuel piped into any one head runs the whole engine */
    private final FuelSupply gallery = new FuelSupply() {
        @Override
        public double draw(double mb) {
            EngineCtl.this.fuelAcc += mb;
            int whole = (int) EngineCtl.this.fuelAcc;
            if (whole <= 0) return mb;
            int got = 0;
            for (BlockPos h : EngineCtl.this.lay.heads) {
                TileEntity te = EngineCtl.this.primary.getWorld().getTileEntity(h);
                if (!(te instanceof EngTiles.HeadTE)) continue;
                FluidStack d = ((EngTiles.HeadTE) te).tank.drainInternal(whole - got, true);
                if (d != null) got += d.amount;
                if (got >= whole) break;
            }
            EngineCtl.this.fuelAcc -= whole;
            return got >= whole ? mb : 0;
        }
        @Nullable @Override
        public FuelSpec fuel() {
            for (BlockPos h : EngineCtl.this.lay.heads) {
                TileEntity te = EngineCtl.this.primary.getWorld().getTileEntity(h);
                if (te instanceof EngTiles.HeadTE && ((EngTiles.HeadTE) te).tank.getFluidAmount() > 0) {
                    EngineCtl.this.fuelName = ((EngTiles.HeadTE) te).tank.getFluid().getLocalizedName();
                    return Engines.fuel(((EngTiles.HeadTE) te).tank.getFluid());
                }
            }
            EngineCtl.this.fuelName = null;
            return null;
        }
    };

    private void rebuild(EngineScan s) {
        EngineSimulation old = this.sim;
        this.lay = s;
        this.models.clear(); this.cams.clear(); this.turboAt.clear();
        for (int i = 0; i < s.camLines.size(); i++) this.cams.add(new Camshaft());
        boolean spark = s.battery;
        IgnitionSource plugs = spark ? IgnitionSource.UNLIMITED : IgnitionSource.NONE;   // ponytail: a battery never runs flat; add charge + the alternator with the electrics
        List<CylinderModel> working = new ArrayList<>();
        double idleInertia = 0, idleStatic = 0;
        double[] leaderTdc = new double[s.lobes.size()];
        Arrays.fill(leaderTdc, Double.NaN);
        for (EngineScan.Cyl c : s.cylinders) {
            if (c.fault != null) {   // a piston that turns with the crank but cannot fire still has mass and rubs
                this.models.add(null);
                idleInertia += CylinderSpec.CRUDE.inertia(); idleStatic += CylinderSpec.CRUDE.frictionStatic();
                continue;
            }
            CylinderModel m = new CylinderModel(CylinderSpec.build(c.precBore, c.precHead, c.forged, c.precInjector), CamProfiles.basic(), c.tdc,
                    this.cams.get(c.camLine), c.lobeAngle);
            m.fuelSupply = this.gallery;
            // the original's CrankLines.fit: what the kind of its throw adds (friction, and the ripple counterweights cancel)
            com.createengines.engine.sim.CrankType ct = c.crankKind == 2 ? com.createengines.engine.sim.CrankType.LIGHT : c.crankKind == 3 ? com.createengines.engine.sim.CrankType.HEAVY
                    : c.crankKind == 4 ? com.createengines.engine.sim.CrankType.BALANCED : com.createengines.engine.sim.CrankType.STANDARD;
            m.throwFriction = ct.friction;
            m.throwRippleCut = ct.rippleCut;
            m.ignition = c.plug ? plugs : IgnitionSource.NONE;
            EngineScan.Net in = s.nets.get(c.intake), ex = s.nets.get(c.exhaust);
            m.intakeFactor = PortFlow.factor(in.openings, in.heads);
            m.exhaustFactor = PortFlow.factor(ex.openings, ex.heads);
            if (Double.isNaN(leaderTdc[c.lobe])) leaderTdc[c.lobe] = c.tdc; else m.shareLobe(leaderTdc[c.lobe]);   // one lobe working several cylinders
            this.models.add(m);
            working.add(m);
        }
        double inertia = idleInertia + s.flywheelInertia, friction = idleStatic + s.segments.size() * 0.01;   // bearingFriction
        inertia += (s.segments.size() - s.throwsPos.size()) * 0.15;                                          // journalInertia
        for (double weight : s.throwWeight) inertia += 0.2 * weight;                                          // throwInertia
        this.sim = new EngineSimulation(working, inertia, friction, 0);
        for (EngineScan.Net ex : s.nets) {
            if (!ex.exhaust) continue;
            for (BlockPos t : ex.turbos) {
                List<Breather> turbine = new ArrayList<>(), compressor = new ArrayList<>();
                for (int i = 0; i < s.cylinders.size(); i++) {
                    EngineScan.Cyl c = s.cylinders.get(i);
                    if (this.models.get(i) == null) continue;
                    if (s.nets.get(c.exhaust) == ex) turbine.add(this.models.get(i));
                    if (s.nets.get(c.intake).turbos.contains(t)) compressor.add(this.models.get(i));
                }
                if (turbine.isEmpty() || compressor.isEmpty()) continue;
                Turbocharger turbo = new Turbocharger(turbine, compressor, 1.0 / ex.turbos.size());
                this.sim.addTurbo(turbo);
                this.turboAt.put(t, turbo);
            }
        }
        for (EngineScan.Net in : s.nets) {
            if (in.exhaust || !in.intercooler) continue;
            List<Breather> charge = new ArrayList<>();
            for (int i = 0; i < s.cylinders.size(); i++) if (this.models.get(i) != null && s.nets.get(s.cylinders.get(i).intake) == in) charge.add(this.models.get(i));
            if (!charge.isEmpty()) this.sim.addIntercooler(new Intercooler(charge));
        }
        if (old != null) { this.sim.restore(old.angle(), old.omega(), old.direction()); this.sim.carryMeanSpeed(old); }
        else if (this.primary.savedOmega != 0) { this.sim.restore(0, this.primary.savedOmega, this.primary.savedDir); this.primary.savedOmega = 0; }
        this.measuring = null; this.ratedFuel = null;
        this.curve = new double[0];
    }

    void tick() {
        World w = this.primary.getWorld();
        if (this.lay == null || this.ticks % SCAN_INTERVAL == 0) {
            // ponytail: polls the layout every 2 s; switch to neighbour-change invalidation if scan cost ever shows up
            EngineScan s = EngineScan.scan(w, this.primary.getPos());
            if (this.lay == null || !s.signature.equals(this.lay.signature)) this.rebuild(s);
        }
        this.ticks++;
        EngineSimulation sim = this.sim;
        float crankSpeed = this.primary.getTheoreticalSpeed();

        // camshafts: the ratio they are geared at, and the fuel rack their redstone closes
        double[] rack = new double[this.cams.size()];
        for (int i = 0; i < rack.length; i++) {
            TileEntity te = w.getTileEntity(this.lay.camLines.get(i));
            float cs = te instanceof TileEntityKinetic ? ((TileEntityKinetic) te).getTheoreticalSpeed() : 0;
            if (crankSpeed != 0) this.cams.get(i).ratio = Math.abs(cs / crankSpeed);
            int power = 0;
            for (BlockPos p : this.lay.camBlocks.get(i)) power = Math.max(power, w.isBlockIndirectlyGettingPowered(p));
            rack[i] = 1 - power / 15.0;
        }
        for (int i = 0; i < this.models.size(); i++) {
            CylinderModel m = this.models.get(i);
            if (m == null) continue;
            EngineScan.Cyl c = this.lay.cylinders.get(i);
            m.rack = rack[c.camLine];
            TileEntity te = w.getTileEntity(c.head);
            if (te instanceof EngTiles.HeadTE) m.metering = ((EngTiles.HeadTE) te).metering;
        }

        // anything turning the crank harder than the engine itself: another kinetic source, or a starter
        double floor = 0;
        int floorDir = sim.direction();
        if (this.primary.hasSource() && crankSpeed != 0) { floor = EngineSimulation.rpmToOmega(Math.abs(crankSpeed)); floorDir = (int) Math.signum(crankSpeed); }
        EngTiles.StarterTE active = null;
        for (BlockPos sp : this.lay.starters) {
            TileEntity te = w.getTileEntity(sp);
            if (!(te instanceof EngTiles.StarterTE)) continue;
            EngTiles.StarterTE st = (EngTiles.StarterTE) te;
            double rpm = Math.abs(st.getSpeed());
            boolean pushing = rpm > 0 && w.isBlockPowered(sp) && EngineSimulation.rpmToOmega(rpm) > Math.abs(sim.omega());   // one-way clutch
            if (pushing && EngineSimulation.rpmToOmega(rpm) > floor) { floor = EngineSimulation.rpmToOmega(rpm); floorDir = st.getSpeed() < 0 ? -1 : 1; active = st; }
            else st.setImpact(0);
        }
        // an overstressed network has stopped everything on it, so nothing is drawing on the engine
        double load = crankSpeed == 0 || this.primary.overstressed ? 0 : Math.max(0, this.primary.stress) / Math.abs(crankSpeed) / Engines.STRESS_PER_TORQUE;
        this.load = load;
        sim.tickCranked(load, EngineSimulation.rpmToOmega(MAX_RPM), floor, floorDir);
        this.cranking = floor > 0 && !sim.isSustaining();
        if (active != null) active.setImpact((float) (sim.crankingTorque() * Engines.STRESS_PER_TORQUE));

        // rating: the torque curve is measured a speed a tick; again when the fuel changes, and now and then (boost, metering)
        FuelSpec fuel = this.gallery.fuel();
        String key = fuel == null ? "" : this.fuelName;
        if (this.measuring == null && (!key.equals(this.ratedFuel) || this.ticks % RATING_INTERVAL == 0)) { this.measuring = new Dynamometer.Measurement(sim, MAX_RPM); this.ratedFuel = key; }
        if (this.measuring != null && this.measuring.advance()) { this.curve = this.measuring.curve(); this.ripples = this.measuring.ripples(); this.measuring = null; }

        this.publish(sim, floor > 0);
        this.effects(w, sim);
        if (this.ticks % 20 == 0) this.sendLines(sim);
    }

    private double rated(EngineSimulation sim) {
        return this.curve.length == 0 || sim.isStopped() ? 0 : Math.max(0, Dynamometer.ratedTorque(this.curve, this.ripples, sim.meanRpm()) * RATING_MARGIN);
    }

    /** the original's ShaftPublisher: every speed sent is a full propagation, so only a change worth having, and not too often */
    private void publish(EngineSimulation sim, boolean driven) {
        float target = sim.isStopped() ? 0 : sim.direction() * (float) Math.min(MAX_RPM, Math.max(1, Math.round(sim.meanRpm())));
        float current = this.primary.getGeneratedSpeed();
        // turned by a starter or another source, the engine coasts on that and has nothing of its own to lend
        // (the original's "carry": it lends just what the network asks, so being cranked under load never overstresses the line;
        // an overstress that comes and goes is what makes Create break blocks)
        this.sustained = sim.isSustaining() ? Math.min(40, this.sustained + 1) : Math.max(0, this.sustained - 1);
        if (this.sustained >= 20) this.lending = true; else if (this.sustained == 0) this.lending = false;
        float asked = current == 0 ? 0 : this.primary.stress / Math.abs(current);
        float cap = this.lending ? (float) (this.rated(sim) * Engines.STRESS_PER_TORQUE) : asked * 1.1F + 1;
        if (Math.abs(cap - this.primary.cap) < Math.max(1, this.primary.cap * (this.lending ? 0.03F : 0.08F)) && cap >= (this.lending ? 0 : asked)) cap = this.primary.cap;
        this.sinceSent++;
        boolean startOrStop = target == 0 || current == 0 || Math.signum(target) != Math.signum(current);
        boolean significant = Math.abs(target - current) >= Math.max(1, Math.abs(current) * 0.04F);
        float speed = current;
        if (target != current && (startOrStop || (significant && this.sinceSent >= PUBLISH_INTERVAL))) {
            // Create breaks a source whose speed is against, or faster than, the network it already belongs to: held until that stops
            float drivenAt = this.primary.getTheoreticalSpeed();
            boolean held = this.primary.hasSource() && drivenAt != 0 && target != 0 && (Math.signum(target) != Math.signum(drivenAt) || Math.abs(target) > Math.abs(drivenAt));
            if (!held) { speed = target; this.sinceSent = 0; }
        }
        this.primary.publish(speed, speed == 0 ? 0 : cap);
    }

    private void effects(World w, EngineSimulation sim) {
        boolean sustaining = sim.isSustaining();
        BlockPos at = this.primary.getPos();
        if (sustaining != this.wasSustaining) {
            w.playSound(null, at, sustaining ? Engines.CATCH : Engines.STALL, SoundCategory.BLOCKS, 0.8F, 1F);
            this.wasSustaining = sustaining;
        }
        this.state = sim.isStopped() ? 1 : sustaining ? 3 : 2;
        if (!sustaining || !(w instanceof WorldServer)) return;
        double rpm = sim.meanRpm();
        // ponytail: one firing sound on a timer by speed, not the original's synthesised engine note
        int every = Math.max(2, (int) (240 / Math.max(16, rpm * Math.max(1, Math.min(4, this.models.size())))));
        if (this.ticks % every == 0) w.playSound(null, at, Engines.FIRE, SoundCategory.BLOCKS, 0.35F, 0.7F + (float) rpm / 400F + w.rand.nextFloat() * 0.1F);
        if (this.ticks % 4 == 0) for (EngineScan.Net n : this.lay.nets) {
            if (!n.exhaust) continue;
            for (BlockPos m : n.mouths) {
                net.minecraft.block.state.IBlockState ms = w.getBlockState(m);
                if (!ms.getPropertyKeys().contains(EngBlocks.FACING)) continue;
                net.minecraft.util.EnumFacing f = ms.getBlock() instanceof EngBlocks.Turbo ? ms.getValue(EngBlocks.FACING).getOpposite() : ms.getValue(EngBlocks.FACING);
                ((WorldServer) w).spawnParticle(this.ticks % 16 == 0 ? EnumParticleTypes.SMOKE_LARGE : EnumParticleTypes.SMOKE_NORMAL, m.getX() + 0.5 + f.getFrontOffsetX() * 0.6,
                        m.getY() + 0.5 + f.getFrontOffsetY() * 0.6, m.getZ() + 0.5 + f.getFrontOffsetZ() * 0.6, 1, 0.05, 0.05, 0.05, 0.01);
            }
        }
    }

    private static String pair(String k, String v) { return TextFormatting.GRAY + k + ": " + TextFormatting.WHITE + v; }

    /** goggles, in the original's words where it has them */
    private void sendLines(EngineSimulation sim) {
        List<String> l = new ArrayList<>();
        int working = 0;
        for (CylinderModel m : this.models) if (m != null) working++;
        String st = this.lay.cylinders.isEmpty() ? "No cylinders" : working == 0 ? "Incomplete" : this.state == 3 ? "Running" : this.state == 2 ? "Cranking" : "Stopped";
        l.add(TextFormatting.GOLD + "Engine: " + (this.state == 3 ? TextFormatting.GREEN : TextFormatting.YELLOW) + st
                + TextFormatting.GRAY + " (" + working + "/" + this.lay.cylinders.size() + " cylinders, " + this.lay.throwsPos.size() + " throws)");
        double rated = this.rated(sim) * Engines.STRESS_PER_TORQUE, rpm = sim.meanRpm();
        if (!sim.isStopped()) {
            l.add(pair("Speed", Math.round(rpm) + " RPM") + TextFormatting.GRAY + "  Speed ripple: " + (sim.ripple() > 0.25 ? TextFormatting.GOLD : TextFormatting.WHITE) + Math.round(sim.ripple() * 100) + "%");
            l.add(pair("Rated", Math.round(rated) + " SU/RPM") + TextFormatting.GRAY + " = " + TextFormatting.AQUA + Math.round(rated * rpm) + " SU");
            l.add(pair("Load", (this.load * Engines.STRESS_PER_TORQUE > rated ? TextFormatting.GOLD : TextFormatting.AQUA).toString() + Math.round(this.load * Engines.STRESS_PER_TORQUE) + " SU/RPM"));
        }
        l.add(pair("Fuel", this.fuelName == null ? TextFormatting.RED + "none in any head" : this.fuelName + TextFormatting.GRAY + String.format(", %.2f mB/s", sim.fuelRate())));
        if (working > 1) {
            double[] fire = new double[working];
            int k = 0;
            for (CylinderModel m : this.models) if (m != null) fire[k++] = m.firingRotorAngle();
            l.add(pair("Firing intervals", com.createengines.engine.sim.FiringPattern.describe(toFloat(FiringPlanner.intervals(fire)))));
        }
        for (int i = 0; i < sim.turbos().size(); i++) l.add(pair("Boost", String.format("%+.2f bar", sim.turbos().get(i).boost())));
        if (this.lay.flywheelInertia > 0) l.add(pair("Flywheel inertia", String.valueOf(this.lay.flywheelInertia)));

        Map<BlockPos, String> parts = new LinkedHashMap<>();
        for (int i = 0; i < this.lay.cylinders.size(); i++) {
            EngineScan.Cyl c = this.lay.cylinders.get(i);
            CylinderModel m = this.models.get(i);
            String s;
            if (c.fault != null) s = TextFormatting.RED + c.fault;
            else if (m.camshaft() != null && !m.camshaft().isPhaseLocked() && !sim.isStopped()) s = TextFormatting.RED + "Camshaft is not at half crank speed (now " + String.format("%.2f", m.camshaft().ratio) + ")";
            else if (this.fuelName == null) s = TextFormatting.RED + "No fuel";
            else if (this.gallery.fuel() != null && this.gallery.fuel().needsSpark() && !c.plug) s = TextFormatting.RED + "No spark plug: this fuel needs one";
            else if (this.gallery.fuel() != null && this.gallery.fuel().needsSpark() && !this.lay.battery) s = TextFormatting.RED + "Spark plug has no battery touching the engine";
            else if (m.camshaft() != null && m.camshaft().isPhaseLocked() && !sim.isStopped() && Math.abs(m.timingError(sim.direction())) > 20)
                s = TextFormatting.GOLD + "Cam timing is " + Math.round(m.timingError(sim.direction())) + "\u00b0 off for the way it turns: turn the lobe, or use a Timing Tool";
            else s = m.fired() ? TextFormatting.GREEN + "Firing" : TextFormatting.YELLOW + "Not firing";
            s += "\n" + pair("Top dead centre", Math.round(((c.tdc % 360) + 360) % 360) + "°");
            parts.put(c.pos, s);
            if (c.head != null) parts.put(c.head, s);
            if (c.lobePos != null) parts.put(c.lobePos, pair("Cam ratio", String.format("%.2f", this.cams.get(c.camLine).ratio)) + (m != null && m.camshaft() != null && !m.camshaft().isPhaseLocked() ? TextFormatting.RED + " (needs 0.50)" : ""));
        }
        for (EngineScan.Net n : this.lay.nets) {
            String s = pair(n.exhaust ? "Exhaust" : "Intake", n.heads + " heads, " + (n.openings == Math.floor(n.openings) ? String.valueOf((int) n.openings) : String.valueOf(n.openings)) + " openings" + (n.intercooler ? ", intercooled" : ""));
            for (BlockPos p : n.members) parts.merge(p, s, (x, y) -> x + "\n" + y);
        }
        for (Map.Entry<BlockPos, Turbocharger> t : this.turboAt.entrySet())
            parts.merge(t.getKey(), pair("Boost", String.format("%+.2f bar", t.getValue().boost())) + TextFormatting.GRAY + "  Wheel: " + TextFormatting.WHITE + Math.round(t.getValue().spool() * 100) + "%", (x, y) -> y + "\n" + x);
        for (BlockPos sp : this.lay.starters) parts.put(sp, pair("Starter", this.cranking ? "cranking" : "idle (needs redstone and rotation at its back)"));
        this.primary.sendLines(this.state, l.toArray(new String[0]), parts);
    }
    private static float[] toFloat(double[] d) { float[] f = new float[d.length]; for (int i = 0; i < d.length; i++) f[i] = (float) d[i]; return f; }

    /** Timing Tool: the original's FiringPlanner sets every throw and cam lobe for the most even firing */
    String autoTime(boolean camsOnly) {
        World w = this.primary.getWorld();
        EngineScan s = EngineScan.scan(w, this.primary.getPos());
        List<FiringPlanner.Cylinder> cyls = new ArrayList<>();
        for (EngineScan.Cyl c : s.cylinders) if (c.lobe >= 0) cyls.add(new FiringPlanner.Cylinder(c.throwIndex, c.bank, c.lobe, c.share));
        if (cyls.isEmpty()) return "No cylinder with a cam lobe to time";
        double[] throwsNow = new double[s.throwsPos.size()], lobesNow = new double[s.lobes.size()], splitsNow = new double[throwsNow.length];
        for (int i = 0; i < throwsNow.length; i++) {
            EngTiles.CrankTE ct = (EngTiles.CrankTE) w.getTileEntity(s.throwsPos.get(i));
            throwsNow[i] = ct.throwAngle;
            splitsNow[i] = ct.splitAngle;
        }
        for (int i = 0; i < lobesNow.length; i++) lobesNow[i] = ((EngTiles.CamTE) w.getTileEntity(s.lobes.get(i))).lobeAngle;
        // the way it turns, or will: a stopped engine is timed for the way its starter would turn it
        int dir = this.sim == null ? 1 : this.sim.direction();
        if (this.sim == null || this.sim.isStopped()) for (BlockPos sp : s.starters) {
            TileEntity st = w.getTileEntity(sp);
            if (st instanceof TileEntityKinetic && ((TileEntityKinetic) st).getTheoreticalSpeed() != 0) dir = ((TileEntityKinetic) st).getTheoreticalSpeed() < 0 ? -1 : 1;
        }
        FiringPlanner.Plan plan = FiringPlanner.solve(camsOnly ? FiringPlanner.Style.CAMS_ONLY : FiringPlanner.Style.SMOOTH, dir, throwsNow, splitsNow, lobesNow, cyls);
        for (int i = 0; i < throwsNow.length; i++) {
            EngTiles.CrankTE te = (EngTiles.CrankTE) w.getTileEntity(s.throwsPos.get(i));
            te.throwAngle = (int) Math.round(plan.throwAngles()[i]) % 360;
            if (!camsOnly && te.splitPin) te.splitAngle = Math.floorMod((int) Math.round(plan.splitAngles()[i] / FiringPlanner.SPLIT_STEP), (int) (360 / FiringPlanner.SPLIT_STEP)) * (int) FiringPlanner.SPLIT_STEP;
            te.sync();
        }
        for (int i = 0; i < lobesNow.length; i++) ((EngTiles.CamTE) w.getTileEntity(s.lobes.get(i))).set(plan.lobeAngles()[i]);
        this.ticks = 0;   // scan again at once
        StringBuilder order = new StringBuilder();
        for (int o : plan.order()) order.append(order.length() > 0 ? "-" : "").append(o + 1);
        return "Timed " + cyls.size() + " cylinders" + (plan.even() ? ", firing evenly" : String.format(", uneven by %.0f°", plan.deviation())) + ": order " + order;
    }
}
