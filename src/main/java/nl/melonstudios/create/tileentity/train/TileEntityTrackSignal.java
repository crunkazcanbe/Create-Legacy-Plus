package nl.melonstudios.create.tileentity.train;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.train.BlockTrackSignal;
import nl.melonstudios.create.block.train.TrackPath;
import nl.melonstudios.create.entity.EntityContraptionTrain;

import java.util.*;

/** keeps the signal lamp right: red while any train is in the section it guards */
public class TileEntityTrackSignal extends TileEntity implements ITickable {
    private static final int MAX_SECTION = 256;   // ponytail: section walk capped at 256 cells; raise if huge networks need it

    @Override
    public void update() {
        if (this.world.isRemote || this.world.getTotalWorldTime() % 4 != 0) return;
        IBlockState me = this.world.getBlockState(this.pos);
        if (!(me.getBlock() instanceof BlockTrackSignal)) return;
        EnumFacing dir = me.getValue(BlockTrackSignal.FACING);
        boolean red = this.world.isBlockPowered(this.pos) || this.sectionTaken(dir);
        if (red != me.getValue(BlockTrackSignal.RED)) {
            this.world.setBlockState(this.pos, me.withProperty(BlockTrackSignal.RED, red), 3);
            this.world.notifyNeighborsOfStateChange(this.pos, me.getBlock(), false);
        }
    }

    /** the guarded cell is the track beside us; the section runs from it the way we face, to the next signal */
    private boolean sectionTaken(EnumFacing dir) {
        BlockPos start = null;
        outer:
        for (int d = 1; d <= 2; d++) for (EnumFacing f : EnumFacing.HORIZONTALS)
            if (TrackPath.isTrackCell(this.world, this.pos.offset(f, d))) { start = this.pos.offset(f, d); break outer; }
        if (start == null) return false;
        Set<BlockPos> cells = new HashSet<>();
        cells.add(start);
        ArrayDeque<TrackPath.Step> todo = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        todo.addAll(TrackPath.options(this.world, start, dir));
        while (!todo.isEmpty() && cells.size() < MAX_SECTION) {
            TrackPath.Step s = todo.poll();
            if (!seen.add(s.cell + "/" + s.heading)) continue;
            if (BlockTrackSignal.hasSignal(this.world, s.cell, s.heading)) continue;   // next signal starts the next section
            cells.add(s.cell);
            todo.addAll(TrackPath.options(this.world, s.cell, s.heading));
        }
        AxisAlignedBB box = new AxisAlignedBB(this.pos).grow(MAX_SECTION / 2.0, 16, MAX_SECTION / 2.0);
        for (EntityContraptionTrain t : this.world.getEntitiesWithinAABB(EntityContraptionTrain.class, box))
            for (BlockPos c : cells) if (t.occupies(c)) return true;
        return false;
    }
}
