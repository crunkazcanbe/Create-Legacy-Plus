package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.kinetics.arm.ArmAngles;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityMechanicalArm;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's ArmRenderer transforms (MIT) on 1.12 GL: base turns, lower/upper arm and claw bend, grips close on items. */
@SideOnly(Side.CLIENT)
public class TESRMechanicalArm extends TESRKineticBase<TileEntityMechanicalArm> {
    @Override
    protected void render(TileEntityMechanicalArm te, float pt, float alpha) {
        IBlockState cog = BlockRender.byEnum(EnumRenderPart.ARM_COG);
        this.spinModel(te, pt, EnumFacing.Axis.Y, this.model(cog), cog, 1.0F);

        ArmAngles a = te.angles(pt);
        boolean has = !te.held.isEmpty(), block = has && te.held.getItem() instanceof ItemBlock;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.translate(0, 4 / 16.0, 0);
        GlStateManager.rotate(a.base, 0, 1, 0);
        this.draw(EnumRenderPart.ARM_BASE);
        GlStateManager.translate(0, 2 / 16.0, 0);
        GlStateManager.rotate(a.lower, 1, 0, 0);
        this.draw(EnumRenderPart.ARM_LOWER);
        GlStateManager.translate(0, 0, -14 / 16.0);
        GlStateManager.rotate(a.upper - 180, 1, 0, 0);
        this.draw(EnumRenderPart.ARM_UPPER);
        GlStateManager.translate(0, 0, -15 / 16.0);
        GlStateManager.rotate(a.head - 45, 1, 0, 0);
        this.draw(EnumRenderPart.ARM_CLAW);
        for (int flip : new int[]{1, -1}) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(0, -flip * (has ? block ? 3 / 16.0 : 5 / 64.0 : 1 / 16.0), -6 / 16.0);
            this.draw(flip > 0 ? EnumRenderPart.ARM_GRIP_LOWER : EnumRenderPart.ARM_GRIP_UPPER);
            GlStateManager.popMatrix();
        }
        if (has) {
            GlStateManager.pushMatrix();
            GlStateManager.rotate(90, 1, 0, 0);
            GlStateManager.translate(0, block ? -9 / 16.0 : -10 / 16.0, 0);
            float s = block ? 0.5F : 0.625F;
            GlStateManager.scale(s, s, s);
            this.mc.getRenderItem().renderItem(te.held, ItemCameraTransforms.TransformType.FIXED);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
        GlStateManager.popMatrix();
    }

    private IBakedModel model(IBlockState s) { return this.mc.getBlockRendererDispatcher().getModelForState(s); }

    private void draw(EnumRenderPart part) {
        IBlockState s = BlockRender.byEnum(part);
        this.renderBakedModel(1.0F, this.model(s), s);
    }
}
