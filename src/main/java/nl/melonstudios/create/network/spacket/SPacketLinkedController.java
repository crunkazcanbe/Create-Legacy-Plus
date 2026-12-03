package nl.melonstudios.create.network.spacket;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.internal.FMLProxyPacket;
import nl.melonstudios.create.item.ItemLinkedController;
import nl.melonstudios.create.network.CreateLegacyPacketManager;
import nl.melonstudios.create.network.SPacketBase;
import nl.melonstudios.create.savedata.WorldRedstoneSignals;
import nl.melonstudios.create.tileentity.redstone.TileEntityLecternController;
import nl.melonstudios.create.tileentity.redstone.TileEntityRedstoneLinker;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * client -> server for the Linked Controller (Create's LinkedControllerInputPacket / BindPacket / StopLecternPacket +
 * LinkedControllerServerHandler, MIT simibubi/Create). Input = which buttons are held (whole mask; the server sends
 * them on their frequencies from the player, or from the lectern). Held signals time out if the client goes quiet.
 */
public class SPacketLinkedController extends SPacketBase {
    private static final int INPUT = 0, BIND = 1, STOP_LECTERN = 2, BIND_TARGET = 3;
    private static final class Held { BlockPos pos; WorldRedstoneSignals.LinkFrequency[] freqs = new WorldRedstoneSignals.LinkFrequency[6]; long seen; }
    private static final Map<UUID, Held> HELD = new ConcurrentHashMap<>();

    @Nullable
    @Override
    public FMLProxyPacket handle(PacketBuffer data, EntityPlayerMP player) {
        int kind = data.readByte();
        if (kind == INPUT) {
            int mask = data.readByte() & 63;
            BlockPos lectern = data.readBoolean() ? data.readBlockPos() : null;
            player.getServerWorld().addScheduledTask(() -> input(player, mask, lectern));
        } else if (kind == BIND) {
            int button = data.readByte();
            BlockPos pos = data.readBlockPos();
            player.getServerWorld().addScheduledTask(() -> bind(player, button, pos));
        } else if (kind == BIND_TARGET) {
            int button = data.readByte();
            BlockPos pos = data.readBlockPos();
            net.minecraft.util.EnumFacing side = net.minecraft.util.EnumFacing.getFront(data.readByte());
            float hx = data.readFloat(), hy = data.readFloat(), hz = data.readFloat();
            player.getServerWorld().addScheduledTask(() -> bindTarget(player, button, pos, side, hx, hy, hz));
        } else if (kind == STOP_LECTERN) {
            BlockPos pos = data.readBlockPos();
            player.getServerWorld().addScheduledTask(() -> {
                if (!player.world.isBlockLoaded(pos)) return;
                TileEntity te = player.world.getTileEntity(pos);
                if (te instanceof TileEntityLecternController) ((TileEntityLecternController) te).tryStopUsing(player);
            });
        }
        return null;
    }

    private static ItemStack heldController(EntityPlayerMP player) {
        return player.getHeldItemMainhand().getItem() instanceof ItemLinkedController ? player.getHeldItemMainhand()
                : player.getHeldItemOffhand().getItem() instanceof ItemLinkedController ? player.getHeldItemOffhand() : ItemStack.EMPTY;
    }

    private static void bind(EntityPlayerMP player, int button, BlockPos pos) {
        ItemStack stack = heldController(player);
        if (stack.isEmpty() || player.isSpectator() || button < 0 || button > 5 || nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64 * 64 || !player.world.isBlockLoaded(pos)) return;
        TileEntity te = player.world.getTileEntity(pos);
        if (!(te instanceof TileEntityRedstoneLinker)) return;
        ItemLinkedController.bind(stack, button, ((TileEntityRedstoneLinker) te).frequency);
    }

    /** Pride: Clockwork's smart flap / gimbal link slots (see LinkBindTarget) */
    private static void bindTarget(EntityPlayerMP player, int button, BlockPos pos, net.minecraft.util.EnumFacing side, float hx, float hy, float hz) {
        ItemStack stack = heldController(player);
        if (stack.isEmpty() || player.isSpectator() || button < 0 || button > 5 || !player.world.isBlockLoaded(pos)) return;
        TileEntity te = player.world.getTileEntity(pos);
        if (!(te instanceof nl.melonstudios.create.util.LinkBindTarget)) return;
        if (nl.melonstudios.create.util.ShipSpace.distSq(player, pos) > 64 * 64) return;
        WorldRedstoneSignals.LinkFrequency f = ((nl.melonstudios.create.util.LinkBindTarget) te).bindFrequency(side, hx, hy, hz);
        if (f != null) ItemLinkedController.bind(stack, button, f);
    }

    private static void input(EntityPlayerMP player, int mask, @Nullable BlockPos lecternPos) {
        ItemStack stack;
        BlockPos from;
        if (lecternPos != null) {                                          // trust boundary: only the lectern's user
            TileEntity te = player.world.isBlockLoaded(lecternPos) ? player.world.getTileEntity(lecternPos) : null;
            boolean ok = te instanceof TileEntityLecternController && ((TileEntityLecternController) te).isUsedBy(player);
            stack = ok ? ((TileEntityLecternController) te).getController() : ItemStack.EMPTY;
            if (ok) ((TileEntityLecternController) te).setPressed(player.isSpectator() ? 0 : mask & 63);
            from = lecternPos;
        } else {
            stack = heldController(player);                                // only a held controller can send
            from = player.getPosition();
        }
        if (stack.isEmpty() || player.isSpectator()) mask = 0;
        WorldRedstoneSignals signals = WorldRedstoneSignals.get(player.world);
        Held old = HELD.remove(player.getUniqueID());
        if (old != null) for (WorldRedstoneSignals.LinkFrequency f : old.freqs) if (f != null) {
            signals.setHeldSignal(f, old.pos, 0);
            WorldRedstoneSignals.updateAllLinksOfFreq(player.world, signals, f);
        }
        if (mask == 0) return;
        Held h = new Held();
        h.pos = from;
        h.seen = player.world.getTotalWorldTime();
        for (int i = 0; i < 6; i++) {
            if ((mask & (1 << i)) == 0) continue;
            WorldRedstoneSignals.LinkFrequency f = ItemLinkedController.frequency(stack, i);
            if (f == WorldRedstoneSignals.LinkFrequency.EMPTY) continue;
            h.freqs[i] = f;
            signals.setHeldSignal(f, h.pos, 15);
            WorldRedstoneSignals.updateAllLinksOfFreq(player.world, signals, f);
        }
        HELD.put(player.getUniqueID(), h);
    }

    /** buttons let go if the client stops talking (Create's TIMEOUT 30 ticks) */
    public static void expire(net.minecraft.world.World world) {
        long now = world.getTotalWorldTime();
        HELD.entrySet().removeIf(e -> {
            Held h = e.getValue();
            if (now - h.seen < 30) return false;
            WorldRedstoneSignals signals = WorldRedstoneSignals.get(world);
            for (WorldRedstoneSignals.LinkFrequency f : h.freqs) if (f != null) { signals.setHeldSignal(f, h.pos, 0); WorldRedstoneSignals.updateAllLinksOfFreq(world, signals, f); }
            return true;
        });
    }

    public FMLProxyPacket input(int mask, @Nullable BlockPos lectern) {
        PacketBuffer data = this.buf();
        data.writeByte(INPUT);
        data.writeByte(mask);
        data.writeBoolean(lectern != null);
        if (lectern != null) data.writeBlockPos(lectern);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }

    public FMLProxyPacket bind(int button, BlockPos link) {
        PacketBuffer data = this.buf();
        data.writeByte(BIND);
        data.writeByte(button);
        data.writeBlockPos(link);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }

    public FMLProxyPacket bindTarget(int button, BlockPos target, net.minecraft.util.EnumFacing side, float hx, float hy, float hz) {
        PacketBuffer data = this.buf();
        data.writeByte(BIND_TARGET);
        data.writeByte(button);
        data.writeBlockPos(target);
        data.writeByte(side.getIndex());
        data.writeFloat(hx); data.writeFloat(hy); data.writeFloat(hz);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }

    public FMLProxyPacket stopLectern(BlockPos pos) {
        PacketBuffer data = this.buf();
        data.writeByte(STOP_LECTERN);
        data.writeBlockPos(pos);
        return new FMLProxyPacket(data, CreateLegacyPacketManager.CHANNEL);
    }
}
