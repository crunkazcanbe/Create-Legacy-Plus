package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockAnalogLever;
import nl.melonstudios.create.tileentity.TileEntityPlacard;
import nl.melonstudios.create.util.EntityLauncher;

/** Create's PlacardRenderer on 1.12 GL: the item lies on the plate, blocks a bit bigger than flat items */
@SideOnly(Side.CLIENT)
public class TESRPlacard extends TileEntitySpecialRenderer<TileEntityPlacard> {
    @Override
    public void render(TileEntityPlacard te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        if (te.held.isEmpty()) return;
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockAnalogLever)) return;
        BlockAnalogLever.Face face = s.getValue(BlockAnalogLever.FACE);
        IBakedModel model = Minecraft.getMinecraft().getRenderItem().getItemModelWithOverrides(te.held, te.getWorld(), null);
        boolean blockItem = model.isGui3d();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
        GlStateManager.rotate((face == BlockAnalogLever.Face.CEILING ? 180 : 0) + 180 + EntityLauncher.horizontalAngle(s.getValue(BlockAnalogLever.FACING)), 0, 1, 0);
        GlStateManager.rotate(face == BlockAnalogLever.Face.CEILING ? -90 : face == BlockAnalogLever.Face.FLOOR ? 90 : 0, 1, 0, 0);
        GlStateManager.translate(0, 0, 4.5F / 16F);
        float sc = blockItem ? 0.5F : 0.375F;
        GlStateManager.scale(sc, sc, sc);
        RenderHelper.enableStandardItemLighting();
        Minecraft.getMinecraft().getRenderItem().renderItem(te.held, ItemCameraTransforms.TransformType.FIXED);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
    }
}
