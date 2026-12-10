package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.actor.BlockBeltDiagonal;

/** Create's sloped belt segment: items hand over to the segment one block along and one block up/down */
public class TileEntityBeltDiagonal extends TileEntityBeltBase {
    public TileEntityBeltDiagonal() {
        super();
    }

    @Override
    protected BlockPos getOffsetPosition(BlockPos pos, EnumFacing side) {
        IBlockState s = this.getState();
        if (!(s.getBlock() instanceof BlockBeltDiagonal) || side.getAxis() != s.getValue(BlockBeltDiagonal.AXIS)) return pos.offset(side);
        return BlockBeltDiagonal.next(s, pos, side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? 1 : -1);
    }

    /** +1 if the belt rises towards +axis, -1 if it falls */
    public int slope() {
        IBlockState s = this.getState();
        return s.getBlock() instanceof BlockBeltDiagonal && !s.getValue(BlockBeltDiagonal.ASCENDING) ? -1 : 1;
    }

    @Override
    public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException {
        int casing = this.casing;
        super.readPacket(buf);
        if (casing != this.casing && this.world != null)   // casing is baked into the chunk model: rebuild it
            this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }

    @Override
    protected boolean flipped() {
        return this.getState().getValue(BlockBeltDiagonal.AXIS) == EnumFacing.Axis.X;
    }

    /** the belt's rotation runs segment to segment along the slope (one along, one up/down) */
    @Override
    public java.util.LinkedList<BlockPos> addPropagationLocations(nl.melonstudios.create.util.interfaces.IRotate block, IBlockState state, java.util.LinkedList<BlockPos> neighbours) {
        nl.melonstudios.create.block.state.EnumBeltPart part = state.getValue(BlockBeltDiagonal.PART);
        if (part != nl.melonstudios.create.block.state.EnumBeltPart.END) neighbours.add(BlockBeltDiagonal.next(state, this.pos, 1));
        if (part != nl.melonstudios.create.block.state.EnumBeltPart.START) neighbours.add(BlockBeltDiagonal.next(state, this.pos, -1));
        return neighbours;
    }

    @Override
    public float propagateRotationTo(nl.melonstudios.create.tileentity.TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff, boolean connectedViaAxes, boolean connectedViaCogs) {
        if (!(target instanceof TileEntityBeltDiagonal) || connectedViaAxes) return 0.0F;
        BlockPos o = target.getPos();
        return o.equals(BlockBeltDiagonal.next(stateFrom, this.pos, 1)) || o.equals(BlockBeltDiagonal.next(stateFrom, this.pos, -1)) ? 1.0F : 0.0F;
    }
}
