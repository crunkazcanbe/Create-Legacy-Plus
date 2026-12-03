package nl.melonstudios.create.tesr;

import net.minecraft.block.state.IBlockState;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.tileentity.TileEntityChainDrive;

/** the shaft turning through the chain drive's casing */
@SideOnly(Side.CLIENT)
public class TESRChainDrive extends TESRKineticBase<TileEntityChainDrive> {
    @Override
    protected void render(TileEntityChainDrive te, float pt, float alpha) {
        IBlockState s = te.getState();
        if (s.getBlock() instanceof BlockEncasedShaftBase) this.spinShaft(te, pt, s.getValue(BlockEncasedShaftBase.AXIS));
    }
}
