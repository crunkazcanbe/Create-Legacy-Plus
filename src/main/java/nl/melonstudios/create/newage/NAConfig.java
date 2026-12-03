package nl.melonstudios.create.newage;

import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * config/create_newage.cfg - Create: New Age's ServerConfig + ClientConfig, same names, defaults and ranges.
 * Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
@Config(modid = "create", name = "create_newage", category = "newage")
@Mod.EventBusSubscriber(modid = "create")
public final class NAConfig {
    private NAConfig() { }

    @Config.Comment({"Responsible for how much energy (FE) is generated per 1 stress unit in a tick",
            "Default value is supposed to be compatible with default configuration of Create: Crafts and Additions"})
    @Config.RangeDouble(min = 0, max = 1000)
    public static double suToEnergy = 0.029296875;

    @Config.Comment("How many coils can the carbon brushes collect energy from")
    @Config.RangeInt(min = 0, max = 1024)
    public static int maxCoils = 8;

    @Config.Comment("Multiplier of wire conductivity")
    @Config.RangeDouble(min = 0, max = 100000)
    public static double conductivityMultiplier = 1.0;

    @Config.Comment("Maximum depth of network pathfinding")
    @Config.RangeInt(min = 1, max = 4096)
    public static int maxPathfindingDepth = 24;

    @Config.Comment("Multiplier of energising speed")
    @Config.RangeDouble(min = 0, max = 100000)
    public static double energiserSpeedMultiplier = 1.0;

    @Config.Comment("Multiplier for the temperature at which components overheat. Set to -1 to disable overheating.")
    @Config.RangeDouble(min = -1, max = 100000)
    public static double overheatingMultiplier = 1.0;

    @Config.Comment("Multiplier for how much heat pipes obtain from passive heat sources like Lava or even Boilers.")
    @Config.RangeDouble(min = 0, max = 100000)
    public static double passiveHeatSourceMultiplier = 1.0;

    @Config.Comment("How much heat do pipes lose per second.")
    @Config.RangeDouble(min = 0, max = 100000)
    public static double passivePipeHeatLoss = 1.0;

    @Config.Comment("Multiplier for how much heat a boiler needs.")
    @Config.RangeDouble(min = 0, max = 100000)
    public static double boilerRequiredHeatMultiplier = 1.0;

    @Config.Comment("Multiplier for how much heat solar panels output.")
    @Config.RangeDouble(min = 0, max = 100000)
    public static double solarPanelHeatMultiplier = 1.0;

    @Config.Comment("Maximum wire length")
    @Config.RangeInt(min = 1, max = 256)
    public static int maxWireLength = 16;

    @Config.Comment("Internal energy capacity of a street light")
    @Config.RangeInt(min = 0, max = Integer.MAX_VALUE)
    public static int streetLightCapacity = 10000;

    @Config.Comment("How much extracted per tick multiplied by current light level")
    @Config.RangeInt(min = 0, max = 1000000)
    public static int streetLightLevelExtraction = 1;

    @Config.Comment("Maximum motor SU multiplier")
    @Config.RangeDouble(min = 0, max = 100000)
    public static double motorSuMultiplier = 1.0;
    @Config.RangeInt(min = 1, max = Integer.MAX_VALUE) @Config.Comment("Internal energy capacity of a basic motor")
    public static int basicMotorCapacity = 16000;
    @Config.RangeInt(min = 1, max = Integer.MAX_VALUE) @Config.Comment("Internal energy capacity of an advanced motor")
    public static int advancedMotorCapacity = 64000;
    @Config.RangeInt(min = 1, max = Integer.MAX_VALUE) @Config.Comment("Internal energy capacity of a reinforced motor")
    public static int reinforcedMotorCapacity = 128000;
    @Config.RangeDouble(min = 1, max = 256) @Config.Comment("Top Speed of a basic motor")
    public static double basicMotorSpeed = 128;
    @Config.RangeDouble(min = 1, max = 256) @Config.Comment("Top Speed of an advanced motor")
    public static double advancedMotorSpeed = 256;
    @Config.RangeDouble(min = 1, max = 256) @Config.Comment("Top Speed of a reinforced motor")
    public static double reinforcedMotorSpeed = 256;
    @Config.RangeDouble(min = 1, max = 1000000) @Config.Comment("Generated SU of a basic motor")
    public static double basicMotorStress = 512;
    @Config.RangeDouble(min = 1, max = 1000000) @Config.Comment("Generated SU of an advanced motor")
    public static double advancedMotorStress = 2048;
    @Config.RangeDouble(min = 1, max = 1000000) @Config.Comment("Generated SU of a reinforced motor")
    public static double reinforcedMotorStress = 8192;

    @Config.RangeDouble(min = 1, max = 1000) @Config.Comment("Power Multiplier of a basic motor extension")
    public static double basicMotorExtensionMultiplier = 2.0;
    @Config.RangeDouble(min = 1, max = 1000) @Config.Comment("Power Multiplier of an advanced motor extension")
    public static double advancedMotorExtensionMultiplier = 8.0;
    @Config.RangeInt(min = 1, max = Integer.MAX_VALUE) @Config.Comment("Extra energy capacity of a basic motor extension")
    public static int basicMotorExtensionExtraCapacity = 64000;
    @Config.RangeInt(min = 1, max = Integer.MAX_VALUE) @Config.Comment("Extra energy capacity of an advanced motor extension")
    public static int advancedMotorExtensionExtraCapacity = 256000;
    @Config.RangeInt(min = 1, max = 1000) @Config.Comment("Basic motor extension scroll step")
    public static int basicMotorExtensionScrollStep = 1;
    @Config.RangeInt(min = 1, max = 1000) @Config.Comment("Advanced motor extension scroll step")
    public static int advancedMotorExtensionScrollStep = 8;

    @Config.RangeInt(min = 0, max = 1024) @Config.Comment("How many reactor rods can a fuel inserter or a heat vent have in a single direction")
    public static int maxRodsInDirection = 32;
    @Config.RangeDouble(min = 0, max = 100) @Config.Comment("How strong the explosion is on destruction of a charged reactor rod")
    public static double radiationDamageExplosionScale = 2.0;
    @Config.Comment("Whether the explosion of a charged reactor rod should should cause fire")
    public static boolean radiationDamageExplosionFire = true;
    @Config.RangeDouble(min = 0, max = 100) @Config.Comment("The multiplier of the explosion caused when reactor rods overheat")
    public static double reactorOverheatExplosionMultiplier = 0.9;
    @Config.Comment("Whether radiation poisoning should play a distinct geiger counter sound")
    public static boolean geigerCounterSounds = true;
    @Config.Comment("Whether radiation poisoning should cause nausea")
    public static boolean nauseaInducingRadiation = true;
    @Config.RangeDouble(min = 0, max = 100000) @Config.Comment("How much heat per tick a nuclear reactor rod generate.")
    public static double reactorRodHeat = 30.0;
    @Config.RangeDouble(min = 0, max = 100000) @Config.Comment("How much heat per tick a nuclear reactor rod loses above the 16000*overheatingMultiplier.")
    public static double reactorRodHeatLoss = 25.0;

    @Config.Comment("Thorium ore veins (16 blocks, 2 per chunk, y 20-120)")
    public static boolean generateThoriumOre = true;
    @Config.Comment("Magnetite block veins (4 blocks, 15 per chunk, y 0-60)")
    public static boolean generateMagnetite = true;

    @Config.RangeInt(min = 1, max = 64) @Config.Comment("[client] How many sections per meter a wire has")
    public static int wireSectionsPerMeter = 10;
    @Config.RangeDouble(min = 0, max = 1) @Config.Comment("[client] Wire thickness")
    public static double wireThickness = 0.03;

    @SubscribeEvent
    public static void changed(ConfigChangedEvent.OnConfigChangedEvent event) {
        if ("create".equals(event.getModID())) ConfigManager.sync("create", Config.Type.INSTANCE);
    }
}
