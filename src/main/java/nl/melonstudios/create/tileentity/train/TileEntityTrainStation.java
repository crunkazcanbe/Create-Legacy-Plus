package nl.melonstudios.create.tileentity.train;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.entity.EntityGlue;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;

import java.util.*;

/** Train Station: right-click to assemble the train standing on the track beside it, or to disassemble one stopped here. */
public class TileEntityTrainStation extends TileEntity {
    public static final int REACH = 24, WIDTH = 2, HEIGHT = 8, MAX_BLOCKS = 1024;

    /** a stop name of its own instead of the sign next to it (add-on stops); null = read the sign */
    @javax.annotation.Nullable
    public String fixedName() { return null; }

    private BlockPos track() {
        for (int d = 1; d <= 2; d++) for (EnumFacing f : EnumFacing.HORIZONTALS) {     // right beside it, or with a one-block gap
            IBlockState s = this.world.getBlockState(this.pos.offset(f, d));
            if (s.getBlock() instanceof BlockTrack && s.getValue(BlockTrack.AXIS) != f.getAxis()) return this.pos.offset(f, d);
        }
        return null;
    }

    public boolean trainHere() {
        for (EntityContraptionTrain t : this.world.getEntitiesWithinAABB(EntityContraptionTrain.class, new net.minecraft.util.math.AxisAlignedBB(this.pos).grow(REACH)))
            if (t.isStoppedAt(this.pos)) return true;
        return false;
    }

    public void use(EntityPlayer player) {
        for (EntityContraptionTrain t : this.world.getEntitiesWithinAABB(EntityContraptionTrain.class, new net.minecraft.util.math.AxisAlignedBB(this.pos).grow(REACH)))
            if (t.isStoppedAt(this.pos)) {
                t.placeBlocks();
                t.setDead();
                this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 1, 0.8F);
                player.sendStatusMessage(new TextComponentString("Train disassembled"), true);
                return;
            }
        BlockPos track = this.track();
        if (track == null) { player.sendStatusMessage(new TextComponentString("Put the station beside a straight track (touching it or one block away)"), true); return; }
        EnumFacing.Axis axis = this.world.getBlockState(track).getValue(BlockTrack.AXIS);
        EnumFacing along = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis);
        List<BlockPos> bogeys = new ArrayList<>();
        boolean hanging = false;
        for (int i = -REACH; i <= REACH; i++) {
            BlockPos b = track.offset(along, i).up();
            if (this.world.getBlockState(b).getBlock() instanceof nl.melonstudios.create.block.train.BlockBogey && BlockTrack.isTrack(this.world, b.down(), axis)) bogeys.add(b);
        }
        if (bogeys.isEmpty())                                  // a hanging train: bogeys upside down under the track
            for (int i = -REACH; i <= REACH; i++) {
                BlockPos b = track.offset(along, i).down();
                if (this.world.getBlockState(b).getBlock() instanceof nl.melonstudios.create.block.train.BlockBogey && BlockTrack.isTrack(this.world, b.up(), axis)) { bogeys.add(b); hanging = true; }
            }
        if (bogeys.isEmpty()) { player.sendStatusMessage(new TextComponentString("No bogey on this track - put a Small Bogey on it and build your train on top"), true); return; }

        // the train = everything connected to the bogeys, within 2 blocks of the track line and 8 high
        int trackY = track.getY();
        Set<BlockPos> parts = new HashSet<>();
        // only the train standing nearest the station: start from its closest bogey, keep the bogeys that are attached
        BlockPos nearest = bogeys.get(0);
        BlockPos near = hanging ? track.down() : track.up();
        for (BlockPos b : bogeys) if (b.distanceSq(near) < nearest.distanceSq(near)) nearest = b;
        Deque<BlockPos> todo = new ArrayDeque<>();
        todo.add(nearest);
        while (!todo.isEmpty() && parts.size() < MAX_BLOCKS) {
            BlockPos p = todo.poll();
            if (parts.contains(p) || (hanging ? p.getY() >= trackY || p.getY() < trackY - HEIGHT : p.getY() <= trackY || p.getY() > trackY + HEIGHT)) continue;
            int side = axis == EnumFacing.Axis.X ? Math.abs(p.getZ() - track.getZ()) : Math.abs(p.getX() - track.getX());
            if (side > WIDTH) continue;
            IBlockState s = this.world.getBlockState(p);
            if (s.getBlock().isAir(s, this.world, p) || s.getBlock() instanceof BlockTrack || s.getBlock() == BlockInit.TRACK_STATION
                    || s.getMaterial().isLiquid() || s.getBlock() == Blocks.BEDROCK) continue;
            parts.add(p);
            for (EnumFacing f : EnumFacing.VALUES) todo.add(p.offset(f));
        }
        bogeys.removeIf(b -> !parts.contains(b));
        bogeys.sort(java.util.Comparator.comparingInt(b -> axis == EnumFacing.Axis.X ? b.getX() : b.getZ()));
        BlockPos origin = bogeys.get(0);
        EntityContraptionTrain train = new EntityContraptionTrain(this.world);
        Contraption c = Contraption.fromPositions(train, origin, parts, new HashSet<EntityGlue>(), null);
        if (c == null) { player.sendStatusMessage(new TextComponentString("Could not build that train"), true); return; }
        train.init(c, origin, axis, this.pos);
        this.world.spawnEntity(train);
        this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 1, 0.8F);
        player.sendStatusMessage(new TextComponentString("Train assembled: " + parts.size() + " blocks on " + bogeys.size() + " bogeys. All aboard!"), true);
    }
}
