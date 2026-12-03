package nl.melonstudios.create.tileentity.train;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;

/** Holds the wheel angle; the train entity spins it while it moves (also inside the contraption). */
public class TileEntityBogey extends TileEntity {
    public float wheelAngle, prevWheelAngle;
    public float yaw, prevYaw;            // swivel relative to the carriage while on a train (follows curves)

    @Override
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(2); }
}
