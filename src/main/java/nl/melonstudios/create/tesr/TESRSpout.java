package nl.melonstudios.create.tesr;

import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntitySpout;

/** Create's SpoutRenderer: the fluid level inside, and the stream that thickens then thins while it pours */
@SideOnly(Side.CLIENT)
public class TESRSpout extends TileEntitySpecialRenderer<TileEntitySpout> {
    @Override
    public void render(TileEntitySpout te, double x, double y, double z, float pt, int destroyStage, float alpha) {
        FluidStack fs = te.tank.getFluid();
        if (fs == null || fs.amount <= 0) return;
        float level = Math.max(fs.amount / (float) te.tank.getCapacity(), 0.175F);
        float min = 2.5F / 16F, max = min + 11F / 16F;
        TESRFluidTank.box(fs, x, y, z, min, min, min, max, min + 11F / 16F * level, max);
        if (te.processingTicks < 0) return;
        float p = te.processingTicks - pt;
        float prog = Math.max(0, Math.min(1, 1 - (p - 5) / 10));
        float radius = (float) (1 - Math.pow(2 * prog - 1, 2));           // 0 -> 1 -> 0 over the pour
        if (radius <= 0.01F) return;
        float w = radius / 32F;
        TESRFluidTank.box(fs, x, y, z, 0.5F - w, -1.2F, 0.5F - w, 0.5F + w, 0F, 0.5F + w);
    }
}
