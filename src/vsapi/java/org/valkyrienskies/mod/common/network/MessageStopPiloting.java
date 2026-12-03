package org.valkyrienskies.mod.common.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

public class MessageStopPiloting implements IMessage {
    public MessageStopPiloting(BlockPos pos) { }
    public MessageStopPiloting() { }
    public void fromBytes(ByteBuf buf) { }
    public void toBytes(ByteBuf buf) { }
}
