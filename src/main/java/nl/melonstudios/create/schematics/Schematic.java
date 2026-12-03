package nl.melonstudios.create.schematics;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.gen.structure.template.PlacementSettings;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraftforge.fml.common.Loader;
import nl.melonstudios.create.CreateLegacy;

import javax.annotation.Nullable;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * A loaded schematic: vanilla 1.12 structure NBT (what Template.writeToNBT writes, and what Create's schematics are),
 * read straight into block entries so the client preview and the server printer share one transform path
 * (Template.transformedBlockPos + IBlockState.withMirror/withRotation, the same order Template uses).
 * Paths follow Create's CreatePaths (MIT): gameDir/schematics for local files, gameDir/schematics/uploaded/[player].
 */
public final class Schematic {
    public static final File GAME_DIR = Loader.instance().getConfigDir().getParentFile();
    public static final File SCHEMATICS_DIR = new File(GAME_DIR, "schematics");
    public static final File UPLOADED_DIR = new File(SCHEMATICS_DIR, "uploaded");

    public static final class Entry {
        public final BlockPos pos;
        public final IBlockState state;
        @Nullable public final NBTTagCompound nbt;
        Entry(BlockPos pos, IBlockState state, @Nullable NBTTagCompound nbt) { this.pos = pos; this.state = state; this.nbt = nbt; }
    }

    public static final Schematic EMPTY = new Schematic(BlockPos.ORIGIN, Collections.<Entry>emptyList());

    public final BlockPos size;
    public final List<Entry> blocks;

    private Schematic(BlockPos size, List<Entry> blocks) { this.size = size; this.blocks = blocks; }

    public boolean isEmpty() { return blocks.isEmpty(); }

    public static Schematic parse(NBTTagCompound nbt) {
        NBTTagList sizeTag = nbt.getTagList("size", 3);
        BlockPos size = sizeTag.tagCount() == 3 ? new BlockPos(sizeTag.getIntAt(0), sizeTag.getIntAt(1), sizeTag.getIntAt(2)) : BlockPos.ORIGIN;
        NBTTagList palette = nbt.getTagList("palette", 10);
        IBlockState[] states = new IBlockState[palette.tagCount()];
        for (int i = 0; i < states.length; i++) {
            IBlockState s = NBTUtil.readBlockState(palette.getCompoundTagAt(i));
            // Create's SchematicAndQuillItem.replaceStructureVoidWithAir: a saved void means "clear this spot"
            states[i] = s.getBlock() == Blocks.STRUCTURE_VOID ? Blocks.AIR.getDefaultState() : s;
        }
        NBTTagList list = nbt.getTagList("blocks", 10);
        List<Entry> blocks = new ArrayList<>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound b = list.getCompoundTagAt(i);
            NBTTagList p = b.getTagList("pos", 3);
            int idx = b.getInteger("state");
            if (p.tagCount() != 3 || idx < 0 || idx >= states.length) continue;
            blocks.add(new Entry(new BlockPos(p.getIntAt(0), p.getIntAt(1), p.getIntAt(2)), states[idx],
                    b.hasKey("nbt", 10) ? b.getCompoundTag("nbt") : null));
        }
        return new Schematic(size, blocks);
    }

    @Nullable
    public static NBTTagCompound readFile(File file) {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(file))))) {
            return CompressedStreamTools.read(in, new NBTSizeTracker(0x20000000L));
        } catch (Exception e) {
            CreateLegacy.logger.warn("Failed to read schematic {}", file, e);
            return null;
        }
    }

    /** a file inside dir, or null if the name walks out of it (Create's path traversal guard) */
    @Nullable
    public static File resolve(File dir, String name) {
        try {
            File f = new File(dir, name).getCanonicalFile();
            return f.getPath().startsWith(dir.getCanonicalPath() + File.separator) ? f : null;
        } catch (Exception e) {
            return null;
        }
    }

    public static Schematic load(File file) {
        if (!file.isFile() || !file.getName().endsWith(".nbt")) return EMPTY;
        NBTTagCompound nbt = readFile(file);
        return nbt == null ? EMPTY : parse(nbt);
    }

    public static PlacementSettings settings(Rotation rot, Mirror mirror) {
        return new PlacementSettings().setRotation(rot).setMirror(mirror);
    }

    /** world position -> transformed state (+ data) at anchor with rotation/mirror, as Template.addBlocksToWorld would place it */
    public Map<BlockPos, Entry> place(BlockPos anchor, Rotation rot, Mirror mirror) {
        PlacementSettings ps = settings(rot, mirror);
        Map<BlockPos, Entry> out = new HashMap<>(blocks.size() * 2);
        for (Entry e : blocks) {
            BlockPos p = Template.transformedBlockPos(ps, e.pos).add(anchor);
            out.put(p, new Entry(p, e.state.withMirror(mirror).withRotation(rot), e.nbt));
        }
        return out;
    }
}
