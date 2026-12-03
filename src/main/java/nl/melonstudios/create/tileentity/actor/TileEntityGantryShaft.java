package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockGantryShaft;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

/** Create's GantryShaftBlockEntity: pinion speed and whether a carriage may start / keep going here */
public class TileEntityGantryShaft extends TileEntityKinetic {
    public float pinionSpeed() {
        IBlockState s = this.world.getBlockState(this.pos);
        if (!(s.getBlock() instanceof BlockGantryShaft)) return 0;
        return Math.max(-0.49F, Math.min(0.49F, -this.getSpeed() / 512F));
    }

    public boolean canAssembleOn() {
        IBlockState s = this.world.getBlockState(this.pos);
        if (!(s.getBlock() instanceof BlockGantryShaft) || s.getValue(BlockGantryShaft.POWERED)) return false;
        float speed = this.pinionSpeed();
        switch (s.getActualState(this.world, this.pos).getValue(BlockGantryShaft.PART)) {
            case END: return speed < 0;
            case MIDDLE: return speed != 0;
            case START: return speed > 0;
            default: return false;
        }
    }

    /** the powered flag lives in the meta: keep the kinetic tile entity when it flips */
    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
