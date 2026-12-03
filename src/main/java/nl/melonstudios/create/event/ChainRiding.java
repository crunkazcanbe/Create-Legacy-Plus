package nl.melonstudios.create.event;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Create 6's chain riding: hold a wrench, right-click a chain conveyor and hang from the chain. You glide along at the
 * chain's speed; at each wheel you carry on along the chain closest to where you look; sneak to let go.
 * Runs the same on client and server (deterministic from the conveyor data), so the ride is smooth.
 */
@Mod.EventBusSubscriber(modid = "create")
public class ChainRiding {
    public static final double HANG = 2.4;                 // feet this far below the chain
    private static final class Ride { BlockPos wheel; BlockPos rel; double t; Vec3d last; }
    private static final Map<UUID, Ride> SERVER = new ConcurrentHashMap<>(), CLIENT = new ConcurrentHashMap<>();

    private static Map<UUID, Ride> rides(EntityPlayer p) { return p.world.isRemote ? CLIENT : SERVER; }

    public static boolean isRiding(EntityPlayer p) { return rides(p).containsKey(p.getUniqueID()); }

    /** grab the chain leaving this wheel that points most the way the player looks */
    public static void start(EntityPlayer p, BlockPos wheel) {
        TileEntity te = p.world.getTileEntity(wheel);
        if (!(te instanceof TileEntityChainConveyor)) return;
        BlockPos rel = pick((TileEntityChainConveyor) te, p, null);
        if (rel == null) { if (!p.world.isRemote) p.sendStatusMessage(new TextComponentString("No chain to ride from here"), true); return; }
        Ride r = new Ride(); r.wheel = wheel.toImmutable(); r.rel = rel; r.t = 0;
        rides(p).put(p.getUniqueID(), r);
    }

    @Nullable
    private static BlockPos pick(TileEntityChainConveyor c, EntityPlayer p, @Nullable BlockPos cameFrom) {
        Vec3d look = Vec3d.fromPitchYaw(0, p.rotationYaw);
        BlockPos best = null; double bestDot = -2;
        for (BlockPos rel : c.links) {
            if (rel.equals(cameFrom)) continue;
            Vec3d d = new Vec3d(rel.getX(), 0, rel.getZ()).normalize();
            double dot = d.dotProduct(look);
            if (dot > bestDot) { bestDot = dot; best = rel; }
        }
        return best;
    }

    /** Linked Controller buttons let go when a client goes quiet */
    @SubscribeEvent
    public static void worldTick(TickEvent.WorldTickEvent e) {
        if (e.phase == TickEvent.Phase.END && !e.world.isRemote && e.world.getTotalWorldTime() % 20 == 0)
            nl.melonstudios.create.network.spacket.SPacketLinkedController.expire(e.world);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        EntityPlayer p = e.player;
        Map<UUID, Ride> map = rides(p);
        Ride r = map.get(p.getUniqueID());
        if (r == null) return;
        TileEntity te = p.world.getTileEntity(r.wheel);
        if (p.isSneaking() || p.isDead || !(te instanceof TileEntityChainConveyor) || !((TileEntityChainConveyor) te).links.contains(r.rel)) {
            map.remove(p.getUniqueID());
            return;
        }
        if (r.last != null && p.getPositionVector().squareDistanceTo(r.last) > 9) { map.remove(p.getUniqueID()); return; }   // teleported away: let go
        TileEntityChainConveyor c = (TileEntityChainConveyor) te;
        double len = c.chainLength(r.rel);
        r.t += Math.abs(c.getSpeed()) / 360F;                              // the chain's own speed (blocks per tick)
        if (r.t >= len) {                                                  // reached the next wheel: carry on or let go
            BlockPos next = r.wheel.add(r.rel);
            TileEntity nt = p.world.getTileEntity(next);
            BlockPos nrel = nt instanceof TileEntityChainConveyor ? pick((TileEntityChainConveyor) nt, p, BlockPos.ORIGIN.subtract(r.rel)) : null;
            if (nrel == null) { map.remove(p.getUniqueID()); return; }
            r.t -= len; r.wheel = next; r.rel = nrel;
            c = (TileEntityChainConveyor) nt;
            len = c.chainLength(r.rel);
        }
        Vec3d a = c.chainStart(r.rel), b = c.chainEnd(r.rel);
        Vec3d at = a.add(b.subtract(a).scale(MathHelper.clamp(r.t / Math.max(0.01, len), 0, 1)));
        p.setPosition(at.x, at.y - HANG, at.z);
        r.last = p.getPositionVector();
        p.motionX = p.motionY = p.motionZ = 0;
        p.fallDistance = 0;
        p.onGround = false;
    }
}
