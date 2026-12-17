package nl.melonstudios.create.schematics;

import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.init.ItemInit;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.*;

/**
 * Create's ServerSchematicLoader (MIT, simibubi/Create): receives a schematic file from a Schematic Table screen in
 * chunks, writes it to schematics/uploaded/[player]/[name] and puts the written Schematic in the table's output.
 * Limits are Create's defaults: 256 KB per file, 1 KB per packet, 10 files per player, 600 idle ticks.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class ServerSchematicLoader {
    public static final int MAX_SCHEMATICS = 10, MAX_TOTAL_SIZE_KB = 256, MAX_PACKET_SIZE = 1024, IDLE_TIMEOUT = 600;

    private static final class Upload {
        final OutputStream stream;
        final long totalBytes;
        final TileEntitySchematicTable table;
        long bytesUploaded;
        int idleTime;
        Upload(OutputStream s, long total, TileEntitySchematicTable t) { stream = s; totalBytes = total; table = t; }
    }

    private static final Map<String, Upload> ACTIVE = new HashMap<>();

    private ServerSchematicLoader() { }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) return;
        for (String id : new ArrayList<>(ACTIVE.keySet()))
            if (ACTIVE.get(id).idleTime++ > IDLE_TIMEOUT) {
                CreateLegacy.logger.warn("Schematic Upload timed out: {}", id);
                cancel(id);
            }
    }

    private static File playerDir(EntityPlayerMP p) { return Schematic.resolve(Schematic.UPLOADED_DIR, p.getGameProfile().getName()); }

    public static void begin(EntityPlayerMP player, String schematic, long size) {
        String id = player.getGameProfile().getName() + "/" + schematic;
        File dir = playerDir(player);
        File file = dir == null ? null : Schematic.resolve(dir, schematic);
        if (file == null || !schematic.endsWith(".nbt")) {
            CreateLegacy.logger.warn("Rejected schematic upload {}", id);
            return;
        }
        if (size > MAX_TOTAL_SIZE_KB * 1000L) {
            player.sendMessage(new TextComponentString(TextFormatting.RED + "Your schematic exceeds limitations specified by the server. (" + size / 1000 + " KB)."));
            player.sendMessage(new TextComponentString(TextFormatting.RED + "The maximum allowed schematic file size is: " + MAX_TOTAL_SIZE_KB + " KB"));
            return;
        }
        if (ACTIVE.containsKey(id)) return;
        if (!(player.openContainer instanceof ContainerSchematic) || !((ContainerSchematic) player.openContainer).canWrite()) return;
        TileEntitySchematicTable table = (TileEntitySchematicTable) ((ContainerSchematic) player.openContainer).te;
        try {
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            if (file.exists() && !file.delete()) return;
            File[] files = dir.listFiles(File::isFile);
            if (files != null && files.length >= MAX_SCHEMATICS) {
                File oldest = Collections.min(Arrays.asList(files), Comparator.comparingLong(File::lastModified));
                if (!oldest.delete()) CreateLegacy.logger.warn("Could not delete old schematic {}", oldest);
            }
            ACTIVE.put(id, new Upload(new FileOutputStream(file), size, table));
            table.startUpload(schematic);
        } catch (IOException ex) {
            CreateLegacy.logger.error("Exception thrown when starting upload: {}", id, ex);
        }
    }

    public static void write(EntityPlayerMP player, String schematic, byte[] data) {
        String id = player.getGameProfile().getName() + "/" + schematic;
        Upload u = ACTIVE.get(id);
        if (u == null) return;
        u.bytesUploaded += data.length;
        if (data.length > MAX_PACKET_SIZE || u.bytesUploaded > u.totalBytes) {
            CreateLegacy.logger.warn("Bad schematic upload packet: {}", id);
            cancel(id);
            return;
        }
        try {
            u.stream.write(data);
            u.idleTime = 0;
            u.table.uploadingProgress = (float) ((double) u.bytesUploaded / u.totalBytes);
            u.table.sendUpdate = true;
        } catch (IOException ex) {
            CreateLegacy.logger.error("Exception thrown when uploading schematic: {}", id, ex);
            cancel(id);
        }
    }

    public static void finish(EntityPlayerMP player, String schematic) {
        String id = player.getGameProfile().getName() + "/" + schematic;
        Upload u = ACTIVE.remove(id);
        if (u == null) return;
        try {
            u.stream.close();
        } catch (IOException ex) {
            CreateLegacy.logger.error("Exception thrown when finishing upload: {}", id, ex);
            return;
        }
        CreateLegacy.logger.info("New Schematic Uploaded: {}", id);
        TileEntitySchematicTable table = u.table;
        if (table.isInvalid() || table.getWorld().getTileEntity(table.getPos()) != table) return;
        table.finishUpload();
        File f = Schematic.resolve(playerDir(player), schematic);
        Schematic s = f == null ? Schematic.EMPTY : Schematic.load(f);
        table.inventory.setStackInSlot(1, ItemSchematic.create(schematic, player.getGameProfile().getName(), s.size));
    }

    private static void cancel(String id) {
        Upload u = ACTIVE.remove(id);
        if (u == null) return;
        try {
            u.stream.close();
            File f = Schematic.resolve(Schematic.UPLOADED_DIR, id);
            if (f != null && f.exists() && !f.delete()) CreateLegacy.logger.warn("Could not delete {}", f);
        } catch (IOException ex) {
            CreateLegacy.logger.error("Exception thrown when cancelling upload: {}", id, ex);
        }
        u.table.finishUpload();
    }

    /** Create's SchematicPlacePacket: creative-only instant print of the schematic in the given hotbar slot */
    public static void placeInstantly(EntityPlayerMP player, int slot) {
        if (!player.capabilities.isCreativeMode || slot < 0 || slot > 8) return;
        ItemStack stack = player.inventory.getStackInSlot(slot);
        if (!(stack.getItem() instanceof ItemSchematic) || !ItemSchematic.deployed(stack)) return;
        BlockPos anchor = ItemSchematic.anchor(stack);
        if (player.getDistanceSq(anchor) > 256 * 256) return;
        Schematic s = ItemSchematic.load(stack, false);
        for (Schematic.Entry e : s.place(anchor, ItemSchematic.rotation(stack), ItemSchematic.mirror(stack)).values()) {
            if (!player.world.isBlockLoaded(e.pos) || e.state.getBlock() == Blocks.STRUCTURE_VOID) continue;
            player.world.setBlockState(e.pos, e.state, 2);
            if (e.nbt != null) {
                net.minecraft.tileentity.TileEntity te = player.world.getTileEntity(e.pos);
                if (te != null) {
                    net.minecraft.nbt.NBTTagCompound d = e.nbt.copy();
                    d.setInteger("x", e.pos.getX()); d.setInteger("y", e.pos.getY()); d.setInteger("z", e.pos.getZ());
                    te.readFromNBT(d);
                    te.mirror(ItemSchematic.mirror(stack));
                    te.rotate(ItemSchematic.rotation(stack));
                    te.markDirty();
                }
            }
        }
        for (Schematic.Entry e : s.place(anchor, ItemSchematic.rotation(stack), ItemSchematic.mirror(stack)).values())
            player.world.notifyNeighborsRespectDebug(e.pos, e.state.getBlock(), false);
        ItemSchematic.write(stack, false, anchor, ItemSchematic.rotation(stack), ItemSchematic.mirror(stack));
    }

    /** Create's SchematicSyncPacket: the client moved / rotated / mirrored / deployed the hologram */
    public static void sync(EntityPlayerMP player, int slot, boolean deployed, BlockPos anchor, net.minecraft.util.Rotation rot, net.minecraft.util.Mirror mirror) {
        if (slot < 0 || slot > 8) return;
        ItemStack stack = player.inventory.getStackInSlot(slot);
        if (!(stack.getItem() instanceof ItemSchematic)) return;
        ItemSchematic.write(stack, deployed, anchor, rot, mirror);
    }
}
