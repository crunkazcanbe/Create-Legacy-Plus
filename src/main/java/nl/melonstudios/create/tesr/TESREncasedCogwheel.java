package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockEncasedCogwheel;
import nl.melonstudios.create.block.BlockRender;
import nl.melonstudios.create.tileentity.TileEntityEncasedCogwheel;
import nl.melonstudios.create.util.EnumRenderPart;

/** Port of Create's EncasedCogRenderer (MIT): shaftless cog + a half shaft on every end that has a shaft connection. */
@SideOnly(Side.CLIENT)
public class TESREncasedCogwheel extends TESRKineticBase<TileEntityEncasedCogwheel> {
    private final IBlockState[] largeCogs = {
            BlockRender.byEnum(EnumRenderPart.SHAFTLESS_LARGE_COG_X),
            BlockRender.byEnum(EnumRenderPart.SHAFTLESS_LARGE_COG_Y),
            BlockRender.byEnum(EnumRenderPart.SHAFTLESS_LARGE_COG_Z)
    };

    @Override
    protected void render(TileEntityEncasedCogwheel te, float pt, float alpha) {
        IBlockState state = te.getState();
        if (!(state.getBlock() instanceof BlockEncasedCogwheel)) return;
        EnumFacing.Axis axis = state.getValue(BlockEncasedCogwheel.AXIS);
        float speed = te.getSpeed();
        if (te.isLarge()) {
            IBlockState cog = this.largeCogs[axis.ordinal()];
            IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(cog);
            this.rotateModel(this.calculateAngle(te, axis, pt, speed), axis, model, cog, 1.0F);
        } else {
            this.spinShaftlessCog(te, speed, axis, pt);
        }
        if (state.getValue(BlockEncasedCogwheel.TOP_SHAFT))
            this.spinHalfShaft(te, speed, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis), pt);
        if (state.getValue(BlockEncasedCogwheel.BOTTOM_SHAFT))
            this.spinHalfShaft(te, speed, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, axis), pt);
        // Bits 'n' Bobs chain drive, drawn by its controller cog
        if (te.chain.isController()) nl.melonstudios.create.bitsnbobs.ChainRenderer.render(te, this.getAdjustedTime(pt));
    }
}
