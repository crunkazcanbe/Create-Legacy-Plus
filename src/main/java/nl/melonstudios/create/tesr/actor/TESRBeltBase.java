package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.block.actor.BlockBeltBase;
import nl.melonstudios.create.block.state.EnumBeltPart;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltBase;
import nl.melonstudios.create.tileentity.actor.TransportedItemStack;
import org.lwjgl.opengl.GL11;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Random;

/**
 * Belt items as Create's BeltRenderer draws them (MIT, commit 6cd9c9be): interpolated position and side offset,
 * flat items lying down at their random angle, blocks standing, a few extra copies for bigger stacks up close,
 * bottles/buckets upright facing the camera. The belt itself is the block model / subclass TESR.
 */
@SideOnly(Side.CLIENT)
public class TESRBeltBase<T extends TileEntityBeltBase> extends TESRKineticBase<T> {
    private static final Map<Item, Boolean> UPRIGHT = new IdentityHashMap<>();
    private final Random rand = new Random();

    @Override
    protected void render(T te, float pt, float alpha) {
        IBlockState state = te.getState();
        BlockBeltBase block = (BlockBeltBase) state.getBlock();
        if (state.getValue(BlockBeltBase.PART) != EnumBeltPart.MIDDLE) {
            this.spinShaft(te, pt, block.getRotationAxis(state));
        }
        if (te.items.isEmpty() || !block.isFunctional(state)) return;

        GlStateManager.enableRescaleNormal();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, 1, 0);

        boolean alongX = block.getTransportAxis(state) == EnumFacing.Axis.X;
        boolean moving = te.getSpeed() != 0.0F;
        Entity cam = this.mc.getRenderViewEntity();
        double camDistSq = cam == null ? 0 : cam.getDistanceSq(te.getPos());
        RenderItem ri = this.mc.getRenderItem();

        for (int i = 0, n = te.items.size(); i < n; i++) {
            TransportedItemStack t = te.items.get(i);
            ItemStack stack = t.stack;
            if (stack.isEmpty()) continue;
            float p = moving ? t.prevBeltPosition + (t.beltPosition - t.prevBeltPosition) * pt : t.beltPosition;
            float side = moving ? t.prevSideOffset + (t.sideOffset - t.prevSideOffset) * pt : t.sideOffset;
            double along = p - 0.5;

            GlStateManager.pushMatrix();
            GlStateManager.translate(0.5 + (alongX ? along : side), 0.75, 0.5 + (alongX ? side : along));
            this.itemOnBelt(te, along);
            GlStateManager.translate(0, 1 / 8f + (t.angle & 7) / 4096f, 0);   // Create's item origin, nudged against z-fighting

            IBakedModel model = ri.getItemModelWithOverrides(stack, this.getWorld(), null);
            boolean blockItem = model.isGui3d();
            boolean upright = this.upright(stack);
            int count = camDistSq < 16 * 16 ? (31 - Integer.numberOfLeadingZeros(stack.getCount())) / 2 : 0;
            this.rand.setSeed(t.angle);

            if (upright && cam != null) {
                double dx = te.getPos().getX() + 0.5 + (alongX ? along : side) - cam.posX;
                double dz = te.getPos().getZ() + 0.5 + (alongX ? side : along) - cam.posZ;
                GlStateManager.rotate((float) Math.toDegrees(Math.atan2(dx, dz) + Math.PI), 0, 1, 0);
                GlStateManager.translate(0, 3 / 32f, 1 / 16f);
            }
            for (int c = 0; c <= count; c++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(t.angle, 0, 1, 0);
                if (!blockItem && !upright) {
                    GlStateManager.translate(0, -0.09375f, 0);
                    GlStateManager.rotate(90, 1, 0, 0);
                }
                if (blockItem) GlStateManager.translate(this.rand.nextFloat() * .0625f * c, 0, this.rand.nextFloat() * .0625f * c);
                GlStateManager.scale(0.5f, 0.5f, 0.5f);
                ri.renderItem(stack, ItemCameraTransforms.TransformType.FIXED);
                GlStateManager.popMatrix();
                if (!upright) {
                    if (!blockItem) GlStateManager.rotate(10, 0, 1, 0);
                    GlStateManager.translate(0, blockItem ? 1 / 64f : 1 / 16f, 0);
                } else GlStateManager.translate(0, 0, -1 / 16f);
            }
            GlStateManager.popMatrix();
        }

        GlStateManager.disableRescaleNormal();
        GlStateManager.disableBlend();
        this.rebindTex();
    }

    /** extra transform for an item at 'pos' blocks from the segment centre along +axis (sloped belts lift and tilt it) */
    protected void itemOnBelt(T te, double pos) {
    }

    /** Create's BeltHelper.isItemUpright: fluid containers and the upright tag stand up */
    private boolean upright(ItemStack stack) {
        Boolean b = UPRIGHT.get(stack.getItem());
        if (b == null) {
            boolean up = stack.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_ITEM_CAPABILITY, null);
            int oreID = OreDictionary.getOreID("create:uprightOnBelt");
            for (int i : OreDictionary.getOreIDs(stack)) if (oreID == i) up = true;
            UPRIGHT.put(stack.getItem(), b = up);
        }
        return b;
    }
}
