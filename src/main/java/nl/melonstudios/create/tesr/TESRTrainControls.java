package nl.melonstudios.create.tesr;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.train.TileEntityTrainControls;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's ControlsRenderer: left lever = the driver's throttle (W ahead / S back), right lever = the train's speed */
public class TESRTrainControls extends TileEntitySpecialRenderer<TileEntityTrainControls> {
    @Override
    public void render(TileEntityTrainControls te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.train != null && te.train.contraption != null ? te.train.contraption.blocks.get(te.getPos()) : null;
        if (s == null) {
            if (te.getWorld() == null) return;                 // on a train before its first tick (no world, no train yet)
            s = te.getWorld().getBlockState(te.getPos());
        }
        if (s.getBlock() != BlockInit.TRAIN_CONTROLS) return;
        float[] lever = {te.prevThrottle + (te.throttle - te.prevThrottle) * pt, te.prevSpeed + (te.speed - te.prevSpeed) * pt};
        IBlockState part = BlockInit.RENDER.getDefaultState().withProperty(BlockRender.RENDER_PART, EnumRenderPart.CONTROLS_LEVER);
        Minecraft mc = Minecraft.getMinecraft();
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);   // registered straight into the renderer map: no dispatcher of its own
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y, z + 0.5);
        GlStateManager.rotate(-((s.getValue(BlockHorizontal.FACING).getHorizontalAngle() + 180) % 360), 0, 1, 0);   // = the blockstate's y
        GlStateManager.translate(-0.5, 0, -0.5);
        for (int i = 0; i < 2; i++) {
            // model rest angles: 45 (throttle) / 22.5 (speed) about x at (y 12, z 11)
            float a = i == 0 ? 45F + lever[0] * 35F : 22.5F + lever[1] * 35F;   // bigger = pushed away from the driver
            GlStateManager.pushMatrix();
            GlStateManager.translate(i * 6 / 16F, 12 / 16F, 11 / 16F);
            GlStateManager.rotate(a, 1, 0, 0);
            GlStateManager.translate(0, -12 / 16F, -11 / 16F);
            mc.getBlockRendererDispatcher().getBlockModelRenderer().renderModelBrightnessColor(mc.getBlockRendererDispatcher().getModelForState(part), 1F, 1F, 1F, 1F);
            GlStateManager.popMatrix();
        }
        GlStateManager.popMatrix();
    }
}
