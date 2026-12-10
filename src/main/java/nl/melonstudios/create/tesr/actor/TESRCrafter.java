package nl.melonstudios.create.tesr.actor;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.client.model.BakedItemModel;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.block.state.EnumDirection;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityCrafter;
import nl.melonstudios.create.util.EnumRenderPart;
import org.lwjgl.opengl.GL11;

@SideOnly(Side.CLIENT)
public class TESRCrafter extends TESRKineticBase<TileEntityCrafter> {
    private static short unpackX(int packed) {
        return (short) (packed & 0xFFFF);
    }
    private static short unpackY(int packed) {
        return (short) ((packed >> 16) & 0xFFFF);
    }


    @Override
    protected void render(TileEntityCrafter te, float pt, float alpha) {
        this.spinShaftlessCog(te, te.getSpeed(), te.getFacing().getAxis(), pt);
        if (te.isOccupied() && te.crafterContext != null && te.getPointerCrafter() != null) this.animateBelt(te, pt);   // items on their way to the next crafter

        if (te.isOccupied()) {
            {
                IBlockState state = BlockRender.byEnum(EnumRenderPart.getCraftingCover(te.getFacing()));
                IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(state);
                this.renderBakedModel(1.0F, model, state);
            }
            if (te.crafterContext != null && te.crafterContext.currentPattern != null) {
                Int2ObjectMap<ItemStack> pattern = te.crafterContext.currentPattern;
                boolean isDestination = te.getPointerCrafter() == null;

                //TODO: render crafter context
                GlStateManager.enableRescaleNormal();
                GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

                GlStateManager.pushMatrix();

                GlStateManager.translate(0.5, 0.5, 0.5);
                GlStateManager.rotate(-te.getFacing().getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
                EnumDirection shift = te.getDirection();
                float adjusted = Math.max(0.0F, te.crafterContext.progress - 0.25F);

                if (isDestination) {

                } else {
                    GlStateManager.translate(adjusted * shift.getOffsetX(), adjusted * shift.getOffsetY(), 0.0F);
                }

                for (Int2ObjectMap.Entry<ItemStack> entry : pattern.int2ObjectEntrySet()) {
                    ItemStack stack = entry.getValue();
                    if (stack.isEmpty()) continue;

                    GlStateManager.pushMatrix();
                    short x = unpackX(entry.getIntKey());
                    short y = unpackY(entry.getIntKey());

                    IBakedModel model = this.mc.getRenderItem().getItemModelWithOverrides(stack, this.getWorld(), null);
                    boolean isFlat = model instanceof BakedItemModel;
                    GlStateManager.translate(x*0.25F, y*0.25F, 0.5F + (isFlat ? 0.03125F : 0.0F));

                    if (!isFlat) GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
                    if (isFlat) {
                        GlStateManager.scale(0.33F, 0.33F, 0.33F);
                    } else {
                        GlStateManager.scale(0.25F, 0.25F, 0.25F);
                    }
                    this.mc.getRenderItem().renderItem(te.containedItem, model);

                    GlStateManager.popMatrix();
                }

                GlStateManager.popMatrix();

                GlStateManager.disableRescaleNormal();
                GlStateManager.disableBlend();
            }
        }
        if (te.shouldRenderItemInside()) {
            GlStateManager.enableRescaleNormal();
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

            IBakedModel model = this.mc.getRenderItem().getItemModelWithOverrides(te.containedItem, this.getWorld(), null);
            boolean isFlat = model instanceof BakedItemModel;

            GlStateManager.translate(0.5, 0.5, 0.5);
            GlStateManager.rotate(-te.getFacing().getHorizontalAngle(), 0.0F, 1.0F, 0.0F);
            GlStateManager.translate(0.0F, 0.0F, 0.5F + (isFlat ? 0.03125F : 0.0F));

            if (!isFlat) GlStateManager.rotate(180.0F, 0.0F, 1.0F, 0.0F);
            if (isFlat) {
                GlStateManager.scale(0.33F, 0.33F, 0.33F);
            } else {
                GlStateManager.scale(0.25F, 0.25F, 0.25F);
            }
            this.mc.getRenderItem().renderItem(te.containedItem, model);

            GlStateManager.disableRescaleNormal();
            GlStateManager.disableBlend();
        }
    }

    /** Create's MechanicalCrafterRenderer: while items ride over to the next crafter the linking belt's texture steps
     *  across crafter_thingies (4 frames); drawn over the baked belt, pulled forward in the depth buffer */
    private void animateBelt(TileEntityCrafter te, float pt) {
        net.minecraft.world.World w = te.getWorld();
        IBlockState state = w.getBlockState(te.getPos()).getActualState(w, te.getPos());
        IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(state);
        int frame = (int) (Math.max(16F, Math.abs(te.getSpeed())) / 64F * (w.getTotalWorldTime() + pt)) % 4;   // Create: countDownSpeed / 128 per tick
        if (frame == 0) return;   // frame 0 is the baked one
        int light = w.getCombinedLight(te.getPos(), 0);
        net.minecraft.client.renderer.Tessellator tes = net.minecraft.client.renderer.Tessellator.getInstance();
        net.minecraft.client.renderer.BufferBuilder bb = tes.getBuffer();
        boolean any = false;
        for (EnumFacing side : new EnumFacing[]{null, EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST}) {
            for (net.minecraft.client.renderer.block.model.BakedQuad q : model.getQuads(state, side, 0)) {
                net.minecraft.client.renderer.texture.TextureAtlasSprite sp = q.getSprite();
                if (sp == null || !sp.getIconName().endsWith("crafter_thingies")) continue;
                int[] v = q.getVertexData().clone();
                int stride = v.length / 4;
                boolean outside = false;
                for (int k = 0; k < 4; k++)
                    for (int c = 0; c < 3; c++) { float f = Float.intBitsToFloat(v[k * stride + c]); if (f < -0.01F || f > 1.01F) outside = true; }
                if (!outside) continue;   // the belt is the part that reaches past the block
                if (!any) { bb.begin(org.lwjgl.opengl.GL11.GL_QUADS, net.minecraft.client.renderer.vertex.DefaultVertexFormats.BLOCK); any = true; }
                float du = (sp.getMaxU() - sp.getMinU()) * frame / 4F;
                for (int k = 0; k < 4; k++) v[k * stride + 4] = Float.floatToRawIntBits(Float.intBitsToFloat(v[k * stride + 4]) + du);
                bb.addVertexData(v);
                bb.putBrightness4(light, light, light, light);
            }
        }
        if (!any) return;
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-1.0F, -10.0F);
        net.minecraft.client.renderer.RenderHelper.disableStandardItemLighting();
        tes.draw();
        net.minecraft.client.renderer.RenderHelper.enableStandardItemLighting();
        GlStateManager.disablePolygonOffset();
    }
}
