package nl.melonstudios.create.tileentity;

import net.minecraft.util.math.AxisAlignedBB;

/** Create's FlywheelBlockEntity: the drawn speed chases the real one (1/64 per tick), angle += speed * 3/10 */
public class TileEntityFlywheel extends TileEntityKinetic {
    public float visualSpeed, angle, prevAngle;

    @Override
    public void tick() {
        super.tick();
        if (!this.world.isRemote) return;
        this.prevAngle = this.angle;
        this.visualSpeed += (this.getSpeed() - this.visualSpeed) / 64F;
        this.angle = (this.angle + this.visualSpeed * 3 / 10F) % 360;
    }

    @Override
    protected AxisAlignedBB createRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(1); }
}
