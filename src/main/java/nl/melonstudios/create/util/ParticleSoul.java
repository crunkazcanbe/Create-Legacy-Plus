package nl.melonstudios.create.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/** Create's soul particle: the 16-frame soul flame rising a little from a spawnable spot */
@SideOnly(Side.CLIENT)
public class ParticleSoul extends Particle {
    public static final TextureAtlasSprite[] FRAMES = new TextureAtlasSprite[16];

    public ParticleSoul(World world, double x, double y, double z) {
        super(world, x, y, z, 0, 0, 0);
        this.motionX = this.motionZ = 0;
        this.motionY = 0.01;
        this.particleMaxAge = 32;
        this.particleScale = 2.0F;
        this.particleGravity = 0;
        this.canCollide = false;
        this.setParticleTexture(FRAMES[0]);
    }

    @Override
    public int getFXLayer() { return 1; }

    @Override
    public void onUpdate() {
        super.onUpdate();
        TextureAtlasSprite f = FRAMES[Math.min(15, this.particleAge * 16 / this.particleMaxAge)];
        if (f != null) this.setParticleTexture(f);
        this.particleAlpha = 1F - (float) this.particleAge / this.particleMaxAge * 0.6F;
    }

    public static void spawn(World world, double x, double y, double z) {
        if (FRAMES[0] == null) return;
        Minecraft.getMinecraft().effectRenderer.addEffect(new ParticleSoul(world, x, y, z));
    }
}
