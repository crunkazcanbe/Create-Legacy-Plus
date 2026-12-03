package nl.melonstudios.create.tesr;

import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityShaft;

import javax.annotation.ParametersAreNonnullByDefault;

@ParametersAreNonnullByDefault
@SideOnly(Side.CLIENT)
public class TESRShaft extends TESRKineticBase<TileEntityShaft> {
    @Override
    protected void render(TileEntityShaft te, float pt, float alpha) {
        this.spinShaft(te, pt, te.getRenderAxis());
        if (te.bracket >= 0 && te.getState().getBlock() == nl.melonstudios.create.init.BlockInit.SHAFT) {
            // Create Legacy+: a wooden / metal bracket clamped to the shaft (static)
            net.minecraft.block.state.IBlockState b = nl.melonstudios.create.block.deco.BlockBracket.modelState(te.bracket,
                    te.getRenderAxis(), nl.melonstudios.create.block.deco.BlockBracket.Kind.SHAFT);
            this.renderBakedModel(1.0F, this.mc.getBlockRendererDispatcher().getModelForState(b), b);
        }
    }
}
