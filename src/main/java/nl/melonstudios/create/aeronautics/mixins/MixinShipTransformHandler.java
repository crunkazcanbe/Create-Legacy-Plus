package nl.melonstudios.create.aeronautics.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Tuple;
import net.minecraft.util.math.AxisAlignedBB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.valkyrienskies.mod.common.network.ShipTransformUpdateMessage;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.IPhysObjectWorld;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;

import java.util.Map;
import java.util.UUID;

/**
 * VS bug behind "the ship froze on my screen while it kept flying": the server sends every loaded ship's pose in one
 * packet, and the client handler RETURNS at the first ship it does not know (one loaded on the server but out of this
 * player's watch range), so every ship after it in the map never moves again on screen. Skip unknown ships instead.
 * (Runs merged into VS's handler class, so it may read the package-private field.)
 */
@Mixin(targets = "org.valkyrienskies.mod.common.network.ShipTransformUpdateMessage$Handler$1", remap = false)
public abstract class MixinShipTransformHandler {
    @Shadow @Final ShipTransformUpdateMessage val$message;

    @Inject(method = "run", at = @At("HEAD"), cancellable = true, remap = false)
    private void create$applyEveryShip(CallbackInfo ci) {
        ci.cancel();
        IPhysObjectWorld world = ValkyrienUtils.getPhysObjWorld(Minecraft.getMinecraft().world);
        if (world == null) return;
        for (Map.Entry<UUID, Tuple<ShipTransform, AxisAlignedBB>> e : this.val$message.shipTransforms.entrySet()) {
            PhysicsObject ship = world.getPhysObjectFromUUID(e.getKey());
            if (ship != null) ship.getTransformInterpolator().onNewTransformPacket(e.getValue().getFirst(), e.getValue().getSecond());
            else nl.melonstudios.create.aeronautics.AeroShips.skippedUnknownShip(e.getKey());
        }
    }
}
