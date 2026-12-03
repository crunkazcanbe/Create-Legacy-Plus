package nl.melonstudios.create.network.cpacket;

import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketBuffer;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.event.MinecartCouplingsClient;
import nl.melonstudios.create.network.CPacketBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;

import javax.annotation.Nullable;

/** server -> client: the coupled minecart pairs of this dimension (entity ids), for drawing the couplings */
public class CPacketCouplings extends CPacketBase {
    @SideOnly(Side.CLIENT)
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data) {
        int n = Math.min(data.readVarInt(), 8192);
        int[] ids = new int[n];
        for (int i = 0; i < n; i++) ids[i] = data.readVarInt();
        Minecraft.getMinecraft().addScheduledTask(() -> MinecartCouplingsClient.pairs = ids);
        return null;
    }

    public FMLProxyPacket create(int[] ids) {
        PacketBuffer data = this.buf();
        int n = Math.min(ids.length, 8192) & ~1;
        data.writeVarInt(n);
        for (int i = 0; i < n; i++) data.writeVarInt(ids[i]);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
