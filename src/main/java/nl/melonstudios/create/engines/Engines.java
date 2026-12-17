package nl.melonstudios.create.engines;

import com.createengines.engine.sim.FuelSpec;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fluids.BlockFluidClassic;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.recipe.MixingRecipe;
import nl.melonstudios.create.recipe.server.MixingRecipes;
import nl.melonstudios.create.util.ModTabs;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Create: Engine Engineer by R-unic (MIT, code and art: github.com/R-unic/create-engines), ported to Create Legacy+.
 * The engine simulation is the original's ({@code com.createengines.engine.sim}, rewritten for Java 8 by
 * tools/port_engine_sim.py); the blocks, scanning and Create coupling here are a smaller 1.12 rewrite of its content.
 * Assets: tools/gen_engine_engineer.py. Port notes: ~/mc-mods/research/engine-engineer-port.md
 */
@Mod.EventBusSubscriber(modid = "create")
public final class Engines {
    private Engines() { }

    public static final List<Block> BLOCKS = new ArrayList<>();
    public static final List<Item> ITEMS = new ArrayList<>();
    public static final List<Block> FLUID_BLOCKS = new ArrayList<>();
    public static final CreativeTabs TAB = new ModTabs("create_engines", () -> new ItemStack(Engines.CYLINDER));
    /** SU per RPM for one unit of simulated torque (the original's power.stressPerTorque default) */
    public static final double STRESS_PER_TORQUE = 78.7;

    // ---- fluids (before the blocks that hold them)
    public static final Map<String, FuelSpec> FUELS = new LinkedHashMap<>();
    public static final Fluid PLANT_OIL = fluid("plant_oil", 920, 3000), DIESEL = fluid("diesel", 850, 2000), GASOLINE = fluid("gasoline", 750, 800),
            KEROSENE = fluid("kerosene", 800, 1200), ETHANOL = fluid("ethanol", 790, 1000), SUGAR_MASH = fluid("sugar_mash", 1100, 4000);
    static {
        // the original's data/create_engines/data_maps/fluid/fuel.json
        FUELS.put("plant_oil", new FuelSpec(30, 1.7, 1.6, 0.9, 0, 1.3, 1.7, 0, 0.5, 1));
        FUELS.put("diesel", new FuelSpec(36, 1.55, 1.7));
        FUELS.put("gasoline", new FuelSpec(40, 2.7, 1.5, 0.8));
        FUELS.put("ethanol", new FuelSpec(27, 3.4, 1.0, 1.8, 0.08, 0, 5.0, 0, 1.5, 1));
        FUELS.put("kerosene", new FuelSpec(38, 2.5, 1.6, 0.9));   // our estimate: between diesel and gasoline, needs a spark
        FUELS.put("cerisene", FUELS.get("kerosene"));             // Loconautics' fuel runs these engines too
    }

    /** the fuel a fluid burns as: ours, Loconautics' cerisene, and other mods' fluids by name (MDG diesel, ...) */
    @Nullable
    public static FuelSpec fuel(@Nullable FluidStack fs) {
        if (fs == null || fs.getFluid() == null) return null;
        String n = fs.getFluid().getName();
        FuelSpec f = FUELS.get(n);
        if (f != null) return f;
        for (String k : new String[] {"diesel", "gasoline", "kerosene", "ethanol"}) if (n.contains(k)) return FUELS.get(k);
        return n.contains("plantoil") || n.contains("seed_oil") ? FUELS.get("plant_oil") : null;
    }

    // ---- blocks
    public static final Block CRANKSHAFT = add(new EngBlocks.Crank(0), "engine_crankshaft"), CRANK_THROW = add(new EngBlocks.Crank(1), "crank_throw"),
            LIGHT_THROW = add(new EngBlocks.Crank(2), "light_crank_throw"), HEAVY_THROW = add(new EngBlocks.Crank(3), "heavy_crank_throw"),
            BALANCED_THROW = add(new EngBlocks.Crank(4), "balanced_crank_throw"),
            CAMSHAFT = add(new EngBlocks.Cam(false), "camshaft"), CAM_LOBE = add(new EngBlocks.Cam(true), "cam_lobe"),
            CYLINDER = add(new EngBlocks.Cylinder(false), "cylinder"), PRECISION_CYLINDER = add(new EngBlocks.Cylinder(true), "precision_cylinder"),
            HEAD = add(new EngBlocks.Head(false), "cylinder_head"), PRECISION_HEAD = add(new EngBlocks.Head(true), "precision_cylinder_head"),
            INTAKE_MANIFOLD = add(new EngBlocks.Manifold(false), "intake_manifold"), EXHAUST_MANIFOLD = add(new EngBlocks.Manifold(true), "exhaust_manifold"),
            AIR_INTAKE = add(new EngBlocks.Opening(false), "engine_air_intake"), EXHAUST_OUTLET = add(new EngBlocks.Opening(true), "exhaust_outlet"),
            TURBOCHARGER = add(new EngBlocks.Turbo(), "turbocharger"), INTERCOOLER = add(new EngBlocks.Intercooler(), "intercooler"),
            STARTER = add(new EngBlocks.Starter(), "engine_starter"), CAST_FLYWHEEL = add(new EngBlocks.CastFlywheel(), "cast_flywheel"),
            BATTERY = add(new EngBlocks.Plain(Material.IRON), "engine_battery"), CASING = add(new EngBlocks.Plain(Material.IRON), "engine_casing"),
            REBOILER = add(new Refinery.Part(0), "reboiler"), COLUMN_SECTION = add(new Refinery.Section(), "column_section"), CONDENSER = add(new Refinery.Part(2), "condenser");

    // ---- items (the Fuel Injector is Loconautics' create:fuel_injector)
    public static final Item PISTON = item("engine_piston"), FORGED_PISTON = item("forged_piston"), ROD = item("connecting_rod"), SPARK_PLUG = item("spark_plug"),
            PRECISION_INJECTOR = item("precision_injector"), SPLIT_PIN = item("split_pin"), TIMING_TOOL = named(new EngBlocks.TimingTool(), "timing_tool");

    public static SoundEvent FIRE, CATCH, STALL, POP;

    private static Fluid fluid(String name, int density, int viscosity) {
        Fluid f = FluidRegistry.getFluid(name);
        if (f == null) {   // another mod's fluid of the same name wins (MDG diesel): the engines burn it just the same
            f = new Fluid(name, new ResourceLocation("create:fluid/" + name + "_still"), new ResourceLocation("create:fluid/" + name + "_flowing"))
                    .setUnlocalizedName("create." + name).setDensity(density).setViscosity(viscosity);
            FluidRegistry.registerFluid(f);
            Block b = new BlockFluidClassic(f, Material.WATER);
            b.setRegistryName("create", name + "_fluid").setUnlocalizedName("create." + name + "_fluid");
            BLOCKS.add(b);
            FLUID_BLOCKS.add(b);
        }
        FluidRegistry.addBucketForFluid(f);
        return f;
    }

    private static <T extends Block> T add(T b, String name) {
        b.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB);
        BLOCKS.add(b);
        ITEMS.add(new ItemBlock(b).setRegistryName("create", name));
        return b;
    }
    private static Item item(String name) { return named(new Item(), name); }
    private static Item named(Item i, String name) {
        i.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB);
        ITEMS.add(i);
        return i;
    }

    @SubscribeEvent
    public static void blocks(RegistryEvent.Register<Block> e) {
        for (Block b : BLOCKS) e.getRegistry().register(b);
        te(EngTiles.CrankTE.class, "engine_crank"); te(EngTiles.CamTE.class, "engine_cam"); te(EngTiles.CylTE.class, "engine_cylinder");
        te(EngTiles.HeadTE.class, "engine_head"); te(EngTiles.StarterTE.class, "engine_starter"); te(EngTiles.CastFlyTE.class, "engine_cast_flywheel");
        te(Refinery.ReboilerTE.class, "engine_reboiler"); te(Refinery.CondenserTE.class, "engine_condenser");
    }
    private static void te(Class<? extends TileEntity> c, String n) { GameRegistry.registerTileEntity(c, new ResourceLocation("create", n)); }

    @SubscribeEvent
    public static void items(RegistryEvent.Register<Item> e) { for (Item i : ITEMS) e.getRegistry().register(i); }

    @SubscribeEvent
    public static void sounds(RegistryEvent.Register<SoundEvent> e) {
        FIRE = sound(e, "engines.fire"); CATCH = sound(e, "engines.catch"); STALL = sound(e, "engines.stall"); POP = sound(e, "engines.pop");
    }
    private static SoundEvent sound(RegistryEvent.Register<SoundEvent> e, String n) {
        ResourceLocation id = new ResourceLocation("create", n);
        SoundEvent s = new SoundEvent(id).setRegistryName(id);
        e.getRegistry().register(s);
        return s;
    }

    @SubscribeEvent
    public static void recipes(RegistryEvent.Register<IRecipe> e) {
        for (Block b : BLOCKS) if (!FLUID_BLOCKS.contains(b)) com.melonstudios.melonlib.blockdict.BlockDictionary.registerOre("create:wrenchPickup", b, true);
        // the original's basin chain (its mixing / compacting data): seeds -> plant oil -> diesel -> gasoline / kerosene, sugar -> mash -> ethanol
        MixingRecipes mix = MixingRecipes.instance;
        mix.addRecipe("create:engines_plant_oil", MixingRecipe.builder().setItemInputs(new ItemStack(Items.WHEAT_SEEDS, 6))
                .setFluidOutputs(new FluidStack(PLANT_OIL, 100)).setProcessingTime64RPM(100).build());
        mix.addRecipe("create:engines_plant_oil_saplings", MixingRecipe.builder().setItemInputs(new ItemStack(Blocks.SAPLING, 2, 32767))
                .setFluidOutputs(new FluidStack(PLANT_OIL, 50)).setProcessingTime64RPM(100).build());
        mix.addRecipe("create:engines_diesel", MixingRecipe.builder().setItemInputs(new ItemStack(Items.COAL, 1, 32767)).setFluidInputs(new FluidStack(PLANT_OIL, 250))
                .setFluidOutputs(new FluidStack(DIESEL, 200)).setRequiredHeat(1).setProcessingTime64RPM(200).build());
        mix.addRecipe("create:engines_gasoline", MixingRecipe.builder().setItemInputs(new ItemStack(Items.BLAZE_POWDER)).setFluidInputs(new FluidStack(DIESEL, 250))
                .setFluidOutputs(new FluidStack(GASOLINE, 200)).setRequiredHeat(1).setProcessingTime64RPM(200).build());
        mix.addRecipe("create:engines_kerosene", MixingRecipe.builder().setItemInputs(new ItemStack(Items.GLOWSTONE_DUST)).setFluidInputs(new FluidStack(DIESEL, 250))
                .setFluidOutputs(new FluidStack(KEROSENE, 200)).setRequiredHeat(1).setProcessingTime64RPM(200).build());
        mix.addRecipe("create:engines_sugar_mash", MixingRecipe.builder().setItemInputs(new ItemStack(Items.REEDS, 4)).setFluidInputs(new FluidStack(FluidRegistry.WATER, 250))
                .setFluidOutputs(new FluidStack(SUGAR_MASH, 250)).setProcessingTime64RPM(100).build());
        mix.addRecipe("create:engines_ethanol", MixingRecipe.builder().setItemInputs(new ItemStack(Items.SUGAR), new ItemStack(Items.APPLE)).setFluidInputs(new FluidStack(SUGAR_MASH, 250))
                .setFluidOutputs(new FluidStack(ETHANOL, 35)).setRequiredHeat(1).setProcessingTime64RPM(200).build());
    }
}
