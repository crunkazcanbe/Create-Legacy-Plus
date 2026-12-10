package nl.melonstudios.create.aeronautics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import nl.melonstudios.create.bitsnbobs.Throttle;
import nl.melonstudios.create.block.actor.BlockEncasedFan;
import nl.melonstudios.create.legacyplus.BlockNozzle;
import nl.melonstudios.create.tileentity.actor.TileEntityEncasedFan;
import org.apache.logging.log4j.LogManager;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One place where every "extra" push on a ship is summed: encased fans (+ nozzles), steam vents, propeller bearings,
 * gyroscopic bearings, wheels, ropes and the physics staff. VS only asks blocks that implement its force interfaces,
 * and Create's own fan must not depend on VS, so the ship's Physics Assembler is the one VS torque provider that, on
 * the physics thread, runs every {@link Source} its server tick found on board (see AssemblerTE / PhysicsAssembler).
 * The hub also owns the ship-wide throttle: helm W/S, else the strongest Throttle Lever on board, else full.
 */
public final class AeroForces {
    private AeroForces() { }

    /** something on a ship that pushes it; {@link #physics} runs on the VS physics thread (read only cached fields!) */
    public interface Source {
        void physics(Phys p);
    }

    /** physics-thread view of one ship for its Sources */
    public static final class Phys {
        public final PhysicsCalculations calc;
        public final PhysicsObject ship;
        final Hub hub;
        private final ShipTransform t;
        private final Vector3d cross = new Vector3d();

        Phys(PhysicsCalculations calc, PhysicsObject ship, Hub hub) {
            this.calc = calc;
            this.ship = ship;
            this.hub = hub;
            this.t = ship.getShipTransformationManager().getCurrentPhysicsTransform();
        }

        /** world-space arm from the centre of mass to a ship-space point */
        public Vector3d arm(Vector3dc shipPoint) {
            Vector3d r = new Vector3d(shipPoint).sub(this.calc.getPhysCenterOfMass());
            this.t.transformDirection(r, TransformType.SUBSPACE_TO_GLOBAL);
            return r;
        }

        public Vector3d worldDir(Vector3dc shipDir) {
            Vector3d d = new Vector3d(shipDir);
            this.t.transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
            return d;
        }

        public Vector3d worldPos(Vector3dc shipPoint) {
            Vector3d d = new Vector3d(shipPoint);
            this.t.transformPosition(d, TransformType.SUBSPACE_TO_GLOBAL);
            return d;
        }

        /** a world-space force at a ship-space point */
        public void push(Vector3dc shipPoint, Vector3dc worldForce) {
            if (worldForce.isFinite()) this.calc.addForceAtPoint(this.arm(shipPoint), worldForce, this.cross);
        }

        /** a ship-space force (turns with the ship) at a ship-space point */
        public void pushLocal(Vector3dc shipPoint, Vector3dc shipForce) { this.push(shipPoint, this.worldDir(shipForce)); }

        public Vector3d velocityAt(Vector3dc shipPoint) { return new Vector3d(this.calc.getVelocityAtPoint(this.arm(shipPoint))); }

        public double mass() { return Math.max(1, this.ship.getInertiaData().getGameTickMass()); }

        public double throttle() { return this.hub.throttle; }

        public int keys() { return this.hub.keys; }

        public int wheels() { return Math.max(1, this.hub.wheels); }

        @Nullable
        public Vector3dc forward() { return this.hub.forward; }

        /** torque (world space) that turns the deck back upright, scaled by strength (1 = the helm's level assist) */
        public void level(double strength) {
            Matrix3d inertia = this.calc.getPhysMOITensor();
            Vector3d w = this.calc.getAngularVelocity();
            if (inertia == null || w == null || strength <= 0) return;
            Vector3d up = this.worldDir(new Vector3d(0, 1, 0));
            double wUp = w.dot(up);
            Vector3d tilt = up.cross(0, 1, 0, new Vector3d());
            Vector3d wTilt = new Vector3d(w).sub(new Vector3d(up).mul(wUp));
            Vector3d alpha = tilt.mul(4.0 * strength).sub(wTilt.mul(3.0 * strength));
            this.calc.addTorque(inertia.transform(alpha, new Vector3d()));
        }

        /** torque (world space) that drives the spin about the deck's up axis toward `want` rad/s (+ = turn left) */
        public void yawRate(double want, double strength) {
            Matrix3d inertia = this.calc.getPhysMOITensor();
            Vector3d w = this.calc.getAngularVelocity();
            if (inertia == null || w == null || strength <= 0) return;
            Vector3d up = this.worldDir(new Vector3d(0, 1, 0));
            Vector3d alpha = up.mul((want - w.dot(up)) * 3.0 * strength);
            this.calc.addTorque(inertia.transform(alpha, new Vector3d()));
        }
    }

    /** per ship: who applies, what pushes, and the throttle */
    static final class Hub {
        volatile BlockPos owner;
        long lastTick;
        volatile Source[] sources = new Source[0];
        volatile double throttle = 1;
        volatile int keys = -1;
        volatile int wheels;
        @Nullable
        volatile Vector3d forward;
        volatile int lever = -1;
        /** helms on board, whether one of them gets a redstone signal (= hold the last throttle), the held throttle */
        volatile int helms;
        volatile boolean hold;
        volatile double cruise = Double.NaN;
        /** the physics staff's grab / nudge on this ship */
        @Nullable
        volatile Source staff;
        /** physics steps run (for /aeroships hub) */
        volatile long calls;
    }

    static final Map<UUID, Hub> HUBS = new ConcurrentHashMap<>();

    /** extra pushes per ship that no tile on board carries (Clockwork Wanderwand joints); run after the tiles' */
    public static final Map<UUID, List<Source>> EXTRA = new ConcurrentHashMap<>();

    @Nullable
    static Hub hub(@Nullable PhysicsObject ship) { return ship == null ? null : HUBS.get(ship.getUuid()); }

    /** ship-wide throttle -1.5..1.5 (helm / throttle lever / full); 1 when the ship has no hub */
    public static double throttle(@Nullable PhysicsObject ship) {
        Hub h = hub(ship);
        return h == null ? 1 : h.throttle;
    }

    /** server tick of an assembler on a ship; only one assembler per ship (the owner) does the work */
    public static void serverTick(World world, BlockPos pos, PhysicsObject ship) {
        Hub h = HUBS.computeIfAbsent(ship.getUuid(), k -> new Hub());
        long t = world.getTotalWorldTime();
        if (h.owner == null || (!h.owner.equals(pos) && t - h.lastTick > 5)) h.owner = pos;
        if (!pos.equals(h.owner)) return;
        h.lastTick = t;
        int keys = AeroContent.helmKeys(ship, t);
        h.keys = keys;
        h.throttle += MathHelper.clamp(target(h, keys) - h.throttle, -0.05, 0.05);
        if (keys >= 0) h.cruise = h.throttle;
        if (t % 10 == 0) scan(world, ship, h);
    }

    /**
     * Who sets the throttle (Aeronautics has no helm throttle: propellers just follow their shaft; ours adds one):
     * a pilot at a helm (W/S, Ctrl = 1.5x), else the strongest Throttle Lever on board, else - with a helm on board but
     * nobody at it - idle, unless a redstone signal reaches a helm: then it holds the last throttle (cruise control).
     * A ship with no helm at all runs on its shafts' RPM alone (full). Burners are not throttled: they keep their level.
     */
    static double target(Hub h, int keys) {
        if (keys >= 0) {
            double t = (keys & AeroContent.FORWARD) != 0 ? 1 : (keys & AeroContent.BACK) != 0 ? -1 : 0;
            return (keys & AeroContent.SPRINT) != 0 ? t * 1.5 : t;
        }
        if (h.lever >= 0) return h.lever / 15.0;
        if (h.helms == 0) return 1;
        return h.hold && !Double.isNaN(h.cruise) ? h.cruise : 0;
    }

    private static void scan(World world, PhysicsObject ship, Hub h) {
        List<Source> found = new ArrayList<>();
        int wheels = 0, lever = -1, helms = 0;
        boolean hold = false;
        Vector3d forward = null;
        for (Chunk c : ship.getClaimedChunkCache()) {
            if (c == null) continue;
            for (TileEntity te : c.getTileEntityMap().values()) {
                if (te.isInvalid()) continue;
                if (te instanceof Source) found.add((Source) te);
                if (te instanceof AeroParts.WheelTE) wheels++;
                else if (te instanceof TileEntityEncasedFan) {
                    IBlockState s = world.getBlockState(te.getPos());
                    if (!(s.getBlock() instanceof BlockEncasedFan)) continue;
                    EnumFacing f = s.getValue(BlockEncasedFan.FACING);
                    IBlockState n = world.getBlockState(te.getPos().offset(f));
                    boolean nozzle = n.getBlock() instanceof BlockNozzle && n.getValue(net.minecraft.block.BlockDirectional.FACING) == f;
                    found.add(new FanSource((TileEntityEncasedFan) te, f, nozzle));
                } else if (te instanceof nl.melonstudios.create.tileentity.actor.TileEntityBearing && !(te instanceof Source)) {
                    BearingWings bw = BearingWings.of((nl.melonstudios.create.tileentity.actor.TileEntityBearing) te);
                    if (bw != null) found.add(bw);
                } else if (te instanceof Throttle.TE) lever = Math.max(lever, ((Throttle.TE) te).power);
                else if (te instanceof AeroBlocks.HelmTE) {
                    IBlockState s = world.getBlockState(te.getPos());
                    if (s.getBlock() instanceof AeroBlocks.Helm) {
                        EnumFacing f = s.getValue(AeroBlocks.HFACING);
                        forward = new Vector3d(f.getFrontOffsetX(), 0, f.getFrontOffsetZ());
                        helms++;
                        AeroBlocks.HelmTE helm = (AeroBlocks.HelmTE) te;
                        if (world.isBlockIndirectlyGettingPowered(te.getPos()) > 0) hold = true;
                        if (Double.isNaN(h.cruise)) h.cruise = helm.cruise;          // after a reload
                        else if (helm.pilot != null) helm.setCruise(h.cruise);
                    }
                }
            }
        }
        h.sources = found.toArray(new Source[0]);
        h.wheels = wheels;
        h.lever = lever;
        h.forward = forward;
        h.helms = helms;
        h.hold = hold;
    }

    private static boolean warned;

    /** physics thread, from the owner assembler's torque hook */
    public static void physics(PhysicsCalculations calc, BlockPos pos) {
        PhysicsObject ship = calc.getParent();
        if (ship == null) return;
        Hub h = HUBS.get(ship.getUuid());
        if (h == null || !pos.equals(h.owner)) return;
        h.calls++;
        Phys p = new Phys(calc, ship, h);
        for (Source s : h.sources) run(s, p);
        List<Source> extra = EXTRA.get(ship.getUuid());
        if (extra != null) for (Source s : extra) run(s, p);
        Source staff = h.staff;
        if (staff != null) run(staff, p);
    }

    private static void run(Source s, Phys p) {
        try {
            s.physics(p);
        } catch (Throwable t) {          // never take the VS physics thread down
            if (!warned) {
                warned = true;
                LogManager.getLogger("create").warn("Create Aeronautics port: a ship force source failed", t);
            }
        }
    }

    // ------------------------------------------------------------------ encased fan (+ nozzle) thrust
    /**
     * Create's Encased Fan on a ship: the air it blows out pushes the ship the other way, like a weak propeller
     * (Cfg.fanThrustPerRpm). A Nozzle on the fan's front focuses the air: Cfg.nozzleMultiplier times the thrust.
     */
    static final class FanSource implements Source {
        private final TileEntityEncasedFan fan;
        private final Vector3d at, dir;
        private final double factor;

        FanSource(TileEntityEncasedFan fan, EnumFacing f, boolean nozzle) {
            this.fan = fan;
            BlockPos p = fan.getPos();
            this.at = new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            this.dir = new Vector3d(-f.getFrontOffsetX(), -f.getFrontOffsetY(), -f.getFrontOffsetZ());
            this.factor = nozzle ? AeroContent.Cfg.nozzleMultiplier : 1.0;
        }

        @Override
        public void physics(Phys p) {
            float speed = this.fan.getSpeed();
            if (speed == 0 || this.fan.isInvalid()) return;
            double n = speed * AeroContent.Cfg.fanThrustPerRpm * this.factor * p.throttle();
            p.pushLocal(this.at, new Vector3d(this.dir).mul(n));
        }
    }

    // ------------------------------------------------------------------ wings on a plain bearing
    /**
     * Sable gives every block on a moving body air resistance; our ships only get it where we add it. A plain Create
     * Mechanical Bearing on a ship whose contraption carries Clockwork Wings / Flaps (or sails) gets their lift/drag at
     * the bearing's current angle - so a Torsion Spring swinging a bearing works as an aileron / elevator / rudder.
     */
    static final class BearingWings implements Source {
        private final nl.melonstudios.create.tileentity.actor.TileEntityBearing bearing;
        private final double[][] wings;
        private final EnumFacing facing;

        private BearingWings(nl.melonstudios.create.tileentity.actor.TileEntityBearing b, double[][] wings, EnumFacing f) {
            this.bearing = b;
            this.wings = wings;
            this.facing = f;
        }

        @Nullable
        static BearingWings of(nl.melonstudios.create.tileentity.actor.TileEntityBearing b) {
            if (!b.isAssembled() || b.attachedContraptionEntity == null || b.attachedContraptionEntity.contraption == null) return null;
            List<double[]> out = new ArrayList<>();
            for (Map.Entry<BlockPos, IBlockState> e : b.attachedContraptionEntity.contraption.blocks.entrySet()) {
                IBlockState s = e.getValue();
                BlockPos p = e.getKey();
                if (s.getBlock() instanceof nl.melonstudios.create.clockwork.CwAero.Wing)
                    out.add(new double[]{p.getX(), p.getY(), p.getZ(), s.getValue(nl.melonstudios.create.clockwork.CwAero.AXIS).ordinal(), 0.6});
            }
            return out.isEmpty() ? null : new BearingWings(b, out.toArray(new double[0][]), b.getFacing());
        }

        @Override
        public void physics(Phys p) {
            if (this.bearing.isInvalid() || !this.bearing.isAssembled()) return;
            nl.melonstudios.create.clockwork.CwAero.Air air = nl.melonstudios.create.clockwork.CwAero.Air.of(p.ship);
            if (air == null) return;
            EnumFacing f = this.facing;
            Vector3d axis = new Vector3d(f.getAxis() == EnumFacing.Axis.X ? 1 : 0, f.getAxis() == EnumFacing.Axis.Y ? 1 : 0, f.getAxis() == EnumFacing.Axis.Z ? 1 : 0);   // bearings turn about the + axis (TESR)
            double rad = Math.toRadians(this.bearing.angle);
            BlockPos anchor = this.bearing.getPos().offset(f);
            Vector3d base = new Vector3d(anchor.getX() + 0.5, anchor.getY() + 0.5, anchor.getZ() + 0.5);
            Vector3d sum = new Vector3d(), centre = new Vector3d();
            double weight = 0;
            for (double[] w : this.wings) {
                Vector3d at = new Vector3d(w[0], w[1], w[2]).rotateAxis(rad, axis.x, axis.y, axis.z).add(base);
                EnumFacing.Axis a = EnumFacing.Axis.values()[(int) w[3]];
                Vector3d n = new Vector3d(a == EnumFacing.Axis.X ? 1 : 0, a == EnumFacing.Axis.Y ? 1 : 0, a == EnumFacing.Axis.Z ? 1 : 0).rotateAxis(rad, axis.x, axis.y, axis.z);
                Vector3d force = air.surface(at, n, 1.0, false);
                double m = force.length() + 1e-3;
                sum.add(force);
                centre.add(new Vector3d(at).mul(m));
                weight += m;
            }
            if (weight > 0) p.push(centre.div(weight), sum);
        }
    }

    // ------------------------------------------------------------------ ropes
    /**
     * Rope between two attach points (each on a ship or in the world): a spring that only pulls (slack rope does
     * nothing) with damping along the rope. Each end with a ship pulls its own ship toward the other end.
     * @return the world-space force on "me", or null when slack
     */
    @Nullable
    static Vector3d ropeForce(Phys p, Vector3dc mine, Vector3dc otherCentre, @Nullable PhysicsObject other, double length) {
        Vector3d a = p.worldPos(mine);
        Vector3d b = new Vector3d(otherCentre);
        Vector3d vb = new Vector3d();
        if (other != null) {
            other.getShipTransformationManager().getCurrentPhysicsTransform().transformPosition(b, TransformType.SUBSPACE_TO_GLOBAL);
            PhysicsCalculations oc = other.getPhysicsCalculations();
            if (oc != null) {
                Vector3d r = new Vector3d(otherCentre).sub(oc.getPhysCenterOfMass());
                other.getShipTransformationManager().getCurrentPhysicsTransform().transformDirection(r, TransformType.SUBSPACE_TO_GLOBAL);
                vb.set(oc.getVelocityAtPoint(r));
            }
        }
        Vector3d d = b.sub(a);
        double dist = d.length();
        if (dist < 1e-6 || dist <= length) return null;
        d.div(dist);
        double stretch = dist - length;
        double closing = vb.sub(p.velocityAt(mine)).dot(d);           // > 0 = the ends fly apart
        double tension = AeroContent.Cfg.ropeStiffness * stretch + AeroContent.Cfg.ropeDamping * closing;
        return tension <= 0 ? null : d.mul(tension);
    }
}
