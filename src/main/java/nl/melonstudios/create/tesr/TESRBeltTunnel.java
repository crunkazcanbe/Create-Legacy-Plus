package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.block.BlockBeltTunnel;
import nl.melonstudios.create.tileentity.TileEntityBeltTunnel;
import nl.melonstudios.create.tileentity.TileEntityBrassTunnel;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.filter.IItemFilter;
import org.lwjgl.opengl.GL11;

/**
 * Tunnel flaps (4 hanging segments per opening, Create's FlapStuffs math, MIT) and the brass tunnel's filter items.
 */
@SideOnly(Side.CLIENT)
@Mod.EventBusSubscriber(modid = CreateLegacy.MODID, value = Side.CLIENT)
public class TESRBeltTunnel extends TESRBase<TileEntityBeltTunnel> {
    private static TextureAtlasSprite andesiteFlap, brassFlap;

    @SubscribeEvent
    public static void stitch(TextureStitchEvent.Pre event) {
        if (event.getMap() != null && "textures".equals(event.getMap().getBasePath())) {
            andesiteFlap = event.getMap().registerSprite(new ResourceLocation(CreateLegacy.MODID, "block/tunnel/andesite_tunnel_flap"));
            brassFlap = event.getMap().registerSprite(new ResourceLocation(CreateLegacy.MODID, "block/tunnel/brass_tunnel_flap"));
        }
    }

    private static final float PIVOT_Y = 10.0F / 16.0F, PIVOT_Z = 15.0F / 16.0F, BOTTOM = -3.0F / 16.0F;

    @Override
    public void render(TileEntityBeltTunnel te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        IBlockState state = te.getWorld().getBlockState(te.getPos());
        if (!(state.getBlock() instanceof BlockBeltTunnel)) return;
        boolean brass = te instanceof TileEntityBrassTunnel;
        TextureAtlasSprite sprite = brass ? brassFlap : andesiteFlap;

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        if (sprite != null) {
            RenderHelper.disableStandardItemLighting();
            GlStateManager.disableCull();
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            int light = te.getWorld().getCombinedLight(te.getPos(), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            for (EnumFacing side : te.getFlaps()) this.renderFlaps(sprite, side, te.getFlap(side, partialTicks));
            GlStateManager.enableCull();
            RenderHelper.enableStandardItemLighting();
        }
        if (brass && x * x + y * y + z * z < 4096) this.renderFilters((TileEntityBrassTunnel) te, state);
        GlStateManager.popMatrix();

        if (brass) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(x, y, z);
            SubInteractionBox.renderPotentialInteractionBoxes(this.mc.objectMouseOver, (TileEntityBrassTunnel) te);
            GlStateManager.popMatrix();
        }
    }

    private void renderFlaps(TextureAtlasSprite sprite, EnumFacing side, float flapness) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5F, 0.0F, 0.5F);
        GlStateManager.rotate(-side.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);   // south-facing flaps -> side
        GlStateManager.translate(-0.5F, 0.0F, -0.5F);
        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.getBuffer();
        for (int segment = 0; segment < 4; segment++) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0.0F, PIVOT_Y, PIVOT_Z);
            GlStateManager.rotate(-TileEntityBeltTunnel.flapAngle(flapness, segment), 1.0F, 0.0F, 0.0F);
            GlStateManager.translate(0.0F, -PIVOT_Y, -PIVOT_Z);
            float x0 = (2 + segment * 3) / 16.0F + 0.004F, x1 = (5 + segment * 3) / 16.0F - 0.004F;
            double u0 = sprite.getInterpolatedU(segment * 4), u1 = sprite.getInterpolatedU(segment * 4 + 3);
            double v0 = sprite.getInterpolatedV(0), v1 = sprite.getInterpolatedV(13);
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            buffer.pos(x0, PIVOT_Y, PIVOT_Z).tex(u0, v0).endVertex();
            buffer.pos(x0, BOTTOM, PIVOT_Z).tex(u0, v1).endVertex();
            buffer.pos(x1, BOTTOM, PIVOT_Z).tex(u1, v1).endVertex();
            buffer.pos(x1, PIVOT_Y, PIVOT_Z).tex(u1, v0).endVertex();
            tessellator.draw();
            GlStateManager.popMatrix();
        }
        GlStateManager.popMatrix();
    }

    private void renderFilters(TileEntityBrassTunnel te, IBlockState state) {
        for (EnumFacing side : BlockBeltTunnel.getSides(state)) {
            IItemFilter filter = te.getFilter(side);
            if (filter == null) continue;
            ItemStack stack = filter.getRenderItem();
            if (stack.isEmpty()) continue;
            float[] p = TileEntityBrassTunnel.filterSlot(side);
            GlStateManager.pushMatrix();
            RenderHelper.enableStandardItemLighting();
            GlStateManager.enableRescaleNormal();
            GlStateManager.translate(p[0], p[1], p[2]);
            GlStateManager.rotate(-side.getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
            GlStateManager.translate(0.0F, 0.0F, 0.04F);
            GlStateManager.scale(0.25F, 0.25F, 0.25F);
            IBakedModel model = this.mc.getRenderItem().getItemModelWithOverrides(stack, te.getWorld(), null);
            this.mc.getRenderItem().renderItem(stack, model);
            GlStateManager.disableRescaleNormal();
            GlStateManager.popMatrix();
        }
    }
}
