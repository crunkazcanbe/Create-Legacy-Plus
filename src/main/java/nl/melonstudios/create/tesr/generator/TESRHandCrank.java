package nl.melonstudios.create.tesr.generator;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraft.client.renderer.GlStateManager;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.util.EnumRenderPart;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.generator.TileEntityHandCrank;

@SideOnly(Side.CLIENT)
public class TESRHandCrank extends TESRKineticBase<TileEntityHandCrank> {
    public TESRHandCrank() {
        for (int i = 0; i < 6; i++) this.facings[i] = BlockInit.HAND_CRANK.getStateFromMeta(i);
    }

    protected final IBlockState[] facings = new IBlockState[6];
    @Override
    protected void render(TileEntityHandCrank te, float pt, float alpha) {
        EnumFacing facing = te.getRenderFacing();
        IBlockState state = this.facings[facing.getIndex()];
        IBakedModel model = Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(state);

        this.spinModel(te, pt, facing.getAxis(), model, state, 1.0F);

        // Create's handle partial: modelled pointing north, turned to face out of the crank, spun with the shaft
        IBlockState handle = BlockRender.byEnum(EnumRenderPart.HAND_CRANK_HANDLE);
        GlStateManager.pushMatrix();
        this.glRotate(this.calculateAngle(te, facing.getAxis(), pt, 1.0F, true), facing.getAxis());
        GlStateManager.translate(0.5F, 0.5F, 0.5F);
        switch (facing) {
            case SOUTH: GlStateManager.rotate(180, 0, 1, 0); break;
            case EAST: GlStateManager.rotate(-90, 0, 1, 0); break;
            case WEST: GlStateManager.rotate(90, 0, 1, 0); break;
            case UP: GlStateManager.rotate(90, 1, 0, 0); break;
            case DOWN: GlStateManager.rotate(-90, 1, 0, 0); break;
            default: break;
        }
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
        this.renderBakedModel(1.0F, Minecraft.getMinecraft().getBlockRendererDispatcher().getModelForState(handle), handle);
        GlStateManager.popMatrix();
    }
}
