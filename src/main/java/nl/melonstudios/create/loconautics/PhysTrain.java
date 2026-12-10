package nl.melonstudios.create.loconautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.block.train.BlockTrack;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * One physics train car (= one Valkyrien Skies ship): its bogeys, cab parts, couplings and controls, plus the rail
 * contact solver that runs on the VS physics thread. Based on Create: Loconautics by Lycoris (MIT) - TrainDerailment /
 * DerailReason (why a car leaves the rails), ConsistPower / ConsistBrake (one driver controls every car through the
 * couplers), TrainBrakes (handbrakes against the car's weight), ScrewLink / Knuckle coupling providers (slack). Their
 * cars move kinematically on Sable; ours are real rigid bodies held on the track by forces:
 * <ul>
 * <li>suspension: two wheels per bogey (one per rail) on preloaded spring-dampers along the rail normal; unilateral,
 * so a wheel can lift (crest at speed) and a leaning car unloads one side;</li>
 * <li>flange: a hard velocity constraint across the rail at every bogey (iterated, Baumgarte-stabilised), pushed at the
 * height of the centre of mass ("virtual cant", so curving never rolls the body over);</li>
 * <li>traction (motor bogeys, constant effort then constant power, capped by adhesion = wheel slip), brake shoes and
 * rolling resistance as friction impulses along the rail;</li>
 * <li>derailment: flange force / wheel load (Nadal L/V) over the limit for a moment, wheels lifted off, track missing
 * or ended, car overturned. A derailed bogey drops every rail force; the hull then lands on the ground in PhysX.</li>
 * </ul>
 * VS's own air drag (1% per 1/20 s) would stop a coasting train within seconds; it is undone while on the rails.
 */
final class PhysTrain implements LocoPhysInit.PhysView {
    enum Derail {
        TRACK_MISSING("ran off the track"), END_OF_TRACK("ran off the end of the line"), FLANGE_CLIMB("flange climbed the rail - too fast for the curve"),
        LIFTED_OFF("wheels lifted off the rails"), OVERTURNED("overturned");
        final String text;
        Derail(String text) { this.text = text; }
    }

    final UUID id;
    final World world;
    volatile PhysicsObject ship;

    // ------------------------------------------------------------------ bogeys
    static final class Bogey {
        final BlockPos pos;
        final boolean motor;
        final EnumFacing.Axis axis;
        volatile RailLine line;
        BlockPos anchor;
        EnumFacing heading;
        int age;
        // physics thread -> server
        volatile Derail derailed;
        volatile double load, ratio, along, lift, traction, radius = Double.MAX_VALUE;
        /** Bogey Drive on top (server -> physics): geared track speed in m/s (signed, along the car's ahead) and its effort cap */
        volatile double driveGear, driveEffort;
        /** Boiler Bogey (server -> physics): share of motor effort the boiler's steam gives (pressure x wheel pairs x pool) */
        volatile double steam = 1;
        @Nullable BlockPos drive;
        volatile boolean slip;
        double loadF, latF, overT, liftT;               // physics thread filters
        final RailLine.Hit hit = new RailLine.Hit();     // physics thread scratch
        final RailLine.Hit shit = new RailLine.Hit();    // server scratch
        float swivel;                                    // server: degrees, for the renderer

        Bogey(BlockPos pos, boolean motor, EnumFacing.Axis axis) { this.pos = pos.toImmutable(); this.motor = motor; this.axis = axis; }
    }

    final Map<BlockPos, Bogey> byPos = new HashMap<>();
    volatile Bogey[] bogeys = new Bogey[0];
    /** the bogey whose force callback runs the solver for the whole car (the others return at once) */
    volatile BlockPos hub;

    // ------------------------------------------------------------------ parts (scanned on the server)
    final List<BlockPos> couplers = new ArrayList<>(), handbrakes = new ArrayList<>(), levers = new ArrayList<>(), smokestacks = new ArrayList<>();
    @Nullable BlockPos controller;
    int blockCount = 1, scanIn;

    // ------------------------------------------------------------------ controls (server -> physics)
    /** -1..1, along `ahead` */
    volatile double throttle;
    /** brake cylinder 0..1 */
    volatile double brake;
    /** ship-space unit vector this car is pulled toward at positive throttle (its own controller, or the driver's car through the consist) */
    volatile double aheadX = 1, aheadZ;
    boolean aheadSet;
    // driver state of the controlling car (consist wide)
    double demand, pipe = 1;
    int notchShown;
    boolean driven;

    // ------------------------------------------------------------------ couplings
    static final class Link {
        final PhysTrain other;
        final BlockPos mine, theirs;
        final EnumFacing mineF, theirsF;
        final double rest, slack;
        volatile double tension;
        volatile boolean broken;
        int over;

        Link(PhysTrain other, BlockPos mine, EnumFacing mineF, BlockPos theirs, EnumFacing theirsF, double rest, double slack) {
            this.other = other; this.mine = mine; this.theirs = theirs; this.mineF = mineF; this.theirsF = theirsF; this.rest = rest; this.slack = slack;
        }
    }

    volatile Link[] links = new Link[0];
    @Nullable UUID apart;
    /** couplings read from the hub tile's save, waiting for the other car to load */
    net.minecraft.nbt.NBTTagList pendingLinks;

    // ------------------------------------------------------------------ misc
    volatile ShipTransform pendingPose;
    /** turntable: held at this pose every physics step while the deck turns (no rail forces) */
    volatile ShipTransform holdPose;
    /** safe speed (m/s) of the tightest curve / crest ahead, for the HUD + overspeed protection; MAX = none near */
    double advice = Double.MAX_VALUE;
    int freeze;
    double speed, odometer, tractionKn, worstFlange;
    boolean wantPhysics;
    int ticks;
    final Set<BlockPos> announced = new HashSet<>();

    PhysTrain(UUID id, World world) { this.id = id; this.world = world; }

    // ================================================================== PhysView (server side; the client reads the hub tile)
    @Override public double speed() { return this.speed; }
    @Override public int notch() { return this.notchShown; }
    @Override public double brake() { return this.brake; }
    @Override public double pipe() { return this.pipe; }
    @Override public double odometer() { return this.odometer; }
    @Override public double traction() { return this.tractionKn; }
    @Override public double flange() { return this.worstFlange; }
    @Override public int derailed() { int n = 0; for (Bogey b : this.bogeys) if (b.derailed != null) n++; return n; }

    // ================================================================== registration from the bogey tiles
    Bogey bogey(BlockPos pos, boolean motor, EnumFacing.Axis axis) {
        Bogey b = this.byPos.get(pos);
        if (b == null) {
            b = new Bogey(pos, motor, axis);
            this.byPos.put(b.pos, b);
            Bogey[] arr = this.byPos.values().toArray(new Bogey[0]);
            java.util.Arrays.sort(arr, (x, y) -> Long.compare(x.pos.toLong(), y.pos.toLong()));
            this.bogeys = arr;
            this.hub = arr[0].pos;
            this.scanIn = 0;
        }
        return b;
    }

    void forget(BlockPos pos) {
        if (this.byPos.remove(pos) == null) return;
        Bogey[] arr = this.byPos.values().toArray(new Bogey[0]);
        java.util.Arrays.sort(arr, (x, y) -> Long.compare(x.pos.toLong(), y.pos.toLong()));
        this.bogeys = arr;
        this.hub = arr.length == 0 ? null : arr[0].pos;
    }

    // ================================================================== server tick (run by the hub bogey's tile)
    void serverTick(PhysicsObject ship, PhysBogey.TE hubTile) {
        this.ship = ship;
        this.ticks++;
        ShipTransform t = ship.getShipTransformationManager().getCurrentTickTransform();
        if (t == null) return;
        if (this.scanIn-- <= 0) { this.scan(ship); this.scanIn = 40; }
        if (this.freeze > 0) this.freeze--;
        boolean ready = true;
        for (Bogey b : this.bogeys) {
            this.track(b, t);
            if (b.line == null) ready = false;
        }
        if (this.wantPhysics && ready && this.bogeys.length >= 2 && !ship.isPhysicsEnabled() && ship.getDeconstructState() == PhysicsObject.DeconstructState.NOT_DECONSTRUCTING) {
            ship.setPhysicsEnabled(true);
            this.wantPhysics = false;
        }
        this.motionStats(t);
        this.derailEvents(t);
        this.consist(t);
        this.drives();
        if (this.ticks % 5 == 0) this.advise(t);
        if (this.pendingLinks != null && this.ticks % 10 == 0) this.restoreLinks();
        if (this.ticks % 2 == 0) this.couple(t);
        this.linkEvents(t);
        this.sounds(t);
        hubTile.publish(this);
    }

    /** keep each bogey's rail line around it: re-anchor on the nearest plain track cell, re-walk now and then (switches) */
    private void track(Bogey b, ShipTransform t) {
        Vector3d p = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
        t.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
        if (b.anchor == null) {
            BlockPos c = new BlockPos(MathHelper.floor(p.x), MathHelper.floor(p.y + 0.05) - 1, MathHelper.floor(p.z));
            IBlockState s = this.world.getBlockState(c);
            if (!(s.getBlock() instanceof BlockTrack)) return;   // waits (derails by "track missing" in the solver if it never comes)
            b.anchor = c;
            b.heading = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, s.getValue(BlockTrack.AXIS));
            b.line = RailLine.build(this.world, b.anchor, b.heading);
            b.age = 0;
            return;
        }
        RailLine l = b.line;
        boolean rewalk = l == null || ++b.age >= 10;
        if (l != null && this.freeze == 0) {
            RailLine.Hit h = l.project(p.x, p.y, p.z, b.shit);
            BlockPos a = l.anchorNear(h);
            if (a != null && !a.equals(b.anchor)) {
                EnumFacing hd = l.headingAt(a);
                if (hd != null) { b.anchor = a; b.heading = hd; rewalk = true; }
            }
            if (l.slackToOpenEnd(h) < 3) rewalk = true;
            // renderer: the bogey swivels to the rail tangent (seen in ship space)
            Vector3d tan = new Vector3d(h.tx, 0, h.tz);
            t.transformDirection(tan, TransformType.GLOBAL_TO_SUBSPACE);
            double ax = b.axis == EnumFacing.Axis.X ? 1 : 0, az = b.axis == EnumFacing.Axis.Z ? 1 : 0;
            if (tan.x * ax + tan.z * az < 0) tan.negate();
            double cross = az * tan.x - ax * tan.z, dot = ax * tan.x + az * tan.z;
            b.swivel = b.derailed != null ? 0 : (float) Math.toDegrees(Math.atan2(cross, dot));
        }
        if (rewalk && b.anchor != null) {
            RailLine n = RailLine.build(this.world, b.anchor, b.heading);
            if (n != null) b.line = n;
            b.age = 0;
        }
    }

    /** cab parts of this car: couplers, handbrakes, brake levers, smokestacks, the controller */
    private void scan(PhysicsObject ship) {
        this.couplers.clear(); this.handbrakes.clear(); this.levers.clear(); this.smokestacks.clear();
        this.controller = null;
        Set<BlockPos> drives = new HashSet<>();
        int n = 0;
        for (BlockPos p : LocoPhys.blocks(ship)) {
            n++;
            IBlockState s = this.world.getBlockState(p);
            if (s.getBlock() instanceof LocoBlocks.Coupler) this.couplers.add(p.toImmutable());
            else if (s.getBlock() instanceof LocoBlocks.Handbrake) this.handbrakes.add(p.toImmutable());
            else if (s.getBlock() instanceof LocoBlocks.BrakeLever) this.levers.add(p.toImmutable());
            else if (s.getBlock() == LocoInit.SMOKESTACK) this.smokestacks.add(p.toImmutable());
            else if (s.getBlock() instanceof LocoBlocks.AnalogController && this.controller == null) this.controller = p.toImmutable();
            else if (s.getBlock() == LocoPhys.BOGEY_DRIVE) drives.add(p.toImmutable());
        }
        for (Bogey b : this.bogeys) b.drive = drives.contains(b.pos.up()) ? b.pos.up() : null;
        this.blockCount = Math.max(1, n);
        if (this.controller != null) {
            EnumFacing f = this.world.getBlockState(this.controller).getValue(LocoBlocks.FACING);
            this.aheadX = f.getFrontOffsetX(); this.aheadZ = f.getFrontOffsetZ();
            this.aheadSet = true;
        }
    }

    @Nullable
    PhysParts.ControllerTE controllerTile() {
        if (this.controller == null) return null;
        TileEntity te = this.world.getTileEntity(this.controller);
        return te instanceof PhysParts.ControllerTE ? (PhysParts.ControllerTE) te : null;
    }

    private void motionStats(ShipTransform t) {
        Bogey[] bs = this.bogeys;
        if (bs.length == 0) return;
        double v = 0, worst = 0, tr = 0;
        int on = 0;
        for (Bogey b : bs) {
            if (b.derailed != null) continue;
            v += b.along; on++;
            worst = Math.max(worst, b.ratio / Math.max(0.1, LocoPhys.Cfg.flangeLimit));
            tr += b.traction;
        }
        PhysicsObject s = this.ship;
        if (on > 0) v /= on;
        else if (s != null && s.getPhysicsCalculations() != null && s.getPhysicsCalculations().getLinearVelocity() != null)
            v = s.getPhysicsCalculations().getLinearVelocity().length();
        // signed along this car's "ahead"
        Vector3d ahead = new Vector3d(this.aheadX, 0, this.aheadZ);
        t.transformDirection(ahead, TransformType.SUBSPACE_TO_GLOBAL);
        this.speed = v;
        this.odometer += Math.abs(v) / 20.0;
        this.worstFlange = worst;
        this.tractionKn = tr / 1000.0;
    }

    // ------------------------------------------------------------------ derailment events (decided on the physics thread)
    private void derailEvents(ShipTransform t) {
        for (Bogey b : this.bogeys) {
            if (b.derailed == null) { this.announced.remove(b.pos); continue; }
            if (!this.announced.add(b.pos)) continue;
            Vector3d p = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
            t.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
            this.world.playSound(null, p.x, p.y, p.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 1.0F, 0.6F);
            this.world.playSound(null, p.x, p.y, p.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 0.5F, 1.5F);
            String msg = String.format(Locale.ROOT, "%s⚠ Derailed:%s %s (%.0f km/h, L/V %.1f)", TextFormatting.RED, TextFormatting.GOLD,
                    b.derailed.text, Math.abs(b.along) * 3.6, b.ratio);
            for (EntityPlayer pl : this.world.playerEntities) if (pl.getDistanceSq(p.x, p.y, p.z) < 96 * 96) pl.sendMessage(new TextComponentString(msg));
        }
    }

    // ------------------------------------------------------------------ consist: one driver, every car (Loconautics ConsistPower / ConsistBrake)
    private void consist(ShipTransform t) {
        List<PhysTrain> cars = this.consistCars();
        // the controlling car: someone in the seat first, else any car with a controller
        PhysTrain lead = null;
        PhysParts.ControllerTE lt = null;
        for (PhysTrain c : cars) {
            PhysParts.ControllerTE ct = c.controllerTile();
            if (ct == null) continue;
            if (lead == null || ct.pilot != null && (lt == null || lt.pilot == null)) { lead = c; lt = ct; }
        }
        int notch = lt == null ? 0 : lt.notch;
        // brake demand: driver's key (applies while held, releases when let go), emergency, any brake lever in the consist
        double floor = 0;
        for (PhysTrain c : cars) for (BlockPos p : c.levers) {
            IBlockState s = this.world.getBlockState(p);
            if (s.getBlock() instanceof LocoBlocks.BrakeLever) floor = Math.max(floor, s.getValue(LocoBlocks.BrakeLever.POSITION) / 3.0);
        }
        if (lt != null) floor = Math.max(floor, lt.autoBrake / 3.0);
        // overspeed protection (ATP): the train brakes itself down to the advised speed of the curve / crest ahead
        if (lead == this && LocoPhys.Cfg.overspeedProtection) {
            double adv = Double.MAX_VALUE;
            for (PhysTrain c : cars) adv = Math.min(adv, c.advice);
            double over = Math.abs(this.speed) - adv;
            if (over > 0) floor = Math.max(floor, Math.min(1, 0.3 + over / 3));
        }
        if (lead == this && lt != null) {
            if (lt.emergency) this.demand = 1;
            else if (lt.brakeKey) this.demand = Math.min(1, this.demand + 0.04);
            else this.demand = Math.max(0, this.demand - 0.025);
        } else if (lead != null) {
            this.demand = lead.demand;
        } else this.demand = 0;
        double want = Math.max(this.demand, floor);
        this.pipe = 1 - want;
        // own handbrakes: strength against this car's weight (Loconautics TrainBrakes.handbrakeStrength)
        int on = 0;
        for (BlockPos p : this.handbrakes) {
            IBlockState s = this.world.getBlockState(p);
            if (s.getBlock() instanceof LocoBlocks.Handbrake && s.getValue(LocoBlocks.Handbrake.POWERED)) on++;
        }
        double hand = on == 0 ? 0 : Math.min(1, on * 24.0 / this.blockCount);
        double cyl = this.brake, target = Math.max(want, hand);
        this.brake = cyl < target ? Math.min(target, cyl + 0.08) : Math.max(target, cyl - 0.03);
        this.notchShown = notch;
        this.throttle = notch / (double) LocoState.MAX_NOTCH;
        this.driven = lead != null;
        // MU: a car without its own controller pulls toward the driver's car's "ahead", snapped onto its own axis
        if (lead != null && lead != this && lead.ship != null) {
            ShipTransform lt2 = lead.ship.getShipTransformationManager().getCurrentTickTransform();
            if (lt2 != null && this.bogeys.length > 0) {
                Vector3d a = new Vector3d(lead.aheadX, 0, lead.aheadZ);
                lt2.transformDirection(a, TransformType.SUBSPACE_TO_GLOBAL);
                t.transformDirection(a, TransformType.GLOBAL_TO_SUBSPACE);
                EnumFacing.Axis ax = this.bogeys[0].axis;
                double comp = ax == EnumFacing.Axis.X ? a.x : a.z;
                double len = Math.sqrt(a.x * a.x + a.z * a.z);
                if (Math.abs(comp) > 0.5 * len || !this.aheadSet) {   // aligned enough to tell (not mid-curve at 90 degrees)
                    double sg = comp >= 0 ? 1 : -1;
                    this.aheadX = ax == EnumFacing.Axis.X ? sg : 0;
                    this.aheadZ = ax == EnumFacing.Axis.Z ? sg : 0;
                    this.aheadSet = true;
                }
            }
        }
    }

    /** Bogey Drives: shaft speed -> geared track speed for the solver (the driver's notch = regulator + reverser) */
    private void drives() {
        for (Bogey b : this.bogeys) {
            double gear = 0, eff = 0;
            double steam = BoilerBogey.steam(this.world, b.pos, b.traction, this.throttle);
            b.steam = steam < 0 ? 1 : 0;
            if (steam >= 0) {
                // Boiler Bogey (Loconautics BoilerBogeyBlockEntity#rawRpm): notch x 256 rpm x boiler pressure, held like a
                // geared drive; pull = motor effort x pressure x wheel pairs (cut back when the boiler pool is overdrawn)
                double ax = b.axis == EnumFacing.Axis.X ? Math.signum(this.aheadX) : Math.signum(this.aheadZ);
                if (ax == 0) ax = 1;
                double p = BoilerBogey.pressure(this.world, b.pos);
                gear = 256.0 * p / 60.0 * LocoPhys.Cfg.driveMetresPerRev * ax * this.throttle;
                eff = gear == 0 ? 0 : LocoPhys.Cfg.motorTractiveEffort * steam;
            }
            BlockPos shaft = b.drive != null ? b.drive : BoilerBogey.axleShaft(this.world, b.pos);
            if (shaft != null && steam < 0) {
                TileEntity te = this.world.getTileEntity(shaft);
                if (te instanceof nl.melonstudios.create.tileentity.TileEntityKinetic) {
                    double rpm = ((nl.melonstudios.create.tileentity.TileEntityKinetic) te).getSpeed();
                    double ax = b.axis == EnumFacing.Axis.X ? Math.signum(this.aheadX) : Math.signum(this.aheadZ);
                    if (ax == 0) ax = 1;
                    gear = rpm / 60.0 * LocoPhys.Cfg.driveMetresPerRev * ax * (this.driven ? this.throttle : 1);
                    eff = rpm == 0 ? 0 : LocoPhys.Cfg.driveTractiveEffort;
                }
            }
            b.driveGear = gear;
            b.driveEffort = eff;
        }
    }

    /** safe speed of the tightest curve / crest each bogey runs into: sqrt(g R (limit + cant)), crest sqrt(g R cos (1 + hold)) */
    private void advise(ShipTransform t) {
        double adv = Double.MAX_VALUE, g = LocoPhys.gravity();
        Vector3d ahead = new Vector3d(this.aheadX, 0, this.aheadZ);
        t.transformDirection(ahead, TransformType.SUBSPACE_TO_GLOBAL);
        for (Bogey b : this.bogeys) {
            RailLine l = b.line;
            if (l == null || b.derailed != null) continue;
            Vector3d p = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
            t.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
            RailLine.Hit h = l.project(p.x, p.y, p.z, b.shit);
            double side = h.tx * ahead.x + h.ty * ahead.y + h.tz * ahead.z >= 0 ? 1 : -1;
            int dir = b.along * side >= 0 ? 1 : -1;
            double reach = 6 + this.speed * this.speed / 6;
            double[] r = l.tightestAhead(h, dir, reach);
            double cant = LocoPhys.Cfg.cant * Math.max(0, Math.min(1, (100 - r[0]) / 50));
            if (r[0] < 1e6) adv = Math.min(adv, Math.sqrt(g * r[0] * (LocoPhys.Cfg.flangeLimit + cant)) * LocoPhys.Cfg.adviceMargin);
            if (r[1] < 1e6) adv = Math.min(adv, Math.sqrt(g * r[1] * r[2] * (1 + Math.max(0, LocoPhys.Cfg.crestHoldDown))) * LocoPhys.Cfg.adviceMargin);
        }
        this.advice = adv;
    }

    /** this car and everything coupled to it, directly or down the chain */
    List<PhysTrain> consistCars() {
        List<PhysTrain> out = new ArrayList<>();
        ArrayDeque<PhysTrain> todo = new ArrayDeque<>();
        Set<PhysTrain> seen = new HashSet<>();
        todo.add(this);
        seen.add(this);
        while (!todo.isEmpty() && out.size() < 64) {
            PhysTrain c = todo.poll();
            out.add(c);
            for (Link l : c.links) if (seen.add(l.other)) todo.add(l.other);
        }
        return out;
    }

    // ------------------------------------------------------------------ coupling
    Vector3d tip(ShipTransform t, BlockPos p, EnumFacing f) {
        Vector3d v = new Vector3d(p.getX() + 0.5 + f.getFrontOffsetX() * 0.5, p.getY() + 0.5, p.getZ() + 0.5 + f.getFrontOffsetZ() * 0.5);
        t.transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    boolean linked(BlockPos coupler) {
        for (Link l : this.links) if (l.mine.equals(coupler)) return true;
        return false;
    }

    /** two free coupler tips of different cars meet, pointing at each other: snap together */
    private void couple(ShipTransform t) {
        if (this.couplers.isEmpty()) return;
        for (PhysTrain o : LocoPhys.TRAINS.values()) {
            if (o == this || o.world != this.world || o.ship == null || o.couplers.isEmpty()) continue;
            ShipTransform ot = o.ship.getShipTransformationManager().getCurrentTickTransform();
            if (ot == null) continue;
            if (o.id.equals(this.apart) || this.id.equals(o.apart)) {   // just let go: wait until pulled apart
                double near = Double.MAX_VALUE;
                for (BlockPos a : this.couplers) for (BlockPos b : o.couplers)
                    near = Math.min(near, this.tip(t, a, LocoPhys.facingOf(this.world, a)).distance(o.tip(ot, b, LocoPhys.facingOf(this.world, b))));
                if (near > 1.5) { this.apart = null; if (this.id.equals(o.apart)) o.apart = null; }
                continue;
            }
            for (BlockPos a : this.couplers) {
                if (this.linked(a)) continue;
                EnumFacing fa = LocoPhys.facingOf(this.world, a);
                Vector3d ta = this.tip(t, a, fa);
                Vector3d da = new Vector3d(fa.getFrontOffsetX(), 0, fa.getFrontOffsetZ());
                t.transformDirection(da, TransformType.SUBSPACE_TO_GLOBAL);
                for (BlockPos b : o.couplers) {
                    if (o.linked(b)) continue;
                    EnumFacing fb = LocoPhys.facingOf(this.world, b);
                    Vector3d tb = o.tip(ot, b, fb);
                    double d = ta.distance(tb);
                    if (d > 0.75) continue;
                    Vector3d db = new Vector3d(fb.getFrontOffsetX(), 0, fb.getFrontOffsetZ());
                    ot.transformDirection(db, TransformType.SUBSPACE_TO_GLOBAL);
                    if (da.dot(db) > -0.6) continue;               // not facing each other
                    boolean screw = this.world.getBlockState(a).getBlock() == LocoInit.SCREW_LINK || this.world.getBlockState(b).getBlock() == LocoInit.SCREW_LINK;
                    double slack = screw ? LocoPhys.Cfg.screwLinkSlack : LocoPhys.Cfg.knuckleSlack;
                    // Create-style: the pull runs between the two nearest bogeys, along the rails, so a coupled train
                    // takes a tight curve without its couplers dragging the wheels sideways
                    Vector3d pa = contact(t, nearestBogey(this, a)), pb = contact(ot, nearestBogey(o, b));
                    if (pa == null || pb == null) continue;
                    double rest = pa.distance(pb);
                    this.addLink(new Link(o, a, fa, b, fb, rest, slack));
                    o.addLink(new Link(this, b, fb, a, fa, rest, slack));
                    this.world.playSound(null, ta.x, ta.y, ta.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.6F, 1.6F);
                    for (EntityPlayer pl : this.world.playerEntities)
                        if (pl.getDistanceSq(ta.x, ta.y, ta.z) < 24 * 24) LocoPhys.say(pl, TextFormatting.GOLD + "Coupled");
                    return;
                }
            }
        }
    }

    net.minecraft.nbt.NBTTagList saveLinks() {
        net.minecraft.nbt.NBTTagList list = new net.minecraft.nbt.NBTTagList();
        for (Link l : this.links) {
            net.minecraft.nbt.NBTTagCompound c = new net.minecraft.nbt.NBTTagCompound();
            c.setUniqueId("Other", l.other.id);
            c.setLong("Mine", l.mine.toLong()); c.setLong("Theirs", l.theirs.toLong());
            c.setByte("MineF", (byte) l.mineF.getIndex()); c.setByte("TheirsF", (byte) l.theirsF.getIndex());
            c.setDouble("Rest", l.rest); c.setDouble("Slack", l.slack);
            list.appendTag(c);
        }
        if (this.pendingLinks != null) for (int i = 0; i < this.pendingLinks.tagCount(); i++) list.appendTag(this.pendingLinks.getCompoundTagAt(i).copy());
        return list;
    }

    /** a reloaded car hooks its saved couplings back on once the car at the other end is loaded too (each side its own half) */
    private void restoreLinks() {
        net.minecraft.nbt.NBTTagList left = new net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < this.pendingLinks.tagCount(); i++) {
            net.minecraft.nbt.NBTTagCompound c = this.pendingLinks.getCompoundTagAt(i);
            PhysTrain o = LocoPhys.TRAINS.get(c.getUniqueId("Other"));
            if (o == null || o.ship == null || o.world != this.world) { if (this.ticks < 2400) left.appendTag(c); continue; }
            BlockPos mine = BlockPos.fromLong(c.getLong("Mine"));
            if (this.linked(mine)) continue;
            this.addLink(new Link(o, mine, EnumFacing.getFront(c.getByte("MineF")), BlockPos.fromLong(c.getLong("Theirs")),
                    EnumFacing.getFront(c.getByte("TheirsF")), c.getDouble("Rest"), c.getDouble("Slack")));
        }
        this.pendingLinks = left.tagCount() == 0 ? null : left;
    }

    /** the bogey of a car nearest to one of its couplers (ship space) */
    @Nullable
    static BlockPos nearestBogey(PhysTrain car, BlockPos coupler) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (Bogey b : car.bogeys) { double d = b.pos.distanceSq(coupler); if (d < bd) { bd = d; best = b.pos; } }
        return best;
    }

    @Nullable
    static Vector3d contact(ShipTransform t, @Nullable BlockPos bogey) {
        if (bogey == null || t == null) return null;
        Vector3d v = new Vector3d(bogey.getX() + 0.5, bogey.getY(), bogey.getZ() + 0.5);
        t.transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    synchronized void addLink(Link l) {
        Link[] a = java.util.Arrays.copyOf(this.links, this.links.length + 1);
        a[a.length - 1] = l;
        this.links = a;
    }

    synchronized void removeLinksTo(PhysTrain o) {
        List<Link> keep = new ArrayList<>();
        for (Link l : this.links) if (l.other != o) keep.add(l);
        this.links = keep.toArray(new Link[0]);
    }

    void dropAllLinks() {
        for (Link l : this.links) l.other.removeLinksTo(this);
        this.links = new Link[0];
    }

    /** right-clicked a coupler on this car: let go of whatever it holds */
    boolean uncoupleAt(BlockPos coupler, @Nullable EntityPlayer by) {
        for (Link l : this.links) {
            if (!l.mine.equals(coupler)) continue;
            this.removeLinksTo(l.other);
            l.other.removeLinksTo(this);
            this.apart = l.other.id;
            l.other.apart = this.id;
            PhysicsObject s = this.ship;
            if (s != null) {
                ShipTransform t = s.getShipTransformationManager().getCurrentTickTransform();
                Vector3d p = this.tip(t, coupler, l.mineF);
                this.world.playSound(null, p.x, p.y, p.z, SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 0.8F, 0.7F);
            }
            if (by != null) LocoPhys.say(by, TextFormatting.GOLD + "Uncoupled");
            return true;
        }
        return false;
    }

    private void linkEvents(ShipTransform t) {
        for (Link l : this.links) {
            if (!l.broken && (l.other.ship == null || !LocoPhys.TRAINS.containsKey(l.other.id))) { this.removeLinksTo(l.other); continue; }
            if (!l.broken) continue;
            this.removeLinksTo(l.other);
            l.other.removeLinksTo(this);
            Vector3d p = this.tip(t, l.mine, l.mineF);
            this.world.playSound(null, p.x, p.y, p.z, SoundEvents.ITEM_SHIELD_BREAK, SoundCategory.BLOCKS, 1.0F, 0.6F);
            this.world.playSound(null, p.x, p.y, p.z, SoundEvents.BLOCK_ANVIL_BREAK, SoundCategory.BLOCKS, 0.8F, 0.8F);
            for (EntityPlayer pl : this.world.playerEntities)
                if (pl.getDistanceSq(p.x, p.y, p.z) < 96 * 96) pl.sendMessage(new TextComponentString(TextFormatting.RED + "⚠ A coupler snapped"));
        }
    }

    // ------------------------------------------------------------------ sounds: flange squeal in curves, brake squeal
    private void sounds(ShipTransform t) {
        if (this.ticks % 8 != 0 || this.bogeys.length == 0 || Math.abs(this.speed) < 2.5) return;
        Bogey b = this.bogeys[0];
        Vector3d p = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
        t.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
        SoundEvent e = null;
        float vol = 0, pitch = 1;
        if (this.worstFlange > 0.35) { e = SoundEvents.BLOCK_ANVIL_USE; vol = (float) Math.min(0.5, this.worstFlange * 0.4); pitch = 1.9F; }
        else if (this.brake > 0.5) { e = SoundEvents.BLOCK_ANVIL_USE; vol = 0.2F; pitch = 2.0F; }
        if (e != null) this.world.playSound(null, p.x, p.y, p.z, e, SoundCategory.BLOCKS, vol, pitch);
    }

    // ================================================================== relocation (creative train relocator)
    /** set the whole pose next physics step; everything rail-side starts over around the new place */
    void teleport(ShipTransform pose, Map<BlockPos, BlockPos> anchors, EnumFacing.Axis trackAxis) {
        this.pendingPose = pose;                      // first: the physics thread must see it before the new lines
        this.freeze = 10;
        for (Bogey b : this.bogeys) {
            BlockPos a = anchors.get(b.pos);
            b.anchor = a;
            b.heading = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, trackAxis);
            b.line = a == null ? null : RailLine.build(this.world, a, b.heading);
            b.loadF = b.latF = b.overT = b.liftT = 0;
            b.derailed = null;
        }
        this.announced.clear();
    }

    // ================================================================== the solver (VS physics thread)
    private static final Vector3d Y = new Vector3d(0, 1, 0);

    /** called once per physics step from the hub bogey's force callback; changes the ship's velocities directly */
    void solve(PhysicsCalculations c, PhysicsObject ship) {
        double dt = c.getPhysicsTimeDeltaPerPhysTick();
        if (dt <= 0 || dt > 0.25) return;
        ShipTransform pose = this.pendingPose;
        if (pose != null) { this.pendingPose = null; this.prevV = null; LocoPhys.forcePose(c, ship, pose); return; }
        ShipTransform held = this.holdPose;
        if (held != null) { this.prevV = null; LocoPhys.forcePose(c, ship, held); return; }   // on a turning turntable
        Bogey[] bs = this.bogeys;
        ShipTransform T = ship.getShipTransformationManager().getCurrentPhysicsTransform();
        Vector3d v = c.getLinearVelocity(), w = c.getAngularVelocity(), com = c.getPhysCenterOfMass();
        Matrix3d I = c.getPhysMOITensor();
        if (bs.length == 0 || T == null || v == null || w == null || com == null || I == null) return;
        int n = bs.length;
        boolean[] act = new boolean[n];
        int on = 0;
        for (int i = 0; i < n; i++) if (bs[i].derailed == null && bs[i].line != null) { act[i] = true; on++; }
        if (on == 0) { this.prevV = null; return; }
        double drag = Math.pow(0.99, dt * 20);         // VS air drag, undone while on the rails
        v.div(drag);
        w.div(drag);
        double invM = c.getInvMass();
        Matrix3d invI = new Matrix3d(I).invert();
        double g = LocoPhys.gravity(), mB = 1 / invM / n;
        double om = 2 * Math.PI * LocoPhys.Cfg.suspensionHz;
        double kH = 0.5 * mB * om * om, cH = 2 * LocoPhys.Cfg.suspensionDamping * 0.5 * mB * om, G = LocoPhys.Cfg.halfGauge;

        Vector3d[] P = new Vector3d[n], Q = new Vector3d[n], tt = new Vector3d[n], ll = new Vector3d[n], nn = new Vector3d[n], rr = new Vector3d[n], lb = new Vector3d[n];
        double[] radius = new double[n];
        Vector3d comW = new Vector3d(com);
        T.transformPosition(comW, TransformType.SUBSPACE_TO_GLOBAL);
        // ---- geometry
        for (int i = 0; i < n; i++) {
            if (!act[i]) continue;
            Bogey b = bs[i];
            Vector3d contact = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
            P[i] = new Vector3d(contact);
            T.transformPosition(P[i], TransformType.SUBSPACE_TO_GLOBAL);
            RailLine line = b.line;
            RailLine.Hit h = line.project(P[i].x, P[i].y, P[i].z, b.hit);
            if (h.beyond > 0.45) { this.derail(b, Derail.END_OF_TRACK); act[i] = false; continue; }
            if (h.dist > 1.1) { this.derail(b, Derail.TRACK_MISSING); act[i] = false; continue; }
            Q[i] = new Vector3d(h.qx, h.qy, h.qz);
            tt[i] = new Vector3d(h.tx, h.ty, h.tz);
            ll[i] = tt[i].cross(Y, new Vector3d());
            if (ll[i].lengthSquared() < 1e-8) { act[i] = false; continue; }
            ll[i].normalize();
            nn[i] = ll[i].cross(tt[i], new Vector3d()).normalize();
            rr[i] = new Vector3d(P[i]).sub(comW);
            lb[i] = new Vector3d(b.axis == EnumFacing.Axis.X ? 0 : 1, 0, b.axis == EnumFacing.Axis.X ? 1 : 0);
            T.transformDirection(lb[i], TransformType.SUBSPACE_TO_GLOBAL);
            if (lb[i].dot(ll[i]) < 0) lb[i].negate();
            radius[i] = line.radiusAt(h);
        }
        on = 0;
        for (int i = 0; i < n; i++) if (act[i]) on++;
        if (on == 0) { this.prevV = null; return; }
        Vector3d tmp = new Vector3d(), tmp2 = new Vector3d(), J = new Vector3d();
        // ---- kick guard: a car on the rails can only be knocked along the track (buffers, couplers). A sudden sideways /
        // vertical change since our last step (a player teleported or boarding into the blocks, PhysX pushing one out of
        // a wall) is cut back to `kickLimit` instead of slamming the flange - that alone could derail a car.
        double kick = LocoPhys.Cfg.kickLimit;
        if (kick > 0 && this.prevV != null) {
            Vector3d tb = new Vector3d(), t0 = firstTangent(tt, act);
            for (int i = 0; i < n; i++) if (act[i]) tb.add(tt[i].dot(t0) >= 0 ? tt[i] : new Vector3d(tt[i]).negate());
            if (tb.lengthSquared() > 1e-8) {
                tb.normalize();
                Vector3d dv = new Vector3d(v).sub(this.prevV);
                dv.y += g * dt;                                        // gravity of the last step is no knock
                Vector3d perp = new Vector3d(dv).sub(new Vector3d(tb).mul(dv.dot(tb)));
                double pl = perp.length();
                if (pl > kick) { v.sub(perp.mul(1 - kick / pl)); this.kicks++; }
                Vector3d dw = new Vector3d(w).sub(this.prevW);
                double wl = dw.length(), wk = kick * 0.8;
                if (wl > wk) { w.sub(dw.mul(1 - wk / wl)); this.kicks++; }
            }
        }
        // ---- suspension: one preloaded spring-damper per rail. Unilateral above the crest hold-down: Create's 45
        // degree slopes have crests no real line has, so the rails may pull a wheel down by `crestHoldDown` x its load
        double hold = Math.max(0, LocoPhys.Cfg.crestHoldDown);
        for (int i = 0; i < n; i++) {
            if (!act[i]) continue;
            Bogey b = bs[i];
            double load = 0, lift = 0;
            for (int s = -1; s <= 1; s += 2) {
                Vector3d rw = new Vector3d(lb[i]).mul(s * G).add(rr[i]);
                Vector3d pw = new Vector3d(lb[i]).mul(s * G).add(P[i]);
                Vector3d qw = new Vector3d(ll[i]).mul(s * G).add(Q[i]);
                double e = pw.sub(qw).dot(nn[i]);
                double vn = velAt(v, w, rw, tmp).dot(nn[i]);
                double F = 0.5 * mB * g - kH * e - cH * vn;
                if (e > 0.35) F = 0;
                F = Math.max(-hold * 0.5 * mB * g, F);   // e > 0.35 = past the flange: free (F = 0 above)
                double imp = F * dt;
                if (e < -0.25 && vn < 0) imp += -vn / effMass(invM, invI, rw, nn[i], tmp2);   // bump stop
                impulse(v, w, invM, invI, rw, J.set(nn[i]).mul(imp), tmp2);
                load += Math.max(0, F);
                lift += e;
            }
            b.loadF += (load - b.loadF) * Math.min(1, dt / 0.12);
            b.load = b.loadF;
            b.lift = lift / 2;
            if (LocoPhys.Cfg.debug && b.lift > 0.12 && ++this.dbg % 3 == 0) {
                RailLine.Hit hh = b.hit;
                org.apache.logging.log4j.LogManager.getLogger("create").info(String.format(Locale.ROOT,
                        "[loco2] LIFT car %s bogey %s lift %.2f load %.0f P %.2f %.2f %.2f Q %.2f %.2f %.2f t %.2f %.2f %.2f n %.2f %.2f %.2f dist %.2f line %s",
                        this.id.toString().substring(0, 6), b.pos, b.lift, b.loadF, P[i].x, P[i].y, P[i].z, Q[i].x, Q[i].y, Q[i].z,
                        tt[i].x, tt[i].y, tt[i].z, nn[i].x, nn[i].y, nn[i].z, hh.dist, b.line.debugAround(hh)));
            }
        }
        // ---- roll: the wheel pairs hold the body square to the rails (anti-roll, stiff instead of bouncing on the
        // springs), up to the most the wheels can give (weight x half gauge); past that the car leans out and overturns
        double lean;
        {
            int hi = -1;
            for (int i = 0; i < n && hi < 0; i++) if (act[i]) hi = i;
            Vector3d ax = new Vector3d(tt[hi]);
            Vector3d up = new Vector3d(0, 1, 0);
            T.transformDirection(up, TransformType.SUBSPACE_TO_GLOBAL);
            double phi = Math.asin(Math.max(-1, Math.min(1, up.dot(ll[hi]))));   // lean toward +l
            lean = Math.abs(phi);
            double rate = w.dot(ax);
            double kRoll = 1 / Math.max(1e-12, ax.dot(invI.transform(new Vector3d(ax))));
            // leaning toward +l is a rotation about +t (Y x l = t): bring the roll rate to a correction of the lean
            double want = -(rate + 0.3 * phi / dt);
            double cap = on * mB * g * G * dt;
            double L = Math.max(-cap, Math.min(cap, want * kRoll));
            w.add(invI.transform(new Vector3d(ax).mul(L)));
        }
        // the rail contact moved up to the height of the centre of mass: every push along or across the rail goes in
        // there (the bogey pivots carry it into the body), so braking on a slope or pulling hard never pitches the car
        // up off one bogey (our cars are short and tall: real weight transfer would lift a wheel set)
        Vector3d[] rl = new Vector3d[n];
        for (int i = 0; i < n; i++) if (act[i]) rl[i] = new Vector3d(nn[i]).mul(-rr[i].dot(nn[i])).add(rr[i]);
        // ---- traction (motor bogeys, bogey drives), brakes, rolling resistance (measured at the rail, pushed at rl)
        double thr = this.throttle, brk = this.brake;
        Vector3d ahead = new Vector3d(this.aheadX, 0, this.aheadZ);
        T.transformDirection(ahead, TransformType.SUBSPACE_TO_GLOBAL);
        for (int i = 0; i < n; i++) {
            if (!act[i]) continue;
            Bogey b = bs[i];
            double vt = velAt(v, w, rr[i], tmp).dot(tt[i]);
            double K = effMass(invM, invI, rl[i], tt[i], tmp2);
            double ld = Math.max(0, b.loadF);
            double drive = 0;
            boolean slip = false;
            double sideA = tt[i].dot(ahead) >= 0 ? 1 : -1;
            if (b.motor && thr != 0) {
                double f = Math.abs(thr) * b.steam * Math.min(LocoPhys.Cfg.motorTractiveEffort, LocoPhys.Cfg.motorPower / Math.max(1.0, Math.abs(vt)));
                double cap = LocoPhys.Cfg.adhesion * ld;
                if (f > cap) { f = cap * 0.85; slip = true; }
                drive = f * sideA * Math.signum(thr);
                impulse(v, w, invM, invI, rl[i], J.set(tt[i]).mul(drive * dt), tmp2);
            }
            double gear = b.driveGear;   // Bogey Drive: geared to its shaft - holds the shaft's speed, pulling or braking
            if (gear != 0) {
                double target = gear * sideA;                                   // m/s along tt
                double max = b.driveEffort, cap = LocoPhys.Cfg.adhesion * ld;
                double vt1 = velAt(v, w, rr[i], tmp).dot(tt[i]);
                double f = Math.max(-max, Math.min(max, (target - vt1) / K / dt * 0.5));
                if (Math.abs(f) > cap) { f = Math.signum(f) * cap * 0.85; slip = true; }
                impulse(v, w, invM, invI, rl[i], J.set(tt[i]).mul(f * dt), tmp2);
                drive += f;
            }
            // the physics engine adds this step's gravity after our impulses: brakes have to hold against it too, or a
            // braked car standing on a slope creeps downhill by g*sin*dt every step (12-03 fix)
            double vt2 = velAt(v, w, rr[i], tmp).dot(tt[i]) - g * dt * tt[i].y;
            double fr = (brk * LocoPhys.Cfg.brakeFriction + LocoPhys.Cfg.rollingResistance) * ld;
            double lam = Math.max(-fr * dt, Math.min(fr * dt, -vt2 / K));
            impulse(v, w, invM, invI, rl[i], J.set(tt[i]).mul(lam), tmp2);
            b.along = vt * sideA;
            b.traction = Math.abs(drive);
            b.slip = slip;
        }
        // ---- flange: hard lateral constraint, iterated, pushed at the centre of mass height (virtual cant)
        double[] acc = new double[n], bias = new double[n];
        for (int it = 0; it < 6; it++) {
            for (int i = 0; i < n; i++) {
                if (!act[i]) continue;
                // keep the wheel contact itself on the rail (velocity measured at the rail), but push at the
                // centre-of-mass height so the push never rolls the body
                double el = tmp.set(P[i]).sub(Q[i]).dot(ll[i]);
                double vl = velAt(v, w, rr[i], tmp).dot(ll[i]);
                double K = effMass(invM, invI, rl[i], ll[i], tmp2);
                double lam = -(vl + 0.25 * el / dt) / K;
                if (it == 0) bias[i] = -(0.25 * el / dt) / K;
                acc[i] += lam;
                impulse(v, w, invM, invI, rl[i], J.set(ll[i]).mul(lam), tmp2);
            }
        }
        // ---- derail checks. The flange force is what the curve asks (minus the position correction, which only
        // re-centres the wheels on a re-walked line), less what the cant carries; over the Nadal limit for a moment = the
        // flange climbs out. So the safe speed grows with the real radius: sqrt(g R (limit + cant)).
        for (int i = 0; i < n; i++) {
            if (!act[i]) continue;
            Bogey b = bs[i];
            double R = radius[i];
            double cantK = LocoPhys.Cfg.cant * Math.max(0, Math.min(1, (100 - R) / 50));
            double V = Math.max(b.loadF, 0.5 * mB * g);
            double lat = Math.max(0, Math.abs(acc[i] - bias[i]) / dt - cantK * V);
            b.latF += (lat - b.latF) * Math.min(1, dt / 0.1);
            double ratio = b.latF / V;
            b.ratio = ratio;
            b.radius = R;
            b.overT = ratio > LocoPhys.Cfg.flangeLimit ? b.overT + dt : Math.max(0, b.overT - dt);
            if (LocoPhys.Cfg.debug && (ratio > 0.6 || b.overT > 0) && ++this.dbg % 6 == 0)
                org.apache.logging.log4j.LogManager.getLogger("create").info(String.format(Locale.ROOT,
                        "[loco2] car %s bogey %s L/V %.2f lat %.0f load %.0f lift %.2f el %.3f vt %.2f R %.1f overT %.2f kicks %d",
                        this.id.toString().substring(0, 6), b.pos, ratio, b.latF, b.loadF, b.lift, tmp.set(P[i]).sub(Q[i]).dot(ll[i]), b.along,
                        Math.min(999, R), b.overT, this.kicks));
            if (b.overT > 0.25) { this.derail(b, Derail.FLANGE_CLIMB); continue; }
            b.liftT = b.lift > 0.45 ? b.liftT + dt : 0;
            if (b.liftT > 0.25) this.derail(b, Derail.LIFTED_OFF);
        }
        // overturned = leaning sideways off the rails (roll only: pitching over a crest or into a 45 degree slope is fine)
        if (Math.toDegrees(lean) > LocoPhys.Cfg.overturnDegrees)
            for (int i = 0; i < n; i++) if (act[i]) this.derail(bs[i], Derail.OVERTURNED);
        Vector3d chord = null;
        {
            int a = -1, z = -1;
            for (int i = 0; i < n; i++) if (act[i]) { if (a < 0) a = i; z = i; }
            if (a >= 0 && z != a) {
                chord = new Vector3d(P[z]).sub(P[a]);
                if (chord.lengthSquared() > 1e-6) chord.normalize(); else chord = null;
            }
        }
        // ---- couplers: a spring with free play between the two nearest bogeys (slack runs in and out); each car
        // pushes its own half, along its own rail - never sideways. Buffing (pushed together) is damped harder, so a
        // train running down a slope bunches up without bouncing its slack back out
        for (Link k : this.links) {
            PhysicsObject o = k.other.ship;
            if (o == null || !o.isPhysicsEnabled()) continue;
            PhysicsCalculations oc = o.getPhysicsCalculations();
            ShipTransform OT = o.getShipTransformationManager().getCurrentPhysicsTransform();
            if (oc == null || OT == null || oc.getLinearVelocity() == null) continue;
            BlockPos mb = nearestBogey(this, k.mine), ob = nearestBogey(k.other, k.theirs);
            Vector3d pa = contact(T, mb), pb = contact(OT, ob);
            if (pa == null || pb == null) continue;
            int mi = -1;
            for (int i = 0; i < n; i++) if (bs[i].pos.equals(mb)) mi = i;
            Vector3d ra = new Vector3d(pa).sub(comW);
            Vector3d ocom = new Vector3d(oc.getPhysCenterOfMass());
            OT.transformPosition(ocom, TransformType.SUBSPACE_TO_GLOBAL);
            Vector3d rb = new Vector3d(pb).sub(ocom);
            Vector3d d = new Vector3d(pb).sub(pa);
            double dist = d.length();
            if (dist < 1e-6) { k.tension = 0; continue; }
            d.div(dist);
            double s = dist - k.rest;
            if (Math.abs(s) <= k.slack) { k.tension = 0; k.over = 0; continue; }
            double e = s - Math.signum(s) * k.slack;
            Vector3d vb = velAt(oc.getLinearVelocity(), oc.getAngularVelocity(), rb, new Vector3d());
            double rel = vb.sub(velAt(v, w, ra, tmp)).dot(d);
            double mRed = 1 / (invM + oc.getInvMass());
            double om2 = 2 * Math.PI * LocoPhys.Cfg.couplerHz;
            double F = mRed * om2 * om2 * e + 2 * (e < 0 ? 1.2 : 0.7) * mRed * om2 * rel;
            F = e > 0 ? Math.max(0, F) : Math.min(0, F);
            Vector3d dir = d;
            Vector3d at = ra;
            if (mi >= 0 && act[mi]) {   // along my car body (bogey to bogey), in at my bogey's pivot height: through the
                dir = chord != null ? new Vector3d(chord) : new Vector3d(tt[mi]);   // centre of mass, so a pull up or
                if (dir.dot(d) < 0) dir.negate();                                   // down a slope never pitches the car
                at = rl[mi];
            }
            impulse(v, w, invM, invI, at, J.set(dir).mul(F * dt), tmp2);
            k.tension = F;
            k.over = F > LocoPhys.Cfg.couplerBreakForce ? k.over + 1 : 0;
            if (k.over > 3) k.broken = true;
        }
        if (this.prevV == null) { this.prevV = new Vector3d(); this.prevW = new Vector3d(); }
        this.prevV.set(v);
        this.prevW.set(w);
    }

    private static Vector3d firstTangent(Vector3d[] tt, boolean[] act) {
        for (int i = 0; i < tt.length; i++) if (act[i]) return tt[i];
        return Y;
    }

    /** physics thread: velocities we left the car with last step (kick guard) */
    private Vector3d prevV, prevW;
    int kicks;

    private int dbg;

    private void derail(Bogey b, Derail why) {
        if (b.derailed == null && LocoPhys.Cfg.debug)
            org.apache.logging.log4j.LogManager.getLogger("create").info(String.format(Locale.ROOT, "[loco2] DERAIL %s bogey %s %s L/V %.2f lat %.0f load %.0f lift %.2f vt %.2f",
                    this.id.toString().substring(0, 6), b.pos, why, b.ratio, b.latF, b.loadF, b.lift, b.along));
        if (b.derailed == null) b.derailed = why;
    }

    private static Vector3d velAt(Vector3d v, Vector3d w, Vector3d r, Vector3d dest) {
        return w.cross(r, dest).add(v);
    }

    /** 1 / (inverse mass felt along unit direction d at arm r) -> actually returns the inverse: invM + (r x d).invI(r x d) */
    private static double effMass(double invM, Matrix3d invI, Vector3d r, Vector3d d, Vector3d tmp) {
        Vector3d rxd = r.cross(d, tmp);
        Vector3d x = invI.transform(new Vector3d(rxd));
        return invM + rxd.dot(x);
    }

    private static void impulse(Vector3d v, Vector3d w, double invM, Matrix3d invI, Vector3d r, Vector3d j, Vector3d tmp) {
        v.fma(invM, j);
        Vector3d rxj = r.cross(j, tmp);
        w.add(invI.transform(rxj));
    }
}
