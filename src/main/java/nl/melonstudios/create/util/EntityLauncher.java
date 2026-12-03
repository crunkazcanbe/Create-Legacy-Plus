package nl.melonstudios.create.util;

import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Create's EntityLauncher (MIT, simibubi + Zelo + Simi's approximations) on 1.12: ballistic arc for a target offset. */
public class EntityLauncher {
    private int horizontalDistance, verticalDistance;
    private double yMotion, xMotion, totalFlyingTicks;

    public EntityLauncher(int h, int v) { this.set(h, v); }

    public void set(int h, int v) { this.horizontalDistance = h; this.verticalDistance = v; this.recalculate(); }

    public int horizontal() { return this.horizontalDistance; }

    public int vertical() { return this.verticalDistance; }

    public double flyingTicks() { return this.totalFlyingTicks; }

    private static Vec3d rotY(Vec3d v, float deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new Vec3d(v.x * c + v.z * s, v.y, v.z * c - v.x * s);
    }

    /** Create's horizontalAngle: SOUTH 0, WEST 90, NORTH 180, EAST 270 (X axis negated) */
    public static float horizontalAngle(EnumFacing f) {
        float a = f.getHorizontalAngle();
        return f.getAxis() == EnumFacing.Axis.X ? -a : a;
    }

    public void applyMotion(Entity e, EnumFacing facing) {
        Vec3d m = rotY(new Vec3d(0, this.yMotion, this.xMotion), horizontalAngle(facing));
        e.motionX = m.x * .91; e.motionY = m.y * .98; e.motionZ = m.z * .91;
        e.velocityChanged = true;
        e.fallDistance = 0;
    }

    public Vec3d globalPos(double t, EnumFacing d, BlockPos launcher) {
        Vec3d start = new Vec3d(launcher.getX() + 0.5, launcher.getY() + 0.5, launcher.getZ() + 0.5);
        float xt = this.x(t), yt = this.y(t);
        double progress = MathHelper.clamp(t / this.totalFlyingTicks, 0, 1), corr = Math.pow(progress, 3);
        Vec3d v = new Vec3d(0, yt + (this.verticalDistance - yt) * corr * 0.5, xt + (this.horizontalDistance - xt) * corr);
        return rotY(v, horizontalAngle(d)).add(start);   // Create passes facing.getOpposite() here; we pass the facing
    }

    public float x(double t) { return (float) (this.xMotion * -10.6033 * (-1 + Math.pow(0.91, t))); }

    public float y(double t) {
        double f = Math.pow(0.98, t);
        return (float) (this.yMotion * -49.4983 * f + 49.4983 * this.yMotion - 194.033 * f - 3.92 * t + 194.033);
    }

    private void recalculate() {
        double xTarget = this.horizontalDistance, yTarget = this.verticalDistance;
        double xError = (-0.0007 * Math.pow(xTarget + .5, 2) + 0.484)
                - (Math.min(5, yTarget) / 5) * Math.min(1, 0.076 * xTarget - 0.0014 * xTarget * xTarget);
        double yPeak = Math.max(0, yTarget + (xTarget + .5) / 8f) + (xTarget <= 1 ? 1 : 4);
        this.yMotion = Math.sqrt(2 * yPeak / 13) + 0.015 * yPeak;
        double tPeak = Math.log(98 / (25 * this.yMotion + 98)) / (2 * Math.log(7) - 2 * Math.log(5) - Math.log(2));
        this.totalFlyingTicks = Math.sqrt(yPeak - this.yMotion) * 4.87 + 0.115 * (yPeak - this.yMotion) + tPeak;
        this.xMotion = (xTarget - xError + .5) / (-10.6033 * (-1 + Math.pow(0.91, this.totalFlyingTicks)));
    }
}
