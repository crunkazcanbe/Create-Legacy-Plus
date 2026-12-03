package nl.melonstudios.create.network.spacket;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumHand;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.item.ItemSchedule;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;

/** client -> server: the text of a schedule the player is holding */
public class SPacketScheduleEdit extends SPacketBase {
    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        EnumHand hand = data.readBoolean() ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
        String text = data.readString(400);
        player.getServerWorld().addScheduledTask(() -> {
            ItemStack s = player.getHeldItem(hand);
            if (!(s.getItem() instanceof ItemSchedule)) return;           // trust boundary: only edit a schedule actually held
            if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
            s.getTagCompound().setString("Stops", text.length() > 360 ? text.substring(0, 360) : text);
        });
        return null;
    }

    public FMLProxyPacket create(EnumHand hand, String text) {
        PacketBuffer data = this.buf();
        data.writeBoolean(hand == EnumHand.OFF_HAND);
        data.writeString(text);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
