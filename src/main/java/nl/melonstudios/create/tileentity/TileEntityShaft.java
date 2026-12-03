package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

public class TileEntityShaft extends TileEntityKinetic {
    /** Create Legacy+ bracket on this shaft: -1 none, else (metal ? 6 : 0) + facing index (see BlockBracket) */
    public int bracket = -1;

    @SideOnly(Side.CLIENT)
    public EnumFacing.Axis getRenderAxis() {
        return this.getState().getValue(BlockStateProperties.AXIS);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound compound) {
        super.writeToNBT(compound);
        if (this.bracket >= 0) compound.setByte("Bracket", (byte) this.bracket);
        return compound;
    }

    @Override
    public void readFromNBT(NBTTagCompound compound) {
        super.readFromNBT(compound);
        this.bracket = compound.hasKey("Bracket") ? compound.getByte("Bracket") : -1;
    }

    @Override
    public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException {
        super.writePacket(buf);
        buf.writeByte(this.bracket);
    }

    @Override
    public void readPacket(ByteBuf buf) throws java.io.IOException {
        super.readPacket(buf);
        this.bracket = buf.isReadable() ? buf.readByte() : -1;
    }
}
