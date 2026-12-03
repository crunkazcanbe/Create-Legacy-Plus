package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

/** holds the lever's strength (0-15); the client eases the handle toward it */
public class TileEntityAnalogLever extends TileEntityOptimizedBase {
    public int state;
    public float shown, prevShown;

    @Override
    public void tick() {
        this.prevShown = this.shown;
        this.shown += (this.state - this.shown) * 0.4F;              // Create chases the value too
    }

    @Override
    public void tickLazy() {}

    @Override
    public void readFromNBT(NBTTagCompound c) { super.readFromNBT(c); this.state = c.getInteger("State"); }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) { super.writeToNBT(c); c.setInteger("State", this.state); return c; }

    @Override
    public void writePacket(TrackedByteBuf buf) { buf.writeInt(this.state); }

    @Override
    public void readPacket(ByteBuf buf) { this.state = buf.readInt(); }
}
