package nl.melonstudios.create.equipment;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.ItemStackHandler;
import org.lwjgl.opengl.GL11;

/** Create's BlueprintRenderer (MIT): the blueprint sheet on the wall with its display item(s) on it */
@SideOnly(Side.CLIENT)
public class RenderBlueprint extends Render<EntityBlueprint> {
    private static final ResourceLocation TEX = new ResourceLocation("create", "textures/entity/crafting_blueprint.png");

    public RenderBlueprint(RenderManager manager) { super(manager); }

    @Override
    public void doRender(EntityBlueprint e, double x, double y, double z, float yaw, float pt) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(180F - yaw, 0, 1, 0);
        GlStateManager.enableRescaleNormal();
        BlockPos light = new BlockPos(e.posX, e.posY + .25, e.posZ);
        int l = this.renderManager.world.getCombinedLight(light, 0);
        net.minecraft.client.renderer.OpenGlHelper.setLightmapTextureCoords(net.minecraft.client.renderer.OpenGlHelper.lightmapTexUnit, l % 65536, l / 65536F);
        GlStateManager.color(1, 1, 1, 1);
        this.bindEntityTexture(e);
        Tessellator t = Tessellator.getInstance();
        BufferBuilder b = t.getBuffer();
        double s = .5, d = 1 / 32D;
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_NORMAL);
        b.pos(s, -s, -d).tex(0, 1).normal(0, 0, -1).endVertex();      // front, facing out of the wall
        b.pos(-s, -s, -d).tex(1, 1).normal(0, 0, -1).endVertex();
        b.pos(-s, s, -d).tex(1, 0).normal(0, 0, -1).endVertex();
        b.pos(s, s, -d).tex(0, 0).normal(0, 0, -1).endVertex();
        b.pos(-s, -s, d).tex(0, 1).normal(0, 0, 1).endVertex();         // back
        b.pos(s, -s, d).tex(1, 1).normal(0, 0, 1).endVertex();
        b.pos(s, s, d).tex(1, 0).normal(0, 0, 1).endVertex();
        b.pos(-s, s, d).tex(0, 0).normal(0, 0, 1).endVertex();
        t.draw();

        ItemStackHandler items = e.items();
        ItemStack main = items.getStackInSlot(9), second = items.getStackInSlot(10);
        this.bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        RenderHelper.enableStandardItemLighting();
        if (!main.isEmpty()) this.item(main, second.isEmpty() ? 0 : .1, second.isEmpty() ? 0 : .08, second.isEmpty() ? .55F : .42F);
        if (!second.isEmpty()) this.item(second, -.17, -.17, .3F);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
        super.doRender(e, x, y, z, yaw, pt);
    }

    private void item(ItemStack s, double ox, double oy, float scale) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(ox, oy, -1 / 16D);
        GlStateManager.rotate(180, 0, 1, 0);
        GlStateManager.scale(scale, scale, scale);
        Minecraft.getMinecraft().getRenderItem().renderItem(s, ItemCameraTransforms.TransformType.FIXED);
        GlStateManager.popMatrix();
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityBlueprint e) { return TEX; }
}
