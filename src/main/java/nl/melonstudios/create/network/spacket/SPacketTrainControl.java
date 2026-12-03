package nl.melonstudios.create.network.spacket;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;

/** client -> server: throttle (-1 brake/reverse, 0 coast, +1 go) from a driver sitting on a train with controls */
public class SPacketTrainControl extends SPacketBase {
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        int id = data.readVarInt();
        int throttle = Math.max(-1, Math.min(1, data.readByte()));
        player.getServerWorld().addScheduledTask(() -> {
            Entity e = player.world.getEntityByID(id);
            // trust boundary: only the player actually sitting on that train may drive it
            if (e instanceof EntityContraptionTrain && ((EntityContraptionTrain) e).isRiding(player.getRidingEntity()))
                ((EntityContraptionTrain) e).driverInput(throttle);
        });
        return null;
    }

    public FMLProxyPacket create(int trainId, int throttle) {
        PacketBuffer data = this.buf();
        data.writeVarInt(trainId);
        data.writeByte(throttle);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
