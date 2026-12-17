package nl.melonstudios.create.nuclear;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.ponder.CreatePonderPlanBuilder;
import nl.melonstudios.ponder.PonderContainer;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import java.io.IOException;
import java.util.function.Consumer;

/** Ponder scenes for Going Nuclear (our own texts). Lang lines: tools/gen_going_nuclear.py reads this file */
@SideOnly(Side.CLIENT)
public final class NucPonder {
    private NucPonder() { }

    private static void scene(PonderRegistrar r, IPonderSceneProvider base, String name, Consumer<CreatePonderPlanBuilder> plan, Block... subjects) {
        for (Block s : subjects)
            r.register(Item.getItemFromBlock(s), new PonderContainer(CreatePonderPlanBuilder.builder(name, b -> {
                b.setInitialScene("main");
                b.setInitialSubject(name);
                b.setInitialOffset(-2, -1, -3);
                for (int x = 0; x < 5; x++) for (int y = 1; y < 10; y++) for (int z = 0; z < 5; z++) b.setBlock(new BlockPos(x, y, z), Blocks.AIR.getDefaultState());
                plan.accept(b);
            })).addSceneProvider("main", base));
    }

    private static boolean edge(int x, int y, int z) { int n = (x == 0 || x == 4 ? 1 : 0) + (y == 1 || y == 5 ? 1 : 0) + (z == 0 || z == 4 ? 1 : 0); return n >= 2; }

    private static void walls(CreatePonderPlanBuilder b, int y) {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            if (x > 0 && x < 4 && z > 0 && z < 4) continue;
            b.setBlock(new BlockPos(x, y, z), (edge(x, y, z) ? Nuclear.CASING : Nuclear.GLASS).getDefaultState());
        }
    }
    private static void core(CreatePonderPlanBuilder b, boolean lit) {
        for (int y = 2; y <= 4; y++) {
            b.setBlock(new BlockPos(2, y, 2), Nuclear.FUEL_CHANNEL.getDefaultState().withProperty(NucBlocks.LIT, lit));
            for (EnumFacing f : EnumFacing.Plane.HORIZONTAL) b.setBlock(new BlockPos(2, y, 2).offset(f), Nuclear.GRAPHITE.getDefaultState());
        }
    }
    private static IBlockState ax(Block bl, EnumFacing.Axis a) { return bl.getDefaultState().withProperty(BlockKineticRotatedPillarBase.AXIS, a); }

    public static void register(PonderRegistrar r) throws IOException {
        IPonderSceneProvider base = IPonderSceneProvider.of(r.getClassNBT("assets/create/ponders/test.nbt"));

        scene(r, base, "create.reactor_building", b -> {   // title: Building a Boiling Water Reactor
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) b.setBlock(new BlockPos(x, 1, z), Nuclear.CASING.getDefaultState());
            b.addTooltip(80, 2.5F, 1.5F, 2.5F, "A reactor is a closed box of Reactor Casing, from 3 to 15 blocks a side. This one is 5 by 5 by 5");
            b.pause(90);
            core(b, false);
            b.addTooltip(100, 2.5F, 3.0F, 2.5F, "Inside go Fuel Channels, one fuel rod each. Graphite Moderator and water beside a channel slow its neutrons: more power from the same rod");
            b.pause(110);
            for (int y = 2; y <= 4; y++) walls(b, y);
            b.setBlock(new BlockPos(2, 2, 4), Nuclear.CONTROLLER.getDefaultState().withProperty(NucBlocks.HFACING, EnumFacing.SOUTH));
            b.addTooltip(100, 2.5F, 2.5F, 4.5F, "Walls may be casing, Reactor Glass to look at the core, nozzles, and exactly one Reactor Controller. Right-click it to check the structure");
            b.pause(110);
            b.setBlock(new BlockPos(4, 2, 2), Nuclear.NOZZLE.getDefaultState().withProperty(NucBlocks.FACING, EnumFacing.EAST));
            b.setBlock(new BlockPos(0, 3, 2), Nuclear.NOZZLE.getDefaultState().withProperty(NucBlocks.FACING, EnumFacing.WEST).withProperty(NucBlocks.MODE, 1));
            b.addTooltip(120, 4.5F, 2.5F, 2.5F, "Reactor Nozzles take the pipes. Click one with an empty hand for Cold Leg (water in), Hot Leg (steam out), Fuel (rods in, spent rods out) or Relief");
            b.pause(130);
            for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) b.setBlock(new BlockPos(x, 5, z), Nuclear.CASING.getDefaultState());
            b.setBlock(new BlockPos(2, 5, 2), Nuclear.ROD_DRIVE.getDefaultState());
            b.addTooltip(100, 2.5F, 5.5F, 2.5F, "Control Rod Drives sit on the roof. Each moves the rods of the fuel columns within two blocks. A column out of reach cannot be shut down");
            b.pause(110);
            for (int y = 6; y <= 8; y++) { b.setBlock(new BlockPos(1, y, 1), Nuclear.STACK.getDefaultState()); b.setBlock(new BlockPos(3, y, 3), Nuclear.STACK.getDefaultState()); }
            core(b, true);
            b.addTooltip(120, 2.5F, 3.0F, 2.5F, "Load fuel rods into the controller or a Fuel nozzle, start the pump and press START at a Control Desk. A critical core glows, and the stacks smoke");
            b.pause(130);
        }, Nuclear.CASING, Nuclear.GLASS, Nuclear.FUEL_CHANNEL, Nuclear.GRAPHITE, Nuclear.ROD_DRIVE, Nuclear.CONTROLLER, Nuclear.NOZZLE, Nuclear.STACK);

        scene(r, base, "create.steam_turbine", b -> {   // title: Stacking Steam Turbines
            b.setBlock(new BlockPos(2, 3, 2), ax(Nuclear.TURBINE, EnumFacing.Axis.Z));
            b.addTooltip(90, 2.5F, 3.5F, 2.5F, "A Steam Turbine is a rotor in the middle of a 3 by 3 ring of Steam Turbine Casing. Its shaft comes out of both ends");
            b.pause(100);
            for (int y = 2; y <= 4; y++) for (int x = 1; x <= 3; x++) if (y != 3 || x != 2) b.setBlock(new BlockPos(x, y, 2), Nuclear.TURBINE_CASING.getDefaultState());
            b.pause(30);
            for (int z : new int[] {1, 3}) {
                b.setBlock(new BlockPos(2, 3, z), ax(Nuclear.TURBINE, EnumFacing.Axis.Z));
                for (int y = 2; y <= 4; y++) for (int x = 1; x <= 3; x++) if (y != 3 || x != 2) b.setBlock(new BlockPos(x, y, z), Nuclear.TURBINE_CASING.getDefaultState());
            }
            b.addTooltip(110, 2.5F, 4.5F, 2.5F, "Turbines stack: rotors in a line on one axis are one machine. Pipe steam into any casing and the stages share it");
            b.pause(120);
            b.setBlock(new BlockPos(2, 3, 0), ax(BlockInit.SHAFT, EnumFacing.Axis.Z)); b.setBlock(new BlockPos(2, 3, 4), ax(BlockInit.SHAFT, EnumFacing.Axis.Z));
            for (int z = 0; z <= 4; z++) b.setSpeed(new BlockPos(2, 3, z), 256);
            b.addTooltip(120, 2.5F, 3.5F, 4.5F, "Each stage takes up to 240 mB of steam a tick and turns it into about 366,000 SU at 256 RPM. Nine stages make over three million");
            b.pause(130);
            b.addTooltip(110, 2.5F, 4.5F, 2.5F, "Used steam leaves through the top. Goggles show the steam, the flow, the load and the output");
            b.pause(120);
        }, Nuclear.TURBINE, Nuclear.TURBINE_CASING);

        scene(r, base, "create.reactor_control", b -> {   // title: The Control Room
            for (int x = 1; x <= 3; x++) for (int y = 1; y <= 3; y++) b.setBlock(new BlockPos(x, y, 1), (x == 2 && y == 2 ? Nuclear.GLASS : Nuclear.CASING).getDefaultState());
            b.setBlock(new BlockPos(2, 1, 1), Nuclear.CONTROLLER.getDefaultState().withProperty(NucBlocks.HFACING, EnumFacing.SOUTH));
            b.setBlock(new BlockPos(2, 1, 3), Nuclear.DESK.getDefaultState().withProperty(NucBlocks.HFACING, EnumFacing.SOUTH));
            b.addTooltip(110, 2.5F, 1.5F, 3.5F, "A Control Desk links to the nearest reactor within 24 blocks (Link button). Its pages: Plant, Core map, Power and Trends");
            b.pause(120);
            b.addTooltip(120, 2.5F, 1.5F, 3.5F, "START clears a SCRAM. The slider sets how deep the rods sit: 100 percent is shut down. SCRAM drives all rods in at once");
            b.pause(130);
            b.addTooltip(120, 2.5F, 1.5F, 3.5F, "PUMP feeds the Cold Leg water in. VALVE opens the Relief nozzles. AUTO is the Safety Operator: pump, relief, a little rod, and SCRAM only if it must");
            b.pause(130);
            b.addTooltip(130, 2.5F, 2.5F, 1.5F, "Too hot (2200 C) or too much pressure (160 bar) and the core melts down or the vessel bursts. Gauge buttons and levers bind to rod drives (SCRAM), the controller (START) and nozzles (PUMP)");
            b.pause(140);
        }, Nuclear.DESK);
    }
}
