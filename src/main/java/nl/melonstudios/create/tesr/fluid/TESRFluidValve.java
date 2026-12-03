package nl.melonstudios.create.tesr.fluid;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.fluid.BlockFluidValve;
import nl.melonstudios.create.block.fluid.BlockModelOnly;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.fluid.TileEntityFluidValve;

/** Fluid Valve: the input half-shaft spins, the handle turns a quarter turn as the valve opens (Create's FluidValveRenderer, MIT) */
@SideOnly(Side.CLIENT)
public class TESRFluidValve extends TESRKineticBase<TileEntityFluidValve> {
    @Override
    protected void render(TileEntityFluidValve te, float pt, float alpha) {
        IBlockState s = te.getWorld().getBlockState(te.getPos());
        if (!(s.getBlock() instanceof BlockFluidValve)) return;
        EnumFacing shaft = BlockFluidValve.shaftSide(s);
        this.spinHalfShaft(te, te.getSpeed(), shaft, pt);
        EnumFacing.Axis axis = shaft.getAxis();
        IBlockState handle = BlockInit.FLUID_VALVE_HANDLE.getDefaultState().withProperty(BlockModelOnly.AXIS, axis);
        IBakedModel model = this.mc.getBlockRendererDispatcher().getModelForState(handle);
        float p = te.prevPointer + (te.pointer - te.prevPointer) * pt;
        this.rotateModel(-90F * p, axis, model, handle, 1.0F);
    }
}
