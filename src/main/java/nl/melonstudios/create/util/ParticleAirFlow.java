package nl.melonstudios.create.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.init.Blocks;
import net.minecraft.block.Block;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.actor.BlockEncasedFan;
import nl.melonstudios.create.tileentity.actor.TileEntityEncasedFan;

/**
 * Create's AirFlowParticle (MIT) on 1.12: a faint wisp riding the fan's air current, slowing towards the end,
 * using the vanilla generic sprites like Create does (air_flow.json = generic_7..0), white at 25% until it passes
 * the catalyst, then tinted per process with that process's extra particles (Create morphAirFlow).
 */
@SideOnly(Side.CLIENT)
public class ParticleAirFlow extends Particle {
    private final BlockPos fan;
    /** Create's exact morph: the three largest generic sprites at alpha 1 (blasting .5); modern MC draws the same
     *  8x8 generic_0..7 pixel sprites, so this matches what Create shows (round 3's 55%/mid sprites was a guess) */
    private static final float MORPH_ALPHA = 1F;   // Create AirFlowParticle: processing streams are opaque (blasting .5)
    private static final int MORPH_SPRITE = 0;     // Create: selectSprite(nextInt(3)) = the three biggest generic puffs

    public ParticleAirFlow(World world, BlockPos fan, double x, double y, double z) {
        super(world, x, y, z, 0, 0, 0);
        this.fan = fan;
        this.motionX = this.motionY = this.motionZ = 0;
        this.particleScale *= 0.75F;
        this.particleMaxAge = 40;
        this.particleGravity = 0;
        this.canCollide = false;
        this.sprite(7);
        double ox = (this.rand.nextDouble() * 2 - 1) * .25, oy = (this.rand.nextDouble() * 2 - 1) * .25, oz = (this.rand.nextDouble() * 2 - 1) * .25;
        this.setPosition(x + ox, y + oy, z + oz);
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        this.color(0xEEEEEE);
        this.setAlphaF(.25F);
    }

    /** Create sprite index k of air_flow.json = vanilla generic_(7-k) = particles.png index 7-k */
    private void sprite(int k) { this.setParticleTextureIndex(7 - MathHelper.clamp(k, 0, 7)); }

    private void color(int rgb) { this.setRBGColorF((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F); }

    private static int mix(int a, int b, float t) {
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | bl;
    }

    @Override
    public int getFXLayer() { return 0; }

    @Override
    public void onUpdate() {
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        TileEntity te = this.world.getTileEntity(this.fan);
        if (this.particleAge++ >= this.particleMaxAge || !(te instanceof TileEntityEncasedFan) || ((TileEntityEncasedFan) te).getSpeed() == 0) { this.setExpired(); return; }
        TileEntityEncasedFan f = (TileEntityEncasedFan) te;
        EnumFacing dir = f.getState().getValue(BlockEncasedFan.FACING);
        float max = f.getRange();
        boolean pushing = f.getSpeed() > 0;
        double distance = (this.posX - this.fan.getX() - .5) * dir.getFrontOffsetX() + (this.posY - this.fan.getY() - .5) * dir.getFrontOffsetY()
                + (this.posZ - this.fan.getZ() - .5) * dir.getFrontOffsetZ() - .5;
        if (max <= 0 || distance > max + 1 || distance < -.25) { this.setExpired(); return; }
        double scale = 1 / 8.0 * (pushing ? 1 : -1) * (max - (distance - 1)) * .5;
        TileEntityEncasedFan.Kind k = f.kindAt(distance);
        switch (k) {
            case NONE:
                this.color(0xEEEEEE); this.setAlphaF(.25F);
                this.sprite((int) MathHelper.clamp(distance / max * 8 + this.rand.nextInt(4), 0, 7));
                break;
            case WASHING:
                this.color(mix(0x4499FF, 0x2277FF, this.rand.nextFloat())); this.setAlphaF(MORPH_ALPHA); this.sprite(MORPH_SPRITE + this.rand.nextInt(3));
                if (this.rand.nextFloat() < 1 / 32F) this.extra(EnumParticleTypes.WATER_SPLASH);
                if (this.rand.nextFloat() < 1 / 32F) this.extra(EnumParticleTypes.WATER_DROP);
                break;
            case SMOKING:
                this.color(mix(0x0, 0x555555, this.rand.nextFloat())); this.setAlphaF(MORPH_ALPHA); this.sprite(MORPH_SPRITE + this.rand.nextInt(3));
                if (this.rand.nextFloat() < 1 / 32F) this.extra(EnumParticleTypes.SMOKE_NORMAL);
                if (this.rand.nextFloat() < 1 / 32F) this.extra(EnumParticleTypes.SMOKE_LARGE);
                break;
            case BLASTING:
                this.color(mix(0xFF4400, 0xFF8855, this.rand.nextFloat())); this.setAlphaF(.5F * MORPH_ALPHA); this.sprite(MORPH_SPRITE + this.rand.nextInt(3));
                if (this.rand.nextFloat() < 1 / 32F) this.extra(EnumParticleTypes.FLAME);
                if (this.rand.nextFloat() < 1 / 16F)
                    this.world.spawnParticle(EnumParticleTypes.BLOCK_CRACK, this.posX, this.posY, this.posZ, this.motionX * .25, this.motionY * .25, this.motionZ * .25, Block.getStateId(Blocks.LAVA.getDefaultState()));
                break;
            case HAUNTING:
                this.color(mix(0x0, 0x126568, this.rand.nextFloat())); this.setAlphaF(MORPH_ALPHA); this.sprite(MORPH_SPRITE + this.rand.nextInt(3));
                if (this.rand.nextFloat() < 1 / 128F) soulFlame(this.world, this.posX, this.posY, this.posZ, this.motionX * .125, this.motionY * .125, this.motionZ * .125);
                if (this.rand.nextFloat() < 1 / 32F) this.extra(EnumParticleTypes.SMOKE_NORMAL);
                break;
            default:   // add-on fan processing types
                TileEntityEncasedFan.ExtraType x = TileEntityEncasedFan.extra(k);
                if (x == null) break;
                int[] c = x.flowColours();
                this.color(mix(c[0], c[1], this.rand.nextFloat())); this.setAlphaF(MORPH_ALPHA); this.sprite(MORPH_SPRITE + this.rand.nextInt(3));
                x.flowExtra(this.world, this.posX, this.posY, this.posZ, this.motionX * .125, this.motionY * .125, this.motionZ * .125, this.rand);
                break;
        }
        this.motionX = dir.getFrontOffsetX() * scale;
        this.motionY = dir.getFrontOffsetY() * scale;
        this.motionZ = dir.getFrontOffsetZ() * scale;
        if (this.onGround) { this.motionX *= 0.7; this.motionZ *= 0.7; }
        this.move(this.motionX, this.motionY, this.motionZ);
    }

    private void extra(EnumParticleTypes t) {
        this.world.spawnParticle(t, this.posX, this.posY, this.posZ, this.motionX * .125, this.motionY * .125, this.motionZ * .125);
    }

    public static net.minecraft.client.renderer.texture.TextureAtlasSprite SOUL_FLAME;

    /** a small cyan flame (own sprite) standing in for 1.12's missing SOUL_FIRE_FLAME, moving like vanilla's flame */
    public static void soulFlame(World w, double x, double y, double z, double mx, double my, double mz) {
        if (SOUL_FLAME != null) Minecraft.getMinecraft().effectRenderer.addEffect(new SoulFlame(w, x, y, z, mx, my, mz));
    }

    @SideOnly(Side.CLIENT)
    public static class SoulFlame extends Particle {
        private final float baseScale;
        SoulFlame(World w, double x, double y, double z, double mx, double my, double mz) {
            super(w, x, y, z, mx, my, mz);
            this.motionX = this.motionX * 0.01 + mx; this.motionY = this.motionY * 0.01 + my; this.motionZ = this.motionZ * 0.01 + mz;
            this.baseScale = this.particleScale;
            this.particleMaxAge = (int) (8.0 / (Math.random() * 0.8 + 0.2)) + 4;
            this.setParticleTexture(SOUL_FLAME);
        }
        @Override public int getFXLayer() { return 1; }
        @Override public int getBrightnessForRender(float pt) { return 0xF000F0; }
        @Override
        public void renderParticle(net.minecraft.client.renderer.BufferBuilder b, net.minecraft.entity.Entity e, float pt, float rx, float rz, float ryz, float rxy, float rxz) {
            float f = (this.particleAge + pt) / this.particleMaxAge;
            this.particleScale = this.baseScale * (1.0F - f * f * 0.5F);
            super.renderParticle(b, e, pt, rx, rz, ryz, rxy, rxz);
        }
        @Override
        public void onUpdate() {
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge) { this.setExpired(); return; }
            this.move(this.motionX, this.motionY, this.motionZ);
            this.motionX *= 0.96; this.motionY *= 0.96; this.motionZ *= 0.96;
            if (this.onGround) { this.motionX *= 0.7; this.motionZ *= 0.7; }
        }
    }
}
