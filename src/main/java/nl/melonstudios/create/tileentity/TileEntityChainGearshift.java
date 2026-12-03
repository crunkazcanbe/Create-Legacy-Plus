package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;

import java.io.IOException;

/** Create's ChainGearshiftBlockEntity: redstone strength speeds the chain up, re-linking the network on change */
public class TileEntityChainGearshift extends TileEntityChainDrive {
    public int signal;
    private boolean signalChanged;

    @Override
    public float modifier() { return this.signal == 0 ? 1F : 1F + (this.signal + 1) / 16F; }

    @Override
    public void neighbourChanged() {
        if (this.world != null && this.world.isBlockIndirectlyGettingPowered(this.pos) != this.signal) this.signalChanged = true;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.world.isRemote) return;
        if (this.world.getTotalWorldTime() % 40 == 0) this.neighbourChanged();
        if (!this.signalChanged) return;
        this.signalChanged = false;
        this.detachKinetics();
        this.clearKineticInformation();
        this.signal = this.world.isBlockIndirectlyGettingPowered(this.pos);
        this.attachKinetics();
        this.sync();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setInteger("Signal", this.signal); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.signal = nbt.getInteger("Signal"); }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); buf.writeInt(this.signal); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);
        int was = this.signal;
        this.signal = buf.readInt();
        if (was != this.signal && this.world != null) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }
}
