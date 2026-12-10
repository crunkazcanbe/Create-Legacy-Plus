package nl.melonstudios.create.tesr.generator;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.generator.TileEntityCreativeMotor;

@SideOnly(Side.CLIENT)
public class TESRCreativeMotor extends TESRKineticBase<TileEntityCreativeMotor> {
    @Override
    protected void render(TileEntityCreativeMotor te, float pt, float alpha) {
        this.spinHalfShaft(te, te.getSpeed(), te.getRenderFacing(), pt);
        // Create's scroll value box: holding a wrench at the motor shows the speed on its back face
        net.minecraft.client.Minecraft mc = this.mc;
        if (mc.gameSettings.hideGUI || mc.objectMouseOver == null || !te.getPos().equals(mc.objectMouseOver.getBlockPos())) return;
        if (!nl.melonstudios.create.util.SubInteractionBox.Helper.basicScrollRequirements(mc.player.getHeldItemMainhand(), mc.player.isSneaking())) return;
        net.minecraft.util.EnumFacing b = te.getRenderFacing().getOpposite();
        String v = te.speed + " RPM";
        float x = 0.5F + b.getFrontOffsetX() * 0.51F, y = 0.5F + b.getFrontOffsetY() * 0.51F, z = 0.5F + b.getFrontOffsetZ() * 0.51F;
        float yaw = b == net.minecraft.util.EnumFacing.EAST ? 90 : b == net.minecraft.util.EnumFacing.SOUTH ? 180 : b == net.minecraft.util.EnumFacing.WEST ? -90 : 0;
        float pitch = b == net.minecraft.util.EnumFacing.UP ? 90 : b == net.minecraft.util.EnumFacing.DOWN ? -90 : 0;
        this.setLightmapDisabled(true);
        nl.melonstudios.create.tesr.TESRDistanceController.drawNumber(mc.fontRenderer, v, x, y + (b.getAxis() == net.minecraft.util.EnumFacing.Axis.Y ? 0 : 0.3F), z, yaw, pitch);
        nl.melonstudios.create.util.SubInteractionBox.renderPotentialInteractionBoxes(mc.objectMouseOver, te);
        this.setLightmapDisabled(false);
        net.minecraft.client.renderer.GlStateManager.color(1, 1, 1, 1);
        this.rebindTex();
    }
}
