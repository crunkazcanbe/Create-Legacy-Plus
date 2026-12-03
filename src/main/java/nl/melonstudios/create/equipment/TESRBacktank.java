package nl.melonstudios.create.equipment;

import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tesr.TESRKineticBase;

/** Create's BacktankRenderer (MIT): the shaft sticking out of the top turns with the network */
@SideOnly(Side.CLIENT)
public class TESRBacktank extends TESRKineticBase<TileEntityBacktank> {
    @Override
    protected void render(TileEntityBacktank te, float pt, float alpha) {
        this.spinHalfShaft(te, te.getSpeed(), EnumFacing.UP, pt);
    }
}
