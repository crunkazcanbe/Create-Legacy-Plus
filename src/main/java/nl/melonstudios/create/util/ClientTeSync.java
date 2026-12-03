package nl.melonstudios.create.util;

import com.melonstudios.melonlib.tileentity.ISyncedTE;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.tileentity.TileEntity;
import nl.melonstudios.create.CreateLegacy;

/** see MixinCPacketSyncTE */
public final class ClientTeSync {
    private ClientTeSync() {}

    public static void readLater(ISyncedTE te, ByteBuf buf) {
        final ByteBuf copy = Unpooled.copiedBuffer(buf);
        buf.skipBytes(buf.readableBytes());
        Minecraft.getMinecraft().addScheduledTask(() -> {
            TileEntity tile = te.self_ISyncedTE();
            if (tile.isInvalid() || tile.getWorld() == null || tile.getWorld().getTileEntity(tile.getPos()) != tile) return;
            try {
                te.readPacket(copy);
            } catch (Throwable t) {
                CreateLegacy.logger.warn("Skipped a sync packet for {} at {} that did not fit ({})", tile.getClass().getSimpleName(), tile.getPos(), t.toString());
            }
        });
    }
}
