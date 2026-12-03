package nl.melonstudios.create.tesr.generator;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.generator.TileEntityLargeWaterWheel;
import nl.melonstudios.create.util.EnumRenderPart;

/** the big wheel turned onto its axis and spun with the network */
@SideOnly(Side.CLIENT)
public class TESRLargeWaterWheel extends TESRKineticBase<TileEntityLargeWaterWheel> {
    @Override
    protected void render(TileEntityLargeWaterWheel te, float pt, float alpha) {
        EnumFacing.Axis axis = te.getState().getValue(BlockKineticRotatedPillarBase.AXIS);
        float x = axis == EnumFacing.Axis.Y ? 0 : 90, y = axis == EnumFacing.Axis.X ? 90 : axis == EnumFacing.Axis.Z ? 180 : 0;
        float a = this.calculateAngle(te, axis, pt, te.getSpeed());
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(-y, 0, 1, 0);
        GlStateManager.rotate(-x, 1, 0, 0);
        GlStateManager.rotate(axis == EnumFacing.Axis.Z ? -a : a, 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
        IBlockState s = BlockRender.byEnum(EnumRenderPart.LARGE_WATER_WHEEL);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(s), s);
        GlStateManager.popMatrix();
    }
}
