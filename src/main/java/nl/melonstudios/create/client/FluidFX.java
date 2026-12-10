package nl.melonstudios.create.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Random;

/**
 * Create's FluidFX on 1.12: little blobs of the fluid's own texture, tinted with its colour. Rim particles where a pipe
 * runs fluid into / out of a tank or machine, the splash under a spout, the drip while an item drain empties an item.
 */
@SideOnly(Side.CLIENT)
public final class FluidFX {
    private FluidFX() { }

    private static final Random R = new Random();

    public static final class FluidParticle extends Particle {
        FluidParticle(World w, double x, double y, double z, double vx, double vy, double vz, FluidStack fs, float gravity) {
            super(w, x, y, z, 0, 0, 0);
            this.motionX = vx; this.motionY = vy; this.motionZ = vz;
            TextureAtlasSprite s = Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(fs.getFluid().getStill(fs).toString());
            this.setParticleTexture(s);
            int c = fs.getFluid().getColor(fs);
            this.particleRed = (c >> 16 & 255) / 255F; this.particleGreen = (c >> 8 & 255) / 255F; this.particleBlue = (c & 255) / 255F;
            this.particleGravity = gravity;
            this.particleScale = 0.35F + R.nextFloat() * 0.25F;
            this.particleMaxAge = 10 + R.nextInt(8);
            if (fs.getFluid().isLighterThanAir()) this.particleGravity = -0.02F;
        }

        @Override public int getFXLayer() { return 1; }

        @Override
        public int getBrightnessForRender(float pt) {
            return this.particleTexture != null && Minecraft.getMinecraft().world != null && this.particleRed > 0.9F && this.particleGreen < 0.5F
                    ? 0xF000F0 : super.getBrightnessForRender(pt);   // lava-ish glows
        }
    }

    private static boolean ok(FluidStack fs) {
        return fs != null && fs.getFluid() != null && fs.amount > 0 && Minecraft.getMinecraft().world != null
                && Minecraft.getMinecraft().gameSettings.particleSetting < 2;
    }

    private static void add(double x, double y, double z, double vx, double vy, double vz, FluidStack fs, float g) {
        Minecraft.getMinecraft().effectRenderer.addEffect(new FluidParticle(Minecraft.getMinecraft().world, x, y, z, vx, vy, vz, fs, g));
    }

    /** Create's spawnRimParticles: a ring of blobs where the pipe meets the block on 'face' (pipe at pos) */
    public static void rim(BlockPos pipe, EnumFacing face, FluidStack fs, boolean outwards) {
        if (!ok(fs)) return;
        Vec3d c = new Vec3d(pipe).addVector(0.5 + face.getFrontOffsetX() * 0.38, 0.5 + face.getFrontOffsetY() * 0.38, 0.5 + face.getFrontOffsetZ() * 0.38);   // just behind the flange, where it shows
        Vec3d n = new Vec3d(face.getDirectionVec());
        for (int i = 0; i < 4; i++) {
            double a = R.nextDouble() * Math.PI * 2, r = 0.36 + R.nextDouble() * 0.06;
            double ox = Math.cos(a) * r, oy = Math.sin(a) * r;
            Vec3d off = face.getAxis() == EnumFacing.Axis.X ? new Vec3d(0, ox, oy) : face.getAxis() == EnumFacing.Axis.Y ? new Vec3d(ox, 0, oy) : new Vec3d(ox, oy, 0);
            Vec3d v = new Vec3d(off.x, off.y, off.z).scale(0.05).add(n.scale(outwards ? 0.01 : -0.01));   // spray off the rim
            add(c.x + off.x, c.y + off.y, c.z + off.z, v.x, v.y, v.z, fs, 0.04F);
        }
    }

    /** the burst when a spout's stream hits the item, or blobs thrown off an item */
    public static void splash(Vec3d at, FluidStack fs, int count) {
        if (!ok(fs)) return;
        for (int i = 0; i < count; i++)
            add(at.x, at.y, at.z, (R.nextDouble() - 0.5) * 0.15, 0.05 + R.nextDouble() * 0.12, (R.nextDouble() - 0.5) * 0.15, fs, 0.6F);
    }

    /** a falling drop (spout stream, draining item) */
    public static void drip(Vec3d at, FluidStack fs) {
        if (!ok(fs)) return;
        add(at.x + (R.nextDouble() - 0.5) * 0.15, at.y, at.z + (R.nextDouble() - 0.5) * 0.15, 0, -0.05, 0, fs, 0.8F);
    }
}
