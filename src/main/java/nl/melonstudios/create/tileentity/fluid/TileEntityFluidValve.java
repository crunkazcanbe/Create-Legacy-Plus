package nl.melonstudios.create.tileentity.fluid;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import nl.melonstudios.create.block.fluid.BlockFluidValve;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

/**
 * Fluid Valve (port of Create's FluidValveBlockEntity, MIT, simibubi): positive rotation winds the pointer open,
 * negative rotation winds it shut (no rotation leaves it where it is), at |speed| / 16 / 20 per tick; the block only opens / closes at the end stops.
 */
public class TileEntityFluidValve extends TileEntityKinetic implements nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions {
    /** Add-on hook (Create: Pipes'n Physics Legacy): tick() true = the add-on moved the pointer (throttle) itself */
    public interface Engine {
        boolean tick(TileEntityFluidValve valve);
        default java.util.Collection<nl.melonstudios.create.util.SubInteractionBox> boxes(TileEntityFluidValve valve) { return java.util.Collections.emptyList(); }
    }
    @javax.annotation.Nullable public static Engine ENGINE;
    /** add-on state (saved + synced) */
    public NBTTagCompound addonData = new NBTTagCompound();

    @Override
    public java.util.Collection<nl.melonstudios.create.util.SubInteractionBox> getSubInteractionBoxes() {
        return ENGINE == null ? java.util.Collections.emptyList() : ENGINE.boxes(this);
    }

    @Override
    public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException {
        super.writePacket(buf);
        buf.writeFloat(this.pointer);
        java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.CompressedStreamTools.write(this.addonData, new java.io.DataOutputStream(bo));
        byte[] b = bo.toByteArray();
        buf.writeInt(b.length).writeBytes(b);
    }

    private static byte[] readBytes(io.netty.buffer.ByteBuf buf) { byte[] b = new byte[buf.readInt()]; buf.readBytes(b); return b; }

    @Override
    public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException {
        super.readPacket(buf);
        float p = buf.readFloat();
        if (ENGINE != null) this.pointer = p;
        NBTTagCompound t = net.minecraft.nbt.CompressedStreamTools.read(new java.io.DataInputStream(new java.io.ByteArrayInputStream(readBytes(buf))));
        this.addonData = t == null ? new NBTTagCompound() : t;
    }

    public float pointer, prevPointer;

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world == null) return;
        if (ENGINE != null && ENGINE.tick(this)) return;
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
        if (!this.addonData.hasNoTags()) compound.setTag("AddonData", this.addonData);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.pointer = this.prevPointer = compound.getFloat("Pointer");
        this.addonData = compound.getCompoundTag("AddonData");
    }
}
