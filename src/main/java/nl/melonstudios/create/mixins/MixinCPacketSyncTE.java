package nl.melonstudios.create.mixins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.melonstudios.melonlib.network.nt.cpacket.CPacketSyncTE;
import com.melonstudios.melonlib.tileentity.ISyncedTE;
import io.netty.buffer.ByteBuf;
import nl.melonstudios.create.util.ClientTeSync;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * MelonLib applies tile-entity sync packets on the netty thread. Create's tiles then change lists the client thread
 * is reading (basin render crash) and a packet that lands on a tile that was just replaced reads the wrong bytes and
 * disconnects the player. Apply them on the client thread instead, and drop the ones that do not fit.
 */
@Mixin(value = CPacketSyncTE.class, remap = false)
public class MixinCPacketSyncTE {
    @WrapOperation(method = "handle", at = @At(value = "INVOKE",
            target = "Lcom/melonstudios/melonlib/tileentity/ISyncedTE;readPacket(Lio/netty/buffer/ByteBuf;)V"))
    private void create$readOnClientThread(ISyncedTE te, ByteBuf buf, Operation<Void> op) {
        ClientTeSync.readLater(te, buf);
    }
}
