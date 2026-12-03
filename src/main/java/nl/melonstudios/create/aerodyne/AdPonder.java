package nl.melonstudios.create.aerodyne;

import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.ponder.PonderContainer;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.plan.PonderPlan;
import nl.melonstudios.ponder.plan.PonderPlanBuilder;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Ponder scenes ("hold W") for the Aerodyne blocks. Text lives in lang: tooltip.ponder.createaerodyne.<scene>.<n> */
@SideOnly(Side.CLIENT)
final class AdPonder {
    private AdPonder() { }

    private static IBlockState facing(net.minecraft.block.Block b, EnumFacing f) { return b.getDefaultState().withProperty(AdBlocks.FACING, f); }

    private static IPonderSceneProvider plate(int size) {
        Map<BlockPos, IBlockState> m = new HashMap<>();
        for (int x = 0; x < size; x++)
            for (int z = 0; z < size; z++)
                m.put(new BlockPos(x, 0, z), (x + z) % 2 == 0 ? Blocks.CONCRETE.getStateFromMeta(8) : Blocks.CONCRETE.getStateFromMeta(7));
        return IPonderSceneProvider.of(m);
    }

    private static void reg(PonderRegistrar r, net.minecraft.block.Block b, String name, int size, Consumer<PonderPlanBuilder> body) {
        r.register(b, new PonderContainer(PonderPlan.withBuilder(CreateAerodyne.MODID + "." + name, builder -> {
            builder.setInitialScene("plate");
            builder.setInitialSubject(CreateAerodyne.MODID + "." + name);   // -> lang title.ponder.createaerodyne.<name>
            builder.setInitialOffset(-size / 2, -1, -size / 2);
            body.accept(builder);
        })).addSceneProvider("plate", plate(size)));
    }

    private static void run(PonderPlanBuilder b, BlockPos p, float spool, float ga, float gb, boolean ab) {
        b.modifyTileEntity(p, EngineTE.class, te -> { te.spool = spool; te.gimA = ga; te.gimB = gb; te.abLit = ab; te.formed = true; te.cores = Math.max(1, te.cores); });
    }

    static void register(PonderRegistrar r) {
        // ---------------- Brass Turbojet
        reg(r, AdContent.TURBOJET, "brass_turbojet", 5, b -> {
            BlockPos jet = new BlockPos(2, 2, 2), tank = new BlockPos(2, 1, 3);
            b.pause(10);
            b.setBlock(jet, facing(AdContent.TURBOJET, EnumFacing.NORTH));
            b.setTileEntity(jet, () -> new EngineTE(EngineTE.Kind.TURBOJET), true);
            b.addTooltip(70, 2.5F, 3.2F, 2.5F, "", "");
            b.pause(80);
            b.setBlock(tank, AdContent.FUEL_TANK.getDefaultState());
            b.setBlock(new BlockPos(2, 1, 2), AdContent.FUEL_TANK.getDefaultState());
            b.addTooltip(70, 2.5F, 1.6F, 3.0F, "", "");
            b.pause(80);
            b.setBlock(new BlockPos(2, 2, 3), Blocks.REDSTONE_BLOCK.getDefaultState());
            run(b, jet, 1, 0, 0, false);
            b.addTooltip(80, 2.5F, 3.0F, 2.0F, "", "");
            b.pause(90);
            run(b, jet, -0.4F, 0, 0, false);
            b.addTooltip(80, 2.5F, 3.0F, 2.0F, "", "");
            b.pause(90);
        });
        // ---------------- Turbofan line + vectoring
        reg(r, AdContent.VECTOR_NOZZLE, "vectoring_nozzle", 7, b -> {
            BlockPos noz = new BlockPos(3, 2, 2), core = new BlockPos(3, 2, 3), intake = new BlockPos(3, 2, 4);
            b.pause(10);
            b.setBlock(intake, facing(AdContent.FAN_INTAKE, EnumFacing.NORTH));
            b.setTileEntity(intake, AdTiles.FanPartTE::new, true);
            b.addTooltip(60, 3.5F, 3.4F, 4.5F, "", "");
            b.pause(70);
            b.setBlock(core, facing(AdContent.FAN_CORE, EnumFacing.NORTH));
            b.setTileEntity(core, AdTiles.FanPartTE::new, true);
            b.addTooltip(60, 3.5F, 3.4F, 3.5F, "", "");
            b.pause(70);
            b.setBlock(noz, facing(AdContent.VECTOR_NOZZLE, EnumFacing.NORTH));
            b.setTileEntity(noz, () -> new EngineTE(EngineTE.Kind.VECTOR), true);
            run(b, noz, 0.8F, 0, 0, false);
            b.addTooltip(70, 3.5F, 3.4F, 2.5F, "", "");
            b.pause(80);
            b.setBlock(new BlockPos(4, 2, 2), Blocks.REDSTONE_BLOCK.getDefaultState());
            run(b, noz, 0.8F, 0, 20, false);
            b.addTooltip(80, 4.5F, 3.0F, 2.5F, "", "");
            b.pause(90);
            b.setBlock(new BlockPos(4, 2, 2), Blocks.AIR.getDefaultState());
            b.setBlock(new BlockPos(3, 3, 2), Blocks.REDSTONE_BLOCK.getDefaultState());
            run(b, noz, 0.8F, 20, 0, false);
            b.addTooltip(80, 3.5F, 4.0F, 2.5F, "", "");
            b.pause(90);
            b.setBlock(new BlockPos(3, 3, 2), Blocks.AIR.getDefaultState());
            run(b, noz, 0.8F, 0, 0, false);
            b.setBlock(noz, facing(AdContent.AFTERBURNER, EnumFacing.NORTH));
            b.setTileEntity(noz, () -> new EngineTE(EngineTE.Kind.AFTERBURNER), true);
            run(b, noz, 1, 0, 0, true);
            b.addTooltip(90, 3.5F, 3.4F, 2.0F, "", "");
            b.pause(100);
        });
        // ---------------- Bell Rocket Engine
        reg(r, AdContent.ROCKET, "bell_rocket_engine", 5, b -> {
            BlockPos rk = new BlockPos(2, 3, 2);
            b.pause(10);
            b.setBlock(rk, facing(AdContent.ROCKET, EnumFacing.DOWN));
            b.setTileEntity(rk, () -> new EngineTE(EngineTE.Kind.ROCKET), true);
            b.setBlock(new BlockPos(2, 4, 2), AdContent.FUEL_TANK.getDefaultState());
            b.setBlock(new BlockPos(1, 3, 2), AdContent.FUEL_TANK.getDefaultState());
            b.addTooltip(80, 2.5F, 4.5F, 2.5F, "", "");
            b.pause(90);
            b.modifyTileEntity(rk, EngineTE.class, te -> te.ignition = 20);
            b.addTooltip(50, 2.5F, 1.5F, 2.5F, "", "");
            b.pause(50);
            b.modifyTileEntity(rk, EngineTE.class, te -> te.ignition = 40);
            run(b, rk, 1, 0, 0, false);
            b.addTooltip(80, 2.5F, 1.0F, 2.5F, "", "");
            b.pause(90);
            run(b, rk, 1, 12, 0, false);
            b.addTooltip(80, 3.5F, 2.5F, 2.5F, "", "");
            b.pause(90);
        });
        // ---------------- Solid Booster
        reg(r, AdContent.BOOSTER_CASING, "booster_casing", 5, b -> {
            BlockPos noz = new BlockPos(2, 2, 2);
            b.pause(10);
            b.setBlock(noz, facing(AdContent.BOOSTER_NOZZLE, EnumFacing.DOWN));
            b.setTileEntity(noz, AdTiles.BoosterTE::new, true);
            b.pause(10);
            b.setBlock(new BlockPos(2, 3, 2), facing(AdContent.BOOSTER_CASING, EnumFacing.DOWN));
            b.pause(10);
            b.setBlock(new BlockPos(2, 4, 2), facing(AdContent.BOOSTER_CASING, EnumFacing.DOWN));
            b.pause(10);
            b.setBlock(new BlockPos(2, 5, 2), facing(AdContent.BOOSTER_NOSE, EnumFacing.DOWN));
            b.addTooltip(80, 2.5F, 6.0F, 2.5F, "", "");
            b.pause(90);
            b.addTooltip(80, 2.5F, 4.0F, 2.5F, "", "");
            b.pause(90);
            b.modifyTileEntity(noz, AdTiles.BoosterTE.class, te -> { te.burning = 2; te.casings = 2; te.lit = true; });
            b.addTooltip(90, 2.5F, 1.5F, 2.5F, "", "");
            b.pause(100);
        });
        // ---------------- Flight Controller
        reg(r, AdContent.CONTROLLER, "flight_controller", 5, b -> {
            BlockPos c = new BlockPos(2, 1, 2);
            b.pause(10);
            b.setBlock(c, AdContent.CONTROLLER.getDefaultState().withProperty(AdBlocks.HFACING, EnumFacing.NORTH));
            b.addTooltip(80, 2.5F, 1.8F, 2.5F, "", "");
            b.pause(90);
            b.addTooltip(90, 2.5F, 1.8F, 2.5F, "", "");
            b.pause(100);
            b.addTooltip(90, 2.5F, 1.8F, 2.5F, "", "");
            b.pause(100);
            b.addTooltip(90, 2.5F, 1.8F, 2.5F, "", "");
            b.pause(100);
        });
    }
}
