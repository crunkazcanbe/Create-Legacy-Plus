package nl.melonstudios.create.network;

import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.bytes.Byte2ObjectArrayMap;
import it.unimi.dsi.fastutil.bytes.Byte2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ByteArrayMap;
import it.unimi.dsi.fastutil.objects.Object2ByteMap;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.PacketBuffer;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;

public class CreateLegacyPacketManager {
    public static final String CHANNEL = "create";
    public static FMLEventChannel bus;

    public static final Byte2ObjectMap<SPacketBase> handlersSPacket = new Byte2ObjectArrayMap<>();
    public static final Object2ByteMap<SPacketBase> idMapSPacket = new Object2ByteArrayMap<>();

    public static final Byte2ObjectMap<CPacketBase> handlersCPacket = new Byte2ObjectArrayMap<>();
    public static final Object2ByteMap<CPacketBase> idMapCPacket = new Object2ByteArrayMap<>();

    private static void register(SPacketBase handler, int id) {
        if (id < 0 || id > 255) throw new IllegalArgumentException("Invalid packet ID: " + id);
        handlersSPacket.put((byte) id, handler);
        idMapSPacket.put(handler, (byte) id);
    }
    private static void register(CPacketBase handler, int id) {
        if (id < 0 || id > 255) throw new IllegalArgumentException("Invalid packet ID: " + id);
        handlersCPacket.put((byte) id, handler);
        idMapCPacket.put(handler, (byte) id);
    }

    public static PacketBuffer pb(ByteBuf buf) {
        return buf instanceof PacketBuffer ? (PacketBuffer) buf : new PacketBuffer(buf);
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public void onPacketData(FMLNetworkEvent.ClientCustomPacketEvent event) {
        FMLProxyPacket packet = event.getPacket();
        PacketBuffer data = pb(packet.payload());
        byte type = data.readByte();
        CPacketBase handler = handlersCPacket.get(type);
        if (handler == null) {
            CreateLegacy.logger.error("Received unknown clientbound packet of ID #{}", Byte.toUnsignedInt(type));
        } else {
            try {
                FMLProxyPacket reply = handler.handle(data);
                if (reply != null) {
                    sendToServer(reply);
                    //event.setReply(reply);
                }
            } catch (Throwable e) {
                // log + drop: a throw here disconnects the player (e.g. a packet that lands before the client world exists)
                CreateLegacy.logger.error("Dropped clientbound packet of ID #{}", Byte.toUnsignedInt(type), e);
            }
        }
    }

    @SubscribeEvent
    public void onPacketData(FMLNetworkEvent.ServerCustomPacketEvent event) {
        FMLProxyPacket packet = event.getPacket();
        PacketBuffer data = pb(packet.payload());
        byte type = data.readByte();
        SPacketBase handler = handlersSPacket.get(type);
        if (handler == null) {
            CreateLegacy.logger.error("Received unknown serverbound packet of ID #{}");
        } else {
            try {
                EntityPlayerMP player = ((NetHandlerPlayServer) event.getHandler()).player;
                FMLProxyPacket reply = handler.handle(data, player);
                if (reply != null) {
                    sendTo(reply, player);
                    //event.setReply(reply);
                }
            } catch (Throwable e) {
                CreateLegacy.logger.error("Exception on serverbound packet of ID #{}", Byte.toUnsignedInt(type));
                throw new RuntimeException("Exception on serverbound packet of ID #" + Byte.toUnsignedInt(type), e);
            }
        }
    }

    public CreateLegacyPacketManager() {
        register(CreateLegacySPackets.SCROLL_INTERACTION, 0);
        register(CreateLegacySPackets.STOCK_ORDER, 1);
        register(CreateLegacySPackets.TRAIN_CONTROL, 2);
        register(CreateLegacySPackets.SCHEDULE_EDIT, 3);
        register(CreateLegacySPackets.SEQUENCER_CONFIG, 4);
        register(CreateLegacySPackets.LINKED_CONTROLLER, 5);
        register(CreateLegacyCPackets.STOCK_LIST, 0);
        register(CreateLegacyCPackets.TRAIN_STATE, 1);
        register(CreateLegacyCPackets.FLUID_FX, 3);
        register(CreateLegacySPackets.THRESHOLD_SWITCH, 20);   // redstone/minecart group
        register(CreateLegacyCPackets.COUPLINGS, 20);
        register(CreateLegacySPackets.SCHEMATIC, 40);   // schematics group
        // equipment group (nl.melonstudios.create.equipment)
        register(nl.melonstudios.create.equipment.EquipmentPackets.TOOLBOX_EQUIP, 60);
        register(nl.melonstudios.create.equipment.EquipmentPackets.TOOLBOX_DISPOSE, 61);
        register(nl.melonstudios.create.equipment.EquipmentPackets.SYMMETRY_CONFIG, 62);
        register(nl.melonstudios.create.equipment.EquipmentPackets.CLIPBOARD_EDIT, 63);
        register(nl.melonstudios.create.equipment.EquipmentPackets.EXTENDO_INTERACT, 64);
        register(nl.melonstudios.create.equipment.EquipmentPackets.TOOLBOX_DATA, 60);
        register(nl.melonstudios.create.equipment.EquipmentPackets.SYMMETRY_EFFECT, 61);
        // Legacy+ completion group (nl.melonstudios.create.legacyplus): settings screens + contraption-controls clicks
        register(nl.melonstudios.create.legacyplus.LPConfig.PACKET, 80);
        register(nl.melonstudios.create.bitsnbobs.BnbPackets.PLACE_CHAIN, 100);   // Bits 'n' Bobs group
        register(nl.melonstudios.create.bitsnbobs.BnbPackets.WRENCH_CHAIN, 101);
        register(nl.melonstudios.create.bitsnbobs.BnbPackets.RIDE_CHAIN, 102);
        register(nl.melonstudios.create.bitsnbobs.BnbPackets.INSERT_COG, 103);
        register(nl.melonstudios.create.bitsnbobs.BnbPackets.INT_VALUE, 104);
        register(nl.melonstudios.create.bitsnbobs.BnbPackets.SUPPRESS, 105);
        register(nl.melonstudios.create.loconautics.LocoPackets.KEYS, 120);   // Loconautics group
        register(nl.melonstudios.create.loconautics.LocoPackets.CLICK, 121);
        register(nl.melonstudios.create.relocate.RelocatePacket.INSTANCE, 140);   // train relocation + Creative Mover
        register(nl.melonstudios.create.aeronautics.AeroFinish.Packets.INSTANCE, 160);   // Aeronautics: Linked Typewriter
        register(nl.melonstudios.create.aeronautics.SimParity.Packet.INSTANCE, 161);     // Simulated: nameplate names
        register(nl.melonstudios.create.clockwork.CwParityMachines.Packet.INSTANCE, 162);        // Clockwork: combobulator settings
        register(nl.melonstudios.create.clockwork.CwParityMachines.CoatPacket.INSTANCE, 162);    // Clockwork: lubricant coats (client)
    }

    /** Server-side sends run on the server thread (netty-thread handler replies hop there); the
     *  per-channel atomicity that stops the TRACKING_POINT disconnect lives in MixinFMLEventChannel. */
    private static void onServerThread(FMLProxyPacket pkt, Runnable send) {
        if (pkt == null) return;
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        if (server != null && !server.isCallingFromMinecraftThread()) server.addScheduledTask(send);
        else send.run();
    }

    public static void sendToAll(FMLProxyPacket pkt) {
        onServerThread(pkt, () -> bus.sendToAll(pkt));
    }
    public static void sendTo(FMLProxyPacket pkt, EntityPlayerMP player) {
        onServerThread(pkt, () -> bus.sendTo(pkt, player));
    }
    public static void sendToAllAround(FMLProxyPacket pkt, NetworkRegistry.TargetPoint point) {
        onServerThread(pkt, () -> bus.sendToAllAround(pkt, point));
    }
    public static void sendToAllTracking(FMLProxyPacket pkt, NetworkRegistry.TargetPoint point) {
        onServerThread(pkt, () -> bus.sendToAllTracking(pkt, point));
    }
    public static void sendToAllTracking(FMLProxyPacket pkt, Entity entity) {
        onServerThread(pkt, () -> bus.sendToAllTracking(pkt, entity));
    }
    public static void sendToDimension(FMLProxyPacket pkt, int dimensionId) {
        onServerThread(pkt, () -> bus.sendToDimension(pkt, dimensionId));
    }
    public static void sendToServer(FMLProxyPacket pkt) {
        if (pkt != null) bus.sendToServer(pkt);
    }
}
