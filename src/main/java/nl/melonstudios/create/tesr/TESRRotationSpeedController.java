package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.tileentity.TileEntityRotationSpeedController;
import nl.melonstudios.create.util.SubInteractionBox;

import java.util.Objects;

/** spinning shaft through the casing + the target rpm shown while you hold a wrench at it */
@SideOnly(Side.CLIENT)
public class TESRRotationSpeedController extends TESRKineticBase<TileEntityRotationSpeedController> {
    @Override
    protected void render(TileEntityRotationSpeedController te, float pt, float alpha) {
        EnumFacing.Axis axis = te.getState().getValue(BlockKineticRotatedPillarBase.AXIS);
        IBlockState shaft = axis == EnumFacing.Axis.X ? this.shaftX : axis == EnumFacing.Axis.Y ? this.shaftY : this.shaftZ;
        this.spinModel(te, pt, axis, this.mc.getBlockRendererDispatcher().getModelForState(shaft), shaft, 1.0F);
        Minecraft mc = this.mc;
        if (mc.gameSettings.hideGUI || mc.objectMouseOver == null) return;
        if (!SubInteractionBox.Helper.basicScrollRequirements(mc.player.getHeldItem(EnumHand.MAIN_HAND), mc.player.isSneaking())) return;
        if (!Objects.equals(mc.objectMouseOver.getBlockPos(), te.getPos())) return;
        String v = te.target + " RPM";
        this.setLightmapDisabled(true);
        TESRDistanceController.drawNumber(mc.fontRenderer, v, 0.5F, 0.5F, -0.01F, 0.0F, 0.0F);
        TESRDistanceController.drawNumber(mc.fontRenderer, v, 1.01F, 0.5F, 0.5F, 90.0F, 0.0F);
        TESRDistanceController.drawNumber(mc.fontRenderer, v, 0.5F, 0.5F, 1.01F, 180.0F, 0.0F);
        TESRDistanceController.drawNumber(mc.fontRenderer, v, -0.01F, 0.5F, 0.5F, -90.0F, 0.0F);
        SubInteractionBox.renderPotentialInteractionBoxes(mc.objectMouseOver, te);
        this.setLightmapDisabled(false);
        GlStateManager.color(1, 1, 1, 1);
        this.rebindTex();
    }
}
