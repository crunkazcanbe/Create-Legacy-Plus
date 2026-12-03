package nl.melonstudios.create.tesr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumHand;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.actor.TileEntityCartAssembler;
import nl.melonstudios.create.util.RenderUtils;
import nl.melonstudios.create.util.SubInteractionBox;

import java.util.Objects;

/** Cart Assembler: while you aim a wrench at it, its movement mode (Create's scroll value box label) and the panels */
@SideOnly(Side.CLIENT)
public class TESRCartAssembler extends TileEntitySpecialRenderer<TileEntityCartAssembler> {
    @Override
    public void render(TileEntityCartAssembler te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.hideGUI || mc.objectMouseOver == null || !Objects.equals(mc.objectMouseOver.getBlockPos(), te.getPos())) return;
        if (!SubInteractionBox.Helper.basicScrollRequirements(mc.player.getHeldItem(EnumHand.MAIN_HAND), mc.player.isSneaking())) return;
        RenderUtils.prepare(x, y, z);
        this.setLightmapDisabled(true);
        String label = TileEntityCartAssembler.MODE_NAMES[Math.max(0, Math.min(2, te.mode))];
        TESRDistanceController.drawNumber(mc.fontRenderer, label, 0.5F, 1.25F, 0.5F, mc.getRenderManager().playerViewY, mc.getRenderManager().playerViewX);
        if (te.lastError != null)
            TESRDistanceController.drawNumber(mc.fontRenderer, "§c" + te.lastError, 0.5F, 1.45F, 0.5F, mc.getRenderManager().playerViewY, mc.getRenderManager().playerViewX);
        SubInteractionBox.renderPotentialInteractionBoxes(mc.objectMouseOver, te);
        this.setLightmapDisabled(false);
        GlStateManager.color(1, 1, 1, 1);
        RenderUtils.finish();
    }
}
