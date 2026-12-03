package nl.melonstudios.create.tesr.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.actor.BlockGantryShaft;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityGantryShaft;

/** the gantry rack turning about its own axis (Create renders the whole block rotating) */
@SideOnly(Side.CLIENT)
public class TESRGantryShaft extends TESRKineticBase<TileEntityGantryShaft> {
    @Override
    protected void render(TileEntityGantryShaft te, float pt, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockGantryShaft)) return;
        s = s.getActualState(te.getWorld(), te.getPos());
        this.spinModel(te, pt, s.getValue(BlockGantryShaft.FACING).getAxis(), this.mc.getBlockRendererDispatcher().getModelForState(s), s, 1.0F);
    }
}
