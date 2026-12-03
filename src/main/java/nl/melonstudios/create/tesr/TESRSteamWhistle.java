package nl.melonstudios.create.tesr;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.block.BlockSteamWhistle;
import nl.melonstudios.create.tileentity.TileEntitySteamWhistle;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's WhistleRenderer: the mouth lifts and wiggles while blowing. */
@SideOnly(Side.CLIENT)
public class TESRSteamWhistle extends TileEntitySpecialRenderer<TileEntitySteamWhistle> {
    @Override
    public void render(TileEntitySteamWhistle te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockSteamWhistle)) return;
        EnumRenderPart part = te.size == BlockSteamWhistle.Size.LARGE ? EnumRenderPart.WHISTLE_MOUTH_LARGE
                : te.size == BlockSteamWhistle.Size.MEDIUM ? EnumRenderPart.WHISTLE_MOUTH_MEDIUM : EnumRenderPart.WHISTLE_MOUTH_SMALL;
        float offset = te.prevWiggle + (te.wiggle - te.prevWiggle) * pt;
        if (offset > 0.5F) offset -= (float) Math.sin((te.getWorld().getTotalWorldTime() + pt) / 8F * 2 * Math.PI * (4 - te.size.ordinal())) / 16F;
        IBlockState m = BlockRender.byEnum(part);
        net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);   // registered without a dispatcher
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.translate(0.5, 0, 0.5);
        GlStateManager.rotate(-s.getValue(BlockHorizontal.FACING).getHorizontalAngle(), 0, 1, 0);
        GlStateManager.translate(-0.5, offset * 4 / 16F, -0.5);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        net.minecraft.client.Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                .renderModelBrightnessColor(m, net.minecraft.client.Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(m), 1.0F, 1, 1, 1);
        net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
        GlStateManager.popMatrix();
    }
}
