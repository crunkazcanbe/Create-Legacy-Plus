package nl.melonstudios.create.legacyplus;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/** vanilla-synced tile entity base for the Legacy+ blocks: save() / load() go to disk and to the client alike */
public abstract class LPTileBase extends TileEntity {
    protected abstract void save(NBTTagCompound tag);

    protected abstract void load(NBTTagCompound tag);

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        this.save(tag);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.load(tag);
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newSate) { return oldState.getBlock() != newSate.getBlock(); }

    /** save + send to watching clients */
    public void sync() {
        this.markDirty();
        if (this.world != null && !this.world.isRemote) {
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }
    }
}
