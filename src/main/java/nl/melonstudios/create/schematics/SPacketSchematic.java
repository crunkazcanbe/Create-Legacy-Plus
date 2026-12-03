package nl.melonstudios.create.schematics;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;

/**
 * client -> server, one packet for Create's SchematicUploadPacket (begin / write / finish), SchematicSyncPacket and
 * SchematicPlacePacket (MIT, simibubi/Create).
 */
public class SPacketSchematic extends SPacketBase {
    private static final int BEGIN = 0, WRITE = 1, FINISH = 2, SYNC = 3, PLACE = 4;

    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        int op = data.readByte();
        switch (op) {
            case BEGIN: {
                String name = data.readString(256);
                long size = data.readLong();
                player.getServerWorld().addScheduledTask(() -> ServerSchematicLoader.begin(player, name, size));
                break;
            }
            case WRITE: {
                String name = data.readString(256);
                byte[] bytes = data.readByteArray(ServerSchematicLoader.MAX_PACKET_SIZE + 1);
                player.getServerWorld().addScheduledTask(() -> ServerSchematicLoader.write(player, name, bytes));
                break;
            }
            case FINISH: {
                String name = data.readString(256);
                player.getServerWorld().addScheduledTask(() -> ServerSchematicLoader.finish(player, name));
                break;
            }
            case SYNC: {
                int slot = data.readByte();
                boolean deployed = data.readBoolean();
                BlockPos anchor = data.readBlockPos();
                Rotation rot = Rotation.values()[Math.floorMod(data.readByte(), 4)];
                Mirror mirror = Mirror.values()[Math.floorMod(data.readByte(), 3)];
                player.getServerWorld().addScheduledTask(() -> ServerSchematicLoader.sync(player, slot, deployed, anchor, rot, mirror));
                break;
            }
            case PLACE: {
                int slot = data.readByte();
                player.getServerWorld().addScheduledTask(() -> ServerSchematicLoader.placeInstantly(player, slot));
                break;
            }
            default:
        }
        return null;
    }

    private PacketBuffer op(int op) {
        PacketBuffer b = this.buf();
        b.writeByte(op);
        return b;
    }

    private static FMLProxyPacket wrap(PacketBuffer b) { return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL); }

    public FMLProxyPacket begin(String name, long size) { PacketBuffer b = op(BEGIN); b.writeString(name); b.writeLong(size); return wrap(b); }
    public FMLProxyPacket write(String name, byte[] data) { PacketBuffer b = op(WRITE); b.writeString(name); b.writeByteArray(data); return wrap(b); }
    public FMLProxyPacket finish(String name) { PacketBuffer b = op(FINISH); b.writeString(name); return wrap(b); }
    public FMLProxyPacket place(int slot) { PacketBuffer b = op(PLACE); b.writeByte(slot); return wrap(b); }

    public FMLProxyPacket sync(int slot, boolean deployed, BlockPos anchor, Rotation rot, Mirror mirror) {
        PacketBuffer b = op(SYNC);
        b.writeByte(slot);
        b.writeBoolean(deployed);
        b.writeBlockPos(anchor);
        b.writeByte(rot.ordinal());
        b.writeByte(mirror.ordinal());
        return wrap(b);
    }
}
