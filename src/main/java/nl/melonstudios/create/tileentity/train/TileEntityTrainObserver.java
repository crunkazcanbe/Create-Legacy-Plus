package nl.melonstudios.create.tileentity.train;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.train.BlockTrainObserver;
import nl.melonstudios.create.block.train.TrackPath;
import nl.melonstudios.create.entity.EntityContraptionTrain;

/** watches the track cells next to it (and one past each way) for any part of a train */
public class TileEntityTrainObserver extends TileEntity implements ITickable {
    @Override
    public void update() {
        if (this.world.isRemote || this.world.getTotalWorldTime() % 4 != 0) return;
        boolean seen = false;
        for (EntityContraptionTrain t : this.world.getEntitiesWithinAABB(EntityContraptionTrain.class, new AxisAlignedBB(this.pos).grow(24))) {
            for (EnumFacing f : EnumFacing.HORIZONTALS) for (int d = 1; d <= 2; d++) {
                BlockPos track = this.pos.offset(f, d);
                if (!TrackPath.isTrackCell(this.world, track)) continue;
                if (t.occupies(track)) { seen = true; break; }
            }
            if (seen) break;
        }
        IBlockState s = this.world.getBlockState(this.pos);
        if (s.getBlock() instanceof BlockTrainObserver && s.getValue(BlockTrainObserver.POWERED) != seen) {
            this.world.setBlockState(this.pos, s.withProperty(BlockTrainObserver.POWERED, seen), 3);
            this.world.notifyNeighborsOfStateChange(this.pos, s.getBlock(), false);
        }
    }
}
