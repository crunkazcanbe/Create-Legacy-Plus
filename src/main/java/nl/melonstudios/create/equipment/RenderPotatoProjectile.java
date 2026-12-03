package nl.melonstudios.create.equipment;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Create's PotatoProjectileRenderer + render modes (MIT): the item tumbling, or pointing along its flight */
@SideOnly(Side.CLIENT)
public class RenderPotatoProjectile extends Render<EntityPotatoProjectile> {
    public RenderPotatoProjectile(RenderManager manager) { super(manager); }

    @Override
    public void doRender(EntityPotatoProjectile e, double x, double y, double z, float yaw, float pt) {
        ItemStack stack = e.getItem();
        if (stack.isEmpty()) return;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + .1, z);
        float time = e.ticksExisted + pt;
        if (e.type().tumbling()) {                         // Create's Tumble
            GlStateManager.rotate(time * 18 % 360, 0, 1, 0);
            GlStateManager.rotate(time * 26 % 360, 1, 0, 0);
        } else {                                           // Create's TowardMotion(140, spin)
            double h = Math.sqrt(e.motionX * e.motionX + e.motionZ * e.motionZ);
            GlStateManager.rotate((float) Math.toDegrees(MathHelper.atan2(e.motionX, e.motionZ)), 0, 1, 0);
            GlStateManager.rotate((float) Math.toDegrees(MathHelper.atan2(-e.motionY, h)), 1, 0, 0);
            GlStateManager.rotate(140, 0, 0, 1);
            GlStateManager.rotate(time * 20 % 360, 0, 0, 1);
        }
        GlStateManager.scale(.75F, .75F, .75F);
        GlStateManager.enableRescaleNormal();
        this.bindEntityTexture(e);
        Minecraft.getMinecraft().getRenderItem().renderItem(stack, ItemCameraTransforms.TransformType.GROUND);
        GlStateManager.disableRescaleNormal();
        GlStateManager.popMatrix();
        super.doRender(e, x, y, z, yaw, pt);
    }

    @Override
    protected ResourceLocation getEntityTexture(EntityPotatoProjectile e) { return TextureMap.LOCATION_BLOCKS_TEXTURE; }
}
