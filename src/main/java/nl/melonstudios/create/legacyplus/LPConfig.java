package nl.melonstudios.create.legacyplus;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;

import javax.annotation.Nullable;

/**
 * The Legacy+ group's one serverbound packet (id 80 in CreateLegacyPacketManager): screens send their settings as
 * NBT to a block (kind 0) or to the held item (kind 1); kind 2 is a click on Contraption Controls riding a contraption.
 * The server re-checks distance and clips every string, so a modified client cannot reach further than a click.
 */
public final class LPConfig extends SPacketBase {
    public static final LPConfig PACKET = new LPConfig();

    /** a tile entity whose screen sends its settings here */
    public interface Configurable {
        void applyConfig(EntityPlayer player, NBTTagCompound tag);
    }

    /** an item whose screen sends its settings here */
    public interface ConfigurableItem {
        void applyConfig(EntityPlayer player, ItemStack stack, NBTTagCompound tag);
    }

    public static String clip(String s, int max) {
        s = s == null ? "" : s.replaceAll("\\p{Cntrl}", "");
        return s.length() > max ? s.substring(0, max) : s;
    }

    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) throws Throwable {
        int kind = data.readByte();
        if (kind == 0) {
            BlockPos pos = data.readBlockPos();
            NBTTagCompound tag = data.readCompoundTag();
            if (tag == null || nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64 || !player.world.isBlockLoaded(pos)) return null;
            player.getServerWorld().addScheduledTask(() -> {
                TileEntity te = player.world.getTileEntity(pos);
                if (te instanceof Configurable) ((Configurable) te).applyConfig(player, tag);
                else FactoryPanels.unbound(player, pos, tag);   // factory gauge: link to a Redstone/Display Link, relocate onto an empty spot
            });
        } else if (kind == 1) {
            EnumHand hand = data.readBoolean() ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
            NBTTagCompound tag = data.readCompoundTag();
            if (tag == null) return null;
            player.getServerWorld().addScheduledTask(() -> {
                ItemStack held = player.getHeldItem(hand);
                if (held.getItem() instanceof ConfigurableItem) ((ConfigurableItem) held.getItem()).applyConfig(player, held, tag);
            });
        } else if (kind == 2) {
            int id = data.readInt();
            BlockPos local = data.readBlockPos();
            int action = data.readByte(), arg = data.readInt();
            player.getServerWorld().addScheduledTask(() -> {
                Entity e = player.world.getEntityByID(id);
                if (e instanceof EntityContraptionBase && player.getDistanceSq(e) < 64 * 64)
                    ContraptionControls.onContraptionClick(player, (EntityContraptionBase) e, local, action, arg);
            });
        }
        return null;
    }

    public FMLProxyPacket toBlock(BlockPos pos, NBTTagCompound tag) {
        PacketBuffer b = this.buf();
        b.writeByte(0);
        b.writeBlockPos(pos);
        b.writeCompoundTag(tag);
        return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
    }

    public FMLProxyPacket toItem(EnumHand hand, NBTTagCompound tag) {
        PacketBuffer b = this.buf();
        b.writeByte(1);
        b.writeBoolean(hand == EnumHand.OFF_HAND);
        b.writeCompoundTag(tag);
        return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
    }

    public FMLProxyPacket contraptionClick(int entityId, BlockPos local, int action, int arg) {
        PacketBuffer b = this.buf();
        b.writeByte(2);
        b.writeInt(entityId);
        b.writeBlockPos(local);
        b.writeByte(action);
        b.writeInt(arg);
        return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
    }
}
