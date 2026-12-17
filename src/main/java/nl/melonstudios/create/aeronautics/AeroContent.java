package nl.melonstudios.create.aeronautics;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemCloth;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.init.ItemInit;
import org.apache.logging.log4j.LogManager;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Aeronautics port: block/item instances, registration, the VS mass table tuning and the per-ship helm state.
 * Only loaded when Valkyrien Skies is present (see AeroInit).
 */
public final class AeroContent {
    private AeroContent() { }

    /** tuning knobs (config/create_aeronautics.cfg). VS works in kg and newtons: wood = 500 kg, stone 1000, iron 8000. */
    @Config(modid = "create", name = "create_aeronautics")
    public static final class Cfg {
        @Config.Comment("Newtons of thrust per RPM of an Andesite Propeller (256 RPM = 64 kN)")
        public static double propellerThrustPerRpm = 250.0;
        @Config.Comment("Newtons of lift per block of fully heated hot air under an envelope")
        public static double hotAirLiftPerBlock = 2500.0;
        @Config.Comment("Newtons of lift per Levitite block (a Levitite block itself weighs 1000 kg)")
        public static double levititeLift = 30000.0;
        @Config.Comment("Largest balloon a Hot Air Burner fills, in blocks of air")
        public static int maxBalloonVolume = 4096;
        @Config.Comment("Helm: turn rate in radians per second while A/D is held")
        public static double helmYawRate = 0.5;
        @Config.Comment("Helm: keep the ship level (pitch/roll) while someone steers")
        public static boolean helmLevelAssist = true;
        @Config.Comment("Newtons of thrust per RPM of a Wooden Propeller")
        public static double woodenPropellerThrustPerRpm = 160.0;
        @Config.Comment("Newtons of thrust per RPM of a Smart Propeller")
        public static double smartPropellerThrustPerRpm = 300.0;
        @Config.Comment("Degrees a Smart Propeller tilts its thrust at redstone 15")
        public static double smartPropellerMaxTilt = 45.0;
        @Config.Comment("Newtons per RPM of an Encased Fan on a ship (it pushes the ship against its airflow)")
        public static double fanThrustPerRpm = 60.0;
        @Config.Comment("A Nozzle on a fan's front focuses the air: thrust x this")
        public static double nozzleMultiplier = 2.5;
        @Config.Comment("Newtons per sail block per RPM of a (Gyroscopic) Propeller Bearing")
        public static double bearingThrustPerSailRpm = 50.0;
        @Config.Comment("How hard a spinning Gyroscopic Propeller Bearing keeps the deck level (1 = like the helm)")
        public static double gyroLevelStrength = 1.0;
        @Config.Comment("Hot Air Burners need fuel (furnace fuel, blaze cake = seething)")
        public static boolean burnerNeedsFuel = true;
        @Config.Comment("Most fuel a burner holds, in ticks (coal = 1600)")
        public static int burnerMaxFuel = 32000;
        @Config.Comment("Blocks of air one burner keeps hot at full output; heaters under one balloon share it")
        public static int burnerCapacity = 256;
        @Config.Comment("Air thins with height: lift x e^-(height above sea level / this). Smaller = lower ceiling")
        public static double airScaleHeight = 200.0;
        @Config.Comment("Steam lifts this many times more than hot air")
        public static double steamLiftFactor = 2.0;
        @Config.Comment("Newtons of a Steam Vent's jet at full output (when it is not filling a balloon)")
        public static double steamVentThrust = 40000.0;
        @Config.Comment("mB of water a Steam Vent boils per tick at full output")
        public static double steamWaterPerTick = 2.0;
        @Config.Comment("Rope: newtons per block of stretch")
        public static double ropeStiffness = 60000.0;
        @Config.Comment("Rope: newtons per block/second the ends move apart")
        public static double ropeDamping = 15000.0;
        @Config.Comment("Longest rope a winch pays out")
        public static double ropeMaxLength = 64.0;
        @Config.Comment("Altitude sensor: blocks above sea level per redstone level")
        public static double altitudePerLevel = 8.0;
        @Config.Comment("Velocity sensor: m/s that gives redstone 15")
        public static double velocityForMax = 20.0;
        @Config.Comment("Wheel: distance from wheel centre to ground at which the spring is fully relaxed")
        public static double suspensionLength = 0.85;
        @Config.Comment("Wheel: how far the springs sink under the vehicle's weight")
        public static double suspensionSag = 0.35;
        @Config.Comment("Wheel: tyre grip (friction coefficient)")
        public static double wheelGrip = 1.0;
        @Config.Comment("Wheel: how quickly an undriven wheel slows down (per second, x speed). 0.02 = a real tyre on tarmac; 0.3 made take-off rolls impossible")
        public static double rollingResistance = 0.02;
        @Config.Comment("Wheel: steering angle of the front wheels in degrees")
        public static double steerAngle = 30.0;
        @Config.Comment("Joints (swivel bearing, docking connector): how stiff, as a natural frequency in Hz (higher = stiffer, too high = jitter)")
        public static double jointHz = 3.0;
        @Config.Comment("Swivel Bearing: friction of a free-swinging rotor (1/s)")
        public static double swivelFriction = 0.6;
        @Config.Comment("Docking Connector: how close (blocks) two faces must come to catch")
        public static double dockRange = 1.2;
        @Config.Comment("Redstone Magnet: reach in blocks")
        public static double magnetRange = 12.0;
        @Config.Comment("Redstone Magnet: newtons at 1 block, both at full power (falls off with distance squared)")
        public static double magnetForce = 400000.0;
        @Config.Comment("Rope Winch in redstone mode: blocks of rope per redstone level")
        public static double winchBlocksPerSignal = 4.0;
        @Config.Comment("Pearlescent Levitite: newtons of lift per block")
        public static double pearlescentLift = 75000.0;
        @Config.Comment("Auger Shaft: newtons of thrust per RPM, only in water")
        public static double augerThrustPerRpm = 400.0;
        @Config.Comment("Propellers push entities in front of them: how far at most (blocks)")
        public static double airflowReach = 8.0;
        @Config.Comment("Propellers push entities in front of them: how hard (blocks/tick per tick at 1 block)")
        public static double airflowStrength = 0.08;
        @Config.Comment("Give Create's metal machines (shafts, casings, cogs...) VS's LIGHT mass (1000 kg) instead of HEAVY (8000 kg)")
        public static boolean lightCreateMachines = true;
        @Config.Comment("Linear Bearing / Mechanical Cylinder: sliding friction of a free slide (1/s)")
        public static double linearFriction = 0.4;
    }

    private static final CreativeTabs TAB = ItemInit.TAB_CREATE;

    public static final AeroBlocks.PhysicsAssembler PHYSICS_ASSEMBLER = named(new AeroBlocks.PhysicsAssembler(), "physics_assembler", TAB);
    public static final AeroBlocks.Propeller ANDESITE_PROPELLER = named(new AeroBlocks.Propeller(AeroBlocks.PropKind.ANDESITE), "andesite_propeller", TAB);
    public static final AeroBlocks.Propeller WOODEN_PROPELLER = named(new AeroBlocks.Propeller(AeroBlocks.PropKind.WOODEN), "wooden_propeller", TAB);
    public static final AeroBlocks.Propeller SMART_PROPELLER = named(new AeroBlocks.Propeller(AeroBlocks.PropKind.SMART), "smart_propeller", TAB);
    public static final AeroParts.PropellerBearing PROPELLER_BEARING = named(new AeroParts.PropellerBearing(false), "propeller_bearing", TAB);
    public static final AeroParts.PropellerBearing GYRO_BEARING = named(new AeroParts.PropellerBearing(true), "gyroscopic_propeller_bearing", TAB);
    public static final AeroParts.SteamVent STEAM_VENT = named(new AeroParts.SteamVent(), "steam_vent", TAB);
    public static final AeroParts.Winch ROPE_WINCH = named(new AeroParts.Winch(), "rope_winch", TAB);
    public static final AeroParts.RopeConnector ROPE_CONNECTOR = named(new AeroParts.RopeConnector(), "rope_connector", TAB);
    public static final AeroParts.Sensor ALTITUDE_SENSOR = named(new AeroParts.Sensor(AeroParts.SensorKind.ALTITUDE), "altitude_sensor", TAB);
    public static final AeroParts.Sensor VELOCITY_SENSOR = named(new AeroParts.Sensor(AeroParts.SensorKind.VELOCITY), "velocity_sensor", TAB);
    public static final AeroParts.Sensor TILT_SENSOR = named(new AeroParts.Sensor(AeroParts.SensorKind.TILT), "tilt_sensor", TAB);
    public static final AeroParts.Wheel WHEEL_MOUNT = named(new AeroParts.Wheel(), "wheel_mount", TAB);
    public static final AeroBlocks.HotAirBurner HOT_AIR_BURNER = named(new AeroBlocks.HotAirBurner(), "hot_air_burner", TAB);
    public static final AeroBlocks.Envelope ENVELOPE = named(new AeroBlocks.Envelope(), "envelope", TAB);
    public static final AeroBlocks.Levitite LEVITITE = named(new AeroBlocks.Levitite(), "levitite", TAB);
    public static final AeroBlocks.Helm PHYSICS_HELM = named(new AeroBlocks.Helm(), "physics_helm", TAB);
    /** render-only: the spinning blades, turned by the TESR */
    public static final Block PROPELLER_BLADES = named(new AeroBlocks.RenderPart(), "andesite_propeller_blades", null);
    public static final Block WOODEN_BLADES = named(new AeroBlocks.RenderPart(), "wooden_propeller_blades", null);
    public static final Block SMART_BLADES = named(new AeroBlocks.RenderPart(), "smart_propeller_blades", null);
    public static final Block WINCH_DRUM = named(new AeroBlocks.RenderPart(), "rope_winch_drum", null);
    public static final Block WHEEL_TIRE = named(new AeroBlocks.RenderPart(), "wheel_tire", null);
    public static final Block HELM_WHEEL = named(new AeroBlocks.RenderPart(), "physics_helm_wheel", null);
    public static final AeroJoints.SwivelBearing SWIVEL_BEARING = named(new AeroJoints.SwivelBearing(), "swivel_bearing", TAB);
    public static final AeroJoints.SwivelPlate SWIVEL_PLATE = named(new AeroJoints.SwivelPlate(), "swivel_plate", null);
    public static final AeroJoints.Spring SPRING = named(new AeroJoints.Spring(), "aero_spring", TAB);
    public static final AeroJoints.DockingConnector DOCKING_CONNECTOR = named(new AeroJoints.DockingConnector(), "docking_connector", TAB);
    public static final AeroJoints.RedstoneMagnet REDSTONE_MAGNET = named(new AeroJoints.RedstoneMagnet(), "ship_magnet", TAB);
    public static final AeroParts.Sensor PILOT_LINK = named(new AeroParts.Sensor(AeroParts.SensorKind.PILOT), "pilot_link", TAB);
    public static final AeroParts.Sensor NAVIGATION_TABLE = named(new AeroParts.Sensor(AeroParts.SensorKind.NAVIGATION), "navigation_table", TAB);
    public static final AeroParts.Sensor OPTICAL_SENSOR = named(new AeroParts.Sensor(AeroParts.SensorKind.OPTICAL), "optical_sensor", TAB);
    public static final AeroParts.Sensor GIMBAL_SENSOR = named(new AeroParts.Sensor(AeroParts.SensorKind.GIMBAL), "gimbal_sensor", TAB);
    public static final AeroBlocks.Propeller AUGER_SHAFT = named(new AeroBlocks.Propeller(AeroBlocks.PropKind.AUGER), "auger_shaft", TAB);
    public static final Block AUGER_BLADES = named(new AeroBlocks.RenderPart(), "auger_shaft_blades", null);
    public static final AeroMore.Transmission ANALOG_TRANSMISSION = named(new AeroMore.Transmission(false), "analog_transmission", TAB);
    public static final AeroMore.Transmission DIRECTIONAL_GEARSHIFT = named(new AeroMore.Transmission(true), "directional_gearshift", TAB);
    public static final AeroMore.RedstoneLogic REDSTONE_ACCUMULATOR = named(new AeroMore.RedstoneLogic(true), "redstone_accumulator", TAB);
    public static final AeroMore.RedstoneLogic REDSTONE_INDUCTOR = named(new AeroMore.RedstoneLogic(false), "redstone_inductor", TAB);
    public static final AeroMore.Absorber ABSORBER = named(new AeroMore.Absorber(), "absorber", TAB);
    public static final AeroMore.Handle IRON_HANDLE = named(new AeroMore.Handle(false), "iron_handle", TAB);
    public static final AeroMore.Handle COPPER_HANDLE = named(new AeroMore.Handle(true), "copper_handle", TAB);
    public static final AeroMore.EnvelopeShaft ENVELOPE_SHAFT = named(new AeroMore.EnvelopeShaft(), "envelope_encased_shaft", TAB);
    public static final AeroMore.Pearlescent PEARLESCENT_LEVITITE = named(new AeroMore.Pearlescent(), "pearlescent_levitite", TAB);
    public static final AeroMore.MountedCannon MOUNTED_CANNON = named(new AeroMore.MountedCannon(), "mounted_potato_cannon", TAB);
    public static final Block SYMMETRIC_SAIL = named(new AeroMore.Sail(), "white_symmetric_sail", TAB);
    public static final AeroFinish.TorsionSpring TORSION_SPRING = named(new AeroFinish.TorsionSpring(), "torsion_spring", TAB);
    public static final Block TORSION_COIL = named(new AeroBlocks.RenderPart(), "torsion_spring_coil", null);
    public static final AeroFinish.Typewriter LINKED_TYPEWRITER = named(new AeroFinish.Typewriter(), "linked_typewriter", TAB);
    /** render-only: one typewriter key / the space bar (the TESR presses them while you type) */
    public static final Block TYPEWRITER_KEY = named(new AeroBlocks.RenderPart(), "linked_typewriter_key", null);
    public static final Block TYPEWRITER_SPACE = named(new AeroBlocks.RenderPart(), "linked_typewriter_space", null);
    public static final AeroFinish.Receiver DIRECTIONAL_RECEIVER = named(new AeroFinish.Receiver(false), "directional_linked_receiver", TAB);
    public static final AeroFinish.Receiver MODULATING_RECEIVER = named(new AeroFinish.Receiver(true), "modulating_linked_receiver", TAB);
    public static final AeroLinkage.PneumaticHead PNEUMATIC_HEAD = named(new AeroLinkage.PneumaticHead(), "pneumatic_connection_head", TAB);
    public static final AeroLinkage.Regulator PNEUMATIC_REGULATOR = named(new AeroLinkage.Regulator(), "pneumatic_regulator", TAB);
    public static final AeroLinkage.JointHead UNIVERSAL_JOINT = named(new AeroLinkage.JointHead(), "universal_joint_head", TAB);
    public static final AeroLinkage.Converter KINETIC_CONVERTER = named(new AeroLinkage.Converter(), "kinetic_conversion_bearing", TAB);
    public static final Block TL_ROD = named(new AeroBlocks.RenderPart(), "pneumatic_rod_part", null);
    public static final Block TL_CREATIVE_ROD = named(new AeroBlocks.RenderPart(), "creative_pneumatic_rod_part", null);
    public static final Block TL_JOINT_LINK = named(new AeroBlocks.RenderPart(), "universal_joint_link_part", null);
    /** upstream's rod pieces: hinge sleeve in a pneumatic head, the thin stretched core, joint sleeve + spinning yoke, andesite middle link */
    public static final Block TL_ROD_SLEEVE = named(new AeroBlocks.RenderPart(), "pneumatic_rod_sleeve_part", null);
    public static final Block TL_THIN_CORE = named(new AeroBlocks.RenderPart(), "linkage_thin_core_part", null);
    public static final Block TL_JOINT_SLEEVE = named(new AeroBlocks.RenderPart(), "universal_joint_sleeve_part", null);
    public static final Block TL_JOINT_YOKE = named(new AeroBlocks.RenderPart(), "universal_joint_yoke_part", null);
    public static final Block TL_ANDESITE_LINK = named(new AeroBlocks.RenderPart(), "andesite_joint_link_part", null);
    public static final Item PNEUMATIC_ROD = new AeroLinkage.Rod(AeroLinkage.ROD_PNEUMATIC).setRegistryName("create", "pneumatic_rod").setUnlocalizedName("create.pneumatic_rod").setCreativeTab(TAB);
    public static final Item CREATIVE_PNEUMATIC_ROD = new AeroLinkage.Rod(AeroLinkage.ROD_CREATIVE).setRegistryName("create", "creative_pneumatic_rod").setUnlocalizedName("create.creative_pneumatic_rod").setCreativeTab(TAB);
    public static final Item BRASS_JOINT_ROD = new AeroLinkage.Rod(AeroLinkage.ROD_BRASS).setRegistryName("create", "brass_universal_joint_rod").setUnlocalizedName("create.brass_universal_joint_rod").setCreativeTab(TAB);
    public static final Item ANDESITE_JOINT_ROD = new AeroLinkage.Rod(AeroLinkage.ROD_ANDESITE).setRegistryName("create", "andesite_universal_joint_rod").setUnlocalizedName("create.andesite_universal_joint_rod").setCreativeTab(TAB);
    public static final net.minecraft.block.BlockColored DYED_SAIL = named(new net.minecraft.block.BlockColored(Material.CLOTH) {
        { this.setHardness(0.8F); this.setSoundType(net.minecraft.block.SoundType.CLOTH); }
    }, "dyed_symmetric_sail", TAB);
    public static final Item AVIATOR_GOGGLES = new AeroMore.Goggles().setRegistryName("create", "aviator_goggles").setUnlocalizedName("create.aviator_goggles").setCreativeTab(TAB);
    public static final Item ENGINE_ASSEMBLY = new AeroMore.Part().setRegistryName("create", "engine_assembly").setUnlocalizedName("create.engine_assembly").setCreativeTab(TAB);
    public static final Item GYRO_MECHANISM = new AeroMore.Part().setRegistryName("create", "gyro_mechanism").setUnlocalizedName("create.gyro_mechanism").setCreativeTab(TAB);
    public static final Item TIRE = new AeroParts.Tire().setRegistryName("create", "tire").setUnlocalizedName("create.tire").setCreativeTab(TAB);
    public static final Item HONEY_GLUE = new AeroJoints.HoneyGlue().setRegistryName("create", "honey_glue").setUnlocalizedName("create.honey_glue").setCreativeTab(TAB);
    public static final Item MERGING_GLUE = new AeroJoints.MergingGlue().setRegistryName("create", "merging_glue").setUnlocalizedName("create.merging_glue").setCreativeTab(TAB);
    public static final Item PHYSICS_STAFF = new AeroParts.PhysicsStaff().setRegistryName("create", "physics_staff").setUnlocalizedName("create.physics_staff").setCreativeTab(TAB);

    // Create: Linear Bearing port (Apache-2.0) + our own Mechanical Cylinder
    public static final AeroLinear.Bearing LINEAR_BEARING = named(new AeroLinear.Bearing(), "linear_bearing", TAB);
    public static final AeroLinear.Casing LINEAR_CASING = named(new AeroLinear.Casing(), "linear_casing", TAB);
    public static final AeroLinear.Carriage LINEAR_MOVING = named(new AeroLinear.Carriage(), "linear_moving", null);
    public static final AeroLinear.MagneticPort MAGNETIC_PORT = named(new AeroLinear.MagneticPort(), "magnetic_port", TAB);
    public static final AeroLinear.TorsionalAnchor TORSIONAL_ANCHOR = named(new AeroLinear.TorsionalAnchor(), "torsional_anchor", TAB);
    public static final AeroLinear.AndesiteLamp ANDESITE_LAMP = named(new AeroLinear.AndesiteLamp(false), "andesite_lamp", TAB);
    public static final AeroLinear.AndesiteLamp ANDESITE_LAMP_INVERTED = named(new AeroLinear.AndesiteLamp(true), "andesite_lamp_inverted", null);
    public static final AeroLinear.RedstoneConverter REDSTONE_CONVERTER = named(new AeroLinear.RedstoneConverter(), "redstone_converter", TAB);
    public static final AeroLinear.GyroGearbox GYROSCOPIC_GEARBOX = named(new AeroLinear.GyroGearbox(), "gyroscopic_gearbox", TAB);
    public static final AeroLinear.SlipperyCopycat SLIPPERY_COPYCAT = new AeroLinear.SlipperyCopycat();
    public static final AeroLinear.BubbleGum BUBBLE_GUM_BLOCK = named(new AeroLinear.BubbleGum(), "bubble_gum_block", TAB);
    public static final AeroLinear.Cylinder MECHANICAL_CYLINDER = named(new AeroLinear.Cylinder(), "mechanical_cylinder", TAB);
    public static final AeroLinear.CylinderHead CYLINDER_HEAD = named(new AeroLinear.CylinderHead(), "mechanical_cylinder_head", null);
    public static final Block CYLINDER_ROD = named(new AeroBlocks.RenderPart(), "mechanical_cylinder_rod", null);

    static final List<Item> ITEMS = new ArrayList<>();

    private static <T extends Block> T named(T b, String name, @Nullable CreativeTabs tab) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(tab);
        return b;
    }

    static void registerBlocks(RegistryEvent.Register<Block> event) {
        AeroShips.install();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(AeroShips.class);
        event.getRegistry().registerAll(PHYSICS_ASSEMBLER, ANDESITE_PROPELLER, HOT_AIR_BURNER, ENVELOPE, LEVITITE, PHYSICS_HELM, PROPELLER_BLADES,
                WOODEN_PROPELLER, SMART_PROPELLER, PROPELLER_BEARING, GYRO_BEARING, STEAM_VENT, ROPE_WINCH, ROPE_CONNECTOR,
                ALTITUDE_SENSOR, VELOCITY_SENSOR, TILT_SENSOR, WHEEL_MOUNT, WOODEN_BLADES, SMART_BLADES, WINCH_DRUM, WHEEL_TIRE,
                SWIVEL_BEARING, SWIVEL_PLATE, SPRING, DOCKING_CONNECTOR, REDSTONE_MAGNET, PILOT_LINK, NAVIGATION_TABLE, OPTICAL_SENSOR, GIMBAL_SENSOR,
                AUGER_SHAFT, AUGER_BLADES, ANALOG_TRANSMISSION, DIRECTIONAL_GEARSHIFT, REDSTONE_ACCUMULATOR, REDSTONE_INDUCTOR, ABSORBER,
                IRON_HANDLE, COPPER_HANDLE, ENVELOPE_SHAFT, PEARLESCENT_LEVITITE, MOUNTED_CANNON, SYMMETRIC_SAIL, HELM_WHEEL,
                TORSION_SPRING, TORSION_COIL, LINKED_TYPEWRITER, TYPEWRITER_KEY, TYPEWRITER_SPACE, DIRECTIONAL_RECEIVER, MODULATING_RECEIVER,
                PNEUMATIC_HEAD, PNEUMATIC_REGULATOR, UNIVERSAL_JOINT, KINETIC_CONVERTER, TL_ROD, TL_CREATIVE_ROD, TL_JOINT_LINK,
                TL_ROD_SLEEVE, TL_THIN_CORE, TL_JOINT_SLEEVE, TL_JOINT_YOKE, TL_ANDESITE_LINK, DYED_SAIL,
                LINEAR_BEARING, LINEAR_CASING, LINEAR_MOVING, MAGNETIC_PORT, TORSIONAL_ANCHOR, ANDESITE_LAMP, ANDESITE_LAMP_INVERTED,
                REDSTONE_CONVERTER, GYROSCOPIC_GEARBOX, SLIPPERY_COPYCAT, BUBBLE_GUM_BLOCK, MECHANICAL_CYLINDER, CYLINDER_HEAD, CYLINDER_ROD);
        te(AeroLinear.CasingTE.class, "aero_linear_casing");
        te(AeroLinear.PlateTE.class, "aero_linear_plate");
        te(AeroLinear.CylinderTE.class, "aero_mechanical_cylinder");
        te(AeroLinear.PortTE.class, "aero_magnetic_port");
        te(AeroLinear.AnchorTE.class, "aero_torsional_anchor");
        te(AeroLinear.ConverterTE.class, "aero_redstone_converter");
        te(AeroLinear.GyroTE.class, "aero_gyroscopic_gearbox");
        te(AeroLinkage.HeadTE.class, "tl_pneumatic_head");
        te(AeroLinkage.RegulatorTE.class, "tl_pneumatic_regulator");
        te(AeroLinkage.JointTE.class, "tl_universal_joint");
        te(AeroLinkage.ConverterTE.class, "tl_kinetic_converter");
        te(AeroFinish.SpringTE.class, "aero_torsion_spring");
        te(AeroFinish.TypewriterTE.class, "aero_linked_typewriter");
        te(AeroFinish.ReceiverTE.class, "aero_linked_receiver");
        te(AeroMore.TransmissionTE.class, "aero_transmission");
        te(AeroMore.LogicTE.class, "aero_redstone_logic");
        te(AeroMore.AbsorberTE.class, "aero_absorber");
        te(AeroMore.CannonTE.class, "aero_mounted_cannon");
        te(AeroJoints.SwivelTE.class, "aero_swivel_bearing");
        te(AeroJoints.PlateTE.class, "aero_swivel_plate");
        te(AeroJoints.SpringTE.class, "aero_spring");
        te(AeroJoints.DockTE.class, "aero_docking_connector");
        te(AeroJoints.MagnetTE.class, "aero_ship_magnet");
        te(AeroParts.PropBearingTE.class, "aero_propeller_bearing");
        te(AeroParts.VentTE.class, "aero_steam_vent");
        te(AeroParts.WinchTE.class, "aero_rope_winch");
        te(AeroParts.ConnectorTE.class, "aero_rope_connector");
        te(AeroParts.SensorTE.class, "aero_sensor");
        te(AeroParts.WheelTE.class, "aero_wheel_mount");
        te(AeroBlocks.AssemblerTE.class, "aero_physics_assembler");
        te(AeroBlocks.PropellerTE.class, "aero_propeller");
        te(AeroBlocks.BurnerTE.class, "aero_hot_air_burner");
        te(AeroBlocks.HelmTE.class, "aero_physics_helm");
    }

    private static void te(Class<? extends TileEntity> c, String name) { GameRegistry.registerTileEntity(c, new ResourceLocation("create", name)); }

    static void registerItems(RegistryEvent.Register<Item> event) {
        for (Block b : new Block[]{PHYSICS_ASSEMBLER, ANDESITE_PROPELLER, HOT_AIR_BURNER, LEVITITE, PHYSICS_HELM,
                WOODEN_PROPELLER, SMART_PROPELLER, PROPELLER_BEARING, GYRO_BEARING, STEAM_VENT, ROPE_WINCH, ROPE_CONNECTOR,
                ALTITUDE_SENSOR, VELOCITY_SENSOR, TILT_SENSOR, WHEEL_MOUNT, SWIVEL_BEARING, SPRING, DOCKING_CONNECTOR, REDSTONE_MAGNET,
                PILOT_LINK, NAVIGATION_TABLE, OPTICAL_SENSOR, GIMBAL_SENSOR, AUGER_SHAFT, ANALOG_TRANSMISSION, DIRECTIONAL_GEARSHIFT,
                REDSTONE_ACCUMULATOR, REDSTONE_INDUCTOR, ABSORBER, IRON_HANDLE, COPPER_HANDLE, ENVELOPE_SHAFT, PEARLESCENT_LEVITITE,
                MOUNTED_CANNON, SYMMETRIC_SAIL, TORSION_SPRING, LINKED_TYPEWRITER, DIRECTIONAL_RECEIVER, MODULATING_RECEIVER,
                PNEUMATIC_HEAD, PNEUMATIC_REGULATOR, UNIVERSAL_JOINT, KINETIC_CONVERTER,
                LINEAR_BEARING, LINEAR_CASING, MAGNETIC_PORT, TORSIONAL_ANCHOR, ANDESITE_LAMP, REDSTONE_CONVERTER, GYROSCOPIC_GEARBOX,
                SLIPPERY_COPYCAT, BUBBLE_GUM_BLOCK, MECHANICAL_CYLINDER})
            ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        ITEMS.add(AVIATOR_GOGGLES);
        ITEMS.add(PNEUMATIC_ROD);
        ITEMS.add(CREATIVE_PNEUMATIC_ROD);
        ITEMS.add(BRASS_JOINT_ROD);
        ITEMS.add(ANDESITE_JOINT_ROD);
        ITEMS.add(ENGINE_ASSEMBLY);
        ITEMS.add(GYRO_MECHANISM);
        ITEMS.add(PHYSICS_STAFF);
        ITEMS.add(TIRE);
        ITEMS.add(HONEY_GLUE);
        ITEMS.add(MERGING_GLUE);
        ITEMS.add(new ItemCloth(ENVELOPE).setRegistryName(ENVELOPE.getRegistryName()));
        ITEMS.add(new ItemCloth(DYED_SAIL).setRegistryName(DYED_SAIL.getRegistryName()));
        for (Item i : ITEMS) event.getRegistry().register(i);
        BlockDictionary.registerOre("create:wrenchPickup", PHYSICS_ASSEMBLER, true);
        BlockDictionary.registerOre("create:wrenchPickup", ANDESITE_PROPELLER, true);
        BlockDictionary.registerOre("create:wrenchPickup", HOT_AIR_BURNER, true);
        BlockDictionary.registerOre("create:wrenchPickup", PHYSICS_HELM, true);
        for (Block b : new Block[]{WOODEN_PROPELLER, SMART_PROPELLER, PROPELLER_BEARING, GYRO_BEARING, STEAM_VENT, ROPE_WINCH,
                ROPE_CONNECTOR, ALTITUDE_SENSOR, VELOCITY_SENSOR, TILT_SENSOR, WHEEL_MOUNT, SWIVEL_BEARING, SPRING, DOCKING_CONNECTOR,
                REDSTONE_MAGNET, PILOT_LINK, NAVIGATION_TABLE, OPTICAL_SENSOR, GIMBAL_SENSOR, AUGER_SHAFT, ANALOG_TRANSMISSION,
                DIRECTIONAL_GEARSHIFT, REDSTONE_ACCUMULATOR, REDSTONE_INDUCTOR, IRON_HANDLE, COPPER_HANDLE, MOUNTED_CANNON,
                TORSION_SPRING, LINKED_TYPEWRITER, DIRECTIONAL_RECEIVER, MODULATING_RECEIVER, PNEUMATIC_HEAD, PNEUMATIC_REGULATOR, UNIVERSAL_JOINT,
                LINEAR_BEARING, LINEAR_CASING, MAGNETIC_PORT, TORSIONAL_ANCHOR, ANDESITE_LAMP, ANDESITE_LAMP_INVERTED, REDSTONE_CONVERTER,
                GYROSCOPIC_GEARBOX, MECHANICAL_CYLINDER})
            BlockDictionary.registerOre("create:wrenchPickup", b, true);
        BlockDictionary.registerOre("create:sail", SYMMETRIC_SAIL, true);
        BlockDictionary.registerOre("create:sail", DYED_SAIL, true);
    }

    static void stress(RegisterStressValuesEvent event) {
        event.registerStress(ANDESITE_PROPELLER, 2.0F);
        event.registerStress(WOODEN_PROPELLER, 1.0F);
        event.registerStress(SMART_PROPELLER, 3.0F);
        event.registerStress(PROPELLER_BEARING, 4.0F);
        event.registerStress(GYRO_BEARING, 6.0F);
        event.registerStress(ROPE_WINCH, 4.0F);
        event.registerStress(WHEEL_MOUNT, 2.0F);
        event.registerStress(SWIVEL_BEARING, 4.0F);
        event.registerStress(AUGER_SHAFT, 2.0F);
        event.registerCapacity(TORSION_SPRING, 16.0F);
        event.registerStress(PNEUMATIC_REGULATOR, 2.0F);
        event.registerCapacity(UNIVERSAL_JOINT, 64.0F);
        event.registerCapacity(KINETIC_CONVERTER, 64.0F);
        event.registerStress(MECHANICAL_CYLINDER, 4.0F);
        event.registerStress(REDSTONE_CONVERTER, 0.0F);
        event.registerCapacity(GYROSCOPIC_GEARBOX, 8192.0F);
        event.registerCapacity(TORSIONAL_ANCHOR, 32.0F);
        event.registerCapacity(MAGNETIC_PORT, 16.0F);
    }

    static void entities(RegistryEvent.Register<net.minecraftforge.fml.common.registry.EntityEntry> event) {
        event.getRegistry().register(net.minecraftforge.fml.common.registry.EntityEntryBuilder.create().entity(AeroJoints.HoneyGlueEntity.class)
                .id("create:honey_glue", 70).name("create.honey_glue").tracker(96, 40, false).build());
    }

    public static void commands(net.minecraftforge.fml.common.event.FMLServerStartingEvent event) {
        event.registerServerCommand(new AeroCommand());
    }

    /**
     * /aeroships - lists the loaded ships (name, where they are, mass); /aeroships tp <n> takes you to one.
     * (VS's own /vs list-ships needs javax.inject, which Cleanroom does not ship.)
     */
    public static class AeroCommand extends net.minecraft.command.CommandBase {
        @Override
        public String getName() { return "aeroships"; }

        @Override
        public String getUsage(net.minecraft.command.ICommandSender s) { return "/aeroships [tp <n> | look <n> [angle] [dist] | anchor <n> | hub <n> | pilot <n> <keys> [ticks] | use|break <x> <y> <z>]"; }

        @Override
        public int getRequiredPermissionLevel() { return 2; }

        @Override
        public void execute(net.minecraft.server.MinecraftServer server, net.minecraft.command.ICommandSender sender, String[] args) throws net.minecraft.command.CommandException {
            World w = sender.getEntityWorld();
            List<PhysicsObject> ships = new ArrayList<>();
            Iterable<PhysicsObject> all = ValkyrienUtils.getPhysosLoadedInWorld(w);
            if (all != null) for (PhysicsObject o : all) ships.add(o);
            if (args.length >= 4 && ("use".equals(args[0]) || "break".equals(args[0]))) {
                // right-click whatever ship (or world) block is at these WORLD coordinates, with the held item: for
                // scripted tests and for blocks the cursor cannot reach
                net.minecraft.entity.player.EntityPlayerMP p = getCommandSenderAsPlayer(sender);
                org.joml.Vector3d at = new org.joml.Vector3d(parseDouble(args[1]), parseDouble(args[2]), parseDouble(args[3]));
                BlockPos hit = new BlockPos(at.x, at.y, at.z);
                for (PhysicsObject o : ships) {
                    org.joml.Vector3d l = new org.joml.Vector3d(at);
                    o.getShipTransformationManager().getCurrentTickTransform().transformPosition(l, valkyrienwarfare.api.TransformType.GLOBAL_TO_SUBSPACE);
                    BlockPos lp = new BlockPos(l.x, l.y, l.z);
                    if (!w.isAirBlock(lp) && ship(w, lp) == o) { hit = lp; break; }
                }
                net.minecraft.block.state.IBlockState st = w.getBlockState(hit);
                if ("break".equals(args[0])) {
                    w.destroyBlock(hit, false);
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString("broke " + st.getBlock().getRegistryName() + " at " + hit));
                    return;
                }
                boolean done = st.getBlock().onBlockActivated(w, hit, st, p, net.minecraft.util.EnumHand.MAIN_HAND, net.minecraft.util.EnumFacing.UP, 0.5F, 1F, 0.5F);
                if (!done && !p.getHeldItemMainhand().isEmpty())
                    p.getHeldItemMainhand().onItemUse(p, w, hit, net.minecraft.util.EnumHand.MAIN_HAND, net.minecraft.util.EnumFacing.UP, 0.5F, 1F, 0.5F);
                sender.sendMessage(new net.minecraft.util.text.TextComponentString("used " + st.getBlock().getRegistryName() + " at " + hit + (done ? "" : " (item)")));
                return;
            }
            if (args.length >= 2 && ("anchor".equals(args[0]) || "look".equals(args[0]) || "hub".equals(args[0]) || "pilot".equals(args[0]))) {
                PhysicsObject o = ships.get(parseInt(args[1], 1, ships.size()) - 1);
                if ("pilot".equals(args[0])) {                        // pilot <n> <w s a d up down boost ...> [ticks]
                    int keys = 0, ticks = 40;
                    for (int i = 2; i < args.length; i++) {
                        String k = args[i].toLowerCase(java.util.Locale.ROOT);
                        if (k.matches("\\d+")) ticks = Integer.parseInt(k);
                        else keys |= "w".equals(k) ? FORWARD : "s".equals(k) ? BACK : "a".equals(k) ? LEFT : "d".equals(k) ? RIGHT
                                : "up".equals(k) ? UP : "down".equals(k) ? DOWN : "boost".equals(k) ? SPRINT : 0;
                    }
                    COMMAND_PILOTS.put(o.getUuid(), new long[]{w.getTotalWorldTime() + ticks, keys});
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(o.getName() + ": keys " + keys + " for " + ticks + " ticks"));
                    return;
                }
                if ("hub".equals(args[1]) || "hub".equals(args[0])) {
                    AeroForces.Hub h = AeroForces.hub(o);
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(h == null ? "no force hub (no assembler / joint block ticking)"
                            : "hub owner " + h.owner + ", " + h.sources.length + " sources, throttle " + String.format("%.2f", h.throttle) + ", physics calls " + h.calls));
                    return;
                }
                if ("anchor".equals(args[0])) {
                    o.setPhysicsEnabled(!o.isPhysicsEnabled());
                    for (TileEntity te : AeroShips.shipTiles(o))                   // the assembler keeps this choice
                        if (te instanceof AeroBlocks.AssemblerTE) { ((AeroBlocks.AssemblerTE) te).wantPhysics = o.isPhysicsEnabled(); ((AeroBlocks.AssemblerTE) te).sync(); }
                    sender.sendMessage(new net.minecraft.util.text.TextComponentString(o.getName() + (o.isPhysicsEnabled() ? " flies" : " anchored")));
                } else {                                                  // a camera spot 12 blocks out, looking at it
                    org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform t = o.getShipTransformationManager().getCurrentTickTransform();
                    double a = args.length >= 3 ? Math.toRadians(parseDouble(args[2])) : 0.7, d = args.length >= 4 ? parseDouble(args[3]) : 12;
                    double x = t.getPosX() + Math.sin(a) * d, z = t.getPosZ() + Math.cos(a) * d, y = t.getPosY() + d * 0.4;
                    net.minecraft.entity.player.EntityPlayerMP p = getCommandSenderAsPlayer(sender);
                    float yaw = (float) Math.toDegrees(Math.atan2(-(t.getPosX() - x), t.getPosZ() - z));
                    float pitch = (float) Math.toDegrees(Math.atan2(y - t.getPosY(), d));
                    if (p.capabilities.isCreativeMode) { p.capabilities.isFlying = true; p.sendPlayerAbilities(); }
                    p.connection.setPlayerLocation(x, y, z, yaw, pitch);
                }
                return;
            }
            if (args.length >= 2 && "tp".equals(args[0])) {
                int i = parseInt(args[1], 1, ships.size()) - 1;
                org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform t = ships.get(i).getShipTransformationManager().getCurrentTickTransform();
                net.minecraft.entity.Entity e = getCommandSenderAsPlayer(sender);
                e.setPositionAndUpdate(t.getPosX(), t.getPosY() + 3, t.getPosZ());
                return;
            }
            sender.sendMessage(new net.minecraft.util.text.TextComponentString(ships.size() + " ships loaded"));
            for (int i = 0; i < ships.size(); i++) {
                PhysicsObject o = ships.get(i);
                org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform t = o.getShipTransformationManager().getCurrentTickTransform();
                sender.sendMessage(new net.minecraft.util.text.TextComponentString(String.format("%d: %s at %.1f %.1f %.1f, %.0f kg%s", i + 1, o.getName(),
                        t.getPosX(), t.getPosY(), t.getPosZ(), o.getInertiaData().getGameTickMass(), o.isPhysicsEnabled() ? "" : " (anchored)")));
            }
        }
    }

    // ------------------------------------------------------------------ VS mass table
    /**
     * VS weighs a block by its Material: Material.IRON = HEAVY = 8000 kg, so a ship with a few shafts and cogs would
     * weigh more than a house. Create's machines get LIGHT (1000 kg); envelopes NONE (cloth is carried by the gas).
     * A player's own VS "blockMass" config entries are left alone. VS rebuilds this table only when its config is
     * edited in game.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void tuneMasses() {
        try {
            Class<?> details = Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails");
            Field f = details.getDeclaredField("blockToMass");
            f.setAccessible(true);
            Map<Block, Object> map = (Map<Block, Object>) f.get(null);
            Class<? extends Enum> mass = (Class<? extends Enum>) Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails$Mass");
            Object none = Enum.valueOf(mass, "NONE"), light = Enum.valueOf(mass, "LIGHT");
            int n = 0;
            for (Block b : ForgeRegistries.BLOCKS) {
                if (!"create".equals(b.getRegistryName().getResourceDomain()) || map.containsKey(b)) continue;
                Material m = b.getDefaultState().getMaterial();
                if (b == ENVELOPE) { map.put(b, none); n++; }
                else if (Cfg.lightCreateMachines && (m == Material.IRON || m == Material.ANVIL)) { map.put(b, light); n++; }
            }
            LogManager.getLogger("create").info("Create Aeronautics port: tuned the VS mass of {} Create blocks", n);
        } catch (Throwable t) {
            LogManager.getLogger("create").warn("Create Aeronautics port: could not tune VS block masses", t);
        }
    }

    // ------------------------------------------------------------------ ships + helm state
    @Nullable
    public static PhysicsObject ship(World world, BlockPos pos) {
        Optional<PhysicsObject> o = ValkyrienUtils.getPhysoManagingBlock(world, pos);
        return o == null ? null : o.orElse(null);
    }

    /** ship id -> {world tick the helm last reported, pilot keys (VS PilotControls bits)} */
    private static final Map<UUID, long[]> HELMS = new ConcurrentHashMap<>();

    static final int UP = 1, DOWN = 2, FORWARD = 4, BACK = 8, LEFT = 16, RIGHT = 32, SPRINT = 64;

    static void reportHelm(PhysicsObject ship, long tick, int keys) {
        HELMS.put(ship.getUuid(), new long[]{tick, keys});
    }

    /** /aeroships pilot: ship id -> {last tick, keys} - a pilot from a command (command blocks, scripts, tests) */
    static final Map<UUID, long[]> COMMAND_PILOTS = new ConcurrentHashMap<>();

    /** keys of the piloted helm on this ship, or -1 when nobody is steering it */
    static int helmKeys(@Nullable PhysicsObject ship, long tick) {
        if (ship == null) return -1;
        long[] c = COMMAND_PILOTS.get(ship.getUuid());
        if (c != null && tick <= c[0]) return (int) c[1];
        long[] h = HELMS.get(ship.getUuid());
        return h == null || tick - h[0] > 10 ? -1 : (int) h[1];
    }
}
