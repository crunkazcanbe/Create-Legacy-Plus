package nl.melonstudios.create.tileentity.train;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.train.TrackPath;

/** Holds the curve's radius (any size when laid with Create's curve placement; old pieces = 3) and lets it draw outside its block. */
public class TileEntityTrackCurve extends TileEntity {
    public int radius = TrackPath.RADIUS;

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) { super.writeToNBT(c); c.setInteger("Radius", this.radius); return c; }

    @Override
    public void readFromNBT(NBTTagCompound c) { super.readFromNBT(c); this.radius = c.hasKey("Radius") ? Math.max(1, c.getInteger("Radius")) : TrackPath.RADIUS; }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(this.radius + 2); }

    @Override
    @SideOnly(Side.CLIENT)
    public double getMaxRenderDistanceSquared() { return 160 * 160; }
}
