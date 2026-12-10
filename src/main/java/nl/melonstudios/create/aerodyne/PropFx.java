/*
 * Create Propulsion port for Create: Aerodyne Propulsion - client particles + looping sounds of the thrusters.
 * Ported from Create Propulsion (MIT) / Create Propulsion: Simulated (GPL-3.0-or-later); see META-INF/propulsion/.
 */
package nl.melonstudios.create.aerodyne;

import net.minecraft.client.Minecraft;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.joml.Vector3d;

@SideOnly(Side.CLIENT)
final class PropFx {
    private PropFx() { }

    static void thrusterTick(PropTiles.ThrusterTE te) {
        World w = te.getWorld();
        float s = Math.abs(te.cSpool);
        loop(te, s);
        if (s < 0.03) return;
        EnumFacing f = te.facing();
        BlockPos o = te.getPos();
        if (te.kind == EngineTE.Kind.RCS_THRUSTER) {
            for (EnumFacing n : EnumFacing.VALUES) {
                if ((te.rcsMask & (1 << n.getIndex())) == 0) continue;
                double x = o.getX() + 0.5 + n.getFrontOffsetX() * 0.55, y = o.getY() + 0.5 + n.getFrontOffsetY() * 0.55, z = o.getZ() + 0.5 + n.getFrontOffsetZ() * 0.55;
                AdFx.spawn(w, o, x, y, z, n.getFrontOffsetX() * 0.35, n.getFrontOffsetY() * 0.35, n.getFrontOffsetZ() * 0.35, AdFx.PUFF, 0.8F);
            }
            return;
        }
        Vector3d e = AdFx.exhaust(f, te);
        double exit = te.kind == EngineTE.Kind.ION_THRUSTER ? 0.6 : 0.8;
        double cx = o.getX() + 0.5 + e.x * exit, cy = o.getY() + 0.5 + e.y * exit, cz = o.getZ() + 0.5 + e.z * exit;
        if (te.kind == EngineTE.Kind.ION_THRUSTER) {
            for (int i = 0; i < 2; i++) {
                double d = Math.random() * 3 * s;
                AdFx.spawn(w, o, cx + e.x * d + AdFx.rnd(0.1), cy + e.y * d + AdFx.rnd(0.1), cz + e.z * d + AdFx.rnd(0.1), e.x * 0.25, e.y * 0.25, e.z * 0.25, AdFx.ARC, 0.8F);
            }
            return;
        }
        boolean big = te.kind == EngineTE.Kind.SOLID_THRUSTER;
        for (int i = 0; i < Math.round((big ? 4 : 2) * s + Math.random()); i++) {
            double v = 0.8 * (0.6 + 0.5 * s);
            AdFx.spawn(w, o, cx + AdFx.rnd(0.12), cy + AdFx.rnd(0.12), cz + AdFx.rnd(0.12), e.x * v + AdFx.rnd(0.04), e.y * v + AdFx.rnd(0.04), e.z * v + AdFx.rnd(0.04),
                    big ? AdFx.HOTFLAME : AdFx.FLAME, (big ? 1.8F : 1.1F) * (0.7F + (float) Math.random() * 0.6F));
        }
        if (Math.random() < (big ? 0.9 : 0.4) * s) {
            double d = 2 + Math.random() * 2;
            AdFx.spawn(w, o, cx + e.x * d, cy + e.y * d, cz + e.z * d, e.x * 0.2 + AdFx.rnd(0.04), e.y * 0.2 + 0.02, e.z * 0.2 + AdFx.rnd(0.04), AdFx.SMOKE, big ? 3.2F : 1.8F);
        }
        if (Math.random() < s) {
            double d = Math.random() * 2.5;
            AdFx.spawn(w, o, cx + e.x * d + AdFx.rnd(0.3), cy + e.y * d + AdFx.rnd(0.3), cz + e.z * d + AdFx.rnd(0.3), e.x * 0.05, e.y * 0.05 + 0.03, e.z * 0.05, AdFx.SHIMMER, 2.2F);
        }
    }

    private static void loop(PropTiles.ThrusterTE te, float s) {
        if (te.getWorld() != Minecraft.getMinecraft().world || s < 0.03) return;
        SoundEvent ev = te.kind == EngineTE.Kind.ION_THRUSTER ? PropContent.sIon : te.kind == EngineTE.Kind.RCS_THRUSTER ? PropContent.sRcs : PropContent.sThruster;
        if (ev == null) return;
        AdFx.Loop cur = te.loopSound instanceof AdFx.Loop ? (AdFx.Loop) te.loopSound : null;
        if (cur != null && !cur.isDonePlaying() && cur.event == ev && Minecraft.getMinecraft().getSoundHandler().isSoundPlaying(cur)) return;
        if (cur != null) cur.stop();
        AdFx.Loop l = new AdFx.Loop(te, ev);
        te.loopSound = l;
        Minecraft.getMinecraft().getSoundHandler().playSound(l);
    }
}
