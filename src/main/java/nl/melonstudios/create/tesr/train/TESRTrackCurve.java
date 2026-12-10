package nl.melonstudios.create.tesr.train;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.block.train.BlockTrackCurve;
import nl.melonstudios.create.block.train.TrackPath;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurve;
import nl.melonstudios.create.util.EnumRenderPart;

import java.util.ArrayList;
import java.util.List;

/** Create's TrackRenderer idea on 1.12: ties every half block along the arc, each rail laid as short segments. */
@SideOnly(Side.CLIENT)
public class TESRTrackCurve extends TileEntitySpecialRenderer<TileEntityTrackCurve> {
    private static final double GAUGE = 0.966, TIE_STEP = 0.5;

    @Override
    public void render(TileEntityTrackCurve te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockTrackCurve)) return;
        EnumFacing d1 = s.getValue(BlockTrackCurve.FACING), d2 = TrackPath.turnOf(s);
        Vec3d origin = new Vec3d(te.getPos());
        Vec3d c = TrackPath.centre(te.getPos());
        List<Vec3d> line = new ArrayList<>();
        line.add(c.subtract(d1.getFrontOffsetX() * 0.5, 0, d1.getFrontOffsetZ() * 0.5));
        line.add(c);
        line.addAll(TrackPath.arc(te.getPos(), s, te.radius));
        Vec3d e = line.get(line.size() - 1);
        line.add(e.addVector(d2.getFrontOffsetX() * 0.5, 0, d2.getFrontOffsetZ() * 0.5));
        for (int i = 0; i < line.size(); i++) line.set(i, line.get(i).subtract(origin).addVector(0, -0.5, 0));

        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        RenderHelper.disableStandardItemLighting();
        // ties
        double len = 0, nextTie = 0.25;
        for (int i = 1; i < line.size(); i++) {
            Vec3d a = line.get(i - 1), b = line.get(i);
            double seg = a.distanceTo(b);
            while (nextTie <= len + seg) {
                double f = (nextTie - len) / seg;
                Vec3d p = a.add(b.subtract(a).scale(f));
                GlStateManager.pushMatrix();
                GlStateManager.translate(p.x, p.y + 0.0625, p.z);
                GlStateManager.rotate((float) Math.toDegrees(Math.atan2(b.x - a.x, b.z - a.z)), 0, 1, 0);
                GlStateManager.translate(-0.5, 0, -0.25);
                draw(EnumRenderPart.TRACK_TIE);
                GlStateManager.popMatrix();
                nextTie += TIE_STEP;
            }
            len += seg;
        }
        // rails
        for (int side : new int[]{-1, 1}) {
            for (int i = 1; i < line.size(); i++) {
                Vec3d a = rail(line, i - 1, side), b = rail(line, i, side);
                double seg = a.distanceTo(b);
                if (seg < 1e-4) continue;
                GlStateManager.pushMatrix();
                GlStateManager.translate(a.x, a.y + 0.0625, a.z);
                GlStateManager.rotate((float) Math.toDegrees(Math.atan2(b.x - a.x, b.z - a.z)), 0, 1, 0);
                GlStateManager.scale(1, 1, seg / 0.5);
                draw(side < 0 ? EnumRenderPart.TRACK_SEGMENT_LEFT : EnumRenderPart.TRACK_SEGMENT_RIGHT);
                GlStateManager.popMatrix();
            }
        }
        RenderHelper.enableStandardItemLighting();
        GlStateManager.popMatrix();
    }

    /** point i of the centre line pushed sideways onto a rail */
    private static Vec3d rail(List<Vec3d> line, int i, int side) {
        Vec3d prev = line.get(Math.max(0, i - 1)), next = line.get(Math.min(line.size() - 1, i + 1));
        Vec3d t = next.subtract(prev).normalize();
        return line.get(i).addVector(-t.z * GAUGE * side, 0, t.x * GAUGE * side);
    }

    private static void draw(EnumRenderPart part) {
        IBlockState m = BlockRender.byEnum(part);
        Minecraft.getMinecraft().getBlockRendererDispatcher().getBlockModelRenderer()
                .renderModelBrightnessColor(m, Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(m), 1.0F, 1, 1, 1);
    }
}
