package nl.melonstudios.create.loconautics;

import com.google.common.collect.ImmutableList;
import com.melonstudios.melonlib.blockdict.BlockDictionary;
import net.minecraft.block.Block;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemCloth;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.init.ItemInit;
import com.melonstudios.melonlib.recipe.Ingredient;
import nl.melonstudios.create.recipe.sequence.SequenceStep;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Create: Loconautics group, part 1 (everything that works without a physics engine) - "Based on Create: Loconautics
 * by Lycoris (MIT)". Cab controls, gauges, handbrakes, couplers, buffers, smokestacks, bolted casings, conductor's hats.
 * The code is ported onto our own trains; every texture / model / lang line is ours (tools/gen_loconautics.py).
 * Registers itself like the Bits 'n' Bobs / Legacy+ / equipment groups. See ~/mc-mods/research/loconautics-port.md.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class LocoInit {
    private LocoInit() { }

    private static final CreativeTabs TAB = ItemInit.TAB_CREATE, DECO = ItemInit.TAB_CREATE_DECORATIONS;

    public static final LocoBlocks.AnalogController[] ANALOG_CONTROLLERS = new LocoBlocks.AnalogController[16];
    public static final LocoBlocks.Dashboard[] DASHBOARDS = new LocoBlocks.Dashboard[16];
    public static final LocoBlocks.Buffer[] BUFFERS = new LocoBlocks.Buffer[16];
    public static final Block LOCOMOTIVE_GAUGE = named(new LocoBlocks.LocomotiveGauge(), "locomotive_gauge", TAB);
    public static final Block HANDBRAKE = named(new LocoBlocks.Handbrake(), "handbrake", TAB);
    public static final Block KNUCKLE = named(new LocoBlocks.Coupler(false), "knuckle", TAB);
    public static final Block SCREW_LINK = named(new LocoBlocks.Coupler(true), "screw_link", TAB);
    public static final Block SMOKESTACK = named(new LocoBlocks.Smokestack(), "smokestack", TAB);
    /** part 2: train brake valve (works best on physics trains) */
    public static final Block BRAKE_LEVER = named(new LocoBlocks.BrakeLever(), "brake_lever", TAB);
    public static final Block BOLTED_CASING = named(new LocoBlocks.BoltedCasing(), "bolted_casing", DECO);
    public static final Block INDUSTRIAL_BOLTED_CASING = named(new Block(net.minecraft.block.material.Material.IRON) {{ this.setSoundType(net.minecraft.block.SoundType.METAL); }}
            .setHardness(2.0F).setResistance(6.0F), "industrial_bolted_casing", DECO);
    /** render-only: the controller's lever, turned by the TESR */
    public static final Block LEVER_MODEL = named(new Block(net.minecraft.block.material.Material.IRON) { }, "analog_controller_lever", null);

    public static final Item INDUSTRIAL_IRON_SHEET = new Item().setRegistryName("create", "industrial_iron_sheet").setUnlocalizedName("create.industrial_iron_sheet").setCreativeTab(TAB);
    public static final Item UNPROCESSED_SHEET = new Item().setRegistryName("create", "unprocessed_reinforced_iron_sheet").setUnlocalizedName("create.unprocessed_reinforced_iron_sheet");
    public static final Item CONDUCTORS_HAT = new LocoItems.Hat();
    public static final Item CONDUCTORS_GOGGLES = new LocoItems.Goggles();

    private static final List<Block> BLOCKS = new ArrayList<>();
    private static final List<Item> ITEMS = new ArrayList<>();

    static {
        for (EnumDyeColor c : EnumDyeColor.values()) {
            ANALOG_CONTROLLERS[c.getMetadata()] = named(new LocoBlocks.AnalogController(c), c.getName() + "_analog_controller", TAB);
            DASHBOARDS[c.getMetadata()] = named(new LocoBlocks.Dashboard(c), c.getName() + "_dashboard", TAB);
            BUFFERS[c.getMetadata()] = named(new LocoBlocks.Buffer(c), c.getName() + "_buffer", TAB);
        }
        List<Block> withItems = new ArrayList<>();
        java.util.Collections.addAll(withItems, ANALOG_CONTROLLERS);
        java.util.Collections.addAll(withItems, LOCOMOTIVE_GAUGE, HANDBRAKE, KNUCKLE, SCREW_LINK, SMOKESTACK, BRAKE_LEVER);
        java.util.Collections.addAll(withItems, DASHBOARDS);
        java.util.Collections.addAll(withItems, BUFFERS);
        withItems.add(INDUSTRIAL_BOLTED_CASING);
        for (Block b : withItems) { BLOCKS.add(b); ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName())); }
        BLOCKS.add(BOLTED_CASING);
        ITEMS.add(new ItemCloth(BOLTED_CASING) {
            @Override
            public String getUnlocalizedName(ItemStack s) { return "tile.create." + EnumDyeColor.byMetadata(s.getMetadata()).getName() + "_bolted_casing"; }
        }.setRegistryName(BOLTED_CASING.getRegistryName()));
        BLOCKS.add(LEVER_MODEL);
        java.util.Collections.addAll(ITEMS, INDUSTRIAL_IRON_SHEET, UNPROCESSED_SHEET, CONDUCTORS_HAT, CONDUCTORS_GOGGLES);
    }

    private static <T extends Block> T named(T b, String name, @Nullable CreativeTabs tab) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(tab);
        return b;
    }

    public static List<Item> items() { return ITEMS; }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Block b : BLOCKS) event.getRegistry().register(b);
        for (Block b : LocoExtras.BLOCKS) event.getRegistry().register(b);   // boilerworks + the rest (12-09)
        LocoExtras.registerTiles();
        te(LocoPhysInit.controllerClass(), "loco_analog_controller");   // VS present: the pilot-seat subclass (part 2)
        te(LocoBlocks.GaugeTE.class, "loco_gauge");
    }

    private static void te(Class<? extends TileEntity> c, String name) { GameRegistry.registerTileEntity(c, new ResourceLocation("create", name)); }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        for (Item i : ITEMS) event.getRegistry().register(i);
        for (Item i : LocoExtras.ITEMS) event.getRegistry().register(i);
        LocoExtras.registerOres();
        OreDictionary.registerOre("plateIndustrialIron", INDUSTRIAL_IRON_SHEET);
        OreDictionary.registerOre("boltedCasing", new ItemStack(BOLTED_CASING, 1, OreDictionary.WILDCARD_VALUE));
        OreDictionary.registerOre("boltedCasing", INDUSTRIAL_BOLTED_CASING);
        for (int i = 0; i < 16; i++) {   // "any colour" for the dyeing recipes
            OreDictionary.registerOre("createAnalogController", ANALOG_CONTROLLERS[i]);
            OreDictionary.registerOre("createDashboard", DASHBOARDS[i]);
            OreDictionary.registerOre("createBuffer", BUFFERS[i]);
        }
    }

    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        for (Block b : BLOCKS) if (b != BOLTED_CASING && b != INDUSTRIAL_BOLTED_CASING && b != LEVER_MODEL) BlockDictionary.registerOre("create:wrenchPickup", b, true);
        for (Block b : LocoExtras.BLOCKS) if (b != LocoExtras.STEAM_PART && b != LocoExtras.CERISENE_FLUID && b != LocoExtras.BALL) BlockDictionary.registerOre("create:wrenchPickup", b, true);
        LocoRecipes.register();
        // industrial iron sheet (Loconautics: iron sheet -> fill with lava -> press -> press). We have no filling step
        // in sequenced assembly, so a deployer puts magma cream on instead of the 100 mB of lava.
        SequencedRecipes.instance.addRecipe("create:industrial_iron_sheet",
                Ingredient.of("plateIron"),
                new ItemStack(UNPROCESSED_SHEET),
                ImmutableList.of(SequenceStep.deploying(new ItemStack(Items.MAGMA_CREAM)), SequenceStep.pressing(), SequenceStep.pressing()), 1,
                new ItemStack(INDUSTRIAL_IRON_SHEET));
    }
}
