package nl.melonstudios.create.mixins;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityTrackerEntry;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.Vec3d;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.util.ShipSpace;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pride: a contraption entity on a physics ship (a bearing's rotor on an airship) sits in the ship's far-away block
 * space, so vanilla never sends it to anyone. Measure the distance from where the ship really is.
 */
@Mixin(EntityTrackerEntry.class)
public class MixinEntityTrackerEntry {
    @Shadow @Final private Entity trackedEntity;
    @Shadow @Final private int range;
    @Shadow private int maxRange;
    @Shadow private boolean updatedPlayerVisibility;
    @Shadow public int updateCounter;

    /**
     * A ship-space entity never moves in its own coordinates, so vanilla re-checks who sees it only when a player
     * walks 4+ blocks. Re-check once a second: a client that re-watches a ship (after the ship flew out of its watch
     * range and back) gets the flaps / blades again without moving.
     */
    @Inject(method = "updatePlayerList", at = @At("HEAD"))
    private void create$recheckShipContraption(java.util.List<net.minecraft.entity.player.EntityPlayer> players, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (ShipSpace.hooks != null && this.trackedEntity instanceof EntityContraptionBase && this.updateCounter % 20 == 0)
            this.updatedPlayerVisibility = false;
    }

    @Inject(method = "isVisibleTo", at = @At("HEAD"), cancellable = true)
    private void create$shipContraptionVisible(EntityPlayerMP player, CallbackInfoReturnable<Boolean> cir) {
        ShipSpace.Hooks hooks = ShipSpace.hooks;
        if (hooks == null || !(this.trackedEntity instanceof EntityContraptionBase)) return;
        Entity e = this.trackedEntity;
        Vec3d w = hooks.toWorld(e.world, e.posX, e.posY, e.posZ);
        if (w == null) return;
        e.forceSpawn = true;                     // the player never "watches" the shipyard chunk itself
        int r = Math.min(this.range, this.maxRange);
        double dx = player.posX - w.x, dz = player.posZ - w.z;
        cir.setReturnValue(dx >= -r && dx <= r && dz >= -r && dz <= r && e.isSpectatedByPlayer(player) && hooks.watching(e, player));
    }
}
