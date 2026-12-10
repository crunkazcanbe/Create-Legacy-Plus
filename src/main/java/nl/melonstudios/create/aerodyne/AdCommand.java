package nl.melonstudios.create.aerodyne;

import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * /aerodyne fuel            fill every loaded Aerodyne engine, tank, booster and beam thruster (creative / testing)
 * /aerodyne status          one line per loaded engine: kind, ship, throttle, thrust, fuel, gimbal
 * /aerodyne fly <throttle> [lift] [yaw] [ab 0|1] [seconds]   pin a flight command on the nearest ship (testing)
 * /aerodyne ships           every loaded ship: name, position, mass
 * /aerodyne delete <name|all>   remove a ship without putting its blocks back (runaway test ships)
 * /aerodyne land <name>     put a ship's blocks back into the world where it is
 * /aerodyne goto <name>     teleport yourself next to a ship
 */
public class AdCommand extends CommandBase {
    private static <T> List<T> toList(Iterable<T> it) {
        List<T> out = new ArrayList<>();
        for (T t : it) out.add(t);
        return out;
    }

    @Override
    public String getName() { return "aerodyne"; }

    @Override
    public String getUsage(ICommandSender sender) { return "/aerodyne fuel | status | airliner <x y z> <exhaust facing> | ships | delete <ship|all> | land <ship> | goto <ship> | fly <throttle> [lift] [yaw] [ab] [seconds]"; }

    @Override
    public int getRequiredPermissionLevel() { return 2; }

    @Override
    public List<String> getAliases() { return Collections.singletonList("aero"); }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length == 0) throw new WrongUsageException(this.getUsage(sender));
        World world = sender.getEntityWorld();
        List<TileEntity> tes = new ArrayList<>(world.loadedTileEntityList);
        switch (args[0]) {
            case "fuel": {
                int n = 0;
                for (TileEntity te : tes) {
                    if (te instanceof EngineTE) { ((EngineTE) te).creativeFill(); n++; }
                    else if (te instanceof AdTiles.FanPartTE) {
                        FluidStack k = AdTiles.defaultFuel(4000);
                        if (k != null && ((AdTiles.FanPartTE) te).core()) { ((AdTiles.FanPartTE) te).tank.setFluid(k); ((AdTiles.FanPartTE) te).sync(); n++; }
                    } else if (te instanceof AdTiles.FuelTankTE) {
                        AdTiles.FuelTankTE t = (AdTiles.FuelTankTE) te;
                        FluidStack k = t.tank.getFluid() != null ? new FluidStack(t.tank.getFluid(), t.tank.getCapacity()) : AdTiles.defaultFuel(t.tank.getCapacity());
                        if (k != null) { t.tank.setFluid(k); t.sync(); n++; }
                    } else if (te instanceof AdTiles.BoosterTE && te.getWorld().getBlockState(te.getPos()).getBlock() == AdContent.BOOSTER_CASING) {
                        ((AdTiles.BoosterTE) te).grains = AdTiles.BoosterTE.CAPACITY;
                        ((AdTiles.BoosterTE) te).sync();
                        n++;
                    }
                }
                sender.sendMessage(new TextComponentString("Aerodyne: filled " + n + " blocks"));
                return;
            }
            case "status": {
                for (TileEntity te : tes) {
                    if (!(te instanceof EngineTE) && !(te instanceof AdTiles.BoosterTE) && !(te instanceof AdTiles.RcsTE) && !(te instanceof AdTiles.ControllerTE)) continue;
                    if (te instanceof AdTiles.BoosterTE && te.getWorld().getBlockState(te.getPos()).getBlock() != AdContent.BOOSTER_NOZZLE) continue;
                    PhysicsObject ship = ShipLink.ship(world, te.getPos());
                    String where = ship == null ? "ground" : "ship " + ship.getName();
                    String line = te.getBlockType().getRegistryName().getResourcePath() + " @" + te.getPos().getX() + "," + te.getPos().getY() + "," + te.getPos().getZ() + " [" + where + "] ";
                    sender.sendMessage(new TextComponentString(line).appendSibling(((AdTiles.Status) te).status()));
                }
                return;
            }
            case "airliner": {          // scripted builds: the same as placing the item (needs the free 3x3x5)
                if (args.length < 5) throw new WrongUsageException("/aerodyne airliner <x y z> <exhaust facing>");
                BlockPos p = parseBlockPos(sender, args, 1, false);
                net.minecraft.util.EnumFacing f = net.minecraft.util.EnumFacing.byName(args[4]);
                if (f == null) throw new CommandException("facing: north/south/east/west/up/down");
                if (!Airliner.EngineBlock.fits(world, p, f)) throw new CommandException("no free 3x3x5 space there");
                world.setBlockState(p, AdContent.AIRLINER.getDefaultState().withProperty(AdBlocks.FACING, f), 3);
                Airliner.EngineBlock.build(world, p, f);
                sender.sendMessage(new TextComponentString("Aerodyne: airliner turbofan at " + p + ", exhaust " + f));
                return;
            }
            case "fly": {
                if (args.length < 2) throw new WrongUsageException(this.getUsage(sender));
                PhysicsObject best = null;
                double bd = Double.MAX_VALUE;
                BlockPos me = sender.getPosition();
                Iterable<PhysicsObject> ships = ValkyrienUtils.getPhysosLoadedInWorld(world);
                if (ships != null) for (PhysicsObject s : ships) {
                    double dx = s.getShipTransform().getPosX() - me.getX(), dy = s.getShipTransform().getPosY() - me.getY(), dz = s.getShipTransform().getPosZ() - me.getZ();
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d < bd) { bd = d; best = s; }
                }
                if (best == null) throw new CommandException("no ship loaded");
                ShipLink.Command c = new ShipLink.Command();
                c.throttle = parseDouble(args[1], -1, 1);
                c.lift = args.length > 2 ? parseDouble(args[2], 0, 1) : 0;
                double yaw = args.length > 3 ? parseDouble(args[3], -1.5, 1.5) : 0;
                c.afterburner = args.length > 4 && parseInt(args[4]) != 0;
                int secs = args.length > 5 ? parseInt(args[5], 1, 600) : 30;
                c.demand.set(0, yaw, 0);
                c.launch = c.throttle >= 0.99;
                c.source = "command";
                c.tick = world.getTotalWorldTime() + secs * 20L;
                ShipLink.put(best, c);
                notifyCommandListener(sender, this, "Aerodyne: ship %s flies at throttle %s for %s s", best.getName(), c.throttle, secs);   // quiet with sendCommandFeedback false (scripts)
                return;
            }
            case "ships": {
                Iterable<PhysicsObject> ships = ValkyrienUtils.getPhysosLoadedInWorld(world);
                if (ships != null) for (PhysicsObject s : ships) {
                    double mass = s.getInertiaData() == null ? 0 : s.getInertiaData().getGameTickMass();
                    org.joml.Vector3d nose = new org.joml.Vector3d(0, 0, -1), up = new org.joml.Vector3d(0, 1, 0);
                    ShipLink.dirToWorld(s, nose, false);
                    ShipLink.dirToWorld(s, up, false);
                    double heading = Math.toDegrees(Math.atan2(nose.x, -nose.z));   // 0 = north, 90 = east
                    double tilt = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, up.y))));
                    org.joml.Vector3dc com = ShipLink.com(s);
                    sender.sendMessage(new TextComponentString(String.format("%s at %.0f %.0f %.0f, %.1f t, ship-north heads %.0f deg, tilt %.0f deg, physics %s, com %s, ref %s",
                            s.getName(), s.getShipTransform().getPosX(), s.getShipTransform().getPosY(), s.getShipTransform().getPosZ(),
                            mass / 1000, heading, tilt, s.isPhysicsEnabled() ? "on" : "off",
                            com == null ? "-" : String.format("%.1f,%.1f,%.1f", com.x(), com.y(), com.z()), s.getReferenceBlockPos())));
                }
                return;
            }
            case "delete":
            case "land":
            case "goto": {
                if (args.length < 2) throw new WrongUsageException(this.getUsage(sender));
                Iterable<PhysicsObject> ships = ValkyrienUtils.getPhysosLoadedInWorld(world);
                int n = 0;
                if (ships != null) for (PhysicsObject s : new ArrayList<>(toList(ships))) {
                    if (!args[1].equals("all") && !args[1].equals(s.getName())) continue;
                    n++;
                    if (args[0].equals("delete")) s.setDeconstructState(PhysicsObject.DeconstructState.DECONSTRUCT_IMMEDIATE_NO_COPY);
                    else if (args[0].equals("land")) {
                        s.setPhysicsEnabled(true);
                        s.setShipAligningToGrid(true);
                        s.setDeconstructState(PhysicsObject.DeconstructState.DECONSTRUCT_NORMAL);
                    } else if (sender instanceof net.minecraft.entity.Entity) {
                        ((net.minecraft.entity.Entity) sender).setPositionAndUpdate(s.getShipTransform().getPosX() + 6, s.getShipTransform().getPosY() + 3, s.getShipTransform().getPosZ() + 6);
                        break;
                    }
                }
                sender.sendMessage(new TextComponentString("Aerodyne: " + args[0] + " " + n + " ship(s)"));
                return;
            }
            default:
                throw new WrongUsageException(this.getUsage(sender));
        }
    }
}
