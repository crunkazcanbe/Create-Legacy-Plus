package nl.melonstudios.create.loconautics;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;

/** Loconautics port packets, ids 120+ in CreateLegacyPacketManager. */
public final class LocoPackets {
    private LocoPackets() { }

    public static final Keys KEYS = new Keys();
    public static final Click CLICK = new Click();

    /** client -> server: the driver's held keys (LocoState.KEY_*) */
    public static class Keys extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            int id = data.readVarInt(), keys = data.readByte() & 15;
            player.getServerWorld().addScheduledTask(() -> {
                Entity e = player.world.getEntityByID(id);
                // trust boundary: only someone sitting on that train may drive it
                if (e instanceof EntityContraptionTrain && ((EntityContraptionTrain) e).isRiding(player.getRidingEntity())) {
                    ((EntityContraptionTrain) e).loco.keys = keys;
                    ((EntityContraptionTrain) e).loco.keyAge = 0;
                }
            });
            return null;
        }

        public FMLProxyPacket create(int train, int keys) {
            PacketBuffer b = this.buf();
            b.writeVarInt(train);
            b.writeByte(keys);
            return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
        }
    }

    /** client -> server: right-clicked a cab block (coupler, handbrake) on a moving train */
    public static class Click extends SPacketBase {
        @Nullable
        @Override
        public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
            int id = data.readVarInt();
            BlockPos local = data.readBlockPos();
            player.getServerWorld().addScheduledTask(() -> {
                Entity e = player.world.getEntityByID(id);
                if (e instanceof EntityContraptionTrain && ((EntityContraptionTrain) e).contraption != null && player.getDistanceSq(e) < 24 * 24)
                    LocoTrains.click(player, (EntityContraptionTrain) e, local);
            });
            return null;
        }

        public FMLProxyPacket create(int train, BlockPos local) {
            PacketBuffer b = this.buf();
            b.writeVarInt(train);
            b.writeBlockPos(local);
            return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
        }
    }
}
