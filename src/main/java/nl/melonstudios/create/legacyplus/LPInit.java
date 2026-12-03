package nl.melonstudios.create.legacyplus;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import com.melonstudios.melonlib.recipe.Ingredient;
import net.minecraft.block.Block;
import net.minecraft.init.Items;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.registries.GameData;
import nl.melonstudios.create.event.RegisterStressValuesEvent;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.item.ItemSandpaper;
import nl.melonstudios.create.recipe.MixingRecipe;
import nl.melonstudios.create.recipe.server.DeployerRecipes;
import nl.melonstudios.create.recipe.server.MixingRecipes;

import java.util.ArrayList;
import java.util.List;

/**
 * Create Legacy+ completion group (requested feature), ported from
 * simibubi/Create (MIT) - logic only; every texture/model/lang line is our own. Registers itself, like the equipment
 * group, so the shared BlockInit/ItemInit stay untouched.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class LPInit {
    private LPInit() { }

    // ---- items
    public static final Item BUILDERS_TEA = LPItems.named(new LPItems.BuildersTea(), "builders_tea");
    public static final Item BAR_OF_CHOCOLATE = LPItems.food("bar_of_chocolate", 6, 0.3F);
    public static final Item SWEET_ROLL = LPItems.food("sweet_roll", 6, 0.8F);
    public static final Item CHOCOLATE_BERRIES = LPItems.food("chocolate_glazed_berries", 7, 0.8F);
    public static final Item HONEYED_APPLE = LPItems.food("honeyed_apple", 8, 0.8F);
    public static final Item CARDBOARD_SWORD = LPItems.named(new LPItems.CardboardSword(), "cardboard_sword");
    public static final Item RED_SAND_PAPER = new ItemSandpaper("red_sand_paper");
    public static final Item CHROMATIC_COMPOUND = LPItems.named(new LPItems.ChromaticCompound(), "chromatic_compound");
    public static final Item CREATIVE_BLAZE_CAKE = LPItems.named(new LPItems.CreativeBlazeCake(), "creative_blaze_cake");
    public static final Item PACKAGE_FILTER = LPItems.named(new LPLogistics.PackageFilter(), "package_filter");
    public static final Item SHOPPING_LIST = LPItems.named(new LPLogistics.ShoppingList(), "shopping_list");
    public static final Item WORLDSHAPER = LPItems.named(new Worldshaper(), "handheld_worldshaper");

    // ---- blocks
    public static final Block CARDBOARD_BLOCK = LPBlocks.named(new LPBlocks.Cardboard(), "cardboard_block");
    public static final Block BOUND_CARDBOARD_BLOCK = LPBlocks.named(new LPBlocks.Cardboard(), "bound_cardboard_block");
    public static final LPBlocks.SailFrame[] SAIL_FRAMES = new LPBlocks.SailFrame[6];
    public static final Block MYSTERIOUS_CUCKOO_CLOCK = LPBlocks.named(new LPBlocks.MysteriousCuckooClock(), "mysterious_cuckoo_clock");
    public static final Block CREATIVE_CRATE = LPBlocks.named(new BlockCreativeStorage(false), "creative_crate");
    public static final Block CREATIVE_FLUID_TANK = LPBlocks.named(new BlockCreativeStorage(true), "creative_fluid_tank");
    public static final BlockValveHandle[] VALVE_HANDLES = new BlockValveHandle[17];   // [0] = copper, [1+dye meta] = dyed
    public static final Block STICKER = LPBlocks.named(new BlockSticker(), "sticker");
    public static final Block SMART_CHUTE = LPBlocks.named(new BlockSmartChute(), "smart_chute");
    public static final Block NOZZLE = LPBlocks.named(new BlockNozzle(), "nozzle");
    public static final Block ELEVATOR_PULLEY = LPBlocks.named(new Elevator.PulleyBlock(), "elevator_pulley");
    public static final Block ELEVATOR_CONTACT = LPBlocks.named(new Elevator.ContactBlock(), "elevator_contact");
    public static final Block CONTRAPTION_CONTROLS = LPBlocks.named(new ContraptionControls(), "contraption_controls");
    public static final Block MECHANICAL_ROLLER = LPBlocks.named(new BlockRoller(), "mechanical_roller");
    public static final Block LARGE_BOGEY = LPBlocks.named(new nl.melonstudios.create.block.train.BlockBogey(true), "large_bogey");
    public static final Block REPACKAGER = LPBlocks.named(new LPLogistics.Repackager(), "repackager");
    public static final Block REDSTONE_REQUESTER = LPBlocks.named(new LPLogistics.Requester(), "redstone_requester");
    public static final Block FACTORY_GAUGE = LPBlocks.named(new FactoryPanels.PanelBlock(), "factory_gauge");
    public static final LPLogistics.TableCloth[] TABLE_CLOTHS = new LPLogistics.TableCloth[19];   // 16 dyes + andesite, brass, copper
    public static final Postbox.PostboxBlock[] POSTBOXES = new Postbox.PostboxBlock[16];          // by dye meta

    private static final List<Block> BLOCKS = new ArrayList<>();
    private static final List<Item> ITEMS = new ArrayList<>();

    static {
        RED_SAND_PAPER.setCreativeTab(ItemInit.TAB_CREATE);
        for (EnumFacing f : EnumFacing.VALUES) {
            SAIL_FRAMES[f.getIndex()] = new LPBlocks.SailFrame(f);
            SAIL_FRAMES[f.getIndex()].setCreativeTab(ItemInit.TAB_CREATE);
        }
        LPBlocks.SailFrame.ITEM = new ItemBlock(SAIL_FRAMES[EnumFacing.NORTH.getIndex()]).setRegistryName("create", "sail_frame")
                .setUnlocalizedName("create.sail_frame").setCreativeTab(ItemInit.TAB_CREATE);
        VALVE_HANDLES[0] = new BlockValveHandle(null);
        for (EnumDyeColor c : EnumDyeColor.values()) VALVE_HANDLES[1 + c.getMetadata()] = new BlockValveHandle(c);
        for (BlockValveHandle v : VALVE_HANDLES) v.setCreativeTab(ItemInit.TAB_CREATE);
        for (EnumDyeColor c : EnumDyeColor.values())
            TABLE_CLOTHS[c.getMetadata()] = LPBlocks.named(new LPLogistics.TableCloth(c, ""), c.getName() + "_table_cloth");
        for (EnumDyeColor c : EnumDyeColor.values())
            POSTBOXES[c.getMetadata()] = LPBlocks.named(new Postbox.PostboxBlock(c), c.getName() + "_postbox");
        String[] metals = {"andesite", "brass", "copper"};
        for (int i = 0; i < 3; i++) TABLE_CLOTHS[16 + i] = LPBlocks.named(new LPLogistics.TableCloth(null, metals[i]), metals[i] + "_table_cloth");

        // registration order = creative tab order (Create's AllBlocks / AllItems order, roughly)
        for (Block b : new Block[]{ELEVATOR_PULLEY, ELEVATOR_CONTACT, CONTRAPTION_CONTROLS, MECHANICAL_ROLLER, STICKER, NOZZLE, SMART_CHUTE}) BLOCKS.add(b);
        for (BlockValveHandle v : VALVE_HANDLES) BLOCKS.add(v);
        BLOCKS.add(MYSTERIOUS_CUCKOO_CLOCK);
        BLOCKS.add(LARGE_BOGEY);
        for (Block b : new Block[]{REPACKAGER, REDSTONE_REQUESTER, FACTORY_GAUGE}) BLOCKS.add(b);
        for (Block b : TABLE_CLOTHS) BLOCKS.add(b);
        for (Block b : POSTBOXES) BLOCKS.add(b);
        for (Block b : new Block[]{CARDBOARD_BLOCK, BOUND_CARDBOARD_BLOCK, CREATIVE_CRATE, CREATIVE_FLUID_TANK}) BLOCKS.add(b);

        for (Block b : BLOCKS) {
            Item it = b instanceof BlockCreativeStorage ? new BlockCreativeStorage.ItemCreative(b)
                    : b == FACTORY_GAUGE ? new FactoryPanels.GaugeItem(b) : new ItemBlock(b);
            ITEMS.add(it.setRegistryName(b.getRegistryName()));
        }
        ITEMS.add(LPBlocks.SailFrame.ITEM);
        for (Item i : new Item[]{PACKAGE_FILTER, SHOPPING_LIST, RED_SAND_PAPER, CARDBOARD_SWORD, BUILDERS_TEA, SWEET_ROLL, HONEYED_APPLE,
                CHOCOLATE_BERRIES, BAR_OF_CHOCOLATE, CHROMATIC_COMPOUND, CREATIVE_BLAZE_CAKE, WORLDSHAPER, MinecartContraptionItem.ITEM}) ITEMS.add(i);
    }

    public static List<Item> items() { return ITEMS; }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        for (Block b : BLOCKS) event.getRegistry().register(b);
        event.getRegistry().registerAll(SAIL_FRAMES);
        reg(BlockValveHandle.TE.class, "valve_handle");
        reg(Postbox.TE.class, "postbox");
        reg(BlockCreativeStorage.CrateTE.class, "creative_crate");
        reg(BlockCreativeStorage.TankTE.class, "creative_fluid_tank");
        reg(BlockSmartChute.TE.class, "smart_chute");
        reg(BlockNozzle.TE.class, "nozzle");
        reg(Elevator.PulleyTE.class, "elevator_pulley");
        reg(Elevator.ContactTE.class, "elevator_contact");
        reg(ContraptionControls.TE.class, "contraption_controls");
        reg(BlockRoller.TE.class, "mechanical_roller");
        reg(LPBlocks.MysteriousClockTE.class, "mysterious_cuckoo_clock");
        reg(LPLogistics.RepackagerTE.class, "repackager");
        reg(LPLogistics.RequesterTE.class, "redstone_requester");
        reg(FactoryPanels.PanelTE.class, "factory_gauge");
        reg(LPLogistics.ClothTE.class, "table_cloth");
    }

    private static void reg(Class<? extends net.minecraft.tileentity.TileEntity> te, String name) {
        GameRegistry.registerTileEntity(te, new ResourceLocation("create", name));
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        for (Item i : ITEMS) event.getRegistry().register(i);
        for (LPBlocks.SailFrame f : SAIL_FRAMES) GameData.getBlockItemMap().forcePut(f, LPBlocks.SailFrame.ITEM);
    }

    /** Create's stress values (Stress.setImpact / setCapacity in AllBlocks) */
    @SubscribeEvent
    public static void stress(RegisterStressValuesEvent event) {
        for (BlockValveHandle v : VALVE_HANDLES) event.registerCapacity(v, 8.0F);
        event.registerStress(ELEVATOR_PULLEY, 4.0F);
        event.registerStress(MYSTERIOUS_CUCKOO_CLOCK, 1.0F);
    }

    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        // sails: frames count for windmills, stick to chassis, pick up with a wrench
        for (LPBlocks.SailFrame f : SAIL_FRAMES) {
            BlockDictionary.registerOre("create:sail", f, true);
            BlockDictionary.registerOre("create:wrenchPickup", f, true);
            BlockDictionary.registerOre("create:autoAttachToChassisRadial", f, true);
        }
        for (Block b : new Block[]{STICKER, NOZZLE, CONTRAPTION_CONTROLS, MECHANICAL_ROLLER, ELEVATOR_CONTACT, ELEVATOR_PULLEY, SMART_CHUTE})
            BlockDictionary.registerOre("create:wrenchPickup", b, true);
        for (Block b : VALVE_HANDLES) BlockDictionary.registerOre("create:wrenchPickup", b, true);

        // Create's sand paper polishing with the red paper too (deploying + hand sanding already handle ItemSandpaper)
        DeployerRecipes.instance.addRecipe("create:rose_quartz_polishing_red", Ingredient.of("gemRoseQuartz"),
                Ingredient.of(new ItemStack(RED_SAND_PAPER), false), new ItemStack(ItemInit.INGREDIENT, 1, 4),
                nl.melonstudios.create.recipe.DeployerRecipe.InputType.DAMAGE);

        Fluid choc = FluidRegistry.getFluid("chocolate"), tea = FluidRegistry.getFluid("builders_tea"), milk = FluidRegistry.getFluid("milk");
        // ponytail: no compacting machine in this port - Create compacts chocolate into bars; the mixer does it here
        if (choc != null) MixingRecipes.instance.addRecipe("create:bar_of_chocolate", MixingRecipe.builder()
                .setItemInputs().setFluidInputs(new FluidStack(choc, 250)).setItemOutputs(new ItemStack(BAR_OF_CHOCOLATE)).setProcessingTime64RPM(20).build());
        // Create's builder's tea: water + milk + leaves, heated
        if (tea != null && milk != null) MixingRecipes.instance.addRecipe("create:tea", MixingRecipe.builder()
                .setItemInputs("treeLeaves").setFluidInputs(new FluidStack(FluidRegistry.WATER, 250), new FluidStack(milk, 250))
                .setFluidOutputs(new FluidStack(tea, 500)).setRequiredHeat(1).setProcessingTime64RPM(40).build());
    }

    // ---- spout filling (Create's FillingRecipeGen): TileEntitySpout asks here before the fluid-container path
    /** {fluid name, mB, item or ore name, result id}; also read by the JEI filling page */
    public static final Object[][] FILLING = {
            {"builders_tea", 250, Items.GLASS_BOTTLE, "builders_tea"},
            {"honey", 250, Items.APPLE, "honeyed_apple"},
            {"milk", 250, Items.BREAD, "sweet_roll"},
            {"chocolate", 250, "cropBerry", "chocolate_glazed_berries"},
            {"chocolate", 250, "listAllberry", "chocolate_glazed_berries"},
    };

    /** fluid this item takes in a Legacy+ filling recipe (0 = none) */
    public static int fillAmount(ItemStack item, FluidStack fluid) {
        Object[] r = filling(item, fluid);
        return r == null ? 0 : (Integer) r[1];
    }

    public static ItemStack fillResult(ItemStack item, FluidStack fluid) {
        Object[] r = filling(item, fluid);
        if (r == null) return ItemStack.EMPTY;
        Item out = Item.REGISTRY.getObject(new ResourceLocation("create", (String) r[3]));
        return out == null ? ItemStack.EMPTY : new ItemStack(out);
    }

    private static Object[] filling(ItemStack item, FluidStack fluid) {
        if (item.isEmpty() || fluid == null) return null;
        for (Object[] r : FILLING) {
            if (!fluid.getFluid().getName().equals(r[0]) || fluid.amount < (Integer) r[1]) continue;
            if (r[2] instanceof Item ? item.getItem() == r[2] : hasOre(item, (String) r[2])) return r;
        }
        return null;
    }

    private static boolean hasOre(ItemStack s, String ore) {
        for (int id : net.minecraftforge.oredict.OreDictionary.getOreIDs(s)) if (net.minecraftforge.oredict.OreDictionary.getOreName(id).equals(ore)) return true;
        return false;
    }
}
