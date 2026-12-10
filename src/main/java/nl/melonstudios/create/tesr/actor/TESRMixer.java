package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityMixer;
import nl.melonstudios.create.util.EnumRenderPart;
import nl.melonstudios.create.util.Utils;

@SideOnly(Side.CLIENT)
public class TESRMixer extends TESRKineticBase<TileEntityMixer> {
    @Override
    protected void render(TileEntityMixer te, float pt, float alpha) {
        this.spinShaftlessCog(te, te.getSpeed(), EnumFacing.Axis.Y, pt);

        // Create's MechanicalMixerBlockEntity.getRenderedHeadOffset: 0..1 block of travel + 7/16 rest offset
        float lowering = Utils.clampedLerp(pt, te.loweringOld, te.lowering) * -0.05F - 7 / 16F;
        GlStateManager.translate(0.0F, lowering, 0.0F);
        {
            // Create's mixer pole + head live in the mixer's own block space and slide down up to one block into the basin
            IBlockState state = BlockRender.byEnum(EnumRenderPart.MIXER_POLE);
            IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(state);
            this.renderBakedModel(1.0F, model, state);
        }
        {
            IBlockState state = BlockRender.byEnum(EnumRenderPart.WHISK);
            IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(state);
            this.spinModel(te, pt, EnumFacing.Axis.Y, model, state, te.lowering == 20 ? 4.0F : 1.0F);
        }
    }
}
