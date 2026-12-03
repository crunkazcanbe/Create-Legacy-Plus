package nl.melonstudios.create.util;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/**
 * Pride: a bridge from core Create code to a physics-ship mod (the Create Aeronautics port on Valkyrien Skies installs
 * {@link #hooks}). Ship blocks live far away in a "shipyard"; a contraption entity spawned by a bearing / piston on a
 * ship sits there too, so tracking and rendering need the ship's transform. Null = no ship mod: nothing changes.
 */
public final class ShipSpace {
    private ShipSpace() { }

    public interface Hooks {
        /** world position of a point in ship block space, or null when no ship owns it */
        @Nullable
        Vec3d toWorld(World world, double x, double y, double z);

        /**
         * client, inside a contraption render pass (GL translated by minus the camera position): move GL into the
         * ship's frame so the entity's own render transform lands in place; false = not on a ship (nothing done)
         */
        boolean beginRender(Entity entity, float partialTicks);

        /**
         * server: does this player's client hold the ship that owns this ship-space entity right now? A client drops
         * the ship's chunks (and the contraption entities in them) when it stops watching the ship; the entity tracker
         * must then forget the player too, or the entity is never sent again (flaps / blades vanished until relog).
         */
        default boolean watching(Entity entity, net.minecraft.entity.player.EntityPlayerMP player) { return true; }

        /** undo what {@link #beginRender} changed on the entity (not the GL matrix: the caller pops it) */
        void endRender(Entity entity);
    }

    @Nullable
    public static Hooks hooks;

    public static boolean beginRender(Entity entity, float partialTicks) {
        Hooks h = hooks;
        return h != null && h.beginRender(entity, partialTicks);
    }

    /**
     * where a block's centre really is: a ship's blocks sit far away in its shipyard, so reach / range checks against
     * the raw position fail on a ship (levers, drag screens, linked controllers, lecterns "too far" from their own pilot)
     */
    public static Vec3d center(World world, net.minecraft.util.math.BlockPos pos) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.5, z = pos.getZ() + 0.5;
        Hooks h = hooks;
        Vec3d w = h == null || world == null ? null : h.toWorld(world, x, y, z);
        return w != null ? w : new Vec3d(x, y, z);
    }

    /** squared distance from an entity to a block's centre, ship-aware (see {@link #center}) */
    public static double distSq(Entity e, net.minecraft.util.math.BlockPos pos) {
        Vec3d c = center(e.world, pos);
        return e.getDistanceSq(c.x, c.y, c.z);
    }

    public static void endRender(Entity entity) {
        Hooks h = hooks;
        if (h != null) h.endRender(entity);
    }
}
