package nl.melonstudios.create.bitsnbobs;

import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * config/create_bitsnbobs.cfg - the options of Create: Bits 'n' Bobs (BnbServerConfig + the behaviour feature flags of
 * BnbCommonConfig), same names, defaults and ranges. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT).
 */
@Config(modid = "create", name = "create_bitsnbobs", category = "bitsnbobs")
@Mod.EventBusSubscriber(modid = "create")
public final class BnbConfig {
    private BnbConfig() { }

    @Config.Comment("Multiplier for the number of chains required for a cogwheel chain. Minimum cost is always 1 chain, unless this value is set to 0. Does not affect the number of chains returned by existing chain drives.")
    @Config.RangeDouble(min = 0, max = 10)
    public static double cogwheelChainDriveCostFactor = 1;

    @Config.Comment("Maximum bounds for cogwheel chain drives. May have undefined behaviour at large values.")
    @Config.RangeInt(min = 1, max = 256)
    public static int cogwheelMaxBounds = 64;

    @Config.Comment("Maximum number of nodes in a cogwheel chain.")
    @Config.RangeInt(min = 1, max = 256)
    public static int cogwheelMaxNodeCount = 64;

    @Config.Comment("Whether the flywheel bearing works as kinetic storage. False = it only gives the flywheel inertia (spin-up / coast-down), like the original's default.")
    public static boolean flywheelBearingStorageCapability = false;

    @Config.Comment("Multiplier for the kinetic storage capacity of flywheels on flywheel bearings (if storage is enabled).")
    @Config.RangeDouble(min = 0, max = 100)
    public static double flywheelStorageFactor = 1;

    @Config.Comment("Stress units per tick per angular mass a flywheel can transfer.")
    @Config.RangeDouble(min = 0.1, max = 100)
    public static double flywheelTransferCapacityPerAngularMass = 5;

    @Config.Comment("Multiplier of the 256 RPM speed limit for the flywheel bearing's top speed when storage is enabled (0.25 = 64 RPM).")
    @Config.RangeDouble(min = 0.1, max = 64)
    public static double flywheelMaxRpmFactor = 0.25;

    @Config.Comment("Chain drives on cogwheels that are not flanged (plain Create cogwheels).")
    public static boolean undedicatedCogwheelChainDrives = true;

    @Config.Comment("Dyeing fluid pipes with dye.")
    public static boolean dyeablePipes = true;

    @Config.Comment("Dyeing fluid tanks with dye.")
    public static boolean dyeableTanks = true;

    @Config.Comment("Glowing belts (right-click a belt with glowstone dust).")
    public static boolean glowingBelts = true;

    @Config.Comment("Cogwheel wood types (right-click a cogwheel with planks).")
    public static boolean cogwheelMaterials = true;

    @SubscribeEvent
    public static void changed(ConfigChangedEvent.OnConfigChangedEvent event) {
        if ("create".equals(event.getModID())) ConfigManager.sync("create", Config.Type.INSTANCE);
    }
}
