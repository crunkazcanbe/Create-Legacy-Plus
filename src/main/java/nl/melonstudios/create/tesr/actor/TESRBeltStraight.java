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
import nl.melonstudios.create.block.actor.BlockBeltStraight;
import nl.melonstudios.create.block.state.EnumBeltPart;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltStraight;
import nl.melonstudios.create.util.RenderUtils;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class TESRBeltStraight extends TESRBeltBase<TileEntityBeltStraight> {
    public TESRBeltStraight() {
        super();
    }

    @Override
    protected void render(TileEntityBeltStraight te, float pt, float alpha) {
        super.render(te, pt, alpha);

        RenderUtils.prepare(0, 0, 0);

        IBlockState state = te.getState();
        EnumBeltPart part = state.getValue(BlockBeltStraight.PART);

        GlStateManager.disableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.enableTexture2D();
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder renderer = tessellator.getBuffer();
        renderer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);

        TextureAtlasSprite sprite = this.mc.getTextureMapBlocks()
                .getAtlasSprite("create:block/belt_scroll" + (te.color != null ? "_" + te.color.getDyeColorName() : ""));

        final int r = 255;
        final int g = 255;
        final int b = 255;
        
        int brightness = te.glowing ? 0xF000F0 : this.getWorld().getCombinedLight(te.getPos(), 0);   // Bits 'n' Bobs glowing belts
        int l1 = brightness >> 0x10 & 0xFFFF;
        int l2 = brightness & 0xFFFF;

        double scroll = ((te.getSpeed() / 480.0) * (this.getAdjustedTime(pt)));
        scroll = scroll - Math.floor(scroll);
        if (scroll < 0) scroll += 1;

        double ascroll = ((te.getSpeed() / -480.0) * (this.getAdjustedTime(pt)));
        ascroll = ascroll - Math.floor(ascroll);
        if (ascroll < 0) ascroll += 1;

        if (state.getValue(BlockBeltStraight.VERTICAL)) {
            if (state.getValue(BlockBeltStraight.AXIS) == EnumFacing.Axis.X) {
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.25, 0.0, 0.0625, 0.5, 1.0, 0.875, EnumFacing.EAST,
                        r, g, b, 255, l1, l2,
                        scroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.75-0.125, 0.0, 0.0625, -0.75, 1.0, 0.875, EnumFacing.WEST,
                        255, 255, 255, 255, l1, l2,
                        scroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.25, 0.0, 0.0625, 0.5, 1.0, 0.875, EnumFacing.WEST,
                        r, g, b, 255, l1, l2,
                        ascroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.25, 0.0, 0.0625, 0.125, 1.0, 0.875, EnumFacing.EAST,
                        255, 255, 255, 255, l1, l2,
                        ascroll, false, false
                );
                if (part == EnumBeltPart.END) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.25, 0.0, 0.0625, 0.5, 1.0, 0.875, EnumFacing.UP,
                            r, g, b, 255, l1, l2,
                            ascroll, true, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.25, 0.875, 0.0625, 0.5, -0.75, 0.875, EnumFacing.DOWN,
                            255, 255, 255, 255, l1, l2,
                            scroll, true, false
                    );
                }
                if (part == EnumBeltPart.START) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.25, 0.0, 0.0625, 0.5, 1.0, 0.875, EnumFacing.DOWN,
                            r, g, b, 255, l1, l2,
                            ascroll, true, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.25, 0.875, 0.0625, 0.5, -0.75, 0.875, EnumFacing.UP,
                            255, 255, 255, 255, l1, l2,
                            scroll, true, false
                    );
                }
            } else {
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.0, 0.25, 0.875, 1.0, 0.5, EnumFacing.NORTH,
                        r, g, b, 255, l1, l2,
                        scroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.0, 0.25, 0.875, 1.0, 0.125, EnumFacing.SOUTH,
                        255, 255, 255, 255, l1, l2,
                        scroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.0, 0.25, 0.875, 1.0, 0.5, EnumFacing.SOUTH,
                        r, g, b, 255, l1, l2,
                        ascroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.0, 0.75-0.125, 0.875, 1.0, 0.125, EnumFacing.NORTH,
                        255, 255, 255, 255, l1, l2,
                        ascroll, false, false
                );
                if (part == EnumBeltPart.END) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.0, 0.25, 0.875, 1.0, 0.5, EnumFacing.UP,
                            r, g, b, 255, l1, l2,
                            ascroll, false, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.875, 0.25, 0.875, -0.75, 0.5, EnumFacing.DOWN,
                            255, 255, 255, 255, l1, l2,
                            ascroll, false, false
                    );
                }
                if (part == EnumBeltPart.START) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.0, 0.25, 0.875, 1.0, 0.5, EnumFacing.DOWN,
                            r, g, b, 255, l1, l2,
                            scroll, false, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.875, 0.25, 0.875, -0.75, 0.5, EnumFacing.UP,
                            255, 255, 255, 255, l1, l2,
                            scroll, false, false
                    );
                }
            }
        } else {
            if (state.getValue(BlockBeltStraight.AXIS) == EnumFacing.Axis.X) {
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0, 0.25, 0.0625, 1.0, 0.5, 0.875, EnumFacing.UP,
                        r, g, b, 255, l1, l2,
                        ascroll, true, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0, 0.75-0.125, 0.0625, 1.0, 0.125, 0.875, EnumFacing.DOWN,
                        255, 255, 255, 255, l1, l2,
                        scroll, true, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0, 0.25, 0.0625, 1.0, 0.5, 0.875, EnumFacing.DOWN,
                        r, g, b, 255, l1, l2,
                        ascroll, true, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0, 0.25, 0.0625, 1.0, 0.125, 0.875, EnumFacing.UP,
                        255, 255, 255, 255, l1, l2,
                        scroll, true, false
                );
                if (part == EnumBeltPart.START) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0, 0.25, 0.0625, 1.0, 0.5, 0.875, EnumFacing.WEST,
                            r, g, b, 255, l1, l2,
                            ascroll, false, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.875, 0.25, 0.0625, -0.75, 0.5, 0.875, EnumFacing.EAST,
                            255, 255, 255, 255, l1, l2,
                            ascroll, false, false
                    );
                }
                if (part == EnumBeltPart.END) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0, 0.25, 0.0625, 1.0, 0.5, 0.875, EnumFacing.EAST,
                            r, g, b, 255, l1, l2,
                            scroll, false, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.875, 0.25, 0.0625, -0.75, 0.5, 0.875, EnumFacing.WEST,
                            255, 255, 255, 255, l1, l2,
                            scroll, false, false
                    );
                }
            } else {
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.25, 0.0, 0.875, 0.5, 1.0, EnumFacing.UP,
                        r, g, b, 255, l1, l2,
                        ascroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.75-0.125, 0.0, 0.875, 0.125, 1.0, EnumFacing.DOWN,
                        255, 255, 255, 255, l1, l2,
                        ascroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.25, 0.0, 0.875, 0.5, 1.0, EnumFacing.DOWN,
                        r, g, b, 255, l1, l2,
                        scroll, false, false
                );
                RenderUtils.renderScrollingQuad(renderer, sprite,
                        0.0625, 0.25, 0.0, 0.875, 0.125, 1.0, EnumFacing.UP,
                        255, 255, 255, 255, l1, l2,
                        scroll, false, false
                );
                if (part == EnumBeltPart.START) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.25, 0.0, 0.875, 0.5, 1.0, EnumFacing.NORTH,
                            r, g, b, 255, l1, l2,
                            scroll, false, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.25, 0.875, 0.875, 0.5, -0.75, EnumFacing.SOUTH,
                            255, 255, 255, 255, l1, l2,
                            scroll, false, false
                    );
                }
                if (part == EnumBeltPart.END) {
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.25, 0.0, 0.875, 0.5, 1.0, EnumFacing.SOUTH,
                            r, g, b, 255, l1, l2,
                            ascroll, false, false
                    );
                    RenderUtils.renderScrollingQuad(renderer, sprite,
                            0.0625, 0.25, 0.875, 0.875, 0.5, -0.75, EnumFacing.NORTH,
                            255, 255, 255, 255, l1, l2,
                            ascroll, false, false
                    );
                }
            }
        }
        if (te.casing != 0) this.renderCasing(te, state, part, renderer, l1, l2);
        tessellator.draw();
        RenderUtils.finish();
        GlStateManager.enableAlpha();
    }

    private static final double H0 = 6 / 16.0, H1 = 10 / 16.0;   // shaft hole

    /**
     * Create's encased belt: a casing block under a flat belt (top 11/16), a 6/16 slab inside a vertical belt;
     * pulley ends keep a hole for the shaft. Drawn with our casing sprites, CONNECTED along the belt like upstream:
     * every face is split in 4 quarters, each picks the plain casing (border) or a tile of the casing's CTM sheet
     * (Chisel 2x2 layout: full / vertical / horizontal / inner corner) from its two in-plane neighbours.
     */
    private void renderCasing(TileEntityBeltStraight te, IBlockState state, EnumBeltPart part, BufferBuilder buf, int l1, int l2) {
        String base = te.casing == 2 ? "create:block/casing/casing_brass" : "create:block/casing/casing_andesite";
        TextureAtlasSprite plain = this.mc.getTextureMapBlocks().getAtlasSprite(base);
        TextureAtlasSprite ctm = this.mc.getTextureMapBlocks().getAtlasSprite(base + "_ctm");
        boolean vertical = state.getValue(BlockBeltStraight.VERTICAL);
        EnumFacing.Axis thick = vertical ? state.getValue(BlockBeltStraight.AXIS) : EnumFacing.Axis.Y;
        EnumFacing.Axis shaft = ((BlockBeltStraight) state.getBlock()).getRotationAxis(state);
        EnumFacing.Axis travel = vertical ? EnumFacing.Axis.Y
                : (shaft == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
        boolean lo = this.casedNeighbour(te, state, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, travel));
        boolean hi = this.casedNeighbour(te, state, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, travel));
        double[] min = {0, 0, 0}, max = {1, 1, 1};
        int t = thick.ordinal();
        if (vertical) { min[t] = 5 / 16.0; max[t] = 11 / 16.0; } else max[t] = 11 / 16.0;
        boolean hole = part != EnumBeltPart.MIDDLE;
        for (EnumFacing f : EnumFacing.VALUES) {
            int a = f.getAxis().ordinal();
            if (f.getAxis() == travel && (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? hi : lo)) continue; // hidden joint
            int u = (a + 1) % 3, v = (a + 2) % 3;
            int c = f == EnumFacing.UP ? 255 : f == EnumFacing.DOWN ? 128 : f.getAxis() == EnumFacing.Axis.Z ? 204 : 153;
            // the face's 4 quarters: connected toward -u/+u/-v/+v only along the belt's travel axis
            double mu = (min[u] + max[u]) / 2, mv = (min[v] + max[v]) / 2;
            for (int qu = 0; qu < 2; qu++) for (int qv = 0; qv < 2; qv++) {
                boolean cu = u == travel.ordinal() && (qu == 0 ? lo : hi);
                boolean cv = v == travel.ordinal() && (qv == 0 ? lo : hi);
                double u0 = qu == 0 ? min[u] : mu, u1 = qu == 0 ? mu : max[u];
                double v0 = qv == 0 ? min[v] : mv, v1 = qv == 0 ? mv : max[v];
                if (hole && f.getAxis() == shaft) {
                    this.casingQuad(buf, plain, ctm, cu, cv, f, min, max, u, Math.max(u0, min[u]), Math.min(u1, H0), v, v0, v1, qu, qv, c, l1, l2);
                    this.casingQuad(buf, plain, ctm, cu, cv, f, min, max, u, Math.max(u0, H1), Math.min(u1, max[u]), v, v0, v1, qu, qv, c, l1, l2);
                    this.casingQuad(buf, plain, ctm, cu, cv, f, min, max, u, Math.max(u0, H0), Math.min(u1, H1), v, v0, Math.min(v1, H0), qu, qv, c, l1, l2);
                    this.casingQuad(buf, plain, ctm, cu, cv, f, min, max, u, Math.max(u0, H0), Math.min(u1, H1), v, Math.max(v0, H1), v1, qu, qv, c, l1, l2);
                } else {
                    this.casingQuad(buf, plain, ctm, cu, cv, f, min, max, u, u0, u1, v, v0, v1, qu, qv, c, l1, l2);
                }
            }
        }
    }

    /** Same belt run, same casing, same orientation next door in direction d? */
    private boolean casedNeighbour(TileEntityBeltStraight te, IBlockState state, EnumFacing d) {
        if (te.getWorld() == null) return false;
        net.minecraft.tileentity.TileEntity o = te.getWorld().getTileEntity(te.getPos().offset(d));
        if (!(o instanceof TileEntityBeltStraight) || ((TileEntityBeltStraight) o).casing != te.casing) return false;
        IBlockState os = te.getWorld().getBlockState(o.getPos());
        return os.getBlock() == state.getBlock()
                && os.getValue(BlockBeltStraight.VERTICAL) == state.getValue(BlockBeltStraight.VERTICAL)
                && os.getValue(BlockBeltStraight.AXIS) == state.getValue(BlockBeltStraight.AXIS);
    }

    /**
     * One clipped piece of a face quarter. Texture pixels are anchored at the face's outer edges (cropped like
     * upstream's 11/16-tall sides), so borders always land on the casing's outline.
     */
    private void casingQuad(BufferBuilder buf, TextureAtlasSprite plain, TextureAtlasSprite ctm, boolean cu, boolean cv,
                            EnumFacing f, double[] boxMin, double[] boxMax,
                            int u, double u0, double u1, int v, double v0, double v1, int qu, int qv, int c, int l1, int l2) {
        if (u1 <= u0 || v1 <= v0) return;
        TextureAtlasSprite sp = cu || cv ? ctm : plain;
        // Chisel CTM sheet tiles (in 16ths of the 32px sprite): TL full, TR vertical run, BL horizontal run, BR inner
        double tu = 0, tv = 0, scale = 1;
        if (cu || cv) {
            scale = 0.5;
            if (cu && !cv) tv = 8; else if (!cu) tu = 8; else { tu = 0; tv = 0; }
        }
        // texture pixel 0..16 along each axis: low quarter measured from the low edge, high quarter from the high edge
        double s0 = qu == 0 ? (u0 - boxMin[u]) * 16 : 16 - (boxMax[u] - u0) * 16;
        double s1 = qu == 0 ? (u1 - boxMin[u]) * 16 : 16 - (boxMax[u] - u1) * 16;
        double t0 = qv == 0 ? (v0 - boxMin[v]) * 16 : 16 - (boxMax[v] - v0) * 16;
        double t1 = qv == 0 ? (v1 - boxMin[v]) * 16 : 16 - (boxMax[v] - v1) * 16;
        double U0 = sp.getInterpolatedU(tu + s0 * scale), U1 = sp.getInterpolatedU(tu + s1 * scale);
        double V0 = sp.getInterpolatedV(tv + t0 * scale), V1 = sp.getInterpolatedV(tv + t1 * scale);
        double plane = f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? boxMax[f.getAxis().ordinal()] : boxMin[f.getAxis().ordinal()];
        // corners (u0,v0) (u0,v1) (u1,v1) (u1,v0): u x v = +axis, so that order is CCW seen from the negative side
        double[][] uv = {{u0, v0, U0, V0}, {u0, v1, U0, V1}, {u1, v1, U1, V1}, {u1, v0, U1, V0}};
        boolean rev = f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
        for (int i = 0; i < 4; i++) {
            double[] q = uv[rev ? 3 - i : i];
            double[] p = new double[3];
            p[f.getAxis().ordinal()] = plane; p[u] = q[0]; p[v] = q[1];
            buf.pos(p[0], p[1], p[2]).color(c, c, c, 255).tex(q[2], q[3]).lightmap(l1, l2).endVertex();
        }
    }
}
