package org.valkyrienskies.mod.common.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

public class MessageStartPiloting implements IMessage {
    public MessageStartPiloting(BlockPos pos) { }
    public MessageStartPiloting() { }
    public void fromBytes(ByteBuf buf) { }
    public void toBytes(ByteBuf buf) { }
}
