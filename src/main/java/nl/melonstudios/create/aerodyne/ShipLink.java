package nl.melonstudios.create.aerodyne;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The bridge to Valkyrien Skies + the per-ship flight command. A Flight Controller (or, read by reflection, the
 * Aeronautics group's Physics Helm) writes one {@link Command} per ship every tick; every engine on that ship reads it.
 */
public final class ShipLink {
    private ShipLink() { }

    /** VS PilotControls bits (same as the Aeronautics helm) */
    public static final int UP = 1, DOWN = 2, FORWARD = 4, BACK = 8, LEFT = 16, RIGHT = 32, SPRINT = 64;

    @Nullable
    public static PhysicsObject ship(World world, BlockPos pos) {
        try {
            Optional<PhysicsObject> o = ValkyrienUtils.getPhysoManagingBlock(world, pos);
            return o == null ? null : o.orElse(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** ship-space centre of mass, or null */
    @Nullable
    public static Vector3dc com(PhysicsObject ship) {
        try {
            return ship.getInertiaData() == null ? null : ship.getInertiaData().getGameTickCenterOfMass();
        } catch (Throwable t) {
            return null;
        }
    }

    /** world direction -> ship space (in place) */
    public static void toShip(PhysicsObject ship, Vector3d dir) {
        ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(dir, TransformType.GLOBAL_TO_SUBSPACE);
    }

    /** ship-space position -> world (in place) */
    public static void posToWorld(PhysicsObject ship, Vector3d p, boolean render) {
        (render ? ship.getShipTransformationManager().getRenderTransform() : ship.getShipTransformationManager().getCurrentTickTransform())
                .transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
    }

    public static void dirToWorld(PhysicsObject ship, Vector3d d, boolean render) {
        (render ? ship.getShipTransformationManager().getRenderTransform() : ship.getShipTransformationManager().getCurrentTickTransform())
                .transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
    }

    // ------------------------------------------------------------------ flight command
    public static final class Command {
        /** -0.4..1 (below 0 = thrust reversers) */
        public double throttle;
        /** 0..1 throttle of the engines that push mostly up (VTOL lift jets, rockets standing on their tail) */
        public double lift;
        public boolean afterburner;
        /** wanted torque direction in ship space, |demand| <= ~1.5 (yaw about +Y, pitch about the controller's right) */
        public final Vector3d demand = new Vector3d();
        /** lights the solid boosters */
        public boolean launch;
        public long tick;
        public String source = "";
        /** the pilot's raw keys (bits above), -1 = nobody sits at the seat (Clockwork flap bearings read pitch / roll from it) */
        public int keys = -1;
    }

    private static final Map<UUID, Command> COMMANDS = new ConcurrentHashMap<>();

    static void put(PhysicsObject ship, Command c) {
        COMMANDS.put(ship.getUuid(), c);
    }

    /** the live command of this ship (controller first, else the Aeronautics helm), or null */
    @Nullable
    public static Command command(@Nullable PhysicsObject ship, long tick) {
        if (ship == null) return null;
        Command c = COMMANDS.get(ship.getUuid());
        if (c != null && tick - c.tick <= 10) return c;
        int keys = helmKeys(ship, tick);
        if (keys < 0) return null;
        Command h = new Command();
        h.tick = tick;
        h.source = "helm";
        h.keys = keys;
        h.throttle = (keys & FORWARD) != 0 ? 1 : (keys & BACK) != 0 ? -AdContent.Cfg.reverseFraction : 0;
        h.lift = h.throttle > 0 ? h.throttle : 0;
        h.afterburner = (keys & SPRINT) != 0;
        double turn = ((keys & LEFT) != 0 ? 1 : 0) - ((keys & RIGHT) != 0 ? 1 : 0);
        h.demand.set(0, turn, 0);
        return h;
    }

    private static Method helm;
    private static boolean helmMissing;

    /** the Aeronautics Physics Helm's keys for this ship (-1 = nobody steers), read without touching that package */
    private static int helmKeys(PhysicsObject ship, long tick) {
        if (helmMissing) return -1;
        try {
            if (helm == null) {
                helm = Class.forName("nl.melonstudios.create.aeronautics.AeroContent").getDeclaredMethod("helmKeys", PhysicsObject.class, long.class);
                helm.setAccessible(true);
            }
            return (Integer) helm.invoke(null, ship, tick);
        } catch (Throwable t) {
            helmMissing = true;
            CreateAerodyne.LOG.warn("could not read the Physics Helm keys - engines follow only Flight Controllers and redstone", t);
            return -1;
        }
    }
}
