package nl.melonstudios.create.clockwork;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.aeronautics.AeroShips;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * /clockwork [n] - what every Clockwork part on the loaded ships is doing (flap angle / target / role, propeller
 * blades / pitch / thrust, gimbal mode, engine heat). For players setting up a plane and for scripted tests.
 */
public class CwCommand extends CommandBase {
    private static boolean registered;

    /** registered when the overworld loads (FMLServerStartingEvent is not on the event bus) */
    @SubscribeEvent
    public static void worldLoad(WorldEvent.Load event) {
        World w = event.getWorld();
        if (w.isRemote || w.getMinecraftServer() == null) return;
        if (registered && w.provider.getDimension() != 0) return;
        net.minecraft.command.ICommandManager m = w.getMinecraftServer().getCommandManager();
        if (m instanceof net.minecraft.command.CommandHandler && !m.getCommands().containsKey("clockwork")) {
            ((net.minecraft.command.CommandHandler) m).registerCommand(new CwCommand());
            registered = true;
        }
    }

    @Override
    public String getName() { return "clockwork"; }

    @Override
    public String getUsage(ICommandSender s) { return "/clockwork [ship number] | /clockwork gas <x y z> | /clockwork pilot <ship> <throttle 0-1.5> [w s a d up down | p=<-1..1> r=<-1..1> | att=<pitch>,<bank>] [ticks] [q]"; }

    @Override
    public int getRequiredPermissionLevel() { return 0; }

    /** "q" as the last word: answer into the game log instead of the chat (screenshots / scripted flights) */
    private boolean quiet;

    private void say(ICommandSender sender, String line) {
        if (this.quiet) org.apache.logging.log4j.LogManager.getLogger("create").info("[clockwork] " + line);
        else sender.sendMessage(new TextComponentString(line));
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws net.minecraft.command.CommandException {
        this.quiet = args.length > 0 && "q".equals(args[args.length - 1]);
        if (this.quiet) args = java.util.Arrays.copyOf(args, args.length - 1);
        World w = sender.getEntityWorld();
        List<PhysicsObject> ships = new ArrayList<>();
        Iterable<PhysicsObject> all = ValkyrienUtils.getPhysosLoadedInWorld(w);
        if (all != null) for (PhysicsObject o : all) ships.add(o);
        if (args.length >= 4 && "gas".equals(args[0])) {
            // /clockwork gas <x> <y> <z>: the gas node there (tests, command blocks)
            net.minecraft.util.math.BlockPos p = parseBlockPos(sender, args, 1, false);
            CwGas.Node n = CwGas.node(w, p);
            sender.sendMessage(new TextComponentString("gas " + p.getX() + " " + p.getY() + " " + p.getZ() + ": " + (n == null ? "no gas block" : n.describe()) + CwGas3.probe(w, p)));
            return;
        }
        if (args.length >= 3 && "pilot".equals(args[0])) {
            // a pilot from a command (command blocks, scripts, tests): keys for the flap bearings, throttle for propellers
            PhysicsObject o = ships.get(parseInt(args[1], 1, Math.max(1, ships.size())) - 1);
            double thr = parseDouble(args[2], 0, 1.5);
            int keys = 0, ticks = 40;
            double pitchAxis = Double.NaN, rollAxis = 0, attP = Double.NaN, attB = 0;
            for (int i = 3; i < args.length; i++) {
                String k = args[i].toLowerCase(java.util.Locale.ROOT);
                if (k.matches("\\d+")) ticks = Integer.parseInt(k);
                else if (k.startsWith("p=")) pitchAxis = parseDouble(k.substring(2), -1, 1);
                else if (k.startsWith("r=")) rollAxis = parseDouble(k.substring(2), -1, 1);
                else if (k.startsWith("att=")) { String[] a = k.substring(4).split(","); attP = parseDouble(a[0], -60, 60); attB = a.length > 1 ? parseDouble(a[1], -60, 60) : 0; }
                else keys |= "w".equals(k) ? nl.melonstudios.create.aerodyne.ShipLink.FORWARD : "s".equals(k) ? nl.melonstudios.create.aerodyne.ShipLink.BACK
                        : "a".equals(k) ? nl.melonstudios.create.aerodyne.ShipLink.LEFT : "d".equals(k) ? nl.melonstudios.create.aerodyne.ShipLink.RIGHT
                        : "up".equals(k) ? nl.melonstudios.create.aerodyne.ShipLink.UP : "down".equals(k) ? nl.melonstudios.create.aerodyne.ShipLink.DOWN : 0;
            }
            if (!Double.isNaN(attP)) CwContent.COMMAND_PILOTS.put(o.getUuid(), new long[]{w.getTotalWorldTime() + ticks, keys, Math.round(thr * 1000), 0, 0,
                    Math.round(attP * 10), Math.round(attB * 10)});
            else CwContent.COMMAND_PILOTS.put(o.getUuid(), Double.isNaN(pitchAxis) ? new long[]{w.getTotalWorldTime() + ticks, keys, Math.round(thr * 1000)}
                    : new long[]{w.getTotalWorldTime() + ticks, keys, Math.round(thr * 1000), Math.round(pitchAxis * 1000), Math.round(rollAxis * 1000)});
            this.say(sender, o.getName() + ": throttle " + thr + ", keys " + keys + " for " + ticks + " ticks");
            return;
        }
        int only = args.length > 0 ? parseInt(args[0], 1, Math.max(1, ships.size())) : -1;
        for (int i = 0; i < ships.size(); i++) {
            if (only > 0 && only != i + 1) continue;
            PhysicsObject o = ships.get(i);
            org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform t = o.getShipTransformationManager().getCurrentTickTransform();
            org.joml.Vector3dc v = o.getPhysicsCalculations() == null ? null : o.getPhysicsCalculations().getLinearVelocity();
            net.minecraft.util.EnumFacing nose = CwFlaps.Nose.of(w, o);
            String att = "";
            if (nose == null) {                                  // any ship: where its +X (east) and +Y axes point now
                org.joml.Vector3d ex = new org.joml.Vector3d(1, 0, 0), ey = new org.joml.Vector3d(0, 1, 0);
                t.transformDirection(ex, valkyrienwarfare.api.TransformType.SUBSPACE_TO_GLOBAL);
                t.transformDirection(ey, valkyrienwarfare.api.TransformType.SUBSPACE_TO_GLOBAL);
                att = String.format(" yaw %.0f tilt %.1f", Math.toDegrees(Math.atan2(ex.z, ex.x)), Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, ey.y)))));
            }
            if (nose != null) {
                org.joml.Vector3d fw = new org.joml.Vector3d(nose.getFrontOffsetX(), 0, nose.getFrontOffsetZ());
                org.joml.Vector3d rt = new org.joml.Vector3d(fw).cross(0, 1, 0);
                t.transformDirection(fw, valkyrienwarfare.api.TransformType.SUBSPACE_TO_GLOBAL);
                t.transformDirection(rt, valkyrienwarfare.api.TransformType.SUBSPACE_TO_GLOBAL);
                att = String.format(" hdg %.0f pitch %.1f roll %.1f", (Math.toDegrees(Math.atan2(fw.x, -fw.z)) + 360) % 360,
                        Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, fw.y)))), Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, rt.y)))));
            }
            this.say(sender, (String.format("%d: %s %.0f kg at %.1f %.1f %.1f speed %.1f m/s vy %.1f%s", i + 1, o.getName(),
                    o.getInertiaData().getGameTickMass(), t.getPosX(), t.getPosY(), t.getPosZ(), v == null ? 0 : v.length(), v == null ? 0 : v.y(), att)));
            for (TileEntity te : AeroShips.shipTiles(o)) {
                String line = null;
                if (te instanceof CwFlaps.FlapTE) {
                    CwFlaps.FlapTE f = (CwFlaps.FlapTE) te;
                    line = String.format(" flap %s %s: %s angle %.1f target %.1f rpm %.0f rs %d %s wings %d", te.getPos(), f.getFacing(),
                            f.isAssembled() ? "on" : "OFF", f.angle, f.target, f.getSpeed(), f.lastPower, f.role, f.wingCount());
                } else if (te instanceof CwProp.PropTE) {
                    CwProp.PropTE p = (CwProp.PropTE) te;
                    line = String.format(" prop %s %s: %s blades %d sails %d pitch %.0f rpm %.0f thrust %.1f kN throttle %.2f", te.getPos(), p.getFacing(),
                            p.isAssembled() ? "on" : "OFF", p.blades.length, p.sails, p.pitch, p.getSpeed(), p.lastThrust / 1000, p.throttle);
                } else if (te instanceof CwGimbal.GimbalTE) {
                    CwGimbal.GimbalTE g = (CwGimbal.GimbalTE) te;
                    line = String.format(" gimbal %s: %s rotor %s rpm %.0f tilt %.0f", te.getPos(), g.mode, g.rotorShip != null, g.getSpeed(), Math.toDegrees(g.tiltRad));
                } else if (te instanceof CwEngine.SterlingTE) {
                    CwEngine.SterlingTE s = (CwEngine.SterlingTE) te;
                    line = String.format(" sterling %s: %.0f K eff %.2f rpm %.0f", te.getPos(), s.kelvin, s.efficiency, s.getSpeed());
                }
                if (line != null) this.say(sender, line);
            }
        }
        if (ships.isEmpty()) this.say(sender, "no ships loaded");
    }
}
