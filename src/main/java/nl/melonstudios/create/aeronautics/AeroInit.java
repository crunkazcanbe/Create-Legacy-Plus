package nl.melonstudios.create.aeronautics;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.EventPriority;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import org.apache.logging.log4j.LogManager;

/**
 * Create: Aeronautics group, phase 1 - "Based on Create Aeronautics / Create Simulated by the Simulated Team (code MIT)".
 * Floating, balancing ships: Physics Assembler, Andesite Propeller, Hot Air Burner + Envelopes, Levitite, Physics Helm.
 * Their own physics engine (Sable) is PolyForm Shield, so it is NOT used; the rigid-body side (mass, centre of mass,
 * gravity, collisions, water buoyancy, players walking on deck) comes from Valkyrien Skies 1 (Rifted Valkyrium 2.0.0,
 * MIT). Without that mod nothing here registers, so this file must never touch a VS class itself: everything that does
 * lives in AeroContent / AeroBlocks, which the JVM only loads once {@link #enabled()} said yes.
 * Art is our own (tools/gen_aeronautics.py). Plan + feature table: ~/mc-mods/research/create-aeronautics-port.md
 */
@Mod.EventBusSubscriber(modid = "create")
public final class AeroInit {
    private AeroInit() { }

    private static Boolean enabled;

    public static boolean enabled() {
        if (enabled == null) {
            enabled = Loader.isModLoaded("valkyrienskies");
            LogManager.getLogger("create").info("Create Aeronautics port: Valkyrien Skies {} - airships {}",
                    enabled ? "found" : "missing", enabled ? "enabled" : "disabled");
        }
        return enabled;
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        if (enabled()) AeroContent.registerBlocks(event);
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        if (enabled()) AeroContent.registerItems(event);
    }

    /** low priority: every mod's blocks exist by now, so the VS mass table can be tuned for Create's blocks */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        if (enabled()) AeroContent.tuneMasses();
    }

    @SubscribeEvent
    public static void entities(RegistryEvent.Register<net.minecraftforge.fml.common.registry.EntityEntry> event) {
        if (enabled()) AeroContent.entities(event);
    }

    @SubscribeEvent
    public static void stress(RegisterStressValuesEvent event) {
        if (enabled()) AeroContent.stress(event);
    }
}
