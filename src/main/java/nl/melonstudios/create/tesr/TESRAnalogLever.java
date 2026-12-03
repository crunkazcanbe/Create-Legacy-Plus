package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3i;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockAnalogLever;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tileentity.TileEntityAnalogLever;
import nl.melonstudios.create.util.EntityLauncher;
import nl.melonstudios.create.util.EnumRenderPart;

import java.util.ArrayList;
import java.util.List;

/** Create's AnalogLeverRenderer on 1.12 GL: handle tilts 0-90 degrees with the strength, indicator dark red -> red */
@SideOnly(Side.CLIENT)
public class TESRAnalogLever extends TESRBase<TileEntityAnalogLever> {
    @Override
    public void render(TileEntityAnalogLever te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockAnalogLever)) return;
        BlockAnalogLever.Face face = s.getValue(BlockAnalogLever.FACE);
        float rX = face == BlockAnalogLever.Face.FLOOR ? 0 : face == BlockAnalogLever.Face.WALL ? 90 : 180;
        float rY = EntityLauncher.horizontalAngle(s.getValue(BlockAnalogLever.FACING));
        float v = te.prevShown + (te.shown - te.prevShown) * pt;
        this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(rY, 0, 1, 0);
        GlStateManager.rotate(rX, 1, 0, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
        // indicator: Color.mixColors(0x2C0300, 0xCD0000, state / 15)
        float t = v / 15F;
        this.tinted(EnumRenderPart.ANALOG_LEVER_INDICATOR, (0x2C + (0xCD - 0x2C) * t) / 255F, (0x03 * (1 - t)) / 255F, 0F);
        GlStateManager.translate(0.5, 1 / 16F, 0.5);
        GlStateManager.rotate(v / 15F * 90F, 1, 0, 0);
        GlStateManager.translate(-0.5, -1 / 16F, -0.5);
        this.tinted(EnumRenderPart.ANALOG_LEVER_HANDLE, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    private void tinted(EnumRenderPart part, float r, float g, float b) {
        IBlockState st = BlockRender.byEnum(part);
        IBakedModel m = this.mc.getBlockRendererDispatcher().getModelForState(st);
        List<BakedQuad> quads = new ArrayList<>(m.getQuads(st, null, 0));
        for (EnumFacing f : EnumFacing.VALUES) quads.addAll(m.getQuads(st, f, 0));
        Tessellator tes = Tessellator.getInstance();
        BufferBuilder bb = tes.getBuffer();
        for (BakedQuad q : quads) {
            bb.begin(7, DefaultVertexFormats.ITEM);
            bb.addVertexData(q.getVertexData());
            bb.putColorRGB_F4(r, g, b);
            Vec3i n = q.getFace().getDirectionVec();
            bb.putNormal(n.getX(), n.getY(), n.getZ());
            tes.draw();
        }
    }
}
