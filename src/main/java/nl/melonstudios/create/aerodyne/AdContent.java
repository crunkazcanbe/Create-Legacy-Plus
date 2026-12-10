package nl.melonstudios.create.aerodyne;

import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import com.melonstudios.melonlib.blockdict.BlockDictionary;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** blocks, items, sounds, fluids, config and the fuel table of Create: Aerodyne Propulsion. Loaded only with VS present. */
public final class AdContent {
    private AdContent() { }

    @Config(modid = CreateAerodyne.MODID, name = "create_aerodyne")
    public static final class Cfg {
        @Config.Comment("Brass Turbojet thrust at full throttle, newtons (VS: a stone block weighs 1000 kg = 9.8 kN)")
        public static double turbojetThrust = 40000;
        @Config.Comment("Turbofan thrust per core block, newtons (1-3 cores)")
        public static double turbofanThrustPerCore = 70000;
        @Config.Comment("Airliner Turbofan (3x3x5) take-off thrust per engine, newtons (150 kN: a 50 t twin flies at ~T/W 0.6 against VS drag)")
        public static double airlinerThrust = 150000;
        @Config.Comment("Airliner Turbofan fuel per tick at take-off power, mB (scales with N1^2, idle burns ~12 %)")
        public static double airlinerFuelPerTick = 2.0;
        @Config.Comment("Airliner reverse thrust as a fraction of forward thrust at the same N1")
        public static double airlinerReverseEfficiency = 0.45;
        @Config.Comment("Airliner N1 (0..1) at full reverse")
        public static double airlinerReverseN1 = 0.75;
        @Config.Comment("Airliner: seconds it keeps idling after the last throttle / reverse demand before it shuts down")
        public static int airlinerIdleSeconds = 30;
        @Config.Comment("Airliner inlet pulls entities in front of it (and hurts them at the fan when plumeDamage is on)")
        public static boolean airlinerInletSuction = true;
        @Config.Comment("Afterburner thrust multiplier")
        public static double afterburnerMultiplier = 1.6;
        @Config.Comment("Bell Rocket Engine thrust, newtons")
        public static double rocketThrust = 400000;
        @Config.Comment("Solid Booster thrust per burning casing, newtons")
        public static double boosterThrustPerCasing = 150000;
        @Config.Comment("Arc Beam Thruster thrust, newtons")
        public static double beamThrust = 25000;
        @Config.Comment("Arc Beam Thruster Forge Energy use per tick at full power")
        public static int beamEnergyPerTick = 2000;
        @Config.Comment("RCS nozzle thrust, newtons (each of the 4 nozzles, at full speed)")
        public static double rcsThrust = 10000;
        @Config.Comment("RCS: shaft speed (rpm) for full nozzle thrust")
        public static double rcsFullRpm = 32;
        @Config.Comment("Reverse thrust as a fraction of forward thrust (turbojet + turbofan)")
        public static double reverseFraction = 0.4;
        @Config.Comment("Largest gimbal angle of the Vectoring Nozzle, degrees")
        public static double vectorNozzleMaxAngle = 20;
        @Config.Comment("Largest gimbal angle of the Bell Rocket Engine, degrees")
        public static double rocketMaxAngle = 15;
        @Config.Comment("Solid Booster nozzle thrust-vector control, degrees (0 = fixed nozzle)")
        public static double boosterMaxAngle = 8;
        @Config.Comment("Fuel per tick at full throttle, millibuckets (divided by the fuel's quality)")
        public static double turbojetFuelPerTick = 1.0;
        public static double turbofanFuelPerTickPerCore = 1.5;
        public static double afterburnerFuelPerTickPerCore = 3.0;
        public static double rocketFuelPerTick = 4.0;
        public static double rocketOxidizerPerTick = 6.0;
        @Config.Comment("Fluid name = quality (thrust and economy multiplier). Fluids not listed are refused.")
        public static String[] fuels = {"jet_fuel=1.15", "kerosene=1.0", "fuel=1.0", "rocketfuel=1.3", "rocket_fuel=1.3",
                "gasoline=0.9", "petrol=0.9", "lpg=0.9", "diesel=0.85", "boosted_diesel=0.95", "naphtha=0.8",
                "light_naphtha=0.8", "biodiesel=0.8", "ethanol=0.6", "bioethanol=0.6", "creosote=0.35", "lava=0.4",
                "hydrogen=1.2", "liquidhydrogen=1.2"};
        @Config.Comment("Oxidizers for the Bell Rocket Engine")
        public static String[] oxidizers = {"liquid_oxygen", "liquidoxygen", "oxygen"};
        @Config.Comment("Premixed rocket fuels: a rocket burns these without any oxidizer")
        public static String[] premixed = {"rocketfuel", "rocket_fuel"};
        @Config.Comment("Exhaust plumes set mobs and players on fire and hurt them")
        public static boolean plumeDamage = true;
        @Config.Comment("Flight Controller: stability assist strength (damps spin and keeps the deck level); 0 = off")
        public static double stabilityAssist = 1.0;
        @Config.Comment("Flight Controller: automatic torque balance - the engines' own torque about the centre of mass is fed back as a counter-demand (gimbals, TVC, RCS, differential throttle trim it out), so controller and assembler need not sit on the thrust line. 0 = off")
        public static double autoTrim = 4.0;
        @Config.Comment("Flight Controller with stability assist on: gyro strength (needs a Physics Assembler on the ship). Levels the deck on lift-off and stops the turn when you let go of A/D. 0 = engines only")
        public static double gyroStrength = 1.0;
        @Config.Comment("Exhaust processing: items floating in a jet / rocket plume get smelted (Create fan-processing style); afterburners and rockets twice as fast")
        public static boolean exhaustProcessing = true;
        @Config.Comment("Exhaust processing: ticks an item has to sit in a plain jet plume")
        public static int exhaustProcessTicks = 60;
        @Config.Comment("Client: move particles of engines on ships to the ship's place in the world (turn off if VS already does)")
        public static boolean transformShipParticles = true;
    }

    // ------------------------------------------------------------------ fuel table
    private static Map<String, Double> fuelTable;

    public static double quality(@Nullable FluidStack fs) {
        if (fs == null || fs.getFluid() == null) return 0;
        if (fuelTable == null) {
            Map<String, Double> m = new HashMap<>();
            for (String s : Cfg.fuels) {
                int i = s.indexOf('=');
                if (i <= 0) continue;
                try { m.put(s.substring(0, i).trim().toLowerCase(Locale.ROOT), Double.parseDouble(s.substring(i + 1).trim())); }
                catch (NumberFormatException ignored) { }
            }
            fuelTable = m;
        }
        Double q = fuelTable.get(fs.getFluid().getName().toLowerCase(Locale.ROOT));
        return q == null ? 0 : q;
    }

    public static boolean isOxidizer(@Nullable FluidStack fs) {
        return fs != null && fs.getFluid() != null && in(Cfg.oxidizers, fs.getFluid().getName());
    }

    public static boolean isPremixed(@Nullable FluidStack fs) {
        return fs != null && fs.getFluid() != null && in(Cfg.premixed, fs.getFluid().getName());
    }

    private static boolean in(String[] list, String name) {
        for (String s : list) if (s.equalsIgnoreCase(name)) return true;
        return false;
    }

    // ------------------------------------------------------------------ fluids (only if no other mod has them)
    @Nullable
    static Fluid kerosene, liquidOxygen;

    static void preInit() {
        kerosene = fluid("kerosene", 0xFFE8C468, 810, 1200, 300);
        liquidOxygen = fluid("liquid_oxygen", 0xFF9FD8FF, 1141, 200, 90);
    }

    private static Fluid fluid(String name, int color, int density, int viscosity, int temp) {
        Fluid f = FluidRegistry.getFluid(name);
        if (f == null) {
            f = new Fluid(name, new ResourceLocation(CreateAerodyne.MODID, "blocks/fluid/" + name + "_still"),
                    new ResourceLocation(CreateAerodyne.MODID, "blocks/fluid/" + name + "_flow"))
                    .setDensity(density).setViscosity(viscosity).setTemperature(temp).setUnlocalizedName(CreateAerodyne.MODID + "." + name);
            FluidRegistry.registerFluid(f);
            CreateAerodyne.LOG.info("registered fluid {}", name);
        }
        FluidRegistry.addBucketForFluid(f);
        return f;
    }

    static boolean ownsFluid(Fluid f) {
        return f != null && f.getStill() != null && CreateAerodyne.MODID.equals(f.getStill().getResourceDomain());
    }

    // ------------------------------------------------------------------ blocks / items
    public static final CreativeTabs TAB = nl.melonstudios.create.init.ItemInit.TAB_CREATE;

    public static final AdBlocks.Engine TURBOJET = named(new AdBlocks.Engine(EngineTE.Kind.TURBOJET), "brass_turbojet");
    public static final AdBlocks.FanPart FAN_INTAKE = named(new AdBlocks.FanPart(true), "turbofan_intake");
    public static final AdBlocks.FanPart FAN_CORE = named(new AdBlocks.FanPart(false), "turbofan_core");
    public static final AdBlocks.Engine VECTOR_NOZZLE = named(new AdBlocks.Engine(EngineTE.Kind.VECTOR), "vectoring_nozzle");
    public static final AdBlocks.Engine AFTERBURNER = named(new AdBlocks.Engine(EngineTE.Kind.AFTERBURNER), "afterburner_nozzle");
    public static final AdBlocks.Engine ROCKET = named(new AdBlocks.Engine(EngineTE.Kind.ROCKET), "bell_rocket_engine");
    public static final AdBlocks.Engine BEAM = named(new AdBlocks.Engine(EngineTE.Kind.BEAM), "arc_beam_thruster");
    public static final AdBlocks.Rcs RCS = named(new AdBlocks.Rcs(), "rcs_thruster");
    public static final AdBlocks.BoosterPart BOOSTER_NOSE = named(new AdBlocks.BoosterPart(0), "booster_nose_cone");
    public static final AdBlocks.BoosterPart BOOSTER_CASING = named(new AdBlocks.BoosterPart(1), "booster_casing");
    public static final AdBlocks.BoosterPart BOOSTER_NOZZLE = named(new AdBlocks.BoosterPart(2), "booster_nozzle");
    public static final AdBlocks.FuelTank FUEL_TANK = named(new AdBlocks.FuelTank(), "pressurized_fuel_tank");
    public static final AdBlocks.Controller CONTROLLER = named(new AdBlocks.Controller(), "flight_controller");
    public static final AdBlocks.Liquefier LIQUEFIER = named(new AdBlocks.Liquefier(), "air_liquefier");
    /** render-only parts (rotors, gimballed nozzles, plumes), drawn by the TESRs */
    public static final AdBlocks.RenderPart RENDER_PART = named(new AdBlocks.RenderPart(), "render_part");
    public static final Airliner.EngineBlock AIRLINER = named(new Airliner.EngineBlock(), "airliner_turbofan");
    public static final Airliner.Shell NACELLE = named(new Airliner.Shell(), "nacelle_shell");
    public static final Airliner.Pylon PYLON = named(new Airliner.Pylon(), "engine_pylon");
    public static final Airliner.PartBlock AIRLINER_PART = named(new Airliner.PartBlock(), "airliner_part");

    public static final Item TURBINE_BLADE = item("turbine_blade");
    public static final Item THRUST_CHAMBER = item("thrust_chamber");
    public static final Item PROPELLANT = item("solid_propellant_grain");

    static final List<Block> BLOCKS = new ArrayList<>();
    public static final List<Item> ITEMS = new ArrayList<>();

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName(CreateAerodyne.MODID, name);
        b.setUnlocalizedName(CreateAerodyne.MODID + "." + name);
        b.setCreativeTab(TAB);
        return b;
    }

    private static Item item(String name) {
        Item i = new Item().setRegistryName(CreateAerodyne.MODID, name).setUnlocalizedName(CreateAerodyne.MODID + "." + name).setCreativeTab(TAB);
        return i;
    }

    static void registerBlocks(RegistryEvent.Register<Block> event) {
        Block[] all = {TURBOJET, FAN_INTAKE, FAN_CORE, VECTOR_NOZZLE, AFTERBURNER, ROCKET, BEAM, RCS, BOOSTER_NOSE,
                BOOSTER_CASING, BOOSTER_NOZZLE, FUEL_TANK, CONTROLLER, LIQUEFIER, RENDER_PART, AIRLINER, NACELLE, PYLON, AIRLINER_PART};
        NACELLE.setCreativeTab(null);
        AIRLINER_PART.setCreativeTab(null);
        RENDER_PART.setCreativeTab(null);
        for (Block b : all) { event.getRegistry().register(b); BLOCKS.add(b); }
        te(EngineTE.class, "engine");
        te(AdTiles.FanPartTE.class, "fan_part");
        te(AdTiles.BoosterTE.class, "booster");
        te(AdTiles.FuelTankTE.class, "fuel_tank");
        te(AdTiles.ControllerTE.class, "flight_controller");
        te(AdTiles.RcsTE.class, "rcs");
        te(AdTiles.LiquefierTE.class, "air_liquefier");
        te(Airliner.AirlinerTE.class, "airliner_turbofan");
        te(Airliner.Shell.TE.class, "nacelle_shell");
    }

    private static void te(Class<? extends TileEntity> c, String name) {
        GameRegistry.registerTileEntity(c, new ResourceLocation(CreateAerodyne.MODID, name));
    }

    static void registerItems(RegistryEvent.Register<Item> event) {
        for (Block b : BLOCKS) {
            if (b == RENDER_PART || b == NACELLE || b == AIRLINER_PART) continue;
            ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        }
        ITEMS.add(TURBINE_BLADE);
        ITEMS.add(THRUST_CHAMBER);
        ITEMS.add(PROPELLANT);
        for (Item i : ITEMS) event.getRegistry().register(i);
        for (Block b : BLOCKS) if (b != RENDER_PART && b != NACELLE && b != AIRLINER_PART) BlockDictionary.registerOre("create:wrenchPickup", b, true);
    }

    static void stress(RegisterStressValuesEvent event) {
        event.registerStress(RCS, 4.0F);
        event.registerStress(LIQUEFIER, 6.0F);
    }

    // ------------------------------------------------------------------ sounds (our own synthesised .ogg files)
    public static SoundEvent sAirliner, sAirlinerStart, sAirlinerReverse;
    public static SoundEvent sJet, sFan, sAfterburner, sRocket, sBeam, sRcs, sIgnite, sSpoolDown, sBooster;

    static void registerSounds(RegistryEvent.Register<SoundEvent> event) {
        sJet = sound(event, "jet_loop");
        sFan = sound(event, "fan_loop");
        sAfterburner = sound(event, "afterburner_loop");
        sRocket = sound(event, "rocket_loop");
        sBeam = sound(event, "beam_loop");
        sRcs = sound(event, "rcs_puff");
        sIgnite = sound(event, "ignite");
        sSpoolDown = sound(event, "spool_down");
        sBooster = sound(event, "booster_loop");
        sAirliner = sound(event, "airliner_loop");
        sAirlinerStart = sound(event, "airliner_start");
        sAirlinerReverse = sound(event, "airliner_reverse");
    }

    private static SoundEvent sound(RegistryEvent.Register<SoundEvent> event, String name) {
        ResourceLocation rl = new ResourceLocation(CreateAerodyne.MODID, name);
        SoundEvent s = new SoundEvent(rl).setRegistryName(rl);
        event.getRegistry().register(s);
        return s;
    }

    /**
     * VS weighs blocks by Material (IRON = 8000 kg): a jet would weigh as much as a house. Same fix as the Aeronautics
     * group: our metal blocks get VS's LIGHT mass (1000 kg). A player's own VS blockMass entries win.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void tuneMasses() {
        try {
            Class<?> details = Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails");
            java.lang.reflect.Field f = details.getDeclaredField("blockToMass");
            f.setAccessible(true);
            Map<Block, Object> map = (Map<Block, Object>) f.get(null);
            Class<? extends Enum> mass = (Class<? extends Enum>) Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails$Mass");
            Object light = Enum.valueOf(mass, "LIGHT");
            int n = 0;
            Object none = Enum.valueOf(mass, "NONE");
            for (Block b : BLOCKS) if (b != RENDER_PART && !map.containsKey(b)) { map.put(b, b == NACELLE ? none : light); n++; }
            CreateAerodyne.LOG.info("tuned the VS mass of {} Aerodyne blocks", n);
        } catch (Throwable t) {
            CreateAerodyne.LOG.warn("could not tune VS block masses", t);
        }
    }

    static ItemStack grain(int n) { return new ItemStack(PROPELLANT, n); }
}
