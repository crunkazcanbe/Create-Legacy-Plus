package nl.melonstudios.create.loconautics;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.entity.EntityContraptionTrain;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Per-train cab state for the Loconautics port: the Analog Controller's lever notch, brakes, gauges, couplers.
 * Based on Create: Loconautics by Lycoris (MIT) - AnalogControllerBlockEntity (notches, ramping, horn) and TrainBrakes
 * (handbrake strength vs train weight), reduced to what our rail-following trains can use without a physics engine.
 * Saved + synced inside the train's own state tag ("Loco").
 */
public final class LocoState {
    public static final int MAX_NOTCH = 15;
    public static final int KEY_UP = 1, KEY_DOWN = 2, KEY_BRAKE = 4, KEY_HORN = 8;

    // ---- synced
    /** lever notch, -15 (full reverse) .. 15 (full forward), relative to the driver's controller */
    public int notch;
    /** a coupled car being pushed that could not move (end of track): its leader has to stop (not saved) */
    public boolean jammed;
    /** just uncoupled from this train: no re-coupling until the couplers are pulled apart (not saved) */
    public java.util.UUID apart;
    /** travelling against the assembly direction (flipped every time the train turns round) */
    public boolean backwards;
    /** brake cylinder pressure 0..1 (gauge) */
    public float brake;
    public double odometer;
    public int handbrakesOn;
    /** lead train only: applied handbrakes on the coupled cars, blocks of the whole consist (server, not saved) */
    public int consistHand, consistBlocks;
    public boolean brakeKey;
    // coupling: we follow `leader`, our coupler `mine` hangs on its coupler `theirs` at `rest` blocks apart
    @Nullable public UUID leader;
    public BlockPos mine = BlockPos.ORIGIN, theirs = BlockPos.ORIGIN;
    public double rest;

    // ---- scanned from the contraption (both sides, once)
    boolean scanned;
    public boolean analog;
    /** +1 if the controller looks along the assembly direction, -1 if it looks back */
    int notchSign = 1;
    final List<BlockPos> couplers = new ArrayList<>(), smokestacks = new ArrayList<>(), handbrakes = new ArrayList<>();
    final List<TileEntity> parts = new ArrayList<>();
    int blockCount = 1;

    // ---- server only
    int keys, keyAge = 999, ramp, hornCooldown, lostTicks;
    double lastSpeed;

    /** directly coupled (either way round) - a coupled neighbour never counts as "a train in the way" */
    public boolean coupledWith(UUID me, EntityContraptionTrain other) {
        return this.leader != null && this.leader.equals(other.getUniqueID()) || me.equals(other.loco.leader);
    }

    /** handbrakes: their strength against the train's weight (Loconautics: hand / rolling weight), 0..1 */
    public double handbrakeStrength() {
        int hand = this.handbrakesOn + this.consistHand, blocks = Math.max(this.blockCount, this.consistBlocks);
        return hand == 0 ? 0 : Math.min(1.0, hand * 24.0 / blocks);
    }

    /** how hard the train brakes this tick (blocks/tick^2), 0 = not at all */
    public double brakeDecel() {
        double s = this.brakeKey ? 1.0 : this.handbrakeStrength();
        return s * EntityContraptionTrain.ACCEL * 3;
    }

    /**
     * Analog Controller driving: the notch sets a speed the train holds by itself. Throwing the lever the other way
     * brakes to a stop first. Returns true when the train has to turn round (standing, lever now points the other way).
     */
    public boolean notchDrive(EntityContraptionTrain t) {
        int n = this.notch * this.notchSign;
        if (n == 0) { t.speed = Math.max(0, t.speed - EntityContraptionTrain.ACCEL / 4); return false; }   // coast
        boolean wantBack = n < 0;
        if (wantBack != this.backwards) {
            if (t.speed > 0) { t.speed = Math.max(0, t.speed - EntityContraptionTrain.ACCEL * 3); return false; }
            return true;
        }
        double target = EntityContraptionTrain.TOP_SPEED * Math.abs(n) / MAX_NOTCH;
        if (t.speed < target) t.speed = Math.min(target, t.speed + EntityContraptionTrain.ACCEL);
        else t.speed = Math.max(target, t.speed - EntityContraptionTrain.ACCEL * 2);
        return false;
    }

    public NBTTagCompound write(NBTTagCompound t) {
        t.setInteger("Notch", this.notch);
        t.setBoolean("Back", this.backwards);
        t.setFloat("Brake", this.brake);
        t.setDouble("Odo", this.odometer);
        t.setInteger("Hand", this.handbrakesOn + this.consistHand);
        t.setBoolean("BrakeKey", this.brakeKey);
        if (this.leader != null) {
            t.setUniqueId("Leader", this.leader);
            t.setLong("Mine", this.mine.toLong());
            t.setLong("Theirs", this.theirs.toLong());
            t.setDouble("Rest", this.rest);
        }
        return t;
    }

    public void read(NBTTagCompound t) {
        this.notch = Math.max(-MAX_NOTCH, Math.min(MAX_NOTCH, t.getInteger("Notch")));
        this.backwards = t.getBoolean("Back");
        this.brake = t.getFloat("Brake");
        this.odometer = t.getDouble("Odo");
        this.handbrakesOn = t.getInteger("Hand");
        this.brakeKey = t.getBoolean("BrakeKey");
        this.leader = t.hasUniqueId("Leader") ? t.getUniqueId("Leader") : null;
        this.mine = BlockPos.fromLong(t.getLong("Mine"));
        this.theirs = BlockPos.fromLong(t.getLong("Theirs"));
        this.rest = t.getDouble("Rest");
    }
}
