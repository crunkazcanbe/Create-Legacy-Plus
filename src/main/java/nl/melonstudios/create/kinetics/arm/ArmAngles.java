package nl.melonstudios.create.kinetics.arm;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Port of Create's ArmAngleTarget (MIT): the joint angles that put the claw on a point, approaching from above. */
public final class ArmAngles {
    public static final ArmAngles REST = new ArmAngles(0, 135, 45, 0);
    public final float base, lower, upper, head;

    public ArmAngles(float base, float lower, float upper, float head) {
        this.base = base; this.lower = lower; this.upper = upper; this.head = head;
    }

    public static ArmAngles towards(BlockPos arm, BlockPos targetBlock) {
        Vec3d point = new Vec3d(targetBlock.getX() + 0.5, targetBlock.getY() + 0.5, targetBlock.getZ() + 0.5);
        Vec3d origin = new Vec3d(arm.getX() + 0.5, arm.getY() + 0.5 + 6 / 16.0, arm.getZ() + 0.5);
        Vec3d target = point.addVector(0, 0.5, 0);                              // claw comes down onto the top face
        Vec3d diff = target.subtract(origin);
        float hd = (float) Math.sqrt(diff.x * diff.x + diff.z * diff.z);
        float base = (float) Math.toDegrees(Math.atan2(diff.x, diff.z)) + 180;
        float alphaOffset = (float) Math.toDegrees(Math.atan2(diff.y, hd));
        float a = 14 / 16f, a2 = a * a, b = 15 / 16f, b2 = b * b;
        float len = MathHelper.clamp((float) Math.sqrt(diff.y * diff.y + hd * hd), 1 / 8f, a + b);
        float len2 = len * len;
        float alpha = (float) Math.toDegrees(Math.acos((-b2 + a2 + len2) / (2 * a * len))) + alphaOffset;
        float beta = (float) Math.toDegrees(Math.acos((-len2 + a2 + b2) / (2 * b * a)));
        if (Float.isNaN(alpha)) alpha = 0;
        if (Float.isNaN(beta)) beta = 0;
        Vec3d head = rotX(new Vec3d(0, b, 0), beta + 180);
        head = rotX(head.addVector(0, a, 0), alpha - 90);
        head = rotY(head, base).add(origin);
        Vec3d hdiff = point.subtract(head);
        float hhd = (float) Math.sqrt(hdiff.x * hdiff.x + hdiff.z * hdiff.z);
        float headAngle = (float) (alpha + beta + 135 - Math.toDegrees(Math.atan2(hdiff.y, hhd)));
        return new ArmAngles(base, alpha, beta, -headAngle);
    }

    public ArmAngles lerp(ArmAngles to, float t) {
        float s = t * t * (3 - 2 * t);                                     // smooth start/stop
        float db = MathHelper.wrapDegrees(to.base - this.base);
        return new ArmAngles(this.base + db * s, this.lower + (to.lower - this.lower) * s,
                this.upper + (to.upper - this.upper) * s, this.head + (to.head - this.head) * s);
    }

    private static Vec3d rotX(Vec3d v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new Vec3d(v.x, v.y * c - v.z * s, v.z * c + v.y * s);
    }

    private static Vec3d rotY(Vec3d v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new Vec3d(v.x * c + v.z * s, v.y, v.z * c - v.x * s);
    }
}
