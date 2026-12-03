package nl.melonstudios.create.tileentity.fluid;

import net.minecraft.nbt.NBTTagCompound;

/** which of the six faces of an Encased Fluid Pipe are open (bit = EnumFacing index) */
public class TileEntityEncasedFluidPipe extends TileEntitySimpleSynced {
    public int mask;

    @Override
    protected void writeData(NBTTagCompound tag) { tag.setByte("Open", (byte) this.mask); }

    @Override
    protected void readData(NBTTagCompound tag) { this.mask = tag.getByte("Open") & 63; }
}
