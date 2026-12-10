/*
 * Create Propulsion port for Create: Aerodyne Propulsion (1.12.2, Valkyrien Skies 1).
 * Ported from Create Propulsion (MIT, (c) 2025 Sergey Feduk / Propulsion Team) and, for the vector / RCS / solid fuel
 * thrusters, Create Propulsion: Simulated (Propulsion Team, code GPL-3.0-or-later, art CC BY-NC-SA 4.0). The parts
 * derived from the Simulated code are GPL-3.0-or-later. Licences + credits: META-INF/propulsion/.
 */
package nl.melonstudios.create.aerodyne;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemCloth;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.event.RegisterStressValuesEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** blocks, items, sounds and config of the Create Propulsion port (registry names createaerodyne:prop_*) */
public final class PropContent {
    private PropContent() { }

    @Config(modid = CreateAerodyne.MODID, name = "create_aerodyne_propulsion")
    public static final class Cfg {
        @Config.Comment("Thruster thrust at redstone 15, newtons (Propulsion's 600 kN was tuned for VS2 masses; a VS1 stone block weighs 1000 kg)")
        public static double thrusterThrust = 60000;
        @Config.Comment("Thruster fuel use at full power, mB per tick (divided by the fuel's quality, see create_aerodyne.cfg fuels)")
        public static double thrusterFuelPerTick = 1.0;
        @Config.Comment("Creative Thruster thrust steps, kN (right-click cycles)")
        public static int[] creativeSteps = {10, 25, 50, 100, 200, 400, 800, 1600};
        @Config.Comment("Ion Thruster thrust at redstone 15, newtons")
        public static double ionThrust = 20000;
        @Config.Comment("Ion Thruster Forge Energy per tick at full power")
        public static int ionFePerTick = 2048;
        @Config.Comment("Vector Thruster thrust at full power, newtons, and its max nozzle angle, degrees")
        public static double vectorThrust = 50000;
        public static double vectorMaxAngle = 22.5;
        @Config.Comment("Solid Fuel Thruster thrust while burning, newtons; burn ticks = furnace burn time x this")
        public static double solidThrust = 120000;
        public static double solidBurnFactor = 0.25;
        @Config.Comment("RCS thrust per nozzle, newtons (no fuel)")
        public static double rcsThrust = 8000;
        @Config.Comment("Blocks behind a thruster that are checked for obstruction (each solid one costs 1/n of the thrust)")
        public static int obstructionLength = 4;
        @Config.Comment("Thrusters set mobs / players in their exhaust on fire")
        public static boolean thrusterDamage = true;
        @Config.Comment("Redstone Magnet: force between two full-power magnets 1 block apart, newtons (falls off with distance^4)")
        public static double magnetStrength = 120000;
        @Config.Comment("Redstone Magnet range, blocks")
        public static double magnetRange = 16;
        @Config.Comment("Optical Sensor max range / Inline Optical Sensor range, blocks")
        public static int opticalMaxRange = 32;
        public static int inlineRange = 16;
        @Config.Comment("Tilt Adapter angle at redstone 15, degrees")
        public static double tiltMaxAngle = 90;
        @Config.Comment("Hot Air Pump: RPM at which it blows at full output")
        public static double pumpFullRpm = 64;
        @Config.Comment("Stirling Engine output speed, RPM, and stress capacity (su per RPM)")
        public static int stirlingRpm = 32;
        @Config.Comment("Reaction Wheel: damping torque at 256 RPM, newton-metres per rad/s of ship spin about its axis")
        public static double reactionWheelTorque = 400000;
        @Config.Comment("Liquid Burner fuel use, mB per tick")
        public static double liquidBurnerFuelPerTick = 0.5;
    }

    // ------------------------------------------------------------------ blocks
    public static final PropBlocks.Thruster THRUSTER = named(new PropBlocks.Thruster(EngineTE.Kind.THRUSTER), "prop_thruster");
    public static final PropBlocks.Thruster CREATIVE_THRUSTER = named(new PropBlocks.Thruster(EngineTE.Kind.CREATIVE_THRUSTER), "prop_creative_thruster");
    public static final PropBlocks.Thruster ION_THRUSTER = named(new PropBlocks.Thruster(EngineTE.Kind.ION_THRUSTER), "prop_ion_thruster");
    public static final PropBlocks.Thruster VECTOR_THRUSTER = named(new PropBlocks.Thruster(EngineTE.Kind.VECTOR_THRUSTER), "prop_vector_thruster");
    public static final PropBlocks.Thruster SOLID_THRUSTER = named(new PropBlocks.Thruster(EngineTE.Kind.SOLID_THRUSTER), "prop_solid_fuel_thruster");
    public static final PropBlocks.Thruster SINGLE_RCS = named(new PropBlocks.Thruster(EngineTE.Kind.RCS_THRUSTER), "prop_single_rcs_thruster");
    public static final PropBlocks.Thruster RCS = named(new PropBlocks.Thruster(EngineTE.Kind.RCS_THRUSTER), "prop_rcs_thruster");
    public static final PropBlocks.Magnet MAGNET = named(new PropBlocks.Magnet(), "prop_redstone_magnet");
    public static final PropBlocks.Optical OPTICAL = named(new PropBlocks.Optical(false), "prop_optical_sensor");
    public static final PropBlocks.Optical INLINE_OPTICAL = named(new PropBlocks.Optical(true), "prop_inline_optical_sensor");
    public static final PropBlocks.HotAirBurner HOT_AIR_BURNER = named(new PropBlocks.HotAirBurner(), "prop_hot_air_burner");
    public static final PropBlocks.HotAirPump HOT_AIR_PUMP = named(new PropBlocks.HotAirPump(), "prop_hot_air_pump");
    public static final PropBlocks.Envelope ENVELOPE = named(new PropBlocks.Envelope(), "prop_envelope");
    public static final PropBlocks.EnvelopedShaft ENVELOPED_SHAFT = named(new PropBlocks.EnvelopedShaft(), "prop_enveloped_shaft");
    public static final PropBlocks.TiltAdapter TILT_ADAPTER = named(new PropBlocks.TiltAdapter(), "prop_tilt_adapter");
    public static final PropBlocks.Wing WING = named(new PropBlocks.Wing(false), "prop_wing");
    public static final PropBlocks.Wing TEMPERED_WING = named(new PropBlocks.Wing(true), "prop_tempered_wing");
    public static final PropBlocks.Burner LIQUID_BURNER = named(new PropBlocks.Burner(true), "prop_liquid_burner");
    public static final PropBlocks.Burner SOLID_BURNER = named(new PropBlocks.Burner(false), "prop_solid_burner");
    public static final PropBlocks.Stirling STIRLING = named(new PropBlocks.Stirling(), "prop_stirling_engine");
    public static final PropBlocks.ReactionWheel REACTION_WHEEL = named(new PropBlocks.ReactionWheel(), "prop_reaction_wheel");
    public static final PropBlocks.Lodestone LODESTONE_TRACKER = named(new PropBlocks.Lodestone(), "prop_lodestone_tracker");

    public static final Item OPTICAL_LENS = new Item().setRegistryName(CreateAerodyne.MODID, "prop_optical_lens")
            .setUnlocalizedName(CreateAerodyne.MODID + ".prop_optical_lens").setCreativeTab(AdContent.TAB);

    static final List<Block> BLOCKS = new ArrayList<>();
    public static final List<Item> ITEMS = new ArrayList<>();

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName(CreateAerodyne.MODID, name);
        b.setUnlocalizedName(CreateAerodyne.MODID + "." + name);
        b.setCreativeTab(AdContent.TAB);
        return b;
    }

    static void registerBlocks(RegistryEvent.Register<Block> event) {
        BLOCKS.addAll(Arrays.asList(THRUSTER, CREATIVE_THRUSTER, ION_THRUSTER, VECTOR_THRUSTER, SOLID_THRUSTER, SINGLE_RCS, RCS,
                MAGNET, OPTICAL, INLINE_OPTICAL, HOT_AIR_BURNER, HOT_AIR_PUMP, ENVELOPE, ENVELOPED_SHAFT, TILT_ADAPTER, WING,
                TEMPERED_WING, LIQUID_BURNER, SOLID_BURNER, STIRLING, REACTION_WHEEL, LODESTONE_TRACKER));
        for (Block b : BLOCKS) event.getRegistry().register(b);
        te(PropTiles.ThrusterTE.class, "prop_thruster");
        te(PropTiles.MagnetTE.class, "prop_magnet");
        te(PropTiles.OpticalTE.class, "prop_optical");
        te(nl.melonstudios.create.aeronautics.PropHotAirPumpTE.class, "prop_hot_air_pump");
        te(PropTiles.TiltTE.class, "prop_tilt_adapter");
        te(PropTiles.BurnerTE.class, "prop_burner");
        te(PropTiles.StirlingTE.class, "prop_stirling");
        te(PropTiles.WheelTE.class, "prop_reaction_wheel");
        te(PropTiles.LodestoneTE.class, "prop_lodestone_tracker");
    }

    private static void te(Class<? extends TileEntity> c, String name) {
        GameRegistry.registerTileEntity(c, new ResourceLocation(CreateAerodyne.MODID, name));
    }

    static void registerItems(RegistryEvent.Register<Item> event) {
        for (Block b : BLOCKS) {
            Item i = b == ENVELOPE ? new ItemCloth(b) : new PropBlocks.CreditItem(b);
            ITEMS.add(i.setRegistryName(b.getRegistryName()));
        }
        ITEMS.add(OPTICAL_LENS);
        for (Item i : ITEMS) event.getRegistry().register(i);
        for (Block b : BLOCKS) if (b != ENVELOPE && b != WING && b != TEMPERED_WING) BlockDictionary.registerOre("create:wrenchPickup", b, true);
        BlockDictionary.registerOre("create:sticksToSelf", WING, true);
        BlockDictionary.registerOre("create:sticksToSelf", TEMPERED_WING, true);
    }

    static void stress(RegisterStressValuesEvent event) {
        event.registerStress(HOT_AIR_PUMP, 4.0F);
        event.registerStress(TILT_ADAPTER, 1.0F);
        event.registerStress(REACTION_WHEEL, 8.0F);
        event.registerCapacity(STIRLING, 128.0F);
    }

    // ------------------------------------------------------------------ sounds (Propulsion's own .ogg)
    public static SoundEvent sThruster, sIon, sRcs;

    static void registerSounds(RegistryEvent.Register<SoundEvent> event) {
        sThruster = sound(event, "prop_thruster_loop");
        sIon = sound(event, "prop_ion_thruster_loop");
        sRcs = sound(event, "prop_rcs_loop");
    }

    private static SoundEvent sound(RegistryEvent.Register<SoundEvent> event, String name) {
        ResourceLocation rl = new ResourceLocation(CreateAerodyne.MODID, name);
        SoundEvent s = new SoundEvent(rl).setRegistryName(rl);
        event.getRegistry().register(s);
        return s;
    }

    /** same VS mass fix as AdContent.tuneMasses: our blocks weigh LIGHT (1000 kg), envelopes nothing (like the Aeronautics envelope) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void tuneMasses() {
        try {
            Class<?> details = Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails");
            java.lang.reflect.Field f = details.getDeclaredField("blockToMass");
            f.setAccessible(true);
            Map<Block, Object> map = (Map<Block, Object>) f.get(null);
            Class<? extends Enum> mass = (Class<? extends Enum>) Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails$Mass");
            Object light = Enum.valueOf(mass, "LIGHT"), none = Enum.valueOf(mass, "NONE");
            for (Block b : BLOCKS) {
                if (map.containsKey(b)) continue;
                map.put(b, b == ENVELOPE ? none : light);
            }
        } catch (Throwable t) {
            CreateAerodyne.LOG.warn("could not tune VS masses of the Propulsion blocks", t);
        }
    }
}
