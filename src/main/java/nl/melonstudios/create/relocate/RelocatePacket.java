package nl.melonstudios.create.relocate;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.item.ItemWrench;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;
import nl.melonstudios.create.tileentity.actor.ContraptionMover;

import javax.annotation.Nullable;

/** client -> server: put a picked-up train / contraption down (Create's TrainRelocationPacket + our Creative Mover) */
public class RelocatePacket extends SPacketBase {
    public static final RelocatePacket INSTANCE = new RelocatePacket();
    public static final int WRENCH_TRAIN = 0, MOVER_TRAIN = 1, MOVER_KEEP = 2, MOVER_BLOCKS = 3;
    /** Create checks 2 x maxTrackPlacementLength (32) */
    static final double WRENCH_RANGE = 64;

    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        int id = data.readVarInt(), kind = data.readByte();
        BlockPos target = data.readBlockPos(), grabbed = data.readBlockPos();
        int arg = data.readByte();
        player.getServerWorld().addScheduledTask(() -> run(player, id, kind, target, grabbed, arg));
        return null;
    }

    private static void run(EntityPlayerMP player, int id, int kind, BlockPos target, BlockPos grabbed, int arg) {
        Entity e = player.world.getEntityByID(id);      // same dimension: only this world's entities
        if (!(e instanceof EntityContraptionBase) || player.isSpectator() || !player.world.isBlockLoaded(target)) return;
        ItemStack held = player.getHeldItemMainhand();
        String why;
        if (kind == WRENCH_TRAIN) {
            // trust boundary like Create's packet: wrench in hand, close to the carriage and to the clicked track
            if (!(held.getItem() instanceof ItemWrench) || !(e instanceof EntityContraptionTrain)) return;
            if (player.getDistanceSq(e) > WRENCH_RANGE * WRENCH_RANGE || player.getDistanceSq(target) > WRENCH_RANGE * WRENCH_RANGE) {
                CreateLegacy.logger.warn("{} could not relocate a train: too far away", player.getName());
                return;
            }
            why = ((EntityContraptionTrain) e).relocate(target, EnumFacing.getHorizontal(arg), false, false).why;
        } else {
            boolean allowed = player.capabilities.isCreativeMode || player.canUseCommand(2, "");
            if (!allowed || held.getItem() != RelocateInit.CREATIVE_MOVER || player.getDistanceSq(target) > 128 * 128) return;
            if (kind == MOVER_TRAIN && e instanceof EntityContraptionTrain)
                why = ((EntityContraptionTrain) e).relocate(target, EnumFacing.getHorizontal(arg), false, true).why;
            else if (kind == MOVER_KEEP || kind == MOVER_BLOCKS)
                why = ContraptionMover.setDown(player.world, (EntityContraptionBase) e, target, grabbed, arg, kind == MOVER_KEEP);
            else return;
        }
        if (why == null) {
            player.sendStatusMessage(new TextComponentTranslation(kind == WRENCH_TRAIN || kind == MOVER_TRAIN ? "create.relocate.success" : "create.mover.success")
                    .setStyle(new net.minecraft.util.text.Style().setColor(TextFormatting.GREEN)), true);
        } else {
            player.sendStatusMessage(new TextComponentTranslation(why).setStyle(new net.minecraft.util.text.Style().setColor(TextFormatting.RED)), true);
        }
    }

    public FMLProxyPacket create(int entity, int kind, BlockPos target, BlockPos grabbed, int arg) {
        PacketBuffer b = this.buf();
        b.writeVarInt(entity);
        b.writeByte(kind);
        b.writeBlockPos(target);
        b.writeBlockPos(grabbed);
        b.writeByte(arg);
        return new FMLProxyPacket(b, CreateLegacyPacketManager.CHANNEL);
    }
}
