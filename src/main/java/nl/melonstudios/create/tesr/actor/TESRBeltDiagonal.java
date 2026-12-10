package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.actor.BlockBeltDiagonal;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltDiagonal;
import nl.melonstudios.create.util.RenderUtils;
import org.lwjgl.opengl.GL11;

/**
 * Create's sloped belt: the flat belt's scrolling top and bottom strips, tilted 45 degrees about the block centre and
 * stretched by sqrt 2 so consecutive segments meet; items ride 0.35 above the belt's centre line, tilted with it.
 * (Casing is baked into the chunk model by the blockstate.)
 */
@SideOnly(Side.CLIENT)
public class TESRBeltDiagonal extends TESRBeltBase<TileEntityBeltDiagonal> {
    private static final float SQRT2 = (float) Math.sqrt(2);

    @Override
    protected void render(TileEntityBeltDiagonal te, float pt, float alpha) {
        super.render(te, pt, alpha);
        IBlockState state = te.getState();
        if (!(state.getBlock() instanceof BlockBeltDiagonal)) return;
        boolean x = state.getValue(BlockBeltDiagonal.AXIS) == EnumFacing.Axis.X;

        RenderUtils.prepare(0, 0, 0);
        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.translate(0.5, 0.5, 0.5);
        this.tilt(te);
        GlStateManager.scale(x ? SQRT2 : 1, 1, x ? 1 : SQRT2);
        GlStateManager.translate(-0.5, -0.5, -0.5);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buf = tessellator.getBuffer();
        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
        TextureAtlasSprite sprite = this.mc.getTextureMapBlocks()
                .getAtlasSprite("create:block/belt_scroll" + (te.color != null ? "_" + te.color.getDyeColorName() : ""));
        TextureAtlasSprite side = this.mc.getTextureMapBlocks().getAtlasSprite("create:block/belt");
        int brightness = te.glowing ? 0xF000F0 : this.getWorld().getCombinedLight(te.getPos().up(), 0);
        int l1 = brightness >> 0x10 & 0xFFFF, l2 = brightness & 0xFFFF;
        double scroll = (te.getSpeed() / 480.0) * this.getAdjustedTime(pt);
        scroll -= Math.floor(scroll);
        double ascroll = (te.getSpeed() / -480.0) * this.getAdjustedTime(pt);
        ascroll -= Math.floor(ascroll);
        // same four strips as a flat middle segment (TESRBeltStraight)
        if (x) {
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0, 0.25, 0.0625, 1.0, 0.5, 0.875, EnumFacing.UP, 255, 255, 255, 255, l1, l2, ascroll, true, false);
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0, 0.75 - 0.125, 0.0625, 1.0, 0.125, 0.875, EnumFacing.DOWN, 255, 255, 255, 255, l1, l2, scroll, true, false);
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0, 0.25, 0.0625, 1.0, 0.5, 0.875, EnumFacing.DOWN, 255, 255, 255, 255, l1, l2, ascroll, true, false);
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0, 0.25, 0.0625, 1.0, 0.125, 0.875, EnumFacing.UP, 255, 255, 255, 255, l1, l2, scroll, true, false);
            // the belt's two edges (a flat segment gets these from its block model)
            RenderUtils.renderScrollingQuad(buf, side, 0.0, 0.25, 0.0625, 1.0, 0.5, 0.0, EnumFacing.NORTH, 255, 255, 255, 255, l1, l2, 0, true, false);
            RenderUtils.renderScrollingQuad(buf, side, 0.0, 0.25, 0.9375, 1.0, 0.5, 0.0, EnumFacing.SOUTH, 255, 255, 255, 255, l1, l2, 0, true, false);
        } else {
            RenderUtils.renderScrollingQuad(buf, side, 0.0625, 0.25, 0.0, 0.0, 0.5, 1.0, EnumFacing.WEST, 255, 255, 255, 255, l1, l2, 0, false, false);
            RenderUtils.renderScrollingQuad(buf, side, 0.9375, 0.25, 0.0, 0.0, 0.5, 1.0, EnumFacing.EAST, 255, 255, 255, 255, l1, l2, 0, false, false);
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0625, 0.25, 0.0, 0.875, 0.5, 1.0, EnumFacing.UP, 255, 255, 255, 255, l1, l2, ascroll, false, false);
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0625, 0.75 - 0.125, 0.0, 0.875, 0.125, 1.0, EnumFacing.DOWN, 255, 255, 255, 255, l1, l2, ascroll, false, false);
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0625, 0.25, 0.0, 0.875, 0.5, 1.0, EnumFacing.DOWN, 255, 255, 255, 255, l1, l2, scroll, false, false);
            RenderUtils.renderScrollingQuad(buf, sprite, 0.0625, 0.25, 0.0, 0.875, 0.125, 1.0, EnumFacing.UP, 255, 255, 255, 255, l1, l2, scroll, false, false);
        }
        tessellator.draw();
        RenderUtils.finish();
        GlStateManager.enableAlpha();
    }

    /** rotate so +axis climbs (ascending) or falls by 45 degrees */
    private void tilt(TileEntityBeltDiagonal te) {
        IBlockState s = te.getState();
        float a = 45 * te.slope();
        if (s.getValue(BlockBeltDiagonal.AXIS) == EnumFacing.Axis.X) GlStateManager.rotate(a, 0, 0, 1);
        else GlStateManager.rotate(-a, 1, 0, 0);
    }

    @Override
    protected void itemOnBelt(TileEntityBeltDiagonal te, double pos) {
        // the flat lane height is 0.75; on a slope the belt's top face is 0.35 above the centre line, rising with pos
        GlStateManager.translate(0, -0.75 + 0.5 + 0.354 + te.slope() * pos, 0);
        this.tilt(te);
    }
}
