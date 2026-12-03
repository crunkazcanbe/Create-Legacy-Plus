package nl.melonstudios.create.mixins;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.VboRenderList;
import net.minecraft.util.BlockRenderLayer;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.extensions.IExtensionChunkRenderContainer;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionRendering;
import nl.melonstudios.create.util.PerFrameDebugInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(VboRenderList.class)
public class MixinVboRenderList {
    @Inject(method = "renderChunkLayer", at = @At("HEAD"))
    public void renderChunkLayer(BlockRenderLayer layer, CallbackInfo ci) {
        Minecraft.getMinecraft().mcProfiler.startSection("contraptions");

        if (layer == BlockRenderLayer.SOLID) ContraptionRendering.collectContraptions(Minecraft.getMinecraft().world);

        List<EntityContraptionBase> entities = ContraptionRendering.getCollectedContraptions();
        synchronized (entities) {
            if (!entities.isEmpty()) {
                GlStateManager.pushMatrix();

                ((IExtensionChunkRenderContainer)this).create$resetPositionToZero();
                float pt = ContraptionRendering.pt();

                for (EntityContraptionBase entity : entities) {
                    Contraption contraption = entity.attachedContraption();

                    if (contraption != null && ContraptionRendering.available(contraption)) {
                        int[] list = ContraptionRendering.getListNoCreate(contraption);
                        if (list != null) {
                            GlStateManager.pushMatrix();

                            boolean onShip = nl.melonstudios.create.util.ShipSpace.beginRender(entity, pt);
                            entity.applyRenderTransforms(pt);
                            GlStateManager.callList(list[layer.ordinal()]);
                            if (onShip) nl.melonstudios.create.util.ShipSpace.endRender(entity);

                            GlStateManager.popMatrix();
                            PerFrameDebugInfo.contraptionsRendered[layer.ordinal()]++;
                        } else PerFrameDebugInfo.contraptionsSkipped[layer.ordinal()]++;
                    } else PerFrameDebugInfo.contraptionsSkipped[layer.ordinal()]++;
                }
                GlStateManager.popMatrix();
            }
        }

        Minecraft.getMinecraft().mcProfiler.endSection();
    }
}
