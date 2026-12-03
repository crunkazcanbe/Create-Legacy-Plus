package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tileentity.TileEntityFlywheel;
import nl.melonstudios.create.util.EnumRenderPart;

/** the whole wheel turned to its axis (Create's blockstate rotations) and spun by the eased angle */
@SideOnly(Side.CLIENT)
public class TESRFlywheel extends TESRKineticBase<TileEntityFlywheel> {
    @Override
    protected void render(TileEntityFlywheel te, float pt, float alpha) {
        EnumFacing.Axis axis = te.getState().getValue(BlockKineticRotatedPillarBase.AXIS);
        float x = axis == EnumFacing.Axis.Y ? 0 : 90, y = axis == EnumFacing.Axis.X ? 90 : axis == EnumFacing.Axis.Z ? 180 : 0;
        float d = te.angle - te.prevAngle;
        if (d > 180) d -= 360; else if (d < -180) d += 360;
        float a = te.prevAngle + d * pt;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(-y, 0, 1, 0);
        GlStateManager.rotate(-x, 1, 0, 0);
        GlStateManager.rotate(a, 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
        IBlockState s = BlockRender.byEnum(EnumRenderPart.FLYWHEEL);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(s), s);
        GlStateManager.popMatrix();
    }
}
