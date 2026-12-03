package nl.melonstudios.create.schematics;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ITickable;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;

/** Create's SchematicTableBlockEntity (MIT, simibubi/Create): slot 0 = empty schematic in, slot 1 = written schematic out */
public class TileEntitySchematicTable extends TileEntity implements ITickable {
    public final ItemStackHandler inventory = new ItemStackHandler(2) {
        @Override
        protected void onContentsChanged(int slot) { markDirty(); }

        @Override
        public boolean isItemValid(int slot, ItemStack s) {
            return slot == 0 && (s.getItem() == ItemInit.EMPTY_SCHEMATIC || s.getItem() == ItemInit.SCHEMATIC_AND_QUILL || s.getItem() == ItemInit.SCHEMATIC);
        }
    };
    public boolean isUploading, sendUpdate;
    @Nullable public String uploadingSchematic;
    public float uploadingProgress;

    @Override
    public void update() {
        if (sendUpdate && world != null && !world.isRemote) {
            sendUpdate = false;
            IBlockState s = world.getBlockState(pos);
            world.notifyBlockUpdate(pos, s, s, 6);
        }
    }

    public void startUpload(String schematic) {
        isUploading = true;
        uploadingProgress = 0;
        uploadingSchematic = schematic;
        sendUpdate = true;
        inventory.setStackInSlot(0, ItemStack.EMPTY);
    }

    public void finishUpload() {
        isUploading = false;
        uploadingProgress = 0;
        uploadingSchematic = null;
        sendUpdate = true;
    }

    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        inventory.deserializeNBT(c.getCompoundTag("Inventory"));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        c.setTag("Inventory", inventory.serializeNBT());
        return c;
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound c = writeToNBT(new NBTTagCompound());
        if (isUploading && uploadingSchematic != null) {
            c.setBoolean("Uploading", true);
            c.setString("Schematic", uploadingSchematic);
            c.setFloat("Progress", uploadingProgress);
        }
        return c;
    }

    @Override
    public void handleUpdateTag(NBTTagCompound c) {
        readFromNBT(c);
        isUploading = c.getBoolean("Uploading");
        uploadingSchematic = isUploading ? c.getString("Schematic") : null;
        uploadingProgress = isUploading ? c.getFloat("Progress") : 0;
    }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { handleUpdateTag(pkt.getNbtCompound()); }
}
