package nl.melonstudios.create.network.spacket;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;
import nl.melonstudios.create.tileentity.TileEntitySequencedGearshift;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** client -> server: the 1-5 steps typed into a Sequenced Gearshift */
public class SPacketSequencerConfig extends SPacketBase {
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        BlockPos pos = data.readBlockPos();
        int n = Math.min(5, data.readVarInt());
        List<TileEntitySequencedGearshift.Instruction> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int t = Math.max(0, Math.min(4, data.readVarInt()));
            int v = data.readVarInt(), m = data.readVarInt() & 3;
            v = Math.max(t == 3 || t == 4 ? 0 : 1, Math.min(TileEntitySequencedGearshift.MAX[t], v));   // trust boundary: clamp like Create
            list.add(new TileEntitySequencedGearshift.Instruction(TileEntitySequencedGearshift.Type.values()[t], v, m));
        }
        player.getServerWorld().addScheduledTask(() -> {
            if (nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64) return;
            TileEntity te = player.world.getTileEntity(pos);
            if (te instanceof TileEntitySequencedGearshift) ((TileEntitySequencedGearshift) te).setInstructions(list);
        });
        return null;
    }

    public FMLProxyPacket create(BlockPos pos, List<TileEntitySequencedGearshift.Instruction> list) {
        PacketBuffer data = this.buf();
        data.writeBlockPos(pos);
        data.writeVarInt(list.size());
        for (TileEntitySequencedGearshift.Instruction in : list) { data.writeVarInt(in.type.ordinal()); data.writeVarInt(in.value); data.writeVarInt(in.modifier); }
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
