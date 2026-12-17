package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.init.ItemInit;
import org.apache.logging.log4j.LogManager;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Clockwork port: block / item instances, registration and config (config/create_clockwork.cfg). VS only. */
public final class CwContent {
    private CwContent() { }

    @Config(modid = "create", name = "create_clockwork")
    public static final class Cfg {
        @Config.Comment("Wings / flaps: aerodynamic force x this (a wing block weighs 500 kg, real air would barely carry it). 1 = real air on a 1 m^2 plate")
        public static double wingForceMultiplier = 100.0;
        @Config.Comment("Horizontal wings: built-in camber, degrees of extra angle of attack (Clockwork: 10). They lift a little when flying level")
        public static double wingCamber = 10.0;
        @Config.Comment("Most newtons one wing block can make (keeps a dive from tearing the physics apart)")
        public static double maxForcePerBlock = 200000.0;
        @Config.Comment("Airspeed (m/s) above which wings stop gaining force")
        public static double maxAirspeed = 60.0;
        @Config.Comment("Flap bearing: largest deflection, degrees (Clockwork: 22.5)")
        public static double flapMaxAngle = 22.5;
        @Config.Comment("Flap bearing: most blocks it can move (Clockwork: 16)")
        public static int flapBearingMaxSize = 16;
        @Config.Comment("Flap bearings under a pilot: how hard they answer the controls (1 = full deflection for a surface lined up with the wanted turn)")
        public static double pilotGain = 1.0;
        @Config.Comment("Flap bearings under a pilot: how much of full deflection the ailerons give for A/D")
        public static double rollMix = 1.0;
        @Config.Comment("Flap bearings under a pilot: how much of full deflection the rudders give for A/D (a banked turn uses both)")
        public static double yawMix = 1.0;
        @Config.Comment("/clockwork pilot att=<pitch>,<bank>: how hard the attitude hold works the surfaces (per degree of error)")
        public static double holdGain = 0.08;
        @Config.Comment("Propeller blades: aerodynamic force x this (Clockwork: 240 x 4 gameplay boost)")
        public static double bladeForceMultiplier = 960.0;
        @Config.Comment("Brass propeller bearing without a Blade Controller: newtons per sail per RPM")
        public static double sailThrustPerRpm = 50.0;
        @Config.Comment("Most newtons one propeller can push with (0 = no limit)")
        public static double propellerMaxForce = 400000.0;
        @Config.Comment("Longest propeller blade (blocks) the crafting grid will join (Clockwork: 8)")
        public static double maxBladeLength = 8.0;
        @Config.Comment("Gimbal bearing: largest redstone tilt, degrees (Clockwork: 45, max 60)")
        public static double gimbalMaxAngle = 45.0;
        @Config.Comment("Gimbal bearing, unlocked mode: push per kg of the rotor at full redstone and 64 RPM (m/s^2)")
        public static double gimbalPushPerKg = 12.0;
        @Config.Comment("Wanderwand: longest rope (blocks)")
        public static double wandRopeMax = 64.0;
        @Config.Comment("Sterling engine: kelvin per efficiency bar above 290 K (Clockwork: 60)")
        public static double sterlingTemperatureStep = 60.0;
        @Config.Comment("Sterling engine: total stress capacity at full efficiency, SU (Clockwork: 16384)")
        public static double sterlingStressCapacity = 16384.0;
        @Config.Comment("Sterling engine: how fast it warms up / cools down, 0..1 per check")
        public static double sterlingSmoothing = 0.25;
        @Config.Comment("Gravitron (survival): heaviest ship it can hold, tonnes (the Creative Gravitron has no limit)")
        public static double gravitronMaxTons = 20.0;
        @Config.Comment("Gas Heater: kelvin to act as a passive / heated / superheated blaze burner (Clockwork: 500 / 800 / 1300; kindled 700 here: a coal burner run reaches ~730 K at the heater)")
        public static double heaterSmoulderingTemp = 500, heaterKindledTemp = 700, heaterSeethingTemp = 1300;
        @Config.Comment("Gas Heater: joules a tick it takes from the gas per heat level (Clockwork: 100; our duct-to-duct heat flow is weaker, so less)")
        public static double heaterHeatPerLevel = 20.0;
        @Config.Comment("Gas Thruster: nozzle area, m^2 (Clockwork: 0.00154)")
        public static double thrusterNozzleArea = 0.00154;
        @Config.Comment("Gas Thruster: force x this (Clockwork: 2000 on VS2; VS1 blocks weigh 500-1000 kg)")
        public static double thrusterForceMultiplier = 200.0;
        @Config.Comment("Gas Thruster: most newtons one thruster pushes with (0 = no limit)")
        public static double thrusterMaxForce = 400000.0;
        @Config.Comment("Gas Nozzle balloons: buoyancy x this (Clockwork balloonForceMult: 3000 on VS2). 400: a block of aether lifts a little more than a block of hot air")
        public static double pocketForceMultiplier = 400.0;
        @Config.Comment("Gas Nozzle balloons: share of the pocket that seeps through the cloth per tick per m^2 of cloth per m^3")
        public static double pocketSeepPerTick = 0.00002;
        @Config.Comment("Gas Nozzle balloons: W/K per m^2 of cloth to the outside air (Clockwork heatTransferCoefficient 0.01, x20 per tick)")
        public static double pocketHeatTransfer = 0.01;
        @Config.Comment("Extendon Hose: longest hose between two Hose Ports, blocks")
        public static double hoseMaxLength = 32.0;
        // ---- phase 3: curiosities
        @Config.Comment("Gyro: how hard a full-speed gyro levels its ship (1 = the helm's level assist; Clockwork caps its gain at 100)")
        public static double gyroStrength = 2.0;
        @Config.Comment("Reaction wheel: torque per RPM = 64 N m x this (Clockwork: 1)")
        public static double reactionWheelEffectiveness = 1.0;
        @Config.Comment("Grip pad: most sideways grip per pad, x its share of the ship's weight (Clockwork: 35)")
        public static double gripPadFriction = 35.0;
        @Config.Comment("Sugar rocket: thrust per sugar level, x 10 N (Clockwork: 10000)")
        public static double sugarRocketThrust = 10000.0;
        @Config.Comment("Extendon: longest rod, blocks (Clockwork: 1000)")
        public static double extendonMaxLength = 64.0;
        @Config.Comment("Extendon: stiffness of the rod as a spring frequency, Hz")
        public static double extendonStiffnessHz = 1.5;
    }

    private static final CreativeTabs TAB = ItemInit.TAB_CREATE;

    public static final CwAero.Wing WING = named(new CwAero.Wing(false), "wing");
    public static final CwAero.Wing FLAP = named(new CwAero.Wing(true), "flap");
    public static final CwFlaps.FlapBearing FLAP_BEARING = named(new CwFlaps.FlapBearing(false), "flap_bearing");
    public static final CwFlaps.FlapBearing SMART_FLAP_BEARING = named(new CwFlaps.FlapBearing(true), "smart_flap_bearing");
    public static final CwProp.PropBearing BRASS_PROPELLER_BEARING = named(new CwProp.PropBearing(), "brass_propeller_bearing");
    public static final CwProp.BladeController BLADE_CONTROLLER = named(new CwProp.BladeController(), "blade_controller");
    public static final CwGimbal.GimbalBearing GIMBAL_BEARING = named(new CwGimbal.GimbalBearing(), "gimbal_bearing");
    public static final CwGimbal.GimbalPlate GIMBAL_PLATE = unlisted(new CwGimbal.GimbalPlate(), "gimbal_plate");
    public static final CwEngine.SterlingEngine STERLING_ENGINE = named(new CwEngine.SterlingEngine(), "sterling_engine");
    /** render-only parts, turned by the renderers */
    public static final Block FLAP_BEARING_TOP = unlisted(new AeroBlocks.RenderPart(), "flap_bearing_top");
    public static final Block PROP_BEARING_TOP = unlisted(new AeroBlocks.RenderPart(), "brass_propeller_bearing_top");
    public static final Block BLADE_SEGMENT = unlisted(new AeroBlocks.RenderPart(), "propeller_blade_segment");
    public static final Block WIDE_BLADE_SEGMENT = unlisted(new AeroBlocks.RenderPart(), "wide_propeller_blade_segment");
    public static final Block STERLING_PISTON = unlisted(new AeroBlocks.RenderPart(), "sterling_engine_piston");

    // ---------------- phase 2: gas (Kelvin port), delivery, dyed wings
    public static final CwGasBlocks.Duct DUCT = named(new CwGasBlocks.Duct(), "duct");
    public static final CwGasBlocks.ValveDuct VALVE_DUCT = named(new CwGasBlocks.ValveDuct(), "valve_duct");
    public static final CwGasBlocks.PumpDuct PUMP_DUCT = named(new CwGasBlocks.PumpDuct(), "pump_duct");
    public static final CwGasBlocks.RedstoneDuct REDSTONE_DUCT = named(new CwGasBlocks.RedstoneDuct(), "redstone_duct");
    public static final CwGasBlocks.GasTank GAS_TANK = named(new CwGasBlocks.GasTank(), "gas_tank");
    public static final CwGasBlocks.CreativeGenerator CREATIVE_GAS_GENERATOR = named(new CwGasBlocks.CreativeGenerator(), "creative_gas_generator");
    public static final CwGasBlocks.Exhaust EXHAUST = named(new CwGasBlocks.Exhaust(), "exhaust");
    public static final CwGasBlocks.AirCompressor AIR_COMPRESSOR = named(new CwGasBlocks.AirCompressor(), "air_compressor");
    public static final CwGasBlocks.CoalBurner COAL_BURNER = named(new CwGasBlocks.CoalBurner(), "coal_burner");
    public static final CwGasBlocks.GasEngine GAS_ENGINE = named(new CwGasBlocks.GasEngine(), "gas_engine");
    public static final CwGasBlocks.Backtank GAS_BACKTANK_BLOCK = unlisted(new CwGasBlocks.Backtank(), "gas_backtank");
    public static final CwDelivery.DeliveryBlock DELIVERY_CANNON = named(new CwDelivery.DeliveryBlock(true), "delivery_cannon");
    public static final CwDelivery.DeliveryBlock DELIVERY_CHUTE = named(new CwDelivery.DeliveryBlock(false), "delivery_chute");
    // ---------------- phase 3: gas (filters, heater, thruster, combustor, intake, nozzle pockets, hose ports, crafter)
    public static final CwGas3.SmartDuct SMART_DUCT = named(new CwGas3.SmartDuct(), "smart_duct");
    public static final CwGas3.GasHeater GAS_HEATER = named(new CwGas3.GasHeater(), "gas_heater");
    public static final CwGas3.GasThruster GAS_THRUSTER = named(new CwGas3.GasThruster(), "gas_thruster");
    public static final CwGas3.GasCombustor GAS_COMBUSTOR = named(new CwGas3.GasCombustor(), "gas_combustor");
    public static final CwGas3.AirIntake AIR_INTAKE = named(new CwGas3.AirIntake(), "air_intake");
    public static final CwGas3.GasNozzle GAS_NOZZLE = named(new CwGas3.GasNozzle(), "gas_nozzle");
    public static final CwGas3.HosePort HOSE_PORT = named(new CwGas3.HosePort(), "hose_port");
    public static final CwGas3.GasCrafter GAS_CRAFTER = named(new CwGas3.GasCrafter(), "gas_crafter");
    public static final CwAero.Wing[] DYED_WINGS = new CwAero.Wing[16], DYED_FLAPS = new CwAero.Wing[16];

    static {
        for (int c = 0; c < 16; c++) {
            String col = net.minecraft.item.EnumDyeColor.byMetadata(c).getName();
            DYED_WINGS[c] = named(new CwAero.Wing(false, c), col + "_wing");
            DYED_FLAPS[c] = named(new CwAero.Wing(true, c), col + "_flap");
        }
    }

    // ---- phase 3: curiosities
    public static final CwSensors.Sensor ALT_METER = named(new CwSensors.Sensor(CwSensors.Kind.ALTITUDE), "alt_meter");
    public static final CwSensors.Sensor DISTANCE_SENSOR = named(new CwSensors.Sensor(CwSensors.Kind.DISTANCE), "distance_sensor");
    public static final CwSensors.Sensor IMPACT_SENSOR = named(new CwSensors.Sensor(CwSensors.Kind.IMPACT), "impact_sensor");
    public static final CwSensors.Sensor GYROSCOPIC_SENSOR = named(new CwSensors.Sensor(CwSensors.Kind.GYROSCOPIC), "gyroscopic_sensor");
    public static final CwSensors.Sensor DIZZITRON = named(new CwSensors.Sensor(CwSensors.Kind.MOTION), "dizzitron");
    public static final CwPhysicalities.Resistor REDSTONE_RESISTOR = named(new CwPhysicalities.Resistor(), "redstone_resistor");
    public static final CwPhysicalities.Clock CLOCK = named(new CwPhysicalities.Clock(), "clock");
    public static final CwPhysicalities.Gyro GYRO = named(new CwPhysicalities.Gyro(), "gyro");
    public static final CwPhysicalities.ReactionWheel REACTION_WHEEL = named(new CwPhysicalities.ReactionWheel(), "reaction_wheel");
    public static final CwPhysicalities.Magnet MAGNET = named(new CwPhysicalities.Magnet(true), "magnet");
    public static final CwPhysicalities.Magnet ELECTROMAGNET = named(new CwPhysicalities.Magnet(false), "electromagnet");
    public static final CwPhysicalities.GripPad GRIP_PAD = named(new CwPhysicalities.GripPad(), "grip_pad");
    public static final CwPhysicalities.SugarRocket SUGAR_ROCKET = named(new CwPhysicalities.SugarRocket(), "sugar_rocket");
    public static final CwPhysicalities.Extendon EXTENDON = named(new CwPhysicalities.Extendon(), "extendon");
    public static final Block GYRO_CORE = unlisted(new AeroBlocks.RenderPart(), "gyro_core");
    public static final Block REACTION_WHEEL_DISC = unlisted(new AeroBlocks.RenderPart(), "reaction_wheel_disc");
    static final Block[] CURIOS = {ALT_METER, DISTANCE_SENSOR, IMPACT_SENSOR, GYROSCOPIC_SENSOR, DIZZITRON, REDSTONE_RESISTOR, CLOCK, GYRO,
            REACTION_WHEEL, MAGNET, ELECTROMAGNET, GRIP_PAD, SUGAR_ROCKET, EXTENDON};
    public static final Item SCREWDRIVER = item(new CwHandTools.Screwdriver(), "screwdriver");
    public static final Item HANDHELD_DRILL = item(new CwHandTools.Drill(), "handheld_drill");
    public static final Item HANDHELD_SAW = item(new CwHandTools.Saw(), "handheld_saw");
    // ---- phase 3: bearings (CwBearings: copter / jury-rigged propellers; CwPhys: physics joints)
    public static final CwBearings.CopterBearing COPTER_BEARING = named(new CwBearings.CopterBearing(), "copter_bearing");
    public static final CwBearings.JuryBearing JURYRIGGED_PROPELLER_BEARING = named(new CwBearings.JuryBearing(), "juryrigged_propeller_bearing");
    public static final CwPhys.PhysBearing PHYS_BEARING = named(new CwPhys.PhysBearing(), "phys_bearing");
    public static final CwPhys.PhysPiston PHYS_PISTON = named(new CwPhys.PhysPiston(), "phys_piston");
    public static final CwPhys.PhysGantry PHYS_GANTRY = named(new CwPhys.PhysGantry(), "phys_gantry");
    public static final CwPhys.Hinge HINGE = named(new CwPhys.Hinge(), "hinge");
    public static final CwPhys.SpinoffBearing SPINOFF_BEARING = named(new CwPhys.SpinoffBearing(), "spinoff_bearing");
    public static final CwPhys.JointPlate PHYS_BEARING_TOP = unlisted(new CwPhys.JointPlate(), "phys_bearing_top");
    public static final CwPhys.JointPlate PHYS_PISTON_HEAD = unlisted(new CwPhys.JointPlate(), "phys_piston_head");
    public static final CwPhys.JointPlate HINGE_ATTACHMENT = unlisted(new CwPhys.JointPlate(), "hinge_attachment");
    public static final Block COPTER_BEARING_TOP = unlisted(new AeroBlocks.RenderPart(), "copter_bearing_top");
    public static final Block JURY_BEARING_TOP = unlisted(new AeroBlocks.RenderPart(), "juryrigged_propeller_bearing_top");
    static final Block[] PHASE3 = {COPTER_BEARING, JURYRIGGED_PROPELLER_BEARING, PHYS_BEARING, PHYS_PISTON, PHYS_GANTRY, HINGE, SPINOFF_BEARING};
    static final Block[] PHASE3_PARTS = {PHYS_BEARING_TOP, PHYS_PISTON_HEAD, HINGE_ATTACHMENT, COPTER_BEARING_TOP, JURY_BEARING_TOP};

    public static final Item GAS_BACKTANK = new CwGasBlocks.GasBacktankItem();
    public static final Item GRAVITRON = item(new CwTools.Gravitron(false), "gravitron");
    public static final Item CREATIVE_GRAVITRON = item(new CwTools.Gravitron(true), "creative_gravitron");

    public static final Item PROPELLER_BLADE = item(new CwProp.BladeItem(false), "propeller_blade");
    public static final Item WIDE_PROPELLER_BLADE = item(new CwProp.BladeItem(true), "wide_propeller_blade");
    public static final Item WANDERWAND = item(new CwWand.Wanderwand(), "wanderwand");
    public static final Item EXTENDON_HOSE = item(new CwGas3.ExtendonHose(), "extendon_hose");

    static final List<Item> ITEMS = new ArrayList<>();

    /** /clockwork pilot: ship id -> {until tick, keys (ShipLink bits), throttle x 1000} - a command / command-block pilot */
    static final Map<java.util.UUID, long[]> COMMAND_PILOTS = new java.util.concurrent.ConcurrentHashMap<>();

    /** the command pilot of this ship right now, or null */
    @Nullable
    static long[] commandPilot(java.util.UUID ship, long tick) {
        long[] c = COMMAND_PILOTS.get(ship);
        return c != null && tick <= c[0] ? c : null;
    }
    static final Block[] LISTED = {WING, FLAP, FLAP_BEARING, SMART_FLAP_BEARING, BRASS_PROPELLER_BEARING, BLADE_CONTROLLER, GIMBAL_BEARING, STERLING_ENGINE,
            DUCT, VALVE_DUCT, PUMP_DUCT, REDSTONE_DUCT, GAS_TANK, CREATIVE_GAS_GENERATOR, EXHAUST, AIR_COMPRESSOR, COAL_BURNER, GAS_ENGINE,
            DELIVERY_CANNON, DELIVERY_CHUTE,
            SMART_DUCT, GAS_HEATER, GAS_THRUSTER, GAS_COMBUSTOR, AIR_INTAKE, GAS_NOZZLE, HOSE_PORT, GAS_CRAFTER};

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(TAB);
        return b;
    }

    private static <T extends Block> T unlisted(T b, String name) {
        named(b, name).setCreativeTab(null);
        return b;
    }

    private static Item item(Item i, String name) {
        return i.setRegistryName("create", name).setUnlocalizedName("create." + name).setCreativeTab(TAB);
    }

    static void registerBlocks(RegistryEvent.Register<Block> event) {
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(CwWand.class);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(CwCommand.class);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(CwGas.class);
        event.getRegistry().registerAll(LISTED);
        event.getRegistry().registerAll(DYED_WINGS);
        event.getRegistry().registerAll(DYED_FLAPS);
        event.getRegistry().register(GAS_BACKTANK_BLOCK);
        event.getRegistry().registerAll(GIMBAL_PLATE, FLAP_BEARING_TOP, PROP_BEARING_TOP, BLADE_SEGMENT, WIDE_BLADE_SEGMENT, STERLING_PISTON);
        te(CwFlaps.FlapTE.class, "cw_flap_bearing");
        te(CwProp.PropTE.class, "cw_brass_propeller_bearing");
        te(CwProp.BladeTE.class, "cw_blade_controller");
        te(CwGimbal.GimbalTE.class, "cw_gimbal_bearing");
        te(CwGimbal.PlateTE.class, "cw_gimbal_plate");
        te(CwEngine.SterlingTE.class, "cw_sterling_engine");
        te(CwGasBlocks.GasTE.class, "cw_gas");
        te(CwGasBlocks.DuctTE.class, "cw_duct");
        te(CwGasBlocks.RedstoneDuctTE.class, "cw_redstone_duct");
        te(CwGasBlocks.CreativeGeneratorTE.class, "cw_creative_gas_generator");
        te(CwGasBlocks.CoalBurnerTE.class, "cw_coal_burner");
        te(CwGasBlocks.GasEngineTE.class, "cw_gas_engine");
        te(CwGasBlocks.CompressorTE.class, "cw_air_compressor");
        te(CwGasBlocks.PumpTE.class, "cw_pump_duct");
        te(CwDelivery.CannonTE.class, "cw_delivery_cannon");
        te(CwDelivery.ChuteTE.class, "cw_delivery_chute");
        te(CwGas3.SmartDuctTE.class, "cw_smart_duct");
        te(CwGas3.HeaterTE.class, "cw_gas_heater");
        te(CwGas3.ThrusterTE.class, "cw_gas_thruster");
        te(CwGas3.CombustorTE.class, "cw_gas_combustor");
        te(CwGas3.NozzleTE.class, "cw_gas_nozzle");
        te(CwGas3.HoseTE.class, "cw_hose_port");
        te(CwGas3.CrafterTE.class, "cw_gas_crafter");
        // ---- phase 3: curiosities
        event.getRegistry().registerAll(CURIOS);
        event.getRegistry().registerAll(GYRO_CORE, REACTION_WHEEL_DISC);
        te(CwSensors.SensorTE.class, "cw_sensor");
        te(CwPhysicalities.ResistorTE.class, "cw_redstone_resistor");
        te(CwPhysicalities.ClockTE.class, "cw_clock");
        te(CwPhysicalities.GyroTE.class, "cw_gyro");
        te(CwPhysicalities.ReactionWheelTE.class, "cw_reaction_wheel");
        te(CwPhysicalities.PermanentMagnetTE.class, "cw_magnet");
        te(CwPhysicalities.GripTE.class, "cw_grip_pad");
        te(CwPhysicalities.RocketTE.class, "cw_sugar_rocket");
        te(CwPhysicalities.ExtendonTE.class, "cw_extendon");
        // ---- phase 3: bearings
        event.getRegistry().registerAll(PHASE3);
        event.getRegistry().registerAll(PHASE3_PARTS);
        te(CwBearings.CopterTE.class, "cw_copter_bearing");
        te(CwPhys.PhysBearingTE.class, "cw_phys_bearing");
        te(CwPhys.PistonTE.class, "cw_phys_piston");
        te(CwPhys.GantryTE.class, "cw_phys_gantry");
        te(CwPhys.HingeTE.class, "cw_hinge");
        te(CwPhys.SpinoffTE.class, "cw_spinoff_bearing");
        te(CwPhys.PlateTE.class, "cw_joint_plate");
        CwParity.registerBlocks(event);   // 12-09 parity pass
    }

    static void entities(RegistryEvent.Register<net.minecraftforge.fml.common.registry.EntityEntry> event) {
        event.getRegistry().register(net.minecraftforge.fml.common.registry.EntityEntryBuilder.create().entity(CwWand.LinkEntity.class)
                .id("create:wand_link", 80).name("create.wand_link").tracker(160, 2, false).build());
    }

    private static void te(Class<? extends TileEntity> c, String name) { GameRegistry.registerTileEntity(c, new ResourceLocation("create", name)); }

    static void registerItems(RegistryEvent.Register<Item> event) {
        for (Block b : LISTED) ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        for (Block b : DYED_WINGS) ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        for (Block b : DYED_FLAPS) ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        // ---- phase 3: bearings
        for (Block b : PHASE3) ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        ITEMS.add(GAS_BACKTANK);
        ITEMS.add(GRAVITRON);
        ITEMS.add(CREATIVE_GRAVITRON);
        ITEMS.add(PROPELLER_BLADE);
        ITEMS.add(WIDE_PROPELLER_BLADE);
        ITEMS.add(WANDERWAND);
        ITEMS.add(EXTENDON_HOSE);
        // ---- phase 3: curiosities
        for (Block b : CURIOS) ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        ITEMS.add(SCREWDRIVER);
        ITEMS.add(HANDHELD_DRILL);
        ITEMS.add(HANDHELD_SAW);
        for (Item i : ITEMS) event.getRegistry().register(i);
        CwParity.registerItems(event);   // 12-09 parity pass
        for (Block b : new Block[]{FLAP_BEARING, SMART_FLAP_BEARING, BRASS_PROPELLER_BEARING, BLADE_CONTROLLER, GIMBAL_BEARING, STERLING_ENGINE})
            BlockDictionary.registerOre("create:wrenchPickup", b, true);
        // neighbouring panels of one kind + axis move together on contraptions (a flap row on a flap bearing)
        BlockDictionary.registerOre("create:sticksToSelf", WING, true);
        BlockDictionary.registerOre("create:sticksToSelf", FLAP, true);
        for (Block b : DYED_WINGS) BlockDictionary.registerOre("create:sticksToSelf", b, true);
        for (Block b : DYED_WINGS) net.minecraftforge.oredict.OreDictionary.registerOre("clockworkWingDyed", b);
        for (Block b : DYED_FLAPS) net.minecraftforge.oredict.OreDictionary.registerOre("clockworkFlapDyed", b);
        for (Block b : DYED_FLAPS) BlockDictionary.registerOre("create:sticksToSelf", b, true);
        for (Block b : new Block[]{PUMP_DUCT, AIR_COMPRESSOR}) BlockDictionary.registerOre("create:wrenchPickup", b, true);
        for (Block b : new Block[]{GYRO, REACTION_WHEEL, REDSTONE_RESISTOR}) BlockDictionary.registerOre("create:wrenchPickup", b, true);   // ---- phase 3
        // ---- phase 3: bearings
        for (Block b : PHASE3) BlockDictionary.registerOre("create:wrenchPickup", b, true);
    }

    /** after every block exists: the blade-joining recipe and the wings' VS weight (cloth: 500 kg -> light panels) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void afterRegistry(RegistryEvent.Register<IRecipe> event) {
        event.getRegistry().register(new CwProp.BladeJoinRecipe().setRegistryName("create", "clockwork_blade_join"));
        try {
            Class<?> details = Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails");
            Field f = details.getDeclaredField("blockToMass");
            f.setAccessible(true);
            Map<Block, Object> map = (Map<Block, Object>) f.get(null);
            Class<? extends Enum> mass = (Class<? extends Enum>) Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails$Mass");
            Object veryLight = Enum.valueOf(mass, "VERY_LIGHT"), light = Enum.valueOf(mass, "LIGHT");
            for (Block b : new Block[]{WING, FLAP}) if (!map.containsKey(b)) map.put(b, veryLight);
            for (Block[] bs : new Block[][]{DYED_WINGS, DYED_FLAPS}) for (Block b : bs) if (!map.containsKey(b)) map.put(b, veryLight);
            for (Block b : new Block[]{FLAP_BEARING, SMART_FLAP_BEARING, BRASS_PROPELLER_BEARING, BLADE_CONTROLLER, GIMBAL_BEARING, GIMBAL_PLATE, STERLING_ENGINE,
                    GAS_THRUSTER, GAS_NOZZLE, HOSE_PORT, SMART_DUCT, GAS_COMBUSTOR, AIR_INTAKE})
                if (!map.containsKey(b)) map.put(b, light);
            // ---- phase 3: bearings
            for (Block[] bs : new Block[][]{PHASE3, PHASE3_PARTS}) for (Block b : bs) if (!map.containsKey(b)) map.put(b, light);
        } catch (Throwable t) {
            LogManager.getLogger("create").warn("Create Clockwork port: could not set the VS block masses", t);
        }
    }

    static void stress(RegisterStressValuesEvent event) {
        event.registerStress(FLAP_BEARING, 1.0F);
        event.registerStress(SMART_FLAP_BEARING, 1.0F);
        event.registerStress(BRASS_PROPELLER_BEARING, 4.0F);
        event.registerStress(GIMBAL_BEARING, 4.0F);
        event.registerStress(PUMP_DUCT, 4.0F);
        event.registerStress(AIR_COMPRESSOR, 4.0F);
        event.registerStress(GYRO, 8.0F);              // ---- phase 3: curiosities
        event.registerStress(REACTION_WHEEL, 4.0F);
        // ---- phase 3: bearings
        event.registerStress(COPTER_BEARING, 4.0F);
        event.registerStress(JURYRIGGED_PROPELLER_BEARING, 2.0F);
        event.registerStress(PHYS_BEARING, 4.0F);
        event.registerStress(PHYS_PISTON, 4.0F);
        CwParityMachines.stress(event);   // 12-09 parity pass
    }

    @Nullable
    static Item itemOf(Block b) { return ForgeRegistries.ITEMS.getValue(b.getRegistryName()); }
}
