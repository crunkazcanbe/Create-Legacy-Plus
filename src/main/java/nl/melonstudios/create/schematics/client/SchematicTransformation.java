package nl.melonstudios.create.schematics.client;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Create's SchematicTransformation (MIT, simibubi/Create): where the hologram is and how it is turned / mirrored,
 * with Create's eased chasing (LerpedFloat EXP at .45) so moves, turns and flips animate.
 */
@SideOnly(Side.CLIENT)
public class SchematicTransformation {
    /** Create's LerpedFloat with an exponential chaser */
    static final class Lerped {
        float prev, value, target;
        void start(float v) { prev = value = target = v; }
        void tick() {
            prev = value;
            value += (target - value) * .45F;
            if (Math.abs(target - value) < 1 / 512F) value = target;
        }
        float get(float pt) { return prev + (value - prev) * pt; }
    }

    private Vec3d chasingPos = Vec3d.ZERO, prevChasingPos = Vec3d.ZERO;
    private BlockPos target = BlockPos.ORIGIN;
    final Lerped scaleFB = new Lerped(), scaleLR = new Lerped(), rotation = new Lerped();
    private double xOrigin, zOrigin;

    public void init(BlockPos anchor, Rotation rot, Mirror mirror, AxisAlignedBB bounds) {
        scaleFB.start(mirror == Mirror.FRONT_BACK ? -1 : 1);
        scaleLR.start(mirror == Mirror.LEFT_RIGHT ? -1 : 1);
        xOrigin = (bounds.maxX - bounds.minX) / 2F;
        zOrigin = (bounds.maxZ - bounds.minZ) / 2F;
        rotation.start(-(rot.ordinal() * 90));
        target = fromAnchor(anchor);
        chasingPos = new Vec3d(target);
        prevChasingPos = chasingPos;
    }

    private static Vec3d lerp(float pt, Vec3d a, Vec3d b) { return a.add(b.subtract(a).scale(pt)); }

    /** Create's applyTransformations, as GL calls (camera already subtracted by the caller's translate) */
    public void applyTransformations(Vec3d camera, float pt) {
        Vec3d p = lerp(pt, prevChasingPos, chasingPos).subtract(camera);
        GlStateManager.translate(p.x, p.y, p.z);
        Vec3d off = getRotationOffset(true);
        float fb = scaleFB.get(pt), lr = scaleLR.get(pt);
        float rot = rotation.get(pt) + ((fb < 0 && lr < 0) ? 180 : 0);
        GlStateManager.translate(xOrigin, 0, zOrigin);
        GlStateManager.translate(off.x, off.y, off.z);
        GlStateManager.rotate(rot, 0, 1, 0);
        GlStateManager.translate(-off.x, -off.y, -off.z);
        GlStateManager.scale(Math.abs(fb), 1, Math.abs(lr));
        GlStateManager.translate(-xOrigin, 0, -zOrigin);
    }

    public Vec3d getRotationOffset(boolean ignoreMirrors) {
        Vec3d off = Vec3d.ZERO;
        if ((int) (zOrigin * 2) % 2 != (int) (xOrigin * 2) % 2) {
            boolean xGreaterZ = xOrigin > zOrigin;
            float xIn = xGreaterZ ? 0 : .5F, zIn = !xGreaterZ ? 0 : .5F;
            if (!ignoreMirrors) {
                xIn *= getMirrorModifier(EnumFacing.Axis.X);
                zIn *= getMirrorModifier(EnumFacing.Axis.Z);
            }
            off = new Vec3d(xIn, 0, zIn);
        }
        return off;
    }

    /** Create's VecHelper.rotate around Y */
    static Vec3d rotateY(Vec3d v, double deg) {
        if (deg == 0) return v;
        float a = (float) (deg / 180F * Math.PI);
        double sin = MathHelper.sin(a), cos = MathHelper.cos(a);
        return new Vec3d(v.x * cos + v.z * sin, v.y, v.z * cos - v.x * sin);
    }

    public Vec3d toLocalSpace(Vec3d vec, float pt) {
        Vec3d off = getRotationOffset(true);
        vec = vec.subtract(lerp(pt, prevChasingPos, chasingPos));
        vec = vec.subtract(xOrigin + off.x, 0, zOrigin + off.z);
        vec = rotateY(vec, -rotation.get(pt));
        vec = vec.addVector(off.x, 0, off.z);
        vec = new Vec3d(vec.x * scaleFB.get(pt), vec.y, vec.z * scaleLR.get(pt));
        return vec.addVector(xOrigin, 0, zOrigin);
    }

    public Rotation getRotation() {
        int i = (int) rotation.target;
        boolean lr = scaleLR.target < 0, fb = scaleFB.target < 0;
        if (lr && fb) i += 180;
        i = Math.floorMod(i, 360);
        switch (i) {
            case 90: return Rotation.COUNTERCLOCKWISE_90;
            case 180: return Rotation.CLOCKWISE_180;
            case 270: return Rotation.CLOCKWISE_90;
            default: return Rotation.NONE;
        }
    }

    public Mirror getMirror() {
        boolean lr = scaleLR.target < 0, fb = scaleFB.target < 0;
        if (lr && fb) return Mirror.NONE;
        return fb ? Mirror.FRONT_BACK : lr ? Mirror.LEFT_RIGHT : Mirror.NONE;
    }

    private Vec3d anchorOffset() {
        Vec3d vec = new Vec3d(.5, 0, .5);
        Vec3d off = getRotationOffset(false);
        vec = vec.subtract(xOrigin, 0, zOrigin);
        vec = vec.subtract(off.x, 0, off.z);
        vec = new Vec3d(vec.x * scaleFB.target, vec.y, vec.z * scaleLR.target);
        vec = rotateY(vec, rotation.target);
        return vec.addVector(xOrigin, 0, zOrigin);
    }

    private static BlockPos containing(Vec3d v) { return new BlockPos(MathHelper.floor(v.x), MathHelper.floor(v.y), MathHelper.floor(v.z)); }

    public BlockPos getAnchor() { return containing(anchorOffset().addVector(target.getX(), target.getY(), target.getZ())); }

    public BlockPos fromAnchor(BlockPos pos) { return pos.subtract(containing(anchorOffset())); }

    public int getRotationTarget() { return (int) rotation.target; }

    public int getMirrorModifier(EnumFacing.Axis axis) { return (int) (axis == EnumFacing.Axis.Z ? scaleLR.target : scaleFB.target); }

    public float getCurrentRotation(float pt) { return rotation.get(pt); }

    public void tick() {
        prevChasingPos = chasingPos;
        chasingPos = lerp(.45F, chasingPos, new Vec3d(target));
        scaleLR.tick();
        scaleFB.tick();
        rotation.tick();
    }

    public void flip(EnumFacing.Axis axis) {
        if (axis == EnumFacing.Axis.X) scaleLR.target *= -1;
        if (axis == EnumFacing.Axis.Z) scaleFB.target *= -1;
    }

    public void rotate90(boolean clockwise) { rotation.target += clockwise ? -90 : 90; }

    public void move(int x, int y, int z) { target = target.add(x, y, z); }

    public void startAt(BlockPos pos) {
        chasingPos = new Vec3d(pos);
        prevChasingPos = chasingPos;
        target = pos;
    }

    public void moveTo(BlockPos pos) { target = pos; }
}
