package nl.melonstudios.create.logistics;

import net.minecraft.block.BlockRailBase;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import nl.melonstudios.create.entity.EntityContraptionCart;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.network.CreateLegacyCPackets;
import nl.melonstudios.create.network.CreateLegacyPacketManager;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Minecart Coupling, ported from Create's MinecartCouplingItem / CouplingHandler / CouplingPhysics (MIT, simibubi &amp;
 * contributors). Each cart holds at most two couplings: "front" (it leads, the link's length is stored with it) and
 * "back". Stored in the carts' Forge entity data so they survive saving; physics runs every server tick, and the
 * links are sent to clients for drawing (see MinecartCouplingsClient).
 */
@Mod.EventBusSubscriber(modid = "create")
public final class MinecartCouplings {
    private static final String FRONT = "CreateCouplingFront", BACK = "CreateCouplingBack", LENGTH = "CreateCouplingLength";
    public static final int MAX_LENGTH = 32;     // Create's maxCartCouplingLength default

    private MinecartCouplings() { }

    // ---- data ----
    @Nullable
    private static UUID get(EntityMinecart cart, String key) {
        NBTTagCompound d = cart.getEntityData();
        return d.hasUniqueId(key) ? d.getUniqueId(key) : null;
    }

    private static void set(EntityMinecart cart, String key, @Nullable UUID id) {
        NBTTagCompound d = cart.getEntityData();
        if (id == null) { d.removeTag(key + "Most"); d.removeTag(key + "Least"); }
        else d.setUniqueId(key, id);
    }

    public static boolean isFullyCoupled(EntityMinecart cart) { return get(cart, FRONT) != null && get(cart, BACK) != null; }

    @Nullable
    private static EntityMinecart find(World world, @Nullable UUID id) {
        if (id == null || !(world instanceof WorldServer)) return null;
        Entity e = ((WorldServer) world).getEntityFromUuid(id);
        return e instanceof EntityMinecart && !e.isDead ? (EntityMinecart) e : null;
    }

    public static void status(@Nullable EntityPlayer player, String msg) {
        if (player != null) player.sendStatusMessage(new TextComponentString(msg), true);
    }

    /** swap front/back along the whole chain this cart belongs to (Create's prepareForCoupling) */
    private static boolean flipChain(World world, EntityMinecart start) {
        List<EntityMinecart> chain = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        Deque<EntityMinecart> todo = new ArrayDeque<>(Collections.singleton(start));
        while (!todo.isEmpty()) {
            EntityMinecart c = todo.poll();
            if (!seen.add(c.getUniqueID())) continue;
            chain.add(c);
            for (String k : new String[]{FRONT, BACK}) {
                UUID id = get(c, k);
                if (id == null) continue;
                EntityMinecart o = find(world, id);
                if (o == null) return false;     // part of the train unloaded
                todo.add(o);
            }
        }
        Map<UUID, EntityMinecart> byId = new HashMap<>();
        for (EntityMinecart c : chain) byId.put(c.getUniqueID(), c);
        Map<UUID, Float> lengths = new HashMap<>();   // a link's length moves from the old leader to the new one
        for (EntityMinecart c : chain) if (get(c, FRONT) != null) lengths.put(get(c, FRONT), c.getEntityData().getFloat(LENGTH));
        for (EntityMinecart c : chain) {
            UUID f = get(c, FRONT), b = get(c, BACK);
            set(c, FRONT, b);
            set(c, BACK, f);
            c.getEntityData().setFloat(LENGTH, b != null && lengths.containsKey(c.getUniqueID()) ? lengths.get(c.getUniqueID()) : 0);
        }
        return true;
    }

    /** is {@code target} anywhere in {@code from}'s chain? */
    private static boolean sameChain(World world, EntityMinecart from, EntityMinecart target) {
        Set<UUID> seen = new HashSet<>();
        Deque<EntityMinecart> todo = new ArrayDeque<>(Collections.singleton(from));
        while (!todo.isEmpty()) {
            EntityMinecart c = todo.poll();
            if (!seen.add(c.getUniqueID())) continue;
            if (c == target) return true;
            for (String k : new String[]{FRONT, BACK}) {
                EntityMinecart o = find(world, get(c, k));
                if (o != null) todo.add(o);
            }
        }
        return false;
    }

    /** Create's CouplingHandler.tryToCoupleCarts */
    public static boolean tryToCouple(@Nullable EntityPlayer player, World world, EntityMinecart cart1, EntityMinecart cart2) {
        if (cart1 == cart2) return false;
        int distance = (int) cart1.getDistance(cart2);
        if (distance < 2) {
            if (player == null) return false;
            distance = 2;
        }
        if (distance > MAX_LENGTH) { status(player, "Minecarts are too far apart"); return false; }
        if (isFullyCoupled(cart1) || isFullyCoupled(cart2)) { status(player, "Minecarts cannot have more than two couplings each"); return false; }
        if (cart1.getUniqueID().equals(get(cart2, FRONT)) || cart2.getUniqueID().equals(get(cart1, FRONT))) return false;
        if (sameChain(world, cart1, cart2)) { status(player, "Couplings cannot form a loop"); return false; }
        if (get(cart1, FRONT) != null && !flipChain(world, cart1)) { status(player, "Parts of your train seem to be in unloaded chunks"); return false; }
        if (get(cart2, BACK) != null && !flipChain(world, cart2)) { status(player, "Parts of your train seem to be in unloaded chunks"); return false; }
        if (player != null && !player.capabilities.isCreativeMode) {
            for (EnumHand hand : EnumHand.values()) {
                ItemStack held = player.getHeldItem(hand);
                if (held.getItem() == ItemInit.MINECART_COUPLING) { held.shrink(1); break; }
            }
        }
        set(cart1, FRONT, cart2.getUniqueID());
        cart1.getEntityData().setFloat(LENGTH, distance);
        set(cart2, BACK, cart1.getUniqueID());
        return true;
    }

    /** wrench: remove every coupling of this cart; returns how many items to give back */
    public static int decouple(World world, EntityMinecart cart) {
        int n = 0;
        UUID f = get(cart, FRONT), b = get(cart, BACK);
        if (f != null) { n++; EntityMinecart o = find(world, f); if (o != null) set(o, BACK, null); }
        if (b != null) { n++; EntityMinecart o = find(world, b); if (o != null) { set(o, FRONT, null); o.getEntityData().removeTag(LENGTH); } }
        set(cart, FRONT, null);
        set(cart, BACK, null);
        cart.getEntityData().removeTag(LENGTH);
        return n;
    }

    // ---- interaction (Create's MinecartCouplingItem.handleInteractionWithMinecart) ----
    private static final Map<UUID, UUID> SELECTED = new HashMap<>();   // player -> first clicked cart

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        Entity target = event.getTarget();
        if (target instanceof EntityContraptionCart && target.getRidingEntity() != null) target = target.getRidingEntity();
        if (!(target instanceof EntityMinecart)) return;
        EntityMinecart cart = (EntityMinecart) target;
        EntityPlayer player = event.getEntityPlayer();
        ItemStack held = event.getItemStack();
        World world = event.getWorld();
        if (held.getItem() == ItemInit.MINECART_COUPLING) {
            event.setCanceled(true);
            event.setCancellationResult(EnumActionResult.SUCCESS);
            if (world.isRemote) return;
            if (isFullyCoupled(cart)) { status(player, "Minecarts cannot have more than two couplings each"); return; }
            UUID first = SELECTED.remove(player.getUniqueID());
            EntityMinecart firstCart = find(world, first);
            if (firstCart == null || firstCart == cart) {
                SELECTED.put(player.getUniqueID(), cart.getUniqueID());
                status(player, "Now click the minecart to couple it with");
                return;
            }
            if (tryToCouple(player, world, firstCart, cart)) {
                status(player, "Minecarts coupled");
                sync((WorldServer) world);
            }
        } else if (held.getItem() == ItemInit.WRENCH) {
            if (get(cart, FRONT) == null && get(cart, BACK) == null) return;
            event.setCanceled(true);
            event.setCancellationResult(EnumActionResult.SUCCESS);
            if (world.isRemote) return;
            int n = decouple(world, cart);
            status(player, "Removed all couplings from minecart");
            if (!player.capabilities.isCreativeMode && n > 0) {
                ItemStack back = new ItemStack(ItemInit.MINECART_COUPLING, n);
                if (!player.inventory.addItemStackToInventory(back)) player.dropItem(back, false);
            }
            sync((WorldServer) world);
        }
    }

    // ---- physics (Create's CouplingPhysics) ----
    @SubscribeEvent
    public static void onWorldTick(TickEvent.WorldTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.world.isRemote) return;
        WorldServer world = (WorldServer) event.world;
        List<EntityMinecart[]> pairs = new ArrayList<>();
        for (Entity e : world.loadedEntityList) {
            if (!(e instanceof EntityMinecart) || e.isDead) continue;
            EntityMinecart cart = (EntityMinecart) e;
            if (world.getTotalWorldTime() % 20 == 0) dropDeadLink(world, cart, BACK);
            UUID front = get(cart, FRONT);
            if (front == null) continue;
            EntityMinecart other = find(world, front);
            if (other == null) { dropDeadLink(world, cart, FRONT); continue; }
            cart.getEntityData().setLong(FRONT + "Pos", other.getPosition().toLong());
            other.getEntityData().setLong(BACK + "Pos", cart.getPosition().toLong());
            pairs.add(new EntityMinecart[]{cart, other});
            float length = cart.getEntityData().getFloat(LENGTH);
            softCollisionStep(world, cart, other, length);
            hardCollisionStep(world, cart, other, length);
        }
        if (world.getTotalWorldTime() % 10 == 0) send(world, pairs);
    }

    /** a partner that is gone while the spot it was last seen at is loaded has died: forget the link (Create: onDeath decouple) */
    private static void dropDeadLink(WorldServer world, EntityMinecart cart, String key) {
        UUID id = get(cart, key);
        if (id == null || find(world, id) != null) return;
        NBTTagCompound d = cart.getEntityData();
        BlockPos last = d.hasKey(key + "Pos") ? BlockPos.fromLong(d.getLong(key + "Pos")) : cart.getPosition();
        if (!world.isBlockLoaded(last)) return;          // just unloaded: keep it
        set(cart, key, null);
        if (key.equals(FRONT)) d.removeTag(LENGTH);
    }

    @Nullable
    private static Vec3d railVec(World world, EntityMinecart cart, Vec3d at) {
        BlockPos p = new BlockPos(MathHelper.floor(at.x), MathHelper.floor(at.y), MathHelper.floor(at.z));
        if (!BlockRailBase.isRailBlock(world, p)) p = p.down();
        IBlockState s = world.getBlockState(p);
        if (!(s.getBlock() instanceof BlockRailBase)) return null;
        switch (((BlockRailBase) s.getBlock()).getRailDirection(world, p, s, cart)) {   // Create's MinecartSim2020.getRailVec
            case NORTH_SOUTH: return new Vec3d(0, 0, 1);
            case EAST_WEST: return new Vec3d(1, 0, 0);
            case ASCENDING_NORTH: case ASCENDING_SOUTH: return new Vec3d(0, 1, 1).normalize();
            case ASCENDING_EAST: case ASCENDING_WEST: return new Vec3d(1, 1, 0).normalize();
            case NORTH_WEST: case SOUTH_EAST: return new Vec3d(1, 0, -1).normalize();
            default: return new Vec3d(1, 0, 1).normalize();
        }
    }

    private static Vec3d clamp(Vec3d v, double max) { double l = v.lengthVector(); return l > max && l > 0 ? v.scale(max / l) : v; }

    /** ponytail: correction is projected on the rail axis instead of Create's sphere intersection (followLinkOnRail) */
    private static Vec3d along(@Nullable Vec3d rail, Vec3d link, double magnitude) {
        Vec3d dir = link.normalize().scale(magnitude);
        if (rail == null) return dir;
        return rail.scale(dir.dotProduct(rail));
    }

    private static void softCollisionStep(World world, EntityMinecart a, EntityMinecart b, double length) {
        EntityMinecart[] carts = {a, b};
        Vec3d[] motion = new Vec3d[2], next = new Vec3d[2];
        for (int i = 0; i < 2; i++) {
            motion[i] = clamp(new Vec3d(carts[i].motionX, carts[i].motionY, carts[i].motionZ), 1);
            next[i] = carts[i].getPositionVector().add(motion[i]);
        }
        double futureStress = length - next[0].distanceTo(next[1]);
        if (Math.abs(futureStress) < 1e-6) return;
        for (int i = 0; i < 2; i++) {
            Vec3d link = next[1 - i].subtract(next[i]);
            Vec3d corr = clamp(along(railVec(world, carts[i], next[i]), link, -futureStress / 2), carts[i].getMaxCartSpeedOnRail());
            Vec3d m = clamp(motion[i].add(corr), carts[i].getMaxCartSpeedOnRail());
            carts[i].motionX = m.x;
            carts[i].motionY = m.y;
            carts[i].motionZ = m.z;
        }
    }

    private static void hardCollisionStep(World world, EntityMinecart a, EntityMinecart b, double length) {
        boolean first = true;
        for (int i : new int[]{0, 1, 0}) {
            EntityMinecart cart = i == 0 ? a : b, other = i == 0 ? b : a;
            double stress = length - cart.getDistance(other);
            if (Math.abs(stress) < 1 / 8D) continue;
            Vec3d link = other.getPositionVector().subtract(cart.getPositionVector());
            Vec3d corr = clamp(along(railVec(world, cart, cart.getPositionVector()), link, first ? -stress / 2 : -stress),
                    Math.min(1.75, cart.getMaxCartSpeedOnRail()));
            cart.setPosition(cart.posX + corr.x, cart.posY + corr.y, cart.posZ + corr.z);
            first = false;
        }
    }

    // ---- client sync: every 10 ticks, the coupled pairs by entity id ----
    private static void send(WorldServer world, List<EntityMinecart[]> pairs) {
        if (world.playerEntities.isEmpty()) return;
        int[] ids = new int[pairs.size() * 2];
        for (int i = 0; i < pairs.size(); i++) { ids[2 * i] = pairs.get(i)[0].getEntityId(); ids[2 * i + 1] = pairs.get(i)[1].getEntityId(); }
        CreateLegacyPacketManager.sendToDimension(CreateLegacyCPackets.COUPLINGS.create(ids), world.provider.getDimension());
    }

    public static void sync(WorldServer world) {
        List<EntityMinecart[]> pairs = new ArrayList<>();
        for (Entity e : world.loadedEntityList) {
            if (!(e instanceof EntityMinecart)) continue;
            EntityMinecart other = find(world, get((EntityMinecart) e, FRONT));
            if (other != null) pairs.add(new EntityMinecart[]{(EntityMinecart) e, other});
        }
        send(world, pairs);
    }

    /** for the Cart Assembler: is this cart part of a coupling? */
    public static boolean isCoupled(EntityMinecart cart) { return get(cart, FRONT) != null || get(cart, BACK) != null; }

}
