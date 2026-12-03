package nl.melonstudios.create.aeronautics.mixins;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.aeronautics.AeroJoints;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

/** a swivel rotor put back into the world never copies its plate: it sits in the bearing's own place (AeroJoints) */
@Mixin(targets = "org.valkyrienskies.mod.common.ships.block_relocation.MoveBlocks", remap = false)
public abstract class MixinMoveBlocks {
    @Inject(method = "copyBlockToPos", at = @At("HEAD"), cancellable = true, remap = false)
    private static void create$skipSwivelPlate(World world, BlockPos oldPos, BlockPos newPos, PhysicsObject ship, CallbackInfo ci) {
        if (world.getBlockState(oldPos).getBlock() instanceof AeroJoints.SwivelPlate) ci.cancel();
    }
}
