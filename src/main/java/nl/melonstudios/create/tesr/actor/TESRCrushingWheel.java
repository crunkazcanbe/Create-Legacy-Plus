package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityCrushingWheel;
import nl.melonstudios.create.util.EnumRenderPart;

/** spins the 2-block-wide wheel around its axis */
@SideOnly(Side.CLIENT)
public class TESRCrushingWheel extends TESRKineticBase<TileEntityCrushingWheel> {
    @Override
    protected void render(TileEntityCrushingWheel te, float pt, float alpha) {
        EnumFacing.Axis axis = te.getState().getValue(BlockKineticRotatedPillarBase.AXIS);
        IBlockState state = BlockRender.byEnum(EnumRenderPart.getCrushingWheel(axis));
        IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(state);
        // neighbouring wheels sit 2 blocks apart: every other one is turned half a tooth so the teeth interlock
        int across = axis == EnumFacing.Axis.X ? te.getPos().getZ() : te.getPos().getX();
        float offset = ((across >> 1) & 1) == 1 ? 11.25F : 0F;
        this.rotateModel(this.calculateAngle(te, axis, pt, 1.0F, true) + offset, axis, model, state, 1.0F);
    }
}
