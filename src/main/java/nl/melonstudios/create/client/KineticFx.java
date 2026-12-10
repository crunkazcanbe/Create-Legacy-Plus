package nl.melonstudios.create.client;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import nl.melonstudios.create.item.ItemGoggles;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.interfaces.IRotate;

/**
 * Create's KineticEffectHandler on the client: rotation indicator particles when a kinetic block's speed changes
 * (seen with goggles on, coloured by speed level: green slow / blue medium / purple fast) and the overstress puff
 * (smoke when a network gets overstressed, a little cloud when it recovers). Our own particle look (vanilla spark
 * sprites tinted like Create's), Create's motion maths.
 */
public final class KineticFx {
    private KineticFx() { }

    /** called from TileEntityKinetic#readPacket on the client */
    public static void onSync(TileEntityKinetic te, float oldSpeed, boolean wasOverstressed) {
        World w = te.getWorld();
        if (w == null || !w.isRemote) return;
        if (te.overstressed != wasOverstressed) {
            Vec3d c = new Vec3d(te.getPos()).addVector(0.5, 0.5, 0.5);
            boolean over = te.overstressed;
            for (int i = 0; i < (over ? 5 : 2); i++) {
                double m = over ? 0.2 : 0.075;
                w.spawnParticle(over ? EnumParticleTypes.SMOKE_NORMAL : EnumParticleTypes.CLOUD, c.x, c.y, c.z,
                        (w.rand.nextDouble() - 0.5) * 2 * m, (w.rand.nextDouble() - 0.5) * 2 * m, (w.rand.nextDouble() - 0.5) * 2 * m);
            }
        }
        float speed = te.getSpeed();
        if (speed != 0 && speed != oldSpeed) rotationIndicators(te, speed);
    }

    static void rotationIndicators(TileEntityKinetic te, float speed) {
        Minecraft mc = Minecraft.getMinecraft();
        Entity viewer = mc.getRenderViewEntity();
        if (viewer == null || viewer.getDistanceSq(te.getPos()) > 32 * 32) return;
        IBlockState st = te.getWorld().getBlockState(te.getPos());
        IRotate r = IRotate.is(st);
        EnumFacing.Axis axis = r == null ? null : r.getRotationAxis(st);
        if (axis == null) return;
        float s = Math.abs(speed);
        int color = s >= 100 ? 0xFF55FF : s >= 30 ? 0x0084FF : 0x22FF22;            // Create SpeedLevel FAST / MEDIUM / SLOW
        int pspeed = (s >= 100 ? 30 : s >= 30 ? 20 : 10) * (int) Math.signum(speed);
        boolean goggles = mc.player != null && mc.player.inventory.armorInventory.get(3).getItem() instanceof ItemGoggles;
        if (!goggles) return;
        for (int i = 0; i < 20; i++)
            mc.effectRenderer.addEffect(new Indicator(te.getWorld(), te.getPos(), color, pspeed, 0.75F, 1.0F, axis));
    }

    /** Create's RotationIndicatorParticle: orbits the rotation axis, radius easing out, trailing behind as it ages */
    static final class Indicator extends Particle {
        private final Vec3d origin, offset;
        private final float radius2, speed;
        private float radius;
        private final EnumFacing.Axis axis;

        Indicator(World w, BlockPos pos, int color, float speed, float r1, float r2, EnumFacing.Axis axis) {
            super(w, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0, 0, 0);
            this.motionX = this.motionY = this.motionZ = 0;
            this.origin = new Vec3d(this.posX, this.posY, this.posZ);
            this.offset = axis.isHorizontal() ? new Vec3d(0, 1, 0) : new Vec3d(1, 0, 0);
            this.radius = r1; this.radius2 = r2; this.speed = speed; this.axis = axis;
            this.particleMaxAge = 10 + this.rand.nextInt(32);
            this.particleScale *= 0.75F;
            this.particleGravity = 0;
            this.canCollide = false;
            int c = mix(color, 0xFFFFFF);
            this.setRBGColorF((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F);
            this.setParticleTextureIndex(160 + 7);   // firework spark, shrinks as it ages
            this.place(0);
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        }

        private static int mix(int a, int b) {
            return ((a >> 16 & 255) + (b >> 16 & 255)) / 2 << 16 | ((a >> 8 & 255) + (b >> 8 & 255)) / 2 << 8 | ((a & 255) + (b & 255)) / 2;
        }

        private void place(float pt) {
            float time = Minecraft.getMinecraft().world.getTotalWorldTime() + pt;
            float age = this.particleAge + pt;
            float angle = (time * this.speed) % 360 - (this.speed / 2 * age * (age / this.particleMaxAge));
            if (this.speed < 0 && this.axis == EnumFacing.Axis.Y) angle += 180;
            Vec3d p = rotate(this.offset.scale(this.radius), angle, this.axis).add(this.origin);
            this.setPosition(p.x, p.y, p.z);
        }

        private static Vec3d rotate(Vec3d v, float deg, EnumFacing.Axis axis) {
            double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
            switch (axis) {
                case X: return new Vec3d(v.x, v.y * c - v.z * s, v.z * c + v.y * s);
                case Y: return new Vec3d(v.x * c + v.z * s, v.y, v.z * c - v.x * s);
                default: return new Vec3d(v.x * c - v.y * s, v.y * c + v.x * s, v.z);
            }
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge) { this.setExpired(); return; }
            this.setParticleTextureIndex(160 + (7 - this.particleAge * 8 / this.particleMaxAge));
            this.radius += (this.radius2 - this.radius) * 0.1F;
            this.place(0);
        }

        @Override
        public int getBrightnessForRender(float pt) { return 0xF000F0; }
    }
}
