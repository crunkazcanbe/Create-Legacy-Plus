package nl.melonstudios.create.tileentity.actor;

import net.minecraft.util.math.MathHelper;
import nl.melonstudios.create.entity.EntityContraptionBearing;

/**
 * Clockwork Bearing (Create): the attached structure is an hour hand that shows the Minecraft time of day.
 * Needs rotation to run (like Create); a stopped bearing freezes the hand. 0 ticks = 6:00.
 * ponytail: hour hand only; Create's second (minute) hand comes when someone builds a two-handed clock.
 */
public class TileEntityClockworkBearing extends TileEntityBearing {
    public static float hourAngle(long worldTime) {
        double hours = ((worldTime % 24000) / 1000.0 + 6) % 12;   // 0..12 on the dial
        return (float) (hours * 30.0);
    }

    @Override
    public void tick() {
        float before = this.angle;
        super.tick();
        if (!this.isAssembled() || this.world == null || this.getSpeed() == 0) return;
        float target = hourAngle(this.world.getWorldTime()) * Math.signum(this.getSpeed());
        // sweep towards the right time (fast if it's far off, e.g. after /time set), never the long way round
        float diff = MathHelper.wrapDegrees(target - before);
        this.angle = before + (Math.abs(diff) < 1 ? diff : diff * 0.2F);
        EntityContraptionBearing e = this.getAttachedContraption();
        if (e != null) { e.cachedAngleOld = this.angleOld; e.cachedAngle = this.angle; }
    }
}
