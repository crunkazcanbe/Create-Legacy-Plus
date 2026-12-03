package nl.melonstudios.create.network.cpacket;

import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.gui.GuiStockTicker;
import nl.melonstudios.create.network.CPacketBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** server -> client: the ticker's network stock; opens (or refreshes) the order screen */
public class CPacketStockList extends CPacketBase {
    @SideOnly(Side.CLIENT)
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data) throws Throwable {
        BlockPos pos = data.readBlockPos();
        String net = data.readString(64);
        int n = data.readVarInt();
        List<ItemStack> stock = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            ItemStack s = data.readItemStack();
            s.setCount(data.readVarInt());
            stock.add(s);
        }
        Minecraft.getMinecraft().addScheduledTask(() -> GuiStockTicker.open(pos, net, stock));
        return null;
    }

    public FMLProxyPacket create(BlockPos pos, String network, List<ItemStack> stock) {
        PacketBuffer data = this.buf();
        data.writeBlockPos(pos);
        data.writeString(network.length() > 64 ? network.substring(0, 64) : network);
        int n = Math.min(stock.size(), 2048);
        data.writeVarInt(n);
        for (int i = 0; i < n; i++) {
            ItemStack one = stock.get(i).copy();
            int count = one.getCount();
            one.setCount(1);
            data.writeItemStack(one);
            data.writeVarInt(count);
        }
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
