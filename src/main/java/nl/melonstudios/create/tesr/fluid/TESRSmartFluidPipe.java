package nl.melonstudios.create.tesr.fluid;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.fluid.BlockAxisPipe;
import nl.melonstudios.create.tileentity.fluid.TileEntitySmartFluidPipe;

/** shows the filter item on the Smart Fluid Pipe's filter window (top face, or east face of vertical pipes) */
@SideOnly(Side.CLIENT)
public class TESRSmartFluidPipe extends TileEntitySpecialRenderer<TileEntitySmartFluidPipe> {
    @Override
    public void render(TileEntitySmartFluidPipe te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        if (te.filter.isEmpty()) return;
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockAxisPipe)) return;
        boolean vertical = s.getValue(BlockAxisPipe.AXIS) == EnumFacing.Axis.Y;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
        if (vertical) {
            GlStateManager.translate(5.05 / 16.0, 0, 0);
            GlStateManager.rotate(90, 0, 1, 0);
        } else {
            GlStateManager.translate(0, 4.05 / 16.0, 0);
            GlStateManager.rotate(-90, 1, 0, 0);
            if (s.getValue(BlockAxisPipe.AXIS) == EnumFacing.Axis.Z) GlStateManager.rotate(90, 0, 0, 1);
        }
        GlStateManager.scale(0.3F, 0.3F, 0.3F);
        RenderHelper.enableStandardItemLighting();
        Minecraft.getMinecraft().getRenderItem().renderItem(te.filter, ItemCameraTransforms.TransformType.FIXED);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }
}
