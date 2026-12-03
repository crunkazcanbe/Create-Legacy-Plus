package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.block.model.ItemCameraTransforms;
import net.minecraft.item.ItemBlock;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityWeightedEjector;
import nl.melonstudios.create.util.EntityLauncher;
import nl.melonstudios.create.util.EnumRenderPart;

/** Create's EjectorRenderer on 1.12 GL: shaft spins, the lid snaps up 70 degrees on its hinge, items fly the arc. */
@SideOnly(Side.CLIENT)
public class TESRWeightedEjector extends TESRKineticBase<TileEntityWeightedEjector> {
    @Override
    protected void render(TileEntityWeightedEjector te, float pt, float alpha) {
        IBlockState shaft = this.halfShafts[EnumFacing.DOWN.getIndex()];
        this.spinModel(te, pt, EnumFacing.Axis.Y, this.mc.getBlockRendererDispatcher().getModelForState(shaft), shaft, 1.0F);
        EnumFacing f = te.facing();
        float angle = (te.prevLid + (te.lid - te.prevLid) * pt) * 70;

        GlStateManager.pushMatrix();
        this.lidTransform(f, angle);
        IBlockState lid = BlockRender.byEnum(EnumRenderPart.EJECTOR_LID);
        this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(lid), lid);
        if (!te.held.isEmpty()) {                                   // the item sitting on the plate
            GlStateManager.translate(0.5, 13.5 / 16.0, 0.5);
            boolean block = te.held.getItem() instanceof ItemBlock;
            GlStateManager.rotate(90, 1, 0, 0);
            GlStateManager.scale(block ? 0.5 : 0.6, block ? 0.5 : 0.6, block ? 0.5 : 0.6);
            this.mc.getRenderItem().renderItem(te.held, ItemCameraTransforms.TransformType.FIXED);
            this.rebindTex();
        }
        GlStateManager.popMatrix();

        Vec3d origin = new Vec3d(te.getPos());
        for (TileEntityWeightedEjector.Flying fl : new java.util.ArrayList<>(te.flying)) {
            float t = fl.t + pt;
            Vec3d p = te.launcher.globalPos(t, f, te.getPos()).subtract(origin);
            GlStateManager.pushMatrix();
            GlStateManager.translate(p.x, p.y, p.z);
            GlStateManager.rotate(t * 20, 0, 1, 0);
            GlStateManager.scale(0.6, 0.6, 0.6);
            this.mc.getRenderItem().renderItem(fl.stack, ItemCameraTransforms.TransformType.FIXED);
            GlStateManager.popMatrix();
            this.rebindTex();
        }
    }

    /** Create: center, rotY(180 + horizontalAngle), uncenter, pivot (0, 11.25, 0.75)/16, rotX(-angle) */
    private void lidTransform(EnumFacing f, float angle) {
        GlStateManager.translate(0.5, 0.5, 0.5);
        GlStateManager.rotate(180 + EntityLauncher.horizontalAngle(f), 0, 1, 0);
        GlStateManager.translate(-0.5, -0.5, -0.5);
        GlStateManager.translate(0, 11.25 / 16, 0.75 / 16);
        GlStateManager.rotate(-angle, 1, 0, 0);
        GlStateManager.translate(0, -11.25 / 16, -0.75 / 16);
    }
}
