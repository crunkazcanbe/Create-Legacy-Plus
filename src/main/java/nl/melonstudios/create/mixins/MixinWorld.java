package nl.melonstudios.create.mixins;

import com.google.common.base.Predicate;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import nl.melonstudios.create.extensions.IExtensionWorld;
import nl.melonstudios.create.kinetics.contraption.ITileEntityWithContraption;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Mixin(World.class)
public abstract class MixinWorld implements IExtensionWorld {
    @Shadow
    @Nullable
    public abstract MapStorage getMapStorage();

    @Shadow
    public abstract <T extends Entity> List<T> getEntities(Class<? extends T> entityType, Predicate<? super T> filter);

    @Shadow
    public abstract void removeEntity(Entity entityIn);

    /** concurrent: Valkyrien Skies removes ship tile entities while another thread adds some (a 4.5 kt ship deletion
     *  crashed the server with a ConcurrentModificationException in removeIf below) */
    @Unique
    private final Set<ITileEntityWithContraption> create$contraptionTileEntities = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override
    public Set<ITileEntityWithContraption> create$getContraptionTileEntities() {
        return this.create$contraptionTileEntities;
    }

    @Inject(method = "addTileEntity", at = @At("RETURN"))
    public void addTileEntity(TileEntity tile, CallbackInfoReturnable<Boolean> cir) {
        if (tile instanceof ITileEntityWithContraption && cir.getReturnValue()) {
            this.create$contraptionTileEntities.add((ITileEntityWithContraption) tile);
        }
    }
    @Inject(method = "removeTileEntity", at = @At("RETURN"))
    public void removeTileEntity(BlockPos pos, CallbackInfo ci) {
        this.create$contraptionTileEntities.removeIf((tile) -> ((TileEntity)tile).getPos().equals(pos));
    }
}
