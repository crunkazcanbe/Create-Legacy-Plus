package nl.melonstudios.create.aerodyne;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.util.SoundEvent;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Create: Aerodyne Propulsion - jet engines, rockets and thrusters for Create Legacy+ airships.
 * A Create Legacy+ add-on that lives in the same jar (FMLCorePluginContainsFMLMod) under its own modid.
 * Features inspired by the public descriptions of AeroEngine, Create Aeronautics: Gadgets & Gizmos and Aphelion
 * (all ARR - nothing of theirs was read, copied or traced); code, models, textures and sounds are our own.
 * The physics come from Valkyrien Skies 1 (Rifted Valkyrium) through the same IBlockForceProvider hook the
 * Aeronautics group uses, so nothing here loads without VS: this class must never touch a VS class itself.
 * Design: ~/mc-mods/research/create-aerodyne-propulsion-design.md
 */
@Mod(modid = CreateAerodyne.MODID, name = CreateAerodyne.NAME, version = CreateAerodyne.VERSION,
        dependencies = "required-after:create;after:valkyrienskies", acceptedMinecraftVersions = "1.12.2")
public class CreateAerodyne {
    public static final String MODID = "createaerodyne";
    public static final String NAME = "Create: Aerodyne Propulsion";
    public static final String VERSION = "1.0.0";
    public static final Logger LOG = LogManager.getLogger(NAME);

    static {
        FluidRegistry.enableUniversalBucket();
    }

    private static Boolean enabled;

    public static boolean enabled() {
        if (enabled == null) {
            enabled = Loader.isModLoaded("valkyrienskies");
            LOG.info("Valkyrien Skies {} - Aerodyne engines {}", enabled ? "found" : "missing", enabled ? "enabled" : "disabled");
        }
        return enabled;
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        if (enabled()) AdContent.preInit();
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        if (enabled()) event.registerServerCommand(new AdCommand());
    }

    @Mod.EventBusSubscriber(modid = MODID)
    public static final class Registry {
        private Registry() { }

        @SubscribeEvent
        public static void blocks(RegistryEvent.Register<Block> event) {
            if (enabled()) { AdContent.registerBlocks(event); PropContent.registerBlocks(event); }
        }

        @SubscribeEvent
        public static void items(RegistryEvent.Register<Item> event) {
            if (enabled()) { AdContent.registerItems(event); PropContent.registerItems(event); }
        }

        @SubscribeEvent
        public static void sounds(RegistryEvent.Register<SoundEvent> event) {
            if (enabled()) { AdContent.registerSounds(event); PropContent.registerSounds(event); }
        }

        @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOW)
        public static void recipes(RegistryEvent.Register<net.minecraft.item.crafting.IRecipe> event) {
            if (enabled()) { AdContent.tuneMasses(); PropContent.tuneMasses(); }
        }

        @SubscribeEvent
        public static void stress(RegisterStressValuesEvent event) {
            if (enabled()) { AdContent.stress(event); PropContent.stress(event); }
        }
    }
}
