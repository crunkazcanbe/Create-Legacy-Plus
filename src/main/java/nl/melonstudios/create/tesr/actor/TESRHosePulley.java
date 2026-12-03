package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityHosePulley;
import nl.melonstudios.create.util.EnumRenderPart;

/** spinning hose coil + the hose hanging down to its magnet tip */
@SideOnly(Side.CLIENT)
public class TESRHosePulley extends TESRKineticBase<TileEntityHosePulley> {
    @Override
    protected void render(TileEntityHosePulley te, float pt, float alpha) {
        EnumFacing f = te.getState().getValue(BlockKineticHorizontalBase.FACING);
        EnumFacing.Axis axis = f.rotateY().getAxis();
        IBlockState shaft = axis == EnumFacing.Axis.X ? this.shaftX : this.shaftZ;
        IBlockState half = this.halfShafts[f.rotateY().getIndex()];
        this.spinModel(te, pt, axis, this.mc.getBlockRendererDispatcher().getModelForState(half), half, 1.0F);
        IBlockState coil = BlockRender.byEnum(EnumRenderPart.HOSE_COIL);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(-f.getHorizontalAngle() + 180, 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(coil), coil);
        GlStateManager.popMatrix();
        float off = te.prevOffset + (te.offset - te.prevOffset) * pt;
        IBlockState rope = BlockRender.byEnum(EnumRenderPart.HOSE_ROPE), magnet = BlockRender.byEnum(EnumRenderPart.HOSE_PULLEY_MAGNET);
        for (int i = 1; i < off; i++) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, -i, 0);
            this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(rope), rope);
            GlStateManager.popMatrix();
        }
        if (off > 0.05F) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, -off, 0);
            this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(magnet), magnet);
            GlStateManager.popMatrix();
        }
    }
}
