package nl.melonstudios.create.network.spacket;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;
import nl.melonstudios.create.tileentity.redstone.TileEntityThresholdSwitch;

import javax.annotation.Nullable;

/** client -> server: Threshold Switch screen settings (Create's ConfigureThresholdSwitchPacket, MIT) */
public class SPacketThresholdSwitch extends SPacketBase {
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        BlockPos pos = data.readBlockPos();
        int offBelow = Math.max(0, data.readVarInt()), onAbove = Math.max(0, data.readVarInt());
        boolean invert = data.readBoolean(), stacks = data.readBoolean();
        player.getServerWorld().addScheduledTask(() -> {
            if (nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64) return;
            TileEntity te = player.world.getTileEntity(pos);
            if (te instanceof TileEntityThresholdSwitch) ((TileEntityThresholdSwitch) te).configure(offBelow, onAbove, invert, stacks);
        });
        return null;
    }

    public FMLProxyPacket create(BlockPos pos, int offBelow, int onAbove, boolean invert, boolean stacks) {
        PacketBuffer data = this.buf();
        data.writeBlockPos(pos);
        data.writeVarInt(Math.max(0, offBelow));
        data.writeVarInt(Math.max(0, onAbove));
        data.writeBoolean(invert);
        data.writeBoolean(stacks);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
