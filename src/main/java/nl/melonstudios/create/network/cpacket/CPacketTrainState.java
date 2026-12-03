package nl.melonstudios.create.network.cpacket;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.network.CPacketBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;

import javax.annotation.Nullable;

/** server -> client: a train's position along its track + speed/direction, for smooth motion */
public class CPacketTrainState extends CPacketBase {
    @SideOnly(Side.CLIENT)
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data) throws Throwable {
        int id = data.readVarInt();
        NBTTagCompound t = data.readCompoundTag();
        Minecraft.getMinecraft().addScheduledTask(() -> {
            if (Minecraft.getMinecraft().world == null || t == null) return;
            Entity e = Minecraft.getMinecraft().world.getEntityByID(id);
            if (e instanceof EntityContraptionTrain) ((EntityContraptionTrain) e).applyServerState(t);
        });
        return null;
    }

    public FMLProxyPacket create(int entityId, NBTTagCompound state) {
        PacketBuffer data = this.buf();
        data.writeVarInt(entityId);
        data.writeCompoundTag(state);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
