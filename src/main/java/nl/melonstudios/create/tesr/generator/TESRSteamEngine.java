package nl.melonstudios.create.tesr.generator;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.block.BlockShaft;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.generator.TileEntitySteamEngine;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's SteamEngineRenderer (MIT) on 1.12 GL: piston slides, linkage swings, crank turns with the driven shaft. */
@SideOnly(Side.CLIENT)
public class TESRSteamEngine extends TESRKineticBase<TileEntitySteamEngine> {
    @Override
    protected void render(TileEntitySteamEngine te, float pt, float alpha) {
        EnumFacing facing = te.facing();
        EnumFacing.Axis axis = EnumFacing.Axis.Y;
        IBlockState shaft = te.getWorld().getBlockState(te.shaftPos());
        TileEntity ste = te.getWorld().getTileEntity(te.shaftPos());
        if (shaft.getBlock() instanceof BlockShaft) axis = shaft.getValue(BlockKineticRotatedPillarBase.AXIS);
        boolean roll90 = facing.getAxis().isHorizontal() && axis == EnumFacing.Axis.Y || facing.getAxis().isVertical() && axis == EnumFacing.Axis.Z;

        float deg = ste instanceof TileEntityKinetic ? this.calculateAngle((TileEntityKinetic) ste, axis, pt, 1.0F, true) : 0.0F;
        float angle = (float) Math.toRadians(deg);
        if (axis == EnumFacing.Axis.X || facing.getAxisDirection() == EnumFacing.AxisDirection.NEGATIVE) angle = -angle;

        float sin = (float) Math.sin(angle), cos = (float) Math.cos(angle);
        float piston = 6 / 16F * sin - (float) Math.sqrt(sq(14 / 16F) - sq(6 / 16F) * sq(cos));
        float distance = Math.abs(piston - 6 / 16F * sin);
        float angle2 = (float) Math.acos(Math.min(1, distance / (14 / 16F))) * (cos >= 0 ? 1F : -1F);

        GlStateManager.pushMatrix();
        this.orient(facing, roll90);
        GlStateManager.translate(0, piston + 20 / 16F, 0);
        this.draw(EnumRenderPart.ENGINE_PISTON);
        GlStateManager.popMatrix();

        GlStateManager.pushMatrix();
        this.orient(facing, roll90);
        GlStateManager.translate(0, 1 + piston + 20 / 16F, 0);
        GlStateManager.translate(0, 4 / 16F, 8 / 16F);
        GlStateManager.rotate((float) Math.toDegrees(angle2), 1, 0, 0);
        GlStateManager.translate(0, -4 / 16F, -8 / 16F);
        this.draw(EnumRenderPart.ENGINE_LINKAGE);
        GlStateManager.popMatrix();

        GlStateManager.pushMatrix();
        this.orient(facing, roll90);
        GlStateManager.translate(0, 2, 0);
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate((float) -Math.toDegrees(angle + Math.PI / 2), 1, 0, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
        this.draw(EnumRenderPart.ENGINE_CONNECTOR);
        GlStateManager.popMatrix();
    }

    private static float sq(float f) { return f * f; }

    /** Create's transformed(): model +Y points away from the tank */
    private void orient(EnumFacing facing, boolean roll90) {
        float h = 0;
        if (facing.getAxis().isHorizontal()) { h = facing.getHorizontalAngle(); if (facing.getAxis() == EnumFacing.Axis.X) h = -h; }
        float v = facing == EnumFacing.UP ? -90 : facing == EnumFacing.DOWN ? 90 : 0;
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(h, 0, 1, 0);
        GlStateManager.rotate(v + 90, 1, 0, 0);
        if (roll90) GlStateManager.rotate(-90, 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
    }

    private void draw(EnumRenderPart part) {
        IBlockState s = BlockRender.byEnum(part);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(s), s);
    }
}
