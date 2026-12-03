package nl.melonstudios.create.equipment;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import nl.melonstudios.create.tileentity.TileEntityOptimizedBase;

import java.io.IOException;

/** Create's ClipboardBlockEntity (MIT): holds the placed clipboard item (its pages) and syncs it to clients */
public class TileEntityClipboard extends TileEntityOptimizedBase {
    public ItemStack item = ItemStack.EMPTY;

    public void setItem(ItemStack s) {
        this.item = s.copy();
        this.item.setCount(1);
        this.sync();
    }

    @Override public void tick() { }
    @Override public void tickLazy() { }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        c.setTag("Item", this.item.writeToNBT(new NBTTagCompound()));
        return c;
    }

    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        this.item = new ItemStack(c.getCompoundTag("Item"));
    }

    @Override
    public void writePacket(TrackedByteBuf buf) {
        ByteBuf temp = Unpooled.buffer();
        new PacketBuffer(temp).writeCompoundTag(this.item.writeToNBT(new NBTTagCompound()));
        buf.writeInt(temp.readableBytes());
        buf.writeBytes(temp);
    }

    @Override
    public void readPacket(ByteBuf buf) {
        int n = buf.readInt();
        try {
            NBTTagCompound tag = new PacketBuffer(buf.readSlice(n)).readCompoundTag();
            this.item = tag == null ? ItemStack.EMPTY : new ItemStack(tag);
        } catch (IOException e) { this.item = ItemStack.EMPTY; }
    }
}
