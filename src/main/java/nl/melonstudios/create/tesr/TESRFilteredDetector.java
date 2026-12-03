package nl.melonstudios.create.tesr;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.redstone.TileEntityFilteredDetector;
import nl.melonstudios.create.util.RenderUtils;
import nl.melonstudios.create.util.SubInteractionBox;

/** filter item lying flat on each filter slot of a Smart Observer / Threshold Switch (Create's FilteringRenderer) */
@SideOnly(Side.CLIENT)
public class TESRFilteredDetector extends TileEntitySpecialRenderer<TileEntityFilteredDetector> {
    @Override
    public void render(TileEntityFilteredDetector te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        if (x * x + y * y + z * z > 1024) return;
        Minecraft mc = Minecraft.getMinecraft();
        RenderUtils.prepare(x, y, z);
        ItemStack stack = te.filter != null ? te.filter.getRenderItem() : ItemStack.EMPTY;
        if (!stack.isEmpty()) {
            this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
            RenderHelper.enableStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            for (EnumFacing side : te.slotSides()) {
                GlStateManager.pushMatrix();
                GlStateManager.translate(0.5 + side.getFrontOffsetX() * 0.505, 0.5 + side.getFrontOffsetY() * 0.505, 0.5 + side.getFrontOffsetZ() * 0.505);
                if (side.getAxis() == EnumFacing.Axis.Y) GlStateManager.rotate(side == EnumFacing.UP ? -90F : 90F, 1F, 0F, 0F);
                else GlStateManager.rotate(-side.getHorizontalAngle(), 0F, 1F, 0F);
                GlStateManager.scale(0.3F, 0.3F, 0.02F);
                mc.getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.GUI);
                GlStateManager.popMatrix();
            }
            GlStateManager.disableRescaleNormal();
            RenderHelper.disableStandardItemLighting();
        }
        if (mc.objectMouseOver != null) SubInteractionBox.renderPotentialInteractionBoxes(mc.objectMouseOver, te);
        RenderUtils.finish();
    }
}
