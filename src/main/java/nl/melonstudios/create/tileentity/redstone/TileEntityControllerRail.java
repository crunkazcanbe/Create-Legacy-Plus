package nl.melonstudios.create.tileentity.redstone;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/** the Controller Rail's POWER (0-15), which Create keeps in the block state; synced for the redstone tint */
public class TileEntityControllerRail extends TileEntity {
    public int power;

    public void setPower(int p) {
        if (p == this.power) return;
        this.power = p;
        this.markDirty();
        IBlockState s = this.world.getBlockState(this.pos);
        this.world.notifyBlockUpdate(this.pos, s, s, 3);
        // Create: placeAndNotify - neighbours (and so the next rails of the line) re-evaluate
        this.world.notifyNeighborsOfStateChange(this.pos, s.getBlock(), false);
        this.world.notifyNeighborsOfStateChange(this.pos.down(), s.getBlock(), false);
        this.world.updateComparatorOutputLevel(this.pos, s.getBlock());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setByte("Power", (byte) this.power);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        int old = this.power;
        this.power = nbt.getByte("Power");
        if (this.world != null && this.world.isRemote && old != this.power) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
