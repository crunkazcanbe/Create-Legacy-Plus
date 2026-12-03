package nl.melonstudios.create.bitsnbobs;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import nl.melonstudios.create.init.ItemInit;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Riding a chain drive: hold a wrench, right-click the chain, hang from it and travel with it; sneak (or put the
 * wrench away) to let go. Simulated the same on both sides from the chain data, like this port's chain conveyor ride.
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): CogwheelChainRidingHelper +
 * ServerCogwheelChainRidingHandler + CogwheelChainAttachment.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class ChainRide {
    private ChainRide() { }

    /** the chain sits this far above the player's feet (player height + half a block, as in the original) */
    static final double HANG = 1.8 + 0.5;
    private static final double MAX_DRIFT = 3.0;

    static final class Ride {
        BlockPos controller;
        double dist;
        int catchUp = 20;
    }

    private static final Map<UUID, Ride> SERVER = new ConcurrentHashMap<>(), CLIENT = new ConcurrentHashMap<>();

    private static Map<UUID, Ride> rides(EntityPlayer p) { return p.world.isRemote ? CLIENT : SERVER; }

    public static boolean isRiding(EntityPlayer p) { return rides(p).containsKey(p.getUniqueID()); }

    public static void start(EntityPlayer p, BlockPos controller, double dist) {
        Ride r = new Ride();
        r.controller = controller.toImmutable();
        r.dist = dist;
        rides(p).put(p.getUniqueID(), r);
        if (p.world.isRemote) {
            p.sendStatusMessage(new TextComponentTranslation("create.bitsnbobs.chain.riding_hint"), true);
            p.playSound(SoundEvents.BLOCK_METAL_HIT, 1F, 0.5F);
        }
    }

    public static void stop(EntityPlayer p) {
        if (rides(p).remove(p.getUniqueID()) != null && p.world.isRemote) p.playSound(SoundEvents.BLOCK_METAL_HIT, 0.75F, 0.35F);
    }

    /** chain speed along its length per tick: CogwheelChainAttachment#getDistPerTick */
    static double distPerTick(ChainLink controller) {
        return -(Math.PI * 2.0 * controller.rotationFactor() * controller.tile().getSpeed() / (60.0 * 20.0));
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        EntityPlayer p = e.player;
        Ride r = rides(p).get(p.getUniqueID());
        if (r == null) return;
        boolean wrench = p.getHeldItemMainhand().getItem() == ItemInit.WRENCH || p.getHeldItemOffhand().getItem() == ItemInit.WRENCH;
        ChainLink c = ChainLink.at(p.world, r.controller);
        if (p.isSneaking() || p.isDead || !wrench || (p.world.isBlockLoaded(r.controller) && (c == null || !c.isController()))) {
            stop(p);
            return;
        }
        if (c == null) return;   // controller unloaded: just hang on
        CogChain chain = c.chain();
        r.dist = chain.wrap(r.dist + distPerTick(c));
        Vec3d at = chain.positionAt(r.dist).add(new Vec3d(r.controller));
        if (r.catchUp > 0) r.catchUp--;
        else if (p.getPositionVector().addVector(0, HANG, 0).distanceTo(at) > MAX_DRIFT) { stop(p); return; }   // pushed / teleported off
        p.setPosition(at.x, at.y - HANG, at.z);
        p.motionX = p.motionY = p.motionZ = 0;
        p.fallDistance = 0;
        p.onGround = false;
        if (!p.world.isRemote && p.world.getTotalWorldTime() % 40 == 0)
            p.world.playSound(null, p.posX, p.posY + HANG, p.posZ, SoundEvents.BLOCK_METAL_STEP, SoundCategory.PLAYERS, 0.15F, 0.6F);
    }
}
