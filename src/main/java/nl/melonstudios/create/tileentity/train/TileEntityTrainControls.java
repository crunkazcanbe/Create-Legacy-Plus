package nl.melonstudios.create.tileentity.train;

import net.minecraft.tileentity.TileEntity;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.loconautics.LocoTrains;

import javax.annotation.Nullable;

/**
 * Train Controls on a train: only there to animate the two levers (Create's ControlsRenderer). The train ticks it
 * (both sides, see LocoTrains.Part); the client eases the levers toward the driver's throttle (synced in the train
 * state) and the train's speed.
 */
public class TileEntityTrainControls extends TileEntity implements LocoTrains.Part {
    /** client: lever angles 0..1 smoothing: [0] throttle -1..1, [1] speed 0..1 */
    public float throttle, prevThrottle, speed, prevSpeed;
    @Nullable public transient EntityContraptionTrain train;

    @Override
    public void trainTick(EntityContraptionTrain t) {
        this.train = t;
        if (!t.world.isRemote) return;
        this.prevThrottle = this.throttle;
        this.prevSpeed = this.speed;
        this.throttle += (t.shownThrottle() - this.throttle) * 0.35F;
        this.speed += ((float) Math.min(1, Math.abs(t.speed) / EntityContraptionTrain.TOP_SPEED) - this.speed) * 0.25F;
    }
}
