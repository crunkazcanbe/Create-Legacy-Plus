package nl.melonstudios.create.newage;

import com.google.common.collect.ImmutableList;
import com.melonstudios.melonlib.blockdict.BlockDictionary;
import com.melonstudios.melonlib.recipe.Ingredient;
import com.melonstudios.melonlib.recipe.RecipeRegistry;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.pattern.BlockMatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.Tuple;
import net.minecraft.world.World;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.recipe.MixingRecipe;
import nl.melonstudios.create.recipe.sequence.SequenceStep;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;
import nl.melonstudios.create.recipe.server.CuttingRecipes;
import nl.melonstudios.create.recipe.server.DeployerRecipes;
import nl.melonstudios.create.recipe.server.MillingRecipes;
import nl.melonstudios.create.recipe.server.MixingRecipes;
import nl.melonstudios.create.recipe.server.PressingRecipes;
import nl.melonstudios.create.util.ModTabs;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Create: New Age group - "Based on Create: New Age by Antarctic Gardens (BSD-3-Clause)", code and art
 * (https://gitlab.com/antarcticgardens/create-new-age; licence text in licenses/create-new-age-LICENSE.txt).
 * Electricity on Forge Energy (so it also talks to Mekanism, the diesel generators and every other FE mod): generator
 * coils + magnets + carbon brushes, wires and connectors, motors + extensions, energisers with energising recipes;
 * heat pipes / pump / heater / solar plates / stirling engine; the thorium nuclear reactor. Registers itself like the
 * Bits 'n' Bobs / Legacy+ / Loconautics groups. Status per feature: ~/mc-mods/research/create-new-age-port.md.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class NAInit {
    private NAInit() { }

    public static final CreativeTabs TAB = new ModTabs("create_newage", () -> new ItemStack(NAInit.BASIC_MOTOR));

    @SuppressWarnings("deprecation")
    public static String tr(String key, Object... args) {
        return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(key, args);
    }

    private static final List<Block> BLOCKS = new ArrayList<>();
    private static final List<Item> ITEMS = new ArrayList<>();

    private static <T extends Block> T block(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(TAB);
        BLOCKS.add(b);
        ITEMS.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        return b;
    }

    /** encased pipes: placed by using a casing on a pipe, no item of their own (like CNA) */
    private static <T extends Block> T blockNoItem(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        BLOCKS.add(b);
        return b;
    }

    private static <T extends Item> T item(T i, String name, boolean inTab) {
        i.setRegistryName("create", name);
        i.setUnlocalizedName("create." + name);
        if (inTab) i.setCreativeTab(TAB);
        ITEMS.add(i);
        return i;
    }

    private static Block pillar(Material m, MapColor c, float hardness) {
        Block b = new BlockRotatedPillar(m, c) {{ this.setSoundType(SoundType.METAL); }};
        b.setHardness(hardness);
        b.setResistance(hardness * 3);
        return b;
    }

    // ---------------------------------------------------------------------------------------------- blocks
    public static final Block BASIC_ENERGISER = block(new NABlocks.Energiser(1), "basic_energiser");
    public static final Block ADVANCED_ENERGISER = block(new NABlocks.Energiser(2), "advanced_energiser");
    public static final Block REINFORCED_ENERGISER = block(new NABlocks.Energiser(3), "reinforced_energiser");
    public static final Block ELECTRICAL_CONNECTOR = block(new NABlocks.Connector(), "electrical_connector");
    public static final Block GENERATOR_COIL = block(new NABlocks.GeneratorCoil(), "generator_coil");
    public static final Block MAGNETITE_BLOCK = block(new NABlocks.Magnet(1), "magnetite_block");
    public static final Block REDSTONE_MAGNET = block(new NABlocks.Magnet(2), "redstone_magnet");
    public static final Block LAYERED_MAGNET = block(new NABlocks.Magnet(4), "layered_magnet");
    public static final Block FLUXUATED_MAGNETITE = block(new NABlocks.Magnet(8), "fluxuated_magnetite");
    public static final Block NETHERITE_MAGNET = block(new NABlocks.Magnet(24), "netherite_magnet");
    public static final Block CARBON_BRUSHES = block(new NABlocks.CarbonBrushes(), "carbon_brushes");
    public static final Block BASIC_MOTOR = block(new NABlocks.Motor(1), "basic_motor");
    public static final Block ADVANCED_MOTOR = block(new NABlocks.Motor(2), "advanced_motor");
    public static final Block REINFORCED_MOTOR = block(new NABlocks.Motor(3), "reinforced_motor");
    public static final Block BASIC_MOTOR_EXTENSION = block(new NABlocks.MotorExtension(1), "basic_motor_extension");
    public static final Block ADVANCED_MOTOR_EXTENSION = block(new NABlocks.MotorExtension(2), "advanced_motor_extension");
    public static final Block HEAT_CASING = block(new NABlocks.Shaped(Material.IRON, MapColor.GRAY, SoundType.METAL, 2.0F, Block.FULL_BLOCK_AABB, BlockRenderLayer.SOLID), "heat_casing");
    public static final Block HEAT_PIPE = block(new NABlocks.HeatPipe(Material.IRON, MapColor.ADOBE, SoundType.METAL, 1.6F, null), "heat_pipe");
    public static final Block ENCASED_HEAT_PIPE = blockNoItem(new NABlocks.HeatPipe(Material.IRON, MapColor.GRAY, SoundType.METAL, 2.0F, HEAT_CASING), "encased_heat_pipe");
    public static final Block HEAT_PUMP = block(new NABlocks.HeatPump(), "heat_pump");
    public static final Block HEATER = block(new NABlocks.Heater(), "heater");
    public static final Block STIRLING_ENGINE = block(new NABlocks.Stirling(), "stirling_engine");
    public static final Block SOLID_CORIUM = block(new NABlocks.SolidCorium(), "solid_corium");
    public static final Block CORIUM = block(new NABlocks.Corium(), "corium");
    public static final Block REACTOR_CASING = block(new NABlocks.ReactorShell(false), "reactor_casing");
    public static final Block REACTOR_ENCASED_HEAT_PIPE = blockNoItem(new NABlocks.HeatPipe(Material.IRON, MapColor.GRAY, SoundType.METAL, 6.0F, REACTOR_CASING), "reactor_encased_heat_pipe");
    public static final Block REACTOR_ROD = block(new NABlocks.ReactorRod(), "reactor_rod");
    public static final Block REACTOR_GLASS = block(new NABlocks.ReactorShell(true), "reactor_glass");
    public static final Block REACTOR_FUEL_ACCEPTOR = block(new NABlocks.ReactorPort(false), "reactor_fuel_acceptor");
    public static final Block REACTOR_HEAT_VENT = block(new NABlocks.ReactorPort(true), "reactor_heat_vent");
    public static final Block BASIC_SOLAR_HEATING_PLATE = block(new NABlocks.SolarPlate(20), "basic_solar_heating_plate");
    public static final Block ADVANCED_SOLAR_HEATING_PLATE = block(new NABlocks.SolarPlate(60), "advanced_solar_heating_plate");
    public static final Block THORIUM_ORE = block(new NABlocks.ThoriumOre(), "thorium_ore");
    public static final Block COPPER_WIRE_BLOCK = block(pillar(Material.IRON, MapColor.ADOBE, 3.0F), "copper_wire_block");
    public static final Block OVERCHARGED_IRON_WIRE_BLOCK = block(pillar(Material.IRON, MapColor.IRON, 5.0F), "overcharged_iron_wire_block");
    public static final Block OVERCHARGED_GOLDEN_WIRE_BLOCK = block(pillar(Material.IRON, MapColor.GOLD, 3.0F), "overcharged_golden_wire_block");
    public static final Block OVERCHARGED_DIAMOND_WIRE_BLOCK = block(pillar(Material.IRON, MapColor.DIAMOND, 5.0F), "overcharged_diamond_wire_block");
    public static final Block STREET_LIGHT = block(new NABlocks.StreetLight(), "street_light");
    public static final Block LAMP_POST = block(new NABlocks.LampPost(), "lamp_post");
    /** render-only (brushes rotor) */
    public static final Block RENDER = new NABlocks.Render().setRegistryName("create", "newage_render");

    // ---------------------------------------------------------------------------------------------- items
    public static final Item OVERCHARGED_GOLD = item(new Item(), "overcharged_gold", true);
    public static final Item OVERCHARGED_IRON = item(new Item(), "overcharged_iron", true);
    public static final Item OVERCHARGED_DIAMOND = item(new Item(), "overcharged_diamond", true);
    public static final Item NUCLEAR_FUEL = item(new Item(), "nuclear_fuel", true);
    public static final Item THORIUM = item(new Item(), "thorium", true);
    public static final Item RADIOACTIVE_THORIUM = item(new Item(), "radioactive_thorium", true);
    public static final Item INCOMPLETE_FUEL = item(new Item().setMaxStackSize(1), "incomplete_fuel", false);
    public static final Item INCOMPLETE_REACTOR_CASING = item(new Item().setMaxStackSize(1), "incomplete_reactor_casing", false);
    public static final Item INCOMPLETE_WIRE = item(new Item().setMaxStackSize(1), "incomplete_wire", false);
    public static final Item INCOMPLETE_ENCHANTED_GOLDEN_APPLE = item(new Item().setMaxStackSize(1), "incomplete_enchanted_golden_apple", false);
    public static final Item OVERCHARGED_IRON_SHEET = item(new Item(), "overcharged_iron_sheet", true);
    public static final Item OVERCHARGED_GOLDEN_SHEET = item(new Item(), "overcharged_golden_sheet", true);
    public static final Item BLANK_CIRCUIT = item(new Item(), "blank_circuit", true);
    public static final Item COPPER_CIRCUIT = item(new Item(), "copper_circuit", true);
    public static final Item COPPER_WIRE = item(new Electric.WireItem(Electric.WireType.COPPER), "copper_wire", true);
    public static final Item OVERCHARGED_IRON_WIRE = item(new Electric.WireItem(Electric.WireType.OVERCHARGED_IRON), "overcharged_iron_wire", true);
    public static final Item OVERCHARGED_GOLDEN_WIRE = item(new Electric.WireItem(Electric.WireType.OVERCHARGED_GOLD), "overcharged_golden_wire", true);
    public static final Item OVERCHARGED_DIAMOND_WIRE = item(new Electric.WireItem(Electric.WireType.OVERCHARGED_DIAMOND), "overcharged_diamond_wire", true);

    public static final Potion RADIATION = new Radiation().setRegistryName("create", "radiation_poisoning").setPotionName("effect.create.radiation_poisoning");
    public static final SoundEvent GEIGER = new SoundEvent(new ResourceLocation("create", "newage.geiger_counter")).setRegistryName("create", "newage.geiger_counter");

    public static List<Item> items() { return ITEMS; }

    public static List<Block> blocks() { return BLOCKS; }

    // ---------------------------------------------------------------------------------------------- registration
    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Block b : BLOCKS) event.getRegistry().register(b);
        event.getRegistry().register(RENDER);
        te(NATiles.CoilTE.class, "generator_coil");
        te(NATiles.BrushesTE.class, "carbon_brushes");
        te(NATiles.MotorTE.class, "motor");
        te(NATiles.ExtensionTE.class, "motor_extension");
        te(NATiles.EnergiserTE.class, "energiser");
        te(NATiles.StirlingTE.class, "stirling_engine");
        te(Electric.ConnectorTE.class, "electrical_connector");
        te(Electric.StreetLightTE.class, "street_light");
        te(Heat.PipeTE.class, "heat_pipe");
        te(Heat.PumpTE.class, "heat_pump");
        te(Heat.HeaterTE.class, "heater");
        te(Heat.SolarTE.class, "solar_heating_plate");
        te(Heat.RodTE.class, "reactor_rod");
        te(Heat.AcceptorTE.class, "reactor_fuel_acceptor");
        te(Heat.VentTE.class, "reactor_heat_vent");
        RecipeRegistry.registerServer(Energising.TYPE, Energising.Server.instance);
    }

    private static void te(Class<? extends TileEntity> c, String name) {
        GameRegistry.registerTileEntity(c, new ResourceLocation("create", "newage_" + name));
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        for (Item i : ITEMS) event.getRegistry().register(i);
        OreDictionary.registerOre("oreThorium", THORIUM_ORE);
        OreDictionary.registerOre("gemThorium", THORIUM);
        OreDictionary.registerOre("plateOverchargedIron", OVERCHARGED_IRON_SHEET);
        OreDictionary.registerOre("plateOverchargedGold", OVERCHARGED_GOLDEN_SHEET);
        OreDictionary.registerOre("wireCopper", COPPER_WIRE);
    }

    @SubscribeEvent
    public static void registerPotions(RegistryEvent.Register<Potion> event) { event.getRegistry().register(RADIATION); }

    @SubscribeEvent
    public static void registerSounds(RegistryEvent.Register<SoundEvent> event) { event.getRegistry().register(GEIGER); }

    @SubscribeEvent
    public static void stress(RegisterStressValuesEvent event) {
        event.registerStress(GENERATOR_COIL, 24.0F);
        event.registerStress(BASIC_ENERGISER, 4.0F);
        event.registerStress(ADVANCED_ENERGISER, 8.0F);
        event.registerStress(REINFORCED_ENERGISER, 32.0F);
        event.registerCapacity(STIRLING_ENGINE, 32.0F);
    }

    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        for (Block b : BLOCKS)
            if (b != REACTOR_ROD && b != CORIUM && b != SOLID_CORIUM && b != THORIUM_ORE && !(b instanceof NABlocks.Magnet) && !(b instanceof BlockRotatedPillar))
                BlockDictionary.registerOre("create:wrenchPickup", b, true);
        GameRegistry.registerWorldGenerator(new Ores(), 10);

        Energising.Server e = Energising.Server.instance;
        e.add("create:newage/experience_bottle", Ingredient.of(new ItemStack(Items.GLASS_BOTTLE), false), new ItemStack(Items.EXPERIENCE_BOTTLE), 50000);
        e.add("create:newage/overcharged_diamond", Ingredient.of("gemDiamond"), new ItemStack(OVERCHARGED_DIAMOND), 10000);
        e.add("create:newage/overcharged_golden_sheet", Ingredient.of("plateGold"), new ItemStack(OVERCHARGED_GOLDEN_SHEET), 2000);
        e.add("create:newage/overcharged_gold", Ingredient.of("ingotGold"), new ItemStack(OVERCHARGED_GOLD), 2000);
        e.add("create:newage/overcharged_iron", Ingredient.of("ingotIron"), new ItemStack(OVERCHARGED_IRON), 1000);
        e.add("create:newage/overcharged_iron_sheet", Ingredient.of("plateIron"), new ItemStack(OVERCHARGED_IRON_SHEET), 1000);

        PressingRecipes.instance.addRecipe("create:newage/overcharged_golden_sheet", Ingredient.of(new ItemStack(OVERCHARGED_GOLD), false), new ItemStack(OVERCHARGED_GOLDEN_SHEET));
        PressingRecipes.instance.addRecipe("create:newage/overcharged_iron_sheet", Ingredient.of(new ItemStack(OVERCHARGED_IRON), false), new ItemStack(OVERCHARGED_IRON_SHEET));

        CuttingRecipes.instance.addRecipe("create:newage/copper_wire", Ingredient.of("plateCopper"), new ItemStack(COPPER_WIRE, 4), 100);
        CuttingRecipes.instance.addRecipe("create:newage/overcharged_golden_wire", Ingredient.of(new ItemStack(OVERCHARGED_GOLDEN_SHEET), false), new ItemStack(OVERCHARGED_GOLDEN_WIRE, 4), 100);
        CuttingRecipes.instance.addRecipe("create:newage/overcharged_iron_wire", Ingredient.of(new ItemStack(OVERCHARGED_IRON_SHEET), false), new ItemStack(OVERCHARGED_IRON_WIRE, 4), 100);

        DeployerRecipes.instance.addRecipe("create:newage/copper_circuit", Ingredient.of(new ItemStack(BLANK_CIRCUIT), false),
                Ingredient.of(new ItemStack(COPPER_WIRE), false), new ItemStack(COPPER_CIRCUIT));
        DeployerRecipes.instance.addRecipe("create:newage/heat_casing", Ingredient.of(new ItemStack(nl.melonstudios.create.init.BlockInit.INDUSTRIAL_IRON_BLOCK), false),
                Ingredient.of("ingotZinc"), new ItemStack(HEAT_CASING));

        MillingRecipes.instance.addRecipe("create:newage/radioactive_thorium", Ingredient.of(new ItemStack(THORIUM), false), 400,
                new Tuple<>(new ItemStack(RADIOACTIVE_THORIUM), 0.1F), new Tuple<>(new ItemStack(Items.IRON_NUGGET), 0.7F),
                new Tuple<>(new ItemStack(ItemInit.EXPERIENCE_NUGGET), 0.75F));

        // blank circuit is compacting (superheated) in CNA: this port has no compactor, the superheated mixer does it
        MixingRecipes.instance.addRecipe("create:newage/blank_circuit", MixingRecipe.builder()
                .setItemInputs("stone", "dustRedstone", "ingotIron", new ItemStack(Items.QUARTZ)).setFluidInputs()
                .setItemOutputs(new ItemStack(BLANK_CIRCUIT, 4)).setRequiredHeat(2).setProcessingTime64RPM(100).build());
        MixingRecipes.instance.addRecipe("create:newage/thorium", MixingRecipe.builder()
                .setItemInputs(new ItemStack(THORIUM), "stone", new ItemStack(Blocks.CLAY)).setFluidInputs(new FluidStack(FluidRegistry.WATER, 1000))
                .setItemOutputs(new ItemStack(THORIUM, 2)).setProcessingTime64RPM(100).build());

        SequencedRecipes s = SequencedRecipes.instance;
        s.addRecipe("create:newage/nuclear_fuel", Ingredient.of(new ItemStack(RADIOACTIVE_THORIUM), false), new ItemStack(INCOMPLETE_FUEL),
                ImmutableList.of(SequenceStep.pressing(), SequenceStep.deploying(Ingredient.of("plateIron")), SequenceStep.pressing()), 1, new ItemStack(NUCLEAR_FUEL));
        s.addRecipe("create:newage/reactor_casing", Ingredient.of(new ItemStack(Blocks.BRICK_BLOCK), false), new ItemStack(INCOMPLETE_REACTOR_CASING),
                ImmutableList.of(Energising.step(500), SequenceStep.deploying(Ingredient.of("plateIron")), SequenceStep.pressing()), 1, new ItemStack(REACTOR_CASING, 4));
        s.addRecipe("create:newage/overcharged_diamond_wire", Ingredient.of(new ItemStack(OVERCHARGED_DIAMOND), false), new ItemStack(INCOMPLETE_WIRE),
                ImmutableList.of(SequenceStep.cutting(), Energising.step(100)), 3, new ItemStack(OVERCHARGED_DIAMOND_WIRE, 2));
        s.addRecipe("create:newage/enchanted_golden_apple", Ingredient.of(new ItemStack(Items.APPLE), false), new ItemStack(INCOMPLETE_ENCHANTED_GOLDEN_APPLE),
                ImmutableList.of(Energising.step(2000000), SequenceStep.deploying(Ingredient.of("blockGold")), SequenceStep.deploying(Ingredient.of("blockGold"))), 4,
                new ItemStack(Items.GOLDEN_APPLE, 1, 1));
    }

    // ---------------------------------------------------------------------------------------------- world gen
    /** CNAPlacedFeatures: thorium ore 16-block veins x2 at y 20..120, magnetite 4-block veins x15 at y 0..60 (overworld) */
    static final class Ores implements IWorldGenerator {
        private final WorldGenMinable thorium = new WorldGenMinable(THORIUM_ORE.getDefaultState(), 16, BlockMatcher.forBlock(Blocks.STONE));
        private final WorldGenMinable magnetite = new WorldGenMinable(MAGNETITE_BLOCK.getDefaultState(), 4, BlockMatcher.forBlock(Blocks.STONE));

        @Override
        public void generate(Random r, int cx, int cz, World w, IChunkGenerator gen, IChunkProvider prov) {
            if (w.provider.getDimension() != 0) return;
            if (NAConfig.generateThoriumOre) for (int i = 0; i < 2; i++)
                this.thorium.generate(w, r, new net.minecraft.util.math.BlockPos(cx * 16 + 8 + r.nextInt(16), 20 + r.nextInt(101), cz * 16 + 8 + r.nextInt(16)));
            if (NAConfig.generateMagnetite) for (int i = 0; i < 15; i++)
                this.magnetite.generate(w, r, new net.minecraft.util.math.BlockPos(cx * 16 + 8 + r.nextInt(16), r.nextInt(61), cz * 16 + 8 + r.nextInt(16)));
        }
    }

    // ---------------------------------------------------------------------------------------------- radiation
    /** RadiationPoisoningEffect: geiger clicks, nausea, mining fatigue, 1 + amplifier damage every 2 s */
    public static final class Radiation extends Potion {
        private static final ResourceLocation ICON = new ResourceLocation("create", "textures/newage_effect/radiation_poisoning.png");

        Radiation() { super(true, 0x8CC34A); }

        @Override
        public boolean isReady(int duration, int amplifier) { return true; }

        @Override
        public void performEffect(EntityLivingBase e, int amp) {
            if (e.world.isRemote) return;
            if (NAConfig.geigerCounterSounds && e instanceof EntityPlayer && e.getRNG().nextFloat() < 0.15F + amp * 0.10F)
                e.world.playSound(null, e.posX, e.posY, e.posZ, GEIGER, SoundCategory.PLAYERS, 0.75F, 0.95F + e.getRNG().nextFloat() * 0.1F);
            if (NAConfig.nauseaInducingRadiation) {
                PotionEffect n = e.getActivePotionEffect(MobEffects.NAUSEA);
                if (n == null || n.getDuration() < 100) e.addPotionEffect(new PotionEffect(MobEffects.NAUSEA, 400, amp, false, false));
            }
            PotionEffect f = e.getActivePotionEffect(MobEffects.MINING_FATIGUE);
            if (f == null || f.getDuration() < 100) e.addPotionEffect(new PotionEffect(MobEffects.MINING_FATIGUE, 300, amp + 1, false, false));
            if (e.ticksExisted % 40 == 0) e.attackEntityFrom(DamageSource.MAGIC, 1.0F + amp);
        }

        @Override
        public boolean hasStatusIcon() { return false; }

        @SideOnly(Side.CLIENT)
        @Override
        public void renderInventoryEffect(int x, int y, PotionEffect effect, Minecraft mc) {
            mc.getTextureManager().bindTexture(ICON);
            Gui.drawModalRectWithCustomSizedTexture(x + 6, y + 7, 0, 0, 18, 18, 18, 18);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void renderHUDEffect(int x, int y, PotionEffect effect, Minecraft mc, float alpha) {
            mc.getTextureManager().bindTexture(ICON);
            Gui.drawModalRectWithCustomSizedTexture(x + 3, y + 3, 0, 0, 18, 18, 18, 18);
        }
    }
}
