package nl.melonstudios.create.aeronautics.mixins;

import nl.melonstudios.create.aeronautics.AeroJoints;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.valkyrienskies.mod.common.ships.block_relocation.SpatialDetector;

/** which blocks VS takes into a new ship: honey glue regions and swivel bearing boundaries (AeroJoints.expansion) */
@Mixin(targets = "org.valkyrienskies.mod.common.ships.block_relocation.ShipSpawnDetector", remap = false)
public abstract class MixinShipSpawnDetector {
    @Inject(method = "isValidExpansion", at = @At("HEAD"), cancellable = true, remap = false)
    private void create$glueAndBounds(int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        SpatialDetector d = (SpatialDetector) (Object) this;
        Boolean r = AeroJoints.expansion(d.worldObj, d.firstBlock, x, y, z);
        if (r != null) cir.setReturnValue(r);
    }
}
