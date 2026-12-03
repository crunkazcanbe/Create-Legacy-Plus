package nl.melonstudios.create.clockwork;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import org.apache.logging.log4j.LogManager;

/**
 * Create: Clockwork group - a port of Clockwork by the Valkyrien Skies team (github ValkyrienSkies/Clockwork, code
 * Apache-2.0; see META-INF/clockwork/NOTICE in the jar). Their art is All Rights Reserved, so every texture and model
 * here is our own (tools/gen_clockwork.py). Clockwork needs Valkyrien Skies 2; this port runs on Valkyrien Skies 1
 * (Rifted Valkyrium, the same base as our Aeronautics port): without it nothing here registers, and this class must
 * never touch a VS class itself. Plan + feature table: ~/mc-mods/research/create-clockwork-port.md
 */
@Mod.EventBusSubscriber(modid = "create")
public final class ClockworkInit {
    private ClockworkInit() { }

    private static Boolean enabled;

    public static boolean enabled() {
        if (enabled == null) {
            enabled = Loader.isModLoaded("valkyrienskies");
            LogManager.getLogger("create").info("Create Clockwork port: Valkyrien Skies {} - wings, flaps and gimbals {}",
                    enabled ? "found" : "missing", enabled ? "enabled" : "disabled");
        }
        return enabled;
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (enabled()) CwContent.registerBlocks(event);
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (enabled()) CwContent.registerItems(event);
    }

    @SubscribeEvent(priority = net.minecraftforge.fml.common.eventhandler.EventPriority.LOWEST)
    public static void registerRecipes(RegistryEvent.Register<net.minecraft.item.crafting.IRecipe> event) {
        if (enabled()) CwContent.afterRegistry(event);
    }

    @SubscribeEvent
    public static void entities(RegistryEvent.Register<net.minecraftforge.fml.common.registry.EntityEntry> event) {
        if (enabled()) CwContent.entities(event);
    }

    @SubscribeEvent
    public static void stress(RegisterStressValuesEvent event) {
        if (enabled()) CwContent.stress(event);
    }
}
