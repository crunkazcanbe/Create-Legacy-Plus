package nl.melonstudios.create.tesr.train;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.MathHelper;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.train.TileEntityBogey;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's small bogey: frame + two wheelsets 12/16 up, one block either side, origin 1.5 blocks under the centre. */
@SideOnly(Side.CLIENT)
public class TESRBogey extends TileEntitySpecialRenderer<TileEntityBogey> {
    @Override
    public void render(TileEntityBogey te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.getWorld() == null ? null : te.getWorld().getBlockState(te.getPos());
        EnumFacing.Axis axis = EnumFacing.Axis.Z;
        if (s != null && s.getBlock() instanceof nl.melonstudios.create.block.train.BlockBogey) axis = s.getValue(BlockTrack.AXIS);
        else if (te.getBlockType() instanceof nl.melonstudios.create.block.train.BlockBogey) axis = BlockInit.SMALL_BOGEY.getStateFromMeta(te.getBlockMetadata()).getValue(BlockTrack.AXIS);
        float angle = te.prevWheelAngle + (te.wheelAngle - te.prevWheelAngle) * pt;
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
        boolean hang = s != null && s.getBlock() instanceof nl.melonstudios.create.block.train.BlockBogey ? s.getValue(nl.melonstudios.create.block.train.BlockBogey.UPSIDE_DOWN)
                : te.getBlockType() instanceof nl.melonstudios.create.block.train.BlockBogey && (te.getBlockMetadata() & 2) != 0;
        te.applySwivel(pt, hang);                                    // swivel on curves, tilt on slopes
        if (hang) GlStateManager.rotate(180, 1, 0, 0);               // upside down: wheels up against the rail above
        if (axis == EnumFacing.Axis.X) GlStateManager.rotate(90, 0, 1, 0);
        GlStateManager.translate(0, -1.5 - 1 / 128F, 0);
        RenderHelper.disableStandardItemLighting();
        // Create Legacy+: the large bogey has bigger, slower-turning wheels further apart
        boolean large = (s != null ? s.getBlock() : te.getBlockType()) instanceof nl.melonstudios.create.block.train.BlockBogey
                && ((nl.melonstudios.create.block.train.BlockBogey) (s != null ? s.getBlock() : te.getBlockType())).large;
        if (large) { GlStateManager.pushMatrix(); GlStateManager.scale(1.25F, 1.0F, 1.6F); }
        draw(EnumRenderPart.BOGEY_FRAME);
        if (large) GlStateManager.popMatrix();
        for (int side : new int[]{1, -1}) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, large ? 1.0F : 12 / 16F, large ? side * 1.5F : side);
            GlStateManager.rotate(large ? angle / 1.6F : angle, 1, 0, 0);
            if (large) GlStateManager.scale(1.0F, 1.6F, 1.6F);   // bigger wheels, same gauge (x = the axle: tyres stay on the rail heads)
            draw(EnumRenderPart.BOGEY_WHEEL);
            GlStateManager.popMatrix();
        }
        RenderHelper.enableStandardItemLighting();
        GlStateManager.popMatrix();
    }

    private static void draw(EnumRenderPart part) {
        IBlockState m = BlockRender.byEnum(part);
        Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                .renderModelBrightnessColor(m, Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(m), 1.0F, 1, 1, 1);
    }
}
