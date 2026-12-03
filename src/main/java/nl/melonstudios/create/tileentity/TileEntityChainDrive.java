package nl.melonstudios.create.tileentity;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.BlockChainDrive;
import nl.melonstudios.create.util.interfaces.IRotate;

import java.util.LinkedList;

/** passes rotation along the chain (Create's getRotationSpeedModifier: from / to) */
public class TileEntityChainDrive extends TileEntityKinetic {
    public float modifier() { return 1F; }

    public void neighbourChanged() {}

    @Override
    public LinkedList<BlockPos> addPropagationLocations(IRotate block, IBlockState state, LinkedList<BlockPos> neighbours) {
        for (EnumFacing d : EnumFacing.VALUES) if (BlockChainDrive.connected(this.world, this.pos, d)) neighbours.add(this.pos.offset(d));
        return neighbours;
    }

    private boolean linked(TileEntityKinetic other) {
        BlockPos d = other.getPos().subtract(this.pos);
        EnumFacing f = EnumFacing.getFacingFromVector(d.getX(), d.getY(), d.getZ());
        return other instanceof TileEntityChainDrive && d.distanceSq(BlockPos.ORIGIN) == 1 && BlockChainDrive.connected(this.world, this.pos, f);
    }

    @Override
    public float propagateRotationTo(TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff, boolean viaAxes, boolean viaCogs) {
        return this.linked(target) ? this.modifier() / ((TileEntityChainDrive) target).modifier() : 0F;
    }

    @Override
    public boolean isCustomConnection(TileEntityKinetic other, IBlockState state, IBlockState otherState) { return this.linked(other); }
}
