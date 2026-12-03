package nl.melonstudios.create.aeronautics.mixins;

import nl.melonstudios.create.aeronautics.AeroShips;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.valkyrienskies.mod.common.ships.ShipData;

/** a ship built out of another ship's blocks (swivel bearing rotor) is placed from the parent's pose (AeroShips) */
@Mixin(targets = "org.valkyrienskies.mod.common.ships.ship_world.WorldServerShipManager", remap = false)
public abstract class MixinWorldServerShipManager {
    @Inject(method = "preserveInfuserPlacementAfterCenterOfMassChange", at = @At("HEAD"), cancellable = true, remap = false)
    private static void create$placeSubShip(ShipData data, CallbackInfo ci) {
        if (AeroShips.placeSubShip(data)) ci.cancel();
    }
}
