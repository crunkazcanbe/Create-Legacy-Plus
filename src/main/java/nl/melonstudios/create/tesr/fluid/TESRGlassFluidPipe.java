package nl.melonstudios.create.tesr.fluid;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.fluid.BlockAxisPipe;
import nl.melonstudios.create.tesr.TESRFluidTank;
import nl.melonstudios.create.tileentity.fluid.TileEntityGlassFluidPipe;

/** the fluid core seen through a Glass Fluid Pipe */
@SideOnly(Side.CLIENT)
public class TESRGlassFluidPipe extends TileEntitySpecialRenderer<TileEntityGlassFluidPipe> {
    @Override
    public void render(TileEntityGlassFluidPipe te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        if (te.fluid == null || te.fluid.getFluid() == null) return;
        net.minecraft.block.state.IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockAxisPipe)) return;
        float lo = 5.01F / 16F, hi = 10.99F / 16F;
        switch (s.getValue(BlockAxisPipe.AXIS)) {
            case X: TESRFluidTank.box(te.fluid, x, y, z, 0, lo, lo, 1, hi, hi); break;
            case Z: TESRFluidTank.box(te.fluid, x, y, z, lo, lo, 0, hi, hi, 1); break;
            default: TESRFluidTank.box(te.fluid, x, y, z, lo, 0, lo, hi, 1, hi);
        }
    }
}
