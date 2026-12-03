package org.valkyrienskies.mod.common.piloting;

import io.netty.buffer.ByteBuf;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;

public class PilotControlsMessage implements IMessage {
    public int getUsedControls() { return 0; }
    public void fromBytes(ByteBuf buf) { }
    public void toBytes(ByteBuf buf) { }
}
