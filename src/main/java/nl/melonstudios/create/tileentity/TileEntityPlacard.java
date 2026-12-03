package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import nl.melonstudios.create.block.BlockAnalogLever;

import java.io.IOException;

/** the placard's shown item and its 19-tick pulse (the pulse uses the analog lever's power path: state 15) */
public class TileEntityPlacard extends TileEntityAnalogLever {
    public ItemStack held = ItemStack.EMPTY;
    public int poweredTicks;

    public void pulse() {
        this.poweredTicks = 19;
        this.state = 15;
        this.sync();
        this.updatePower();
    }

    private void updatePower() {
        net.minecraft.block.state.IBlockState s = this.world.getBlockState(this.pos);
        this.world.notifyNeighborsOfStateChange(this.pos, s.getBlock(), false);
        if (s.getBlock() instanceof BlockAnalogLever)
            this.world.notifyNeighborsOfStateChange(this.pos.offset(BlockAnalogLever.attachedTo(s)), s.getBlock(), false);
    }

    @Override
    public void tick() {
        if (this.world.isRemote || this.poweredTicks == 0) return;
        if (--this.poweredTicks > 0) return;
        this.state = 0;
        this.sync();
        this.updatePower();
    }

    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        this.held = new ItemStack(c.getCompoundTag("Item"));
        this.poweredTicks = c.getInteger("PoweredTicks");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        c.setTag("Item", this.held.writeToNBT(new NBTTagCompound()));
        c.setInteger("PoweredTicks", this.poweredTicks);
        return c;
    }

    @Override
    public void writePacket(TrackedByteBuf buf) {
        super.writePacket(buf);
        ByteBuf temp = Unpooled.buffer();
        new PacketBuffer(temp).writeCompoundTag(this.held.writeToNBT(new NBTTagCompound()));
        buf.writeInt(temp.readableBytes());
        buf.writeBytes(temp);
    }

    @Override
    public void readPacket(ByteBuf buf) {
        super.readPacket(buf);
        int n = buf.readInt();
        try {
            NBTTagCompound tag = new PacketBuffer(buf.readSlice(n)).readCompoundTag();
            this.held = tag == null ? ItemStack.EMPTY : new ItemStack(tag);
        } catch (IOException e) { this.held = ItemStack.EMPTY; }
    }
}
