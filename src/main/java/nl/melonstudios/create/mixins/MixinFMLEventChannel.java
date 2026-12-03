package nl.melonstudios.create.mixins;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraftforge.fml.common.network.FMLEventChannel;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import org.spongepowered.asm.mixin.Mixin;

/**
 * FMLEventChannel.sendX sets the shared FML_MESSAGETARGET + FML_MESSAGETARGETARGS channel attributes,
 * then writes. Two threads on the same channel (e.g. MelonLib's TileSyncFix on the server thread and
 * MelonLib's netty-thread reply to SPacketRequestSyncTE) interleave: target=TRACKING_POINT, args=player
 * -> "TRACKING_POINT expects a TargetPoint argument" -> client disconnected.
 * Making each send atomic per channel fixes every mod's FMLEventChannel (ours, MelonLib's, others).
 */
@Mixin(value = FMLEventChannel.class, remap = false)
public class MixinFMLEventChannel {
    @WrapMethod(method = "sendToAll")
    private void create$lockAll(FMLProxyPacket pkt, Operation<Void> op) {
        synchronized (this) { op.call(pkt); }
    }

    @WrapMethod(method = "sendTo")
    private void create$lockTo(FMLProxyPacket pkt, EntityPlayerMP player, Operation<Void> op) {
        synchronized (this) { op.call(pkt, player); }
    }

    @WrapMethod(method = "sendToAllAround")
    private void create$lockAround(FMLProxyPacket pkt, NetworkRegistry.TargetPoint point, Operation<Void> op) {
        synchronized (this) { op.call(pkt, point); }
    }

    @WrapMethod(method = "sendToAllTracking(Lnet/minecraftforge/fml/common/network/internal/FMLProxyPacket;Lnet/minecraftforge/fml/common/network/NetworkRegistry$TargetPoint;)V")
    private void create$lockTrackingPoint(FMLProxyPacket pkt, NetworkRegistry.TargetPoint point, Operation<Void> op) {
        synchronized (this) { op.call(pkt, point); }
    }

    @WrapMethod(method = "sendToAllTracking(Lnet/minecraftforge/fml/common/network/internal/FMLProxyPacket;Lnet/minecraft/entity/Entity;)V")
    private void create$lockTrackingEntity(FMLProxyPacket pkt, Entity entity, Operation<Void> op) {
        synchronized (this) { op.call(pkt, entity); }
    }

    @WrapMethod(method = "sendToDimension")
    private void create$lockDim(FMLProxyPacket pkt, int dim, Operation<Void> op) {
        synchronized (this) { op.call(pkt, dim); }
    }

    @WrapMethod(method = "sendToServer")
    private void create$lockServer(FMLProxyPacket pkt, Operation<Void> op) {
        synchronized (this) { op.call(pkt); }
    }
}
