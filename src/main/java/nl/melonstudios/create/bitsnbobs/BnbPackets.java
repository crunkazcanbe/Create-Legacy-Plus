package nl.melonstudios.create.bitsnbobs;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Chain drive packets (PlaceCogwheelChainPacket / WrenchCogwheelChainPacket from Create: Bits 'n' Bobs by
 * Industrialists of Create, MIT). Ids 100+ in CreateLegacyPacketManager.
 */
public final class BnbPackets {
    private BnbPackets() { }

    public static final PlaceChain PLACE_CHAIN = new PlaceChain();
    public static final WrenchChain WRENCH_CHAIN = new WrenchChain();
    public static final RideChain RIDE_CHAIN = new RideChain();
    public static final InsertCog INSERT_COG = new InsertCog();
    public static final IntValue INT_VALUE = new IntValue();
    public static final Suppress SUPPRESS = new Suppress();

    private static FMLProxyPacket pkt(PacketBuffer b) { return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL); }

    private static double maxReachSq() { return 3.0 * (ChainGeometry.maxBounds() + 10) * (ChainGeometry.maxBounds() + 10); }

    /** client -> server: the clicked cogs of a closed loop + which item pays for it */
    public static class PlaceChain extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            ChainType type = ChainType.values()[Math.floorMod(data.readByte(), ChainType.values().length)];
            Item item = Item.getItemById(data.readVarInt());
            int meta = data.readVarInt();
            int n = data.readVarInt();
            if (n < 2 || n > ChainGeometry.maxNodes()) return null;
            List<ChainNode> nodes = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                BlockPos p = data.readBlockPos();
                EnumFacing.Axis a = EnumFacing.Axis.values()[Math.floorMod(data.readByte(), 3)];
                byte f = data.readByte();
                nodes.add(new ChainNode(p, a, (f & 1) != 0, (f & 2) != 0, 0));
            }
            player.getServerWorld().addScheduledTask(() -> place(player, type, item, meta, nodes));
            return null;
        }

        private static void place(EntityPlayerMP player, ChainType type, Item item, int meta, List<ChainNode> nodes) {
            World w = player.world;
            if (item == null || ChainType.forItem(new ItemStack(item, 1, meta)) != type) return;
            if (nl.melonstudios.create.util.ShipSpace.distSq(player, nodes.get(0).pos) > maxReachSq()) return;
            Placement p = new Placement(nodes, type);
            if (p.missingNodes(w)) return;
            for (ChainNode c : nodes) if (!w.isBlockLoaded(c.pos)) return;
            // replay the client's clicks so the server checks every rule itself
            Placement check = new Placement(nodes.get(0), type);
            try {
                for (int i = 1; i < nodes.size(); i++) if (!check.tryAdd(w, nodes.get(i).pos)) return;
                if (!check.tryAdd(w, nodes.get(0).pos) || !check.tryCompleteLoop()) return;
            } catch (ChainException e) {
                return;
            }
            int cost = Placement.chainsRequiredInLoop(check.nodes);
            ItemStack kind = new ItemStack(item, 1, meta);
            boolean creative = player.capabilities.isCreativeMode;
            if (!creative && !CogChain.takeFromInventory(player, kind, cost, true)) return;
            List<ChainNode> path;
            try {
                path = ChainGeometry.buildChainPath(check.nodes);
            } catch (ChainException e) {
                return;
            }
            if (!creative) CogChain.takeFromInventory(player, kind, cost, false);
            ChainLink.place(w, check.nodes, new CogChain(path, type, item, meta), creative ? 0 : cost, creative);
        }

        public FMLProxyPacket create(Placement p, ItemStack paidWith) {
            PacketBuffer b = this.buf();
            b.writeByte(p.type.ordinal());
            b.writeVarInt(Item.getIdFromItem(paidWith.getItem()));
            b.writeVarInt(paidWith.getMetadata());
            b.writeVarInt(p.nodes.size());
            for (ChainNode n : p.nodes) {
                b.writeBlockPos(n.pos);
                b.writeByte(n.axis.ordinal());
                b.writeByte((n.large ? 1 : 0) | (n.smallOffset ? 2 : 0));
            }
            return pkt(b);
        }
    }

    /** client -> server: wrench used on a chain: take it off, items back to the player */
    public static class WrenchChain extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos pos = data.readBlockPos();
            player.getServerWorld().addScheduledTask(() -> wrench(player, pos));
            return null;
        }

        static void wrench(EntityPlayerMP player, BlockPos pos) {
            if (nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > maxReachSq() || !player.world.isBlockLoaded(pos)) return;
            ChainLink l = ChainLink.at(player.world, pos);
            if (l == null || !l.isPart()) return;
            ItemStack drops = l.destroyChain(false, true);
            if (!player.capabilities.isCreativeMode && !drops.isEmpty() && !player.inventory.addItemStackToInventory(drops))
                player.dropItem(drops, false);
        }

        public FMLProxyPacket create(BlockPos controller) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(controller);
            return pkt(b);
        }
    }

    /** client -> server: start riding a chain at a distance along it (CogwheelChainRidingPacket) */
    public static class RideChain extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos pos = data.readBlockPos();
            double dist = data.readDouble();
            player.getServerWorld().addScheduledTask(() -> {
                if (nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > maxReachSq()) return;
                ChainLink l = ChainLink.at(player.world, pos);
                if (l != null && l.isController()) ChainRide.start(player, pos, dist);
            });
            return null;
        }

        public FMLProxyPacket create(BlockPos controller, double dist) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(controller);
            b.writeDouble(dist);
            return pkt(b);
        }
    }

    /** client -> server: put the cogwheel in hand into a straight run of a chain (PartialEditCogwheelChainPacket) */
    public static class InsertCog extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos controller = data.readBlockPos();
            int startIndex = data.readVarInt();
            BlockPos at = data.readBlockPos();
            net.minecraft.util.EnumHand hand = data.readBoolean() ? net.minecraft.util.EnumHand.OFF_HAND : net.minecraft.util.EnumHand.MAIN_HAND;
            player.getServerWorld().addScheduledTask(() -> {
                try {
                    ChainLink.insert(player, controller, startIndex, at, hand);
                } catch (ChainException e) {
                    player.sendStatusMessage(e.text(), true);
                }
            });
            return null;
        }

        public FMLProxyPacket create(BlockPos controller, int startIndex, BlockPos at, net.minecraft.util.EnumHand hand) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(controller);
            b.writeVarInt(startIndex);
            b.writeBlockPos(at);
            b.writeBoolean(hand == net.minecraft.util.EnumHand.OFF_HAND);
            return pkt(b);
        }
    }

    /** client -> server: a dragged/picked number for a block (throttle lever power, ...) */
    public static class IntValue extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            BlockPos pos = data.readBlockPos();
            int value = data.readVarInt();
            player.getServerWorld().addScheduledTask(() -> {
                if (nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64 || !player.world.isBlockLoaded(pos)) return;
                net.minecraft.block.Block b = player.world.getBlockState(pos).getBlock();
                if (b instanceof IIntValueBlock) ((IIntValueBlock) b).setValue(player.world, pos, value);
            });
            return null;
        }

        public FMLProxyPacket create(BlockPos pos, int value) {
            PacketBuffer b = this.buf();
            b.writeBlockPos(pos);
            b.writeVarInt(value);
            return pkt(b);
        }
    }

    /** blocks a client can set a number on through {@link IntValue} */
    public interface IIntValueBlock {
        void setValue(World world, BlockPos pos, int value);
    }

    /**
     * client -> server: "the click you are about to get was mine" - sent before the use-on-block packet a cancelled
     * client RightClickBlock still produces, so the server does not also place / wrench / use the held item
     */
    public static class Suppress extends SPacketBase {
        static final java.util.Map<java.util.UUID, Long> UNTIL = new java.util.concurrent.ConcurrentHashMap<>();

        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            UNTIL.put(player.getUniqueID(), player.world.getTotalWorldTime() + 5);
            return null;
        }

        static boolean consume(net.minecraft.entity.player.EntityPlayer p) {
            Long t = UNTIL.remove(p.getUniqueID());
            return t != null && p.world.getTotalWorldTime() <= t;
        }

        public FMLProxyPacket create() { return pkt(this.buf()); }
    }
}
