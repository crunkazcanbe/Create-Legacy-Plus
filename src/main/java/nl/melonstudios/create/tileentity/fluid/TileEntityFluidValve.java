package nl.melonstudios.create.tileentity.fluid;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import nl.melonstudios.create.block.fluid.BlockFluidValve;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

/**
 * Fluid Valve (port of Create's FluidValveBlockEntity, MIT, simibubi): positive rotation winds the pointer open,
 * negative rotation winds it shut (no rotation leaves it where it is), at |speed| / 16 / 20 per tick; the block only opens / closes at the end stops.
 */
public class TileEntityFluidValve extends TileEntityKinetic {
    public float pointer, prevPointer;

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world == null) return;
        float target = this.getSpeed() > 0 ? 1 : 0;
        float step = Math.min(1, Math.abs(this.getSpeed()) / 16F / 20F);
        this.prevPointer = this.pointer;
        if (this.pointer < target) this.pointer = Math.min(target, this.pointer + step);
        else if (this.pointer > target) this.pointer = Math.max(target, this.pointer - step);
        if (this.world.isRemote) return;
        IBlockState s = this.world.getBlockState(this.pos);
        if (!(s.getBlock() instanceof BlockFluidValve)) return;
        boolean open = s.getValue(BlockFluidValve.OPEN);
        if (open && this.pointer == 0) this.world.setBlockState(this.pos, s.withProperty(BlockFluidValve.OPEN, false), 3);
        else if (!open && this.pointer == 1) this.world.setBlockState(this.pos, s.withProperty(BlockFluidValve.OPEN, true), 3);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        compound.setFloat("Pointer", this.pointer);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.pointer = this.prevPointer = compound.getFloat("Pointer");
    }
}
