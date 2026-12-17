package nl.melonstudios.create.util.interfaces;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public interface IGoggleInfo {
    List<String> getGoggleInfo(World world, BlockPos pos, IBlockState state);

    /** add-ons: extra goggle lines for any block (Workshop's engineering state on machines of every mod) */
    interface Extra { void add(World world, BlockPos pos, IBlockState state, List<String> lines); }
    List<Extra> EXTRA = new ArrayList<>();

    /** the goggle lines of a block: its own (if it has any) + the add-ons' */
    static List<String> collect(World world, BlockPos pos, IBlockState state) {
        List<String> own = state.getBlock() instanceof IGoggleInfo ? ((IGoggleInfo) state.getBlock()).getGoggleInfo(world, pos, state) : Collections.emptyList();
        if (EXTRA.isEmpty()) return own;
        List<String> l = new ArrayList<>(own);
        for (Extra e : EXTRA) e.add(world, pos, state, l);
        return l;
    }
}
