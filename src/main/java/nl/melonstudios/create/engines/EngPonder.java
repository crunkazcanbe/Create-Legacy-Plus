package nl.melonstudios.create.engines;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRotatedPillar;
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

/** Ponder scenes for the engines; the texts are the original's (its lang file), shortened. Lang lines: tools/gen_engine_engineer.py reads this file */
@SideOnly(Side.CLIENT)
public final class EngPonder {
    private EngPonder() { }

    private static IBlockState ax(Block b) { return b.getDefaultState().withProperty(BlockKineticRotatedPillarBase.AXIS, EnumFacing.Axis.X); }
    private static IBlockState up(Block b) { return b.getDefaultState().withProperty(EngBlocks.FACING, EnumFacing.UP); }
    private static IBlockState face(Block b, EnumFacing f) { return b.getDefaultState().withProperty(EngBlocks.FACING, f); }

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

    /** a single cylinder on its throw, with head, cam lobe, intake and exhaust; x = 1..3 is the crank */
    private static void single(CreatePonderPlanBuilder b, boolean withAir) {
        b.setBlock(new BlockPos(1, 2, 2), ax(Engines.CRANKSHAFT)); b.setBlock(new BlockPos(2, 2, 2), ax(Engines.CRANK_THROW)); b.setBlock(new BlockPos(3, 2, 2), ax(Engines.CRANKSHAFT));
        b.setBlock(new BlockPos(2, 3, 2), up(Engines.CYLINDER));
        b.modifyTileEntity(new BlockPos(2, 3, 2), EngTiles.CylTE.class, te -> { te.piston = 1; te.rod = true; });
        b.setBlock(new BlockPos(2, 4, 2), up(Engines.HEAD));
        b.modifyTileEntity(new BlockPos(2, 4, 2), EngTiles.HeadTE.class, te -> te.injector = 1);
        if (!withAir) return;
        b.setBlock(new BlockPos(2, 4, 1), face(Engines.AIR_INTAKE, EnumFacing.NORTH));
        b.setBlock(new BlockPos(2, 4, 3), face(Engines.EXHAUST_OUTLET, EnumFacing.SOUTH));
    }
    private static void spin(CreatePonderPlanBuilder b, float rpm) {
        for (int x = 1; x <= 3; x++) b.setSpeed(new BlockPos(x, 2, 2), rpm);
    }

    public static void register(PonderRegistrar r) throws IOException {
        IPonderSceneProvider base = IPonderSceneProvider.of(r.getClassNBT("assets/create/ponders/test.nbt"));

        scene(r, base, "create.engine_cylinder", b -> {   // title: Building an Engine
            b.setBlock(new BlockPos(1, 2, 2), ax(Engines.CRANKSHAFT)); b.setBlock(new BlockPos(2, 2, 2), ax(Engines.CRANK_THROW)); b.setBlock(new BlockPos(3, 2, 2), ax(Engines.CRANKSHAFT));
            b.addTooltip(90, 2.5F, 2.5F, 2.5F, "A crankshaft is an unbroken line of Crankshaft and Crank Throw blocks on one axis. A plain Shaft in the middle splits it");
            b.pause(100);
            b.setBlock(new BlockPos(2, 3, 2), up(Engines.CYLINDER));
            b.addTooltip(80, 2.5F, 3.5F, 2.5F, "A Cylinder sits on a Crank Throw, its bore pointing away from the crank. Throws carry cylinders on all four sides");
            b.pause(90);
            b.modifyTileEntity(new BlockPos(2, 3, 2), EngTiles.CylTE.class, te -> { te.piston = 1; te.rod = true; });
            b.addTooltip(80, 2.5F, 3.5F, 2.5F, "Install a Connecting Rod and an Engine Piston by right-clicking. Sneak-right-click with an empty hand to take them out");
            b.pause(90);
            b.setBlock(new BlockPos(2, 4, 2), up(Engines.HEAD));
            b.modifyTileEntity(new BlockPos(2, 4, 2), EngTiles.HeadTE.class, te -> te.injector = 1);
            b.addTooltip(80, 2.5F, 4.5F, 2.5F, "A Cylinder Head closes the bore. It holds the valves and a Fuel Injector, which must be installed");
            b.pause(90);
            b.setBlock(new BlockPos(2, 4, 1), face(Engines.AIR_INTAKE, EnumFacing.NORTH)); b.setBlock(new BlockPos(2, 4, 3), face(Engines.EXHAUST_OUTLET, EnumFacing.SOUTH));
            b.addTooltip(80, 2.5F, 4.5F, 1.5F, "The head's other faces are its connections: an intake and an exhaust. Fuel is piped into any head and shared by all of them");
            b.pause(90);
            spin(b, 48);
            b.addTooltip(120, 2.5F, 2.5F, 2.5F, "Each piston reaches the top of its stroke when the crank pin points up its bore. A wrench turns a throw's pin in 15 degree steps");
            b.pause(130);
            b.addTooltip(120, 2.5F, 3.5F, 2.5F, "Goggles on any engine part show whether that cylinder is firing, and if not, why");
            b.pause(130);
        }, Engines.CYLINDER, Engines.PRECISION_CYLINDER, Engines.HEAD, Engines.PRECISION_HEAD, Engines.CRANKSHAFT, Engines.CRANK_THROW, Engines.LIGHT_THROW, Engines.HEAVY_THROW);

        scene(r, base, "create.engine_camshaft", b -> {   // title: Timing an Engine with Camshafts
            single(b, true);
            b.setBlock(new BlockPos(1, 3, 3), ax(Engines.CAMSHAFT)); b.setBlock(new BlockPos(2, 3, 3), ax(Engines.CAM_LOBE)); b.setBlock(new BlockPos(3, 3, 3), ax(Engines.CAMSHAFT));
            b.addTooltip(100, 2.5F, 3.5F, 3.5F, "A Cam Lobe touching a cylinder head, or the cylinder below it, opens its valves and fires its injector as the camshaft turns");
            b.pause(110);
            b.setBlock(new BlockPos(0, 2, 2), ax(BlockInit.COG_SMALL)); b.setBlock(new BlockPos(0, 3, 3), ax(BlockInit.COG_LARGE));
            spin(b, 64); b.setSpeed(new BlockPos(0, 2, 2), 64);
            for (int x = 0; x <= 3; x++) b.setSpeed(new BlockPos(x, 3, 3), -32);
            b.addTooltip(120, 0.5F, 3.0F, 2.5F, "In a four-stroke engine the camshaft must turn at exactly half crank speed: a small cogwheel on the crank driving a large one on the camshaft");
            b.pause(130);
            b.addTooltip(120, 2.5F, 3.5F, 3.5F, "The Lobe Angle (wrench) decides when the valves open. It counts double, so two angles 180 degrees apart both work, a crank turn apart: that sets the firing order");
            b.pause(130);
            b.addTooltip(120, 2.5F, 3.5F, 3.5F, "A Timing Tool on the crankshaft sets every throw and lobe for even firing. Redstone on a camshaft closes the fuel rack: 15 stops the engine");
            b.pause(130);
        }, Engines.CAMSHAFT, Engines.CAM_LOBE);

        scene(r, base, "create.engine_airflow", b -> {   // title: Intake, Exhaust and Forced Induction
            single(b, false);
            b.setBlock(new BlockPos(2, 4, 1), Engines.INTAKE_MANIFOLD.getDefaultState()); b.setBlock(new BlockPos(2, 4, 3), Engines.EXHAUST_MANIFOLD.getDefaultState());
            b.addTooltip(100, 2.5F, 4.5F, 1.5F, "Every cylinder head needs an intake and an exhaust on its free faces. Manifolds are pipes: they join the heads, pipes and openings beside them");
            b.pause(110);
            b.setBlock(new BlockPos(3, 4, 1), face(Engines.AIR_INTAKE, EnumFacing.EAST)); b.setBlock(new BlockPos(3, 4, 3), face(Engines.EXHAUST_OUTLET, EnumFacing.EAST));
            b.addTooltip(100, 3.5F, 4.5F, 1.5F, "One opening for every four heads gives nearly all the air they can breathe. Openings need a clear mouth, and ones touching each other count for half");
            b.pause(110);
            b.setBlock(new BlockPos(3, 4, 1), Engines.INTAKE_MANIFOLD.getDefaultState()); b.setBlock(new BlockPos(3, 4, 3), Engines.EXHAUST_MANIFOLD.getDefaultState());
            b.setBlock(new BlockPos(3, 4, 2), face(Engines.TURBOCHARGER, EnumFacing.NORTH));
            b.addTooltip(120, 3.5F, 4.5F, 2.5F, "A Turbocharger sits in the exhaust line and the intake line at once. Exhaust spins its turbine, and the compressor on the other end pushes air into the engine");
            b.pause(130);
            b.setBlock(new BlockPos(2, 5, 1), Engines.INTERCOOLER.getDefaultState().withProperty(BlockRotatedPillar.AXIS, EnumFacing.Axis.X));
            b.addTooltip(120, 2.5F, 5.5F, 1.5F, "Squeezing air heats it: an Intercooler on the intake run cools the charge. More air only helps if there is fuel for it, so turn the head's Fuel Metering up with a wrench");
            b.pause(130);
        }, Engines.INTAKE_MANIFOLD, Engines.EXHAUST_MANIFOLD, Engines.AIR_INTAKE, Engines.EXHAUST_OUTLET, Engines.TURBOCHARGER, Engines.INTERCOOLER);

        scene(r, base, "create.engine_starter", b -> {   // title: Starting an Engine
            single(b, true);
            b.setBlock(new BlockPos(2, 3, 3), ax(Engines.CAM_LOBE));
            b.setBlock(new BlockPos(4, 2, 2), ax(Engines.CAST_FLYWHEEL));
            b.setBlock(new BlockPos(1, 2, 1), Engines.STARTER.getDefaultState().withProperty(nl.melonstudios.create.block.BlockKineticDirectionalBase.FACING, EnumFacing.SOUTH));
            b.addTooltip(100, 1.5F, 2.5F, 1.5F, "A Starter cranks the crankshaft block it faces. Feed it rotation through its back; it engages while powered by redstone");
            b.pause(110);
            b.setSpeed(new BlockPos(1, 2, 1), 32); spin(b, 32); b.setSpeed(new BlockPos(4, 2, 2), 32);
            b.addTooltip(100, 2.5F, 3.5F, 2.5F, "Once the engine fires and runs faster than the starter, a one-way clutch lets go. A Hand Crank on the crankshaft also works for small engines");
            b.pause(110);
            spin(b, 64); b.setSpeed(new BlockPos(4, 2, 2), 64);
            b.addTooltip(120, 4.5F, 2.5F, 2.5F, "A Cast Flywheel on the crankshaft's shaft line is cheap rotating mass: each power stroke changes the speed less, and a rough engine is rated for more");
            b.pause(130);
            b.addTooltip(120, 2.5F, 4.5F, 2.5F, "Diesel and plant oil light by compression. Gasoline, kerosene and ethanol need a Spark Plug in each head and a Battery touching the engine");
            b.pause(130);
        }, Engines.STARTER, Engines.CAST_FLYWHEEL, Engines.BATTERY);

        scene(r, base, "create.engine_refinery", b -> {   // title: Refining in a Column
            b.setBlock(new BlockPos(2, 1, 2), BlockInit.BLAZE_BURNER.getDefaultState());
            b.setBlock(new BlockPos(2, 2, 2), Engines.REBOILER.getDefaultState());
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "A refining column makes fuel from feed in one pass. The base is a square of Reboilers, one to three blocks wide, set on a Blaze Burner");
            b.pause(110);
            for (int y = 3; y <= 5; y++) b.setBlock(new BlockPos(2, y, 2), Engines.COLUMN_SECTION.getDefaultState());
            b.setBlock(new BlockPos(2, 6, 2), Engines.CONDENSER.getDefaultState());
            b.addTooltip(100, 2.5F, 4.5F, 2.5F, "Column Sections go on the Reboilers, up to thirty-two layers, and a layer of Condensers closes the top. Every layer is the same square");
            b.pause(110);
            b.addTooltip(100, 2.5F, 2.5F, 2.5F, "Pump feed into any Reboiler and take the product from any Condenser. The Reboilers only fill and the Condensers only drain");
            b.pause(110);
            for (int y = 3; y <= 5; y++) b.setBlock(new BlockPos(2, y, 2), Engines.COLUMN_SECTION.getDefaultState().withProperty(Refinery.Part.ACTIVE, true));
            b.addTooltip(120, 2.5F, 4.5F, 2.5F, "Each route uses up a catalyst handed to a Reboiler: coal for diesel, blaze powder for gasoline, glowstone dust for kerosene, Nether Wart for ethanol");
            b.pause(130);
            b.addTooltip(120, 2.5F, 5.5F, 2.5F, "While it works the sight windows glow. A wider and taller column runs faster, and it gives more than the same feed in a basin. Goggles say what is stopping it");
            b.pause(130);
        }, Engines.REBOILER, Engines.COLUMN_SECTION, Engines.CONDENSER);
    }
}
