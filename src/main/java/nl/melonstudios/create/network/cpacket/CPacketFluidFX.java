package nl.melonstudios.create.network.cpacket;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.network.CPacketBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;

import javax.annotation.Nullable;
import java.util.List;

/** server -> client: a pump moved this fluid; rim particles at these pipe-to-block connections (Create's FluidFX) */
public class CPacketFluidFX extends CPacketBase {
    @SideOnly(Side.CLIENT)
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data) throws Throwable {
        NBTTagCompound tag = data.readCompoundTag();
        int n = data.readVarInt();
        long[] pos = new long[n]; byte[] face = new byte[n]; boolean[] out = new boolean[n];
        for (int i = 0; i < n; i++) { pos[i] = data.readLong(); face[i] = data.readByte(); out[i] = data.readBoolean(); }
        Minecraft.getMinecraft().addScheduledTask(() -> {
            FluidStack fs = tag == null ? null : FluidStack.loadFluidStackFromNBT(tag);
            if (fs == null) return;
            for (int i = 0; i < n; i++)
                nl.melonstudios.create.client.FluidFX.rim(BlockPos.fromLong(pos[i]), EnumFacing.VALUES[face[i] % 6], fs, out[i]);
        });
        return null;
    }

    /** rims: {pipe pos, face index, 1 = fluid leaving the pipe} */
    public FMLProxyPacket create(FluidStack fs, List<long[]> rims) {
        PacketBuffer data = this.buf();
        data.writeCompoundTag(fs.writeToNBT(new NBTTagCompound()));
        data.writeVarInt(rims.size());
        for (long[] r : rims) { data.writeLong(r[0]); data.writeByte((int) r[1]); data.writeBoolean(r[2] != 0); }
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
