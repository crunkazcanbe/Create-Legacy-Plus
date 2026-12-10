package nl.melonstudios.create.aerodyne;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.MovingSound;
import net.minecraft.client.particle.Particle;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import java.util.Random;

/**
 * Client effects: exhaust flames, smoke, heat shimmer, sparks, reverser puffs, RCS cold gas, beam sparkles, booster
 * smoke columns, and the looping engine sounds. Only ever called from tile entities on the client side.
 */
@SideOnly(Side.CLIENT)
public final class AdFx {
    private AdFx() { }

    private static final Random R = new Random();

    /** our own soft sprites in the block atlas (registered by AdClient on texture stitch) */
    static net.minecraft.client.renderer.texture.TextureAtlasSprite SMOKE_SPRITE, FLAME_SPRITE, SPARK_SPRITE;

    // ------------------------------------------------------------------ particle kinds
    static final int FLAME = 0, SMOKE = 1, SHIMMER = 2, SPARK = 3, ARC = 4, PUFF = 5, SOOT = 6, HOTFLAME = 7, MIST = 8;

    /** spawn in block space (shipyard coordinates if on a ship) - moved to the ship's place in the world */
    static void spawn(World w, BlockPos origin, double x, double y, double z, double vx, double vy, double vz, int kind, float scale) {
        if (w != Minecraft.getMinecraft().world) return;   // Ponder scenes have their own world: no particles there
        Vector3d p = new Vector3d(x, y, z), v = new Vector3d(vx, vy, vz);
        if (AdContent.Cfg.transformShipParticles) {
            PhysicsObject ship = ShipLink.ship(w, origin);
            if (ship != null) {
                try {
                    ShipLink.posToWorld(ship, p, true);
                    ShipLink.dirToWorld(ship, v, true);
                } catch (Throwable ignored) { }
            }
        }
        Minecraft.getMinecraft().effectRenderer.addEffect(new Jet(w, p.x, p.y, p.z, v.x, v.y, v.z, kind, scale));
    }

    static double rnd(double a) { return (R.nextDouble() - 0.5) * 2 * a; }

    /** exhaust direction after the client gimbal */
    static Vector3d exhaust(EnumFacing f, EngineTE te) {
        Vector3d e = new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ());
        if (te.kind.gimbal) {
            EnumFacing[] ax = EngineTE.gimbalAxes(f);
            e.rotateAxis(Math.toRadians(te.cGimA), ax[0].getFrontOffsetX(), ax[0].getFrontOffsetY(), ax[0].getFrontOffsetZ());
            e.rotateAxis(Math.toRadians(te.cGimB), ax[1].getFrontOffsetX(), ax[1].getFrontOffsetY(), ax[1].getFrontOffsetZ());
        }
        return e;
    }

    // ------------------------------------------------------------------ engines
    static void engineTick(EngineTE te) {
        World w = te.getWorld();
        float s = Math.abs(te.cSpool);
        boolean igniting = te.kind == EngineTE.Kind.ROCKET && te.ignition > 0 && te.ignition < 40;
        loop(te, s, igniting);
        if (s < 0.03 && !igniting) return;
        EnumFacing f = te.facing();
        Vector3d e = exhaust(f, te);
        BlockPos o = te.getPos();
        double exit;
        switch (te.kind) {
            case ROCKET: exit = 1.45; break;
            case TURBOJET: exit = 0.55; break;
            case BEAM: exit = 0.55; break;
            default: exit = 0.75;
        }
        double cx = o.getX() + 0.5 + e.x * exit, cy = o.getY() + 0.5 + e.y * exit, cz = o.getZ() + 0.5 + e.z * exit;
        if (te.kind == EngineTE.Kind.ROCKET) {
            // the bell hangs from the mount: its exit is on the exhaust side, 1.45 blocks out
            cx = o.getX() + 0.5 + f.getFrontOffsetX() * 0.35 + e.x * 1.1;
            cy = o.getY() + 0.5 + f.getFrontOffsetY() * 0.35 + e.y * 1.1;
            cz = o.getZ() + 0.5 + f.getFrontOffsetZ() * 0.35 + e.z * 1.1;
        }
        if (igniting) {
            for (int i = 0; i < 3; i++) spawn(w, o, cx, cy, cz, e.x * 0.2 + rnd(0.15), e.y * 0.2 + rnd(0.15), e.z * 0.2 + rnd(0.15), SPARK, 0.6F);
            if (te.ignition > 20) spawn(w, o, cx, cy, cz, e.x * 0.1 + rnd(0.05), e.y * 0.1, e.z * 0.1 + rnd(0.05), SMOKE, 2.5F);
            return;
        }
        if (te.cSpool < 0) {   // reversers: puffs forward and out of the sides
            EnumFacing[] ax = EngineTE.gimbalAxes(f);
            for (int i = 0; i < 2; i++) {
                EnumFacing side = R.nextBoolean() ? ax[R.nextInt(2)] : ax[R.nextInt(2)].getOpposite();
                spawn(w, o, o.getX() + 0.5 + side.getFrontOffsetX() * 0.6, o.getY() + 0.5 + side.getFrontOffsetY() * 0.6, o.getZ() + 0.5 + side.getFrontOffsetZ() * 0.6,
                        side.getFrontOffsetX() * 0.25 - e.x * 0.25, side.getFrontOffsetY() * 0.25 - e.y * 0.25, side.getFrontOffsetZ() * 0.25 - e.z * 0.25, PUFF, 1.4F);
            }
            return;
        }
        double sp;
        int flames, smoke, shimmer;
        float fs;
        switch (te.kind) {
            case TURBOJET: sp = 0.7; flames = 2; smoke = 1; shimmer = 1; fs = 1.0F; break;
            case ROCKET: sp = 1.1; flames = 7; smoke = 4; shimmer = 2; fs = 3.0F; break;
            case BEAM: sp = 1.2; flames = 0; smoke = 0; shimmer = 0; fs = 0.8F; break;
            default: sp = 0.9; flames = te.abLit ? 7 : 3; smoke = te.abLit ? 2 : 1; shimmer = 2; fs = te.abLit ? 2.6F : 1.7F;
        }
        double spread = te.kind == EngineTE.Kind.ROCKET ? 0.35 : te.kind.fan() ? 0.22 : 0.12;
        for (int i = 0; i < Math.round(flames * s + R.nextFloat()); i++) {
            double v = sp * (0.6 + 0.5 * s) * (0.8 + R.nextDouble() * 0.4);
            spawn(w, o, cx + rnd(spread), cy + rnd(spread), cz + rnd(spread), e.x * v + rnd(0.04), e.y * v + rnd(0.04), e.z * v + rnd(0.04),
                    te.abLit || te.kind == EngineTE.Kind.ROCKET ? HOTFLAME : FLAME, fs * (0.7F + R.nextFloat() * 0.6F));
        }
        for (int i = 0; i < Math.round(smoke * s + R.nextFloat() * 0.5); i++) {
            double d = te.plumeLength() * (0.5 + R.nextDouble() * 0.6);
            double v = sp * 0.25;
            spawn(w, o, cx + e.x * d + rnd(spread * 2), cy + e.y * d + rnd(spread * 2), cz + e.z * d + rnd(spread * 2),
                    e.x * v + rnd(0.05), e.y * v + rnd(0.05) + 0.02, e.z * v + rnd(0.05), SMOKE, fs * 1.6F);
        }
        for (int i = 0; i < shimmer; i++) {
            if (R.nextFloat() > s) continue;
            double d = R.nextDouble() * te.plumeLength() * 0.8;
            spawn(w, o, cx + e.x * d + rnd(0.3), cy + e.y * d + rnd(0.3), cz + e.z * d + rnd(0.3), e.x * 0.05, e.y * 0.05 + 0.03, e.z * 0.05, SHIMMER, 2.4F);
        }
        if (te.kind == EngineTE.Kind.BEAM) {
            for (int i = 0; i < 3; i++) {
                double d = R.nextDouble() * 5 * s;
                spawn(w, o, cx + e.x * d + rnd(0.08), cy + e.y * d + rnd(0.08), cz + e.z * d + rnd(0.08), e.x * 0.3, e.y * 0.3, e.z * 0.3, ARC, 0.7F);
            }
        }
        if (te.abLit && R.nextInt(2) == 0) {   // sparks of the afterburner
            spawn(w, o, cx, cy, cz, e.x * 1.3 + rnd(0.1), e.y * 1.3 + rnd(0.1), e.z * 1.3 + rnd(0.1), SPARK, 0.5F);
        }
        if (te.overheated && R.nextInt(2) == 0) {
            spawn(w, o, o.getX() + 0.5 + rnd(0.5), o.getY() + 0.9, o.getZ() + 0.5 + rnd(0.5), rnd(0.02), 0.08, rnd(0.02), SOOT, 2.2F);
        }
    }

    static void boosterTick(AdTiles.BoosterTE te) {
        World w = te.getWorld();
        float s = Math.min(1, te.cBurn / Math.max(1, te.casings));
        loopBooster(te, s);
        if (te.cBurn < 0.05) return;
        EnumFacing f = w.getBlockState(te.getPos()).getValue(AdBlocks.FACING);
        BlockPos o = te.getPos();
        double cx = o.getX() + 0.5 + f.getFrontOffsetX() * 0.75, cy = o.getY() + 0.5 + f.getFrontOffsetY() * 0.75, cz = o.getZ() + 0.5 + f.getFrontOffsetZ() * 0.75;
        int n = 3 + Math.round(te.cBurn * 2);
        for (int i = 0; i < n; i++) {
            double v = 0.9 + R.nextDouble() * 0.4;
            spawn(w, o, cx + rnd(0.2), cy + rnd(0.2), cz + rnd(0.2), f.getFrontOffsetX() * v + rnd(0.05), f.getFrontOffsetY() * v + rnd(0.05), f.getFrontOffsetZ() * v + rnd(0.05), HOTFLAME, 2.4F);
        }
        for (int i = 0; i < 3; i++) {   // the thick white column
            double d = 1 + R.nextDouble() * 6;
            spawn(w, o, cx + f.getFrontOffsetX() * d + rnd(0.4), cy + f.getFrontOffsetY() * d + rnd(0.4), cz + f.getFrontOffsetZ() * d + rnd(0.4),
                    f.getFrontOffsetX() * 0.15 + rnd(0.04), f.getFrontOffsetY() * 0.15 + rnd(0.04), f.getFrontOffsetZ() * 0.15 + rnd(0.04), PUFF, 4.0F);
        }
    }

    static void rcsTick(AdTiles.RcsTE te) {
        World w = te.getWorld();
        BlockPos o = te.getPos();
        boolean any = false;
        for (EnumFacing n : EnumFacing.VALUES) {
            float lv = te.cLevel[n.getIndex()];
            if (lv < 0.5F) continue;
            any = true;
            double v = 0.15 + lv / 15.0 * 0.35;
            for (int i = 0; i < 1 + (int) (lv / 6); i++)
                spawn(w, o, o.getX() + 0.5 + n.getFrontOffsetX() * 0.55, o.getY() + 0.47 + n.getFrontOffsetY() * 0.55, o.getZ() + 0.5 + n.getFrontOffsetZ() * 0.55,
                        n.getFrontOffsetX() * v + rnd(0.03), n.getFrontOffsetY() * v + rnd(0.03), n.getFrontOffsetZ() * v + rnd(0.03), PUFF, 1.0F + lv / 15F * 1.2F);
        }
        if (any && w == Minecraft.getMinecraft().world && w.getTotalWorldTime() % 6 == 0)
            w.playSound(o.getX() + 0.5, o.getY() + 0.5, o.getZ() + 0.5, AdContent.sRcs, SoundCategory.BLOCKS, 0.5F, 0.9F + R.nextFloat() * 0.2F, false);
    }

    static void liquefierTick(AdTiles.LiquefierTE te) {
        if (R.nextInt(4) != 0) return;
        BlockPos o = te.getPos();
        spawn(te.getWorld(), o, o.getX() + 0.5 + rnd(0.5), o.getY() + 0.2, o.getZ() + 0.5 + rnd(0.5), rnd(0.01), -0.02, rnd(0.01), MIST, 1.2F);
    }

    // ------------------------------------------------------------------ looping sounds
    static void loop(EngineTE te, float s, boolean igniting) {
        if (te.getWorld() != Minecraft.getMinecraft().world) return;
        if (s < 0.03 && !igniting) return;
        SoundEvent ev;
        switch (te.kind) {
            case AIRLINER: ev = te instanceof Airliner.AirlinerTE && ((Airliner.AirlinerTE) te).cRev > 0.6F ? AdContent.sAirlinerReverse : AdContent.sAirliner; break;
            case TURBOJET: ev = AdContent.sJet; break;
            case ROCKET: ev = AdContent.sRocket; break;
            case BEAM: ev = AdContent.sBeam; break;
            default: ev = te.abLit ? AdContent.sAfterburner : AdContent.sFan;
        }
        if (ev == null || igniting) return;
        Loop cur = te.loopSound instanceof Loop ? (Loop) te.loopSound : null;
        if (cur != null && !cur.isDonePlaying() && cur.event == ev && Minecraft.getMinecraft().getSoundHandler().isSoundPlaying(cur)) return;
        if (cur != null) cur.stop();
        Loop l = new Loop(te, ev);
        te.loopSound = l;
        Minecraft.getMinecraft().getSoundHandler().playSound(l);
    }

    /**
     * airliner: heat shimmer behind the core + bypass, light grey exhaust haze at high power, condensation wisps in the
     * inlet at take-off power, and reverser efflux blowing forward-outward from the open cascades.
     */
    static void airlinerTick(Airliner.AirlinerTE te) {
        World w = te.getWorld();
        float s = Math.abs(te.cSpool);
        loop(te, s, false);
        if (s < 0.05) return;
        EnumFacing f = te.facing();
        Vector3d e = new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ());
        EnumFacing[] ax = EngineTE.gimbalAxes(f);
        BlockPos o = te.getPos();
        double cx = o.getX() + 0.5, cy = o.getY() + 0.5, cz = o.getZ() + 0.5;
        if (te.cRev > 0.5) {
            for (int i = 0; i < 2 + Math.round(3 * s); i++) {          // out of the cascades, radially + forward
                double a = R.nextDouble() * Math.PI * 2;
                double ux = Math.cos(a), vx = Math.sin(a);
                double rx = ax[0].getFrontOffsetX() * ux + ax[1].getFrontOffsetX() * vx;
                double ry = ax[0].getFrontOffsetY() * ux + ax[1].getFrontOffsetY() * vx;
                double rz = ax[0].getFrontOffsetZ() * ux + ax[1].getFrontOffsetZ() * vx;
                double px = cx + e.x * 0.3 + rx * 1.5, py = cy + e.y * 0.3 + ry * 1.5, pz = cz + e.z * 0.3 + rz * 1.5;
                double v = 0.25 + 0.35 * s;
                spawn(w, o, px, py, pz, (rx * 0.7 - e.x * 0.7) * v, (ry * 0.7 - e.y * 0.7) * v + 0.01, (rz * 0.7 - e.z * 0.7) * v, PUFF, 2.2F);
            }
            return;
        }
        double exit = 2.55;
        for (int i = 0; i < 2 + Math.round(4 * s); i++) {               // heat shimmer: core (hot) + bypass ring (cool)
            boolean core = R.nextFloat() < 0.6;
            double rad = core ? R.nextDouble() * 0.5 : 0.9 + R.nextDouble() * 0.4;
            double a = R.nextDouble() * Math.PI * 2;
            double ox = (ax[0].getFrontOffsetX() * Math.cos(a) + ax[1].getFrontOffsetX() * Math.sin(a)) * rad;
            double oy = (ax[0].getFrontOffsetY() * Math.cos(a) + ax[1].getFrontOffsetY() * Math.sin(a)) * rad;
            double oz = (ax[0].getFrontOffsetZ() * Math.cos(a) + ax[1].getFrontOffsetZ() * Math.sin(a)) * rad;
            double d = exit + R.nextDouble() * 5 * s;
            double v = 0.15 + 0.5 * s;
            spawn(w, o, cx + e.x * d + ox, cy + e.y * d + oy, cz + e.z * d + oz, e.x * v, e.y * v + 0.01, e.z * v, SHIMMER, core ? 3.0F : 2.4F);
        }
        if (s > 0.45 && R.nextFloat() < s * 0.8) {                        // thin exhaust haze
            double d = exit + 1 + R.nextDouble() * 6 * s;
            spawn(w, o, cx + e.x * d + rnd(0.5), cy + e.y * d + rnd(0.5), cz + e.z * d + rnd(0.5), e.x * 0.35 * s, e.y * 0.35 * s + 0.015, e.z * 0.35 * s, SMOKE, 3.2F);
        }
        if (s > 0.85 && R.nextInt(3) == 0) {                             // inlet vortex wisp at take-off power
            double d = -2.7 - R.nextDouble() * 1.5;
            spawn(w, o, cx + e.x * d + rnd(0.6), cy + e.y * d + rnd(0.6), cz + e.z * d + rnd(0.6), e.x * 0.2, e.y * 0.2, e.z * 0.2, MIST, 1.6F);
        }
    }

    static void loopBooster(AdTiles.BoosterTE te, float s) {
        if (te.getWorld() != Minecraft.getMinecraft().world) return;
        if (s < 0.05) return;
        Loop cur = te.loopSound instanceof Loop ? (Loop) te.loopSound : null;
        if (cur != null && !cur.isDonePlaying() && Minecraft.getMinecraft().getSoundHandler().isSoundPlaying(cur)) return;
        if (AdContent.sBooster == null) return;
        Loop l = new Loop(te, AdContent.sBooster);
        te.loopSound = l;
        Minecraft.getMinecraft().getSoundHandler().playSound(l);
    }

    static final class Loop extends MovingSound {
        final TileEntity te;
        final SoundEvent event;

        Loop(TileEntity te, SoundEvent ev) {
            super(ev, SoundCategory.BLOCKS);
            this.te = te;
            this.event = ev;
            this.repeat = true;
            this.repeatDelay = 0;
            this.volume = 0.01F;
            this.place();
        }

        void stop() { this.donePlaying = true; }

        float level() {
            if (this.te instanceof EngineTE) {
                EngineTE e = (EngineTE) this.te;
                if (e.loopSound != this) return 0;
                return Math.abs(e.cSpool);
            }
            if (this.te instanceof AdTiles.BoosterTE) {
                AdTiles.BoosterTE b = (AdTiles.BoosterTE) this.te;
                return b.loopSound == this ? Math.min(1, b.cBurn / Math.max(1, b.casings)) : 0;
            }
            return 0;
        }

        private void place() {
            BlockPos p = this.te.getPos();
            Vector3d v = new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            PhysicsObject ship = ShipLink.ship(this.te.getWorld(), p);
            if (ship != null) {
                try { ShipLink.posToWorld(ship, v, true); } catch (Throwable ignored) { }
            }
            this.xPosF = (float) v.x;
            this.yPosF = (float) v.y;
            this.zPosF = (float) v.z;
        }

        @Override
        public void update() {
            float s = this.level();
            if (this.te.isInvalid() || s < 0.02F) { this.donePlaying = true; return; }
            this.place();
            boolean big = this.event == AdContent.sRocket || this.event == AdContent.sBooster || this.event == AdContent.sAfterburner
                    || this.event == AdContent.sAirliner || this.event == AdContent.sAirlinerReverse;
            if (this.event == AdContent.sAirliner) {          // big fan: loud, pitch follows N1 from a low idle hum
                this.volume = 3.0F * (0.3F + 0.7F * s);
                this.pitch = 0.5F + 0.75F * s;
                return;
            }
            this.volume = (big ? 2.5F : 1.4F) * (0.25F + 0.75F * s);
            this.pitch = (this.event == AdContent.sJet || this.event == AdContent.sFan) ? 0.55F + 0.7F * s : 0.85F + 0.25F * s;
        }
    }

    // ------------------------------------------------------------------ the particle
    static final class Jet extends Particle {
        final int kind;
        final float baseScale;

        Jet(World w, double x, double y, double z, double vx, double vy, double vz, int kind, float scale) {
            super(w, x, y, z, 0, 0, 0);
            this.motionX = vx;
            this.motionY = vy;
            this.motionZ = vz;
            this.kind = kind;
            this.baseScale = scale;
            this.particleScale = scale;
            this.canCollide = kind == SMOKE || kind == PUFF || kind == SOOT;
            this.particleGravity = 0;
            net.minecraft.client.renderer.texture.TextureAtlasSprite sp = kind == FLAME || kind == HOTFLAME ? FLAME_SPRITE
                    : kind == SPARK || kind == ARC ? SPARK_SPRITE : SMOKE_SPRITE;
            this.sprite = sp != null;
            switch (kind) {
                case FLAME:
                    this.idx(48);
                    this.particleMaxAge = 8 + this.rand.nextInt(5);
                    this.setRBGColorF(1.0F, 0.85F, 0.55F);
                    break;
                case HOTFLAME:
                    this.idx(48);
                    this.particleMaxAge = 9 + this.rand.nextInt(6);
                    this.setRBGColorF(1.0F, 0.95F, 0.8F);
                    break;
                case SPARK:
                    this.idx(160 + this.rand.nextInt(8));
                    this.particleMaxAge = 10 + this.rand.nextInt(10);
                    this.setRBGColorF(1.0F, 0.75F, 0.3F);
                    this.particleGravity = 0.04F;
                    break;
                case ARC:
                    this.idx(160 + this.rand.nextInt(8));
                    this.particleMaxAge = 8 + this.rand.nextInt(6);
                    this.setRBGColorF(0.55F, 0.85F, 1.0F);
                    break;
                case SHIMMER:
                    this.idx(this.rand.nextInt(4));
                    this.particleMaxAge = 14 + this.rand.nextInt(8);
                    this.setRBGColorF(1.0F, 1.0F, 1.0F);
                    this.setAlphaF(0.06F);
                    break;
                case PUFF:
                    this.idx(7);
                    this.particleMaxAge = 18 + this.rand.nextInt(12);
                    float g = 0.88F + this.rand.nextFloat() * 0.1F;
                    this.setRBGColorF(g, g, g);
                    this.setAlphaF(0.85F);
                    break;
                case MIST:
                    this.idx(7);
                    this.particleMaxAge = 30;
                    this.setRBGColorF(0.8F, 0.92F, 1.0F);
                    this.setAlphaF(0.5F);
                    break;
                case SOOT:
                    this.idx(7);
                    this.particleMaxAge = 40 + this.rand.nextInt(20);
                    this.setRBGColorF(0.12F, 0.11F, 0.11F);
                    break;
                default:   // SMOKE
                    this.idx(7);
                    this.particleMaxAge = 30 + this.rand.nextInt(25);
                    float c = 0.35F + this.rand.nextFloat() * 0.2F;
                    this.setRBGColorF(c, c, c);
                    this.setAlphaF(0.55F);
            }
            if (sp != null) this.setParticleTexture(sp);
        }

        final boolean sprite;

        private void idx(int i) { if (!this.sprite) this.setParticleTextureIndex(i); }

        @Override
        public int getFXLayer() { return this.sprite ? 1 : 0; }

        @Override
        public int getBrightnessForRender(float pt) {
            if (this.kind == FLAME || this.kind == HOTFLAME || this.kind == SPARK || this.kind == ARC) return 0xF000F0;
            return super.getBrightnessForRender(pt);
        }

        @Override
        public void onUpdate() {
            this.prevPosX = this.posX;
            this.prevPosY = this.posY;
            this.prevPosZ = this.posZ;
            if (this.particleAge++ >= this.particleMaxAge) { this.setExpired(); return; }
            float t = (float) this.particleAge / this.particleMaxAge;
            this.motionY -= 0.04 * this.particleGravity;
            this.move(this.motionX, this.motionY, this.motionZ);
            switch (this.kind) {
                case FLAME:
                case HOTFLAME:
                    this.motionX *= 0.86; this.motionY *= 0.86; this.motionZ *= 0.86;
                    this.particleScale = this.baseScale * (1 + t * 1.2F);
                    if (this.kind == HOTFLAME) this.setRBGColorF(1.0F, 0.95F - 0.45F * t, 0.8F - 0.7F * t);
                    else this.setRBGColorF(1.0F, 0.85F - 0.4F * t, 0.55F - 0.45F * t);
                    break;
                case SHIMMER:
                    this.motionX += rnd(0.01); this.motionZ += rnd(0.01);
                    this.particleScale = this.baseScale * (1 + t);
                    this.setAlphaF(0.06F * (1 - t));
                    break;
                case SPARK:
                case ARC:
                    this.motionX *= 0.92; this.motionY *= 0.92; this.motionZ *= 0.92;
                    this.particleScale = this.baseScale * (1 - t * 0.7F);
                    break;
                default:
                    this.motionX *= 0.9; this.motionY = this.motionY * 0.9 + 0.004; this.motionZ *= 0.9;
                    this.particleScale = this.baseScale * (1 + t * 1.5F);
                    if (!this.sprite) this.setParticleTextureIndex(7 - Math.min(7, (int) (t * 8)));
                    if (this.kind == SMOKE || this.kind == PUFF || this.kind == MIST) this.setAlphaF(Math.max(0, (this.kind == MIST ? 0.45F : this.kind == PUFF ? 0.7F : 0.55F) * (1 - t)));
            }
        }
    }
}
