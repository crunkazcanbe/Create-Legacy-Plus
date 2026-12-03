package nl.melonstudios.create.network.spacket;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.logistics.StockNetworks;
import nl.melonstudios.create.network.CreateLegacyCPackets;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/** client -> server: "send these to this address" from the Stock Ticker screen */
public class SPacketStockOrder extends SPacketBase {
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        BlockPos pos = data.readBlockPos();
        String address = data.readString(64);
        int n = Math.min(data.readVarInt(), 256);
        List<ItemStack> order = new ArrayList<>();
        try {
            for (int i = 0; i < n; i++) {
                ItemStack s = data.readItemStack();
                s.setCount(Math.max(0, Math.min(data.readVarInt(), 100000)));
                if (!s.isEmpty()) order.add(s);
            }
        } catch (java.io.IOException e) { return null; }
        player.getServerWorld().addScheduledTask(() -> {
            // trust boundary: only from a real ticker the player is standing at
            if (player.world.getBlockState(pos).getBlock() != BlockInit.STOCK_TICKER || nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64) return;
            String net = StockNetworks.signText(player.world, pos, "main");
            int sent = StockNetworks.order(player.world, net, address, order);
            player.sendStatusMessage(new TextComponentString(sent > 0 ? "Order sent: " + sent + " items to " + (address.isEmpty() ? "(no address)" : address) : "Nothing to send"), true);
            CreateLegacyPacketManager.sendTo(CreateLegacyCPackets.STOCK_LIST.create(pos, net, StockNetworks.stock(player.world, net)), player);
        });
        return null;
    }

    public FMLProxyPacket create(BlockPos pos, String address, List<ItemStack> order) {
        PacketBuffer data = this.buf();
        data.writeBlockPos(pos);
        data.writeString(address.length() > 64 ? address.substring(0, 64) : address);
        data.writeVarInt(order.size());
        for (ItemStack s : order) {
            ItemStack one = s.copy(); int c = one.getCount(); one.setCount(1);
            data.writeItemStack(one); data.writeVarInt(c);
        }
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
