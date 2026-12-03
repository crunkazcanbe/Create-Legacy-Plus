package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockDeskBell;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tileentity.TileEntityDeskBell;
import nl.melonstudios.create.util.EntityLauncher;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's DeskBellRenderer on 1.12 GL: plunger dips, bell wobbles around while the ding fades */
@SideOnly(Side.CLIENT)
public class TESRDeskBell extends TESRBase<TileEntityDeskBell> {
    @Override
    public void render(TileEntityDeskBell te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockDeskBell)) return;
        float p = te.prevAnim + (te.anim - te.prevAnim) * pt;
        if (p < 0.004F && !s.getValue(BlockDeskBell.POWERED)) return;     // the block model shows the resting bell
        float f = (float) (1 - 4 * Math.pow(Math.max(p - 0.5, 0) - 0.5, 2));
        float f2 = (float) Math.pow(p, 1.25F);
        EnumFacing facing = s.getValue(BlockDeskBell.FACING);
        float vert = facing == EnumFacing.UP ? -90 : facing == EnumFacing.DOWN ? 90 : 0;
        this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 0.5, y + 0.5, z + 0.5);
        GlStateManager.rotate(EntityLauncher.horizontalAngle(facing), 0, 1, 0);
        GlStateManager.rotate(vert + 90, 1, 0, 0);
        GlStateManager.pushMatrix();
        GlStateManager.translate(-0.5, -0.5 + f * -0.75F / 16F, -0.5);
        this.draw(EnumRenderPart.DESK_BELL_PLUNGER);
        GlStateManager.popMatrix();
        float a = p * (float) Math.PI * 4 + te.offset;
        GlStateManager.rotate(f2 * 8 * (float) Math.sin(a), 1, 0, 0);
        GlStateManager.rotate(f2 * 8 * (float) Math.cos(a), 0, 0, 1);
        GlStateManager.scale(0.995F, 0.995F, 0.995F);
        GlStateManager.translate(-0.5, -0.5, -0.5);
        this.draw(EnumRenderPart.DESK_BELL_BELL);
        GlStateManager.popMatrix();
    }

    private void draw(EnumRenderPart part) {
        IBlockState st = BlockRender.byEnum(part);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(st), st);
    }
}
