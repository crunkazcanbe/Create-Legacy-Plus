package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityRopePulley;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's AbstractPulleyRenderer on 1.12 GL: shaft, coil, and the rope/magnet down to the load while it runs */
@SideOnly(Side.CLIENT)
public class TESRRopePulley extends TESRKineticBase<TileEntityRopePulley> {
    @Override
    protected void render(TileEntityRopePulley te, float pt, float alpha) {
        EnumFacing f = te.getState().getValue(BlockKineticHorizontalBase.FACING);
        EnumFacing.Axis axis = f.rotateY().getAxis();
        IBlockState shaft = axis == EnumFacing.Axis.X ? this.shaftX : this.shaftZ;
        this.spinModel(te, pt, axis, this.mc.getBlockRendererDispatcher().getModelForState(shaft), shaft, 1.0F);
        GlStateManager.pushMatrix();
        if (axis == EnumFacing.Axis.X) {
            GlStateManager.translate(0.5, 0.5, 0.5);
            GlStateManager.rotate(90, 0, 1, 0);
            GlStateManager.translate(-0.5, -0.5, -0.5);
        }
        this.draw(EnumRenderPart.ROPE_COIL);
        GlStateManager.popMatrix();

        float offset = te.prevOffset + (te.offset - te.prevOffset) * pt;
        boolean running = te.running;
        if (running || offset == 0) this.at(offset > 0.25F ? EnumRenderPart.ROPE_MAGNET : EnumRenderPart.ROPE_HALF_MAGNET, offset);
        float frac = offset % 1;
        if (offset > 0.75F && (frac < 0.25F || frac > 0.75F)) this.at(EnumRenderPart.ROPE_HALF, frac > 0.75F ? frac - 1 : frac);
        if (!running) return;
        for (int i = 0; i < offset - 1.25F; i++) this.at(EnumRenderPart.ROPE, offset - i - 1);
    }

    /** Bits 'n' Bobs chain pulley swaps the coil / rope / magnet models */
    protected IBlockState partState(EnumRenderPart part) { return BlockRender.byEnum(part); }

    private void at(EnumRenderPart part, float offset) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, -offset, 0);
        this.draw(part);
        GlStateManager.popMatrix();
    }

    protected void draw(EnumRenderPart part) {
        IBlockState s = this.partState(part);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(s), s);
    }
}
