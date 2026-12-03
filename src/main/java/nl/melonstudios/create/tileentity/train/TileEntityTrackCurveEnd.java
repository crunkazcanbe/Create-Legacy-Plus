package nl.melonstudios.create.tileentity.train;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

import javax.annotation.Nullable;

public class TileEntityTrackCurveEnd extends TileEntity {
    @Nullable public BlockPos curve;

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); if (this.curve != null) nbt.setLong("Curve", this.curve.toLong()); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.curve = nbt.hasKey("Curve") ? BlockPos.fromLong(nbt.getLong("Curve")) : null; }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }
}
