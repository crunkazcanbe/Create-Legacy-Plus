package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tileentity.TileEntityCuckooClock;
import nl.melonstudios.create.util.EntityLauncher;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's CuckooClockRenderer on 1.12 GL: hands on the dial, doors swing to 135 degrees, the pig slides out. */
@SideOnly(Side.CLIENT)
public class TESRCuckooClock extends TESRKineticBase<TileEntityCuckooClock> {
    @Override
    protected void render(TileEntityCuckooClock te, float pt, float alpha) {
        EnumFacing f = te.getState().getValue(BlockKineticHorizontalBase.FACING);
        IBlockState half = this.halfShafts[f.getOpposite().getIndex()];
        this.spinModel(te, pt, f.getAxis(), this.mc.getBlockRendererDispatcher().getModelForState(half), half, 1.0F);
        float face = EntityLauncher.horizontalAngle(f.rotateYCCW());
        hand(EnumRenderPart.CUCKOO_HOUR_HAND, lerpAngle(te.prevHour, te.hourAngle, pt), face);
        hand(EnumRenderPart.CUCKOO_MINUTE_HAND, lerpAngle(te.prevMinute, te.minuteAngle, pt), face);
        float value = te.show < 0 ? -1 : te.prevShow < 0 ? te.show : te.prevShow + (te.show - te.prevShow) * pt;
        float angle = 0;
        if (value >= 0) for (int phase = 30; phase <= 60; phase += 15) {          // Create's door timing
            float local = value - phase;
            if (local < -5) continue;
            else if (local < 0) angle = lerp((value - (phase - 5)) / 5, 0, 135);
            else if (local < 5) angle = 135;
            else if (local < 10) angle = lerp((value - (phase + 5)) / 5, 135, 0);
        }
        door(EnumRenderPart.CUCKOO_LEFT_DOOR, angle, true, face);
        door(EnumRenderPart.CUCKOO_RIGHT_DOOR, angle, false, face);
        if (value >= 0) {
            GlStateManager.pushMatrix();
            this.facing(face);
            GlStateManager.translate(-(angle / 135F) / 2F + 10 / 16F, 0, 0);
            this.draw(EnumRenderPart.CUCKOO_PIG);
            GlStateManager.popMatrix();
        }
    }

    private static float lerp(float t, float a, float b) { t = MathHelper.clamp(t, 0, 1); return a + (b - a) * t; }

    private static float lerpAngle(float a, float b, float pt) { return a + MathHelper.wrapDegrees(b - a) * pt; }

    private void facing(float face) {
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(face, 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    private void hand(EnumRenderPart part, float angle, float face) {
        GlStateManager.pushMatrix();
        this.facing(face);
        GlStateManager.translate(2 / 16F, 6 / 16F, 8 / 16F);
        GlStateManager.rotate(angle, 1, 0, 0);
        GlStateManager.translate(-2 / 16F, -6 / 16F, -8 / 16F);
        this.draw(part);
        GlStateManager.popMatrix();
    }

    private void door(EnumRenderPart part, float angle, boolean left, float face) {
        GlStateManager.pushMatrix();
        this.facing(face);
        GlStateManager.translate(2 / 16F, 0, (left ? 6 : 10) / 16F);
        GlStateManager.rotate(angle * (left ? -1 : 1), 0, 1, 0);
        GlStateManager.translate(-2 / 16F, 0, -(left ? 6 : 10) / 16F);
        this.draw(part);
        GlStateManager.popMatrix();
    }

    private void draw(EnumRenderPart part) {
        IBlockState s = BlockRender.byEnum(part);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(s), s);
    }
}
