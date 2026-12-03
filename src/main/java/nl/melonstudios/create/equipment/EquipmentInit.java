package nl.melonstudios.create.equipment;

import net.minecraft.block.Block;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.event.RegisterStressValuesEvent;

/**
 * Create Legacy+ equipment group (port of Create's content/equipment, MIT, simibubi/Create): backtanks, diving gear,
 * extendo grip, potato cannon, toolboxes, wand of symmetry, clipboard and crafting blueprint. Registers itself (own
 * registry events) so the shared BlockInit/ItemInit stay untouched.
 * <p>
 * Netherite does not exist in 1.12: the "netherite" pieces keep Create's names and are made from the copper piece +
 * obsidian sturdy sheets (or an 'ingotNetherite' from a backport mod, see recipes/tools/netherite_*.json).
 */
@Mod.EventBusSubscriber(modid = "create")
public final class EquipmentInit {
    /** Create's AllArmorMaterials.COPPER ({helmet 2, chest 4, legs 3, boots 1}, enchantability 7) */
    public static final ItemArmor.ArmorMaterial COPPER = EnumHelper.addArmorMaterial("CREATE$COPPER", "create:copper",
            7, new int[]{1, 3, 4, 2}, 7, SoundEvents.ITEM_ARMOR_EQUIP_GOLD, 0.0F);
    /** vanilla netherite stats (3/8/6/3, toughness 3) */
    public static final ItemArmor.ArmorMaterial NETHERITE = EnumHelper.addArmorMaterial("CREATE$NETHERITE", "create:netherite",
            37, new int[]{3, 6, 8, 3}, 15, SoundEvents.ITEM_ARMOR_EQUIP_DIAMOND, 3.0F);

    public static final ItemBacktank COPPER_BACKTANK = new ItemBacktank("copper", COPPER, false);
    public static final ItemBacktank NETHERITE_BACKTANK = new ItemBacktank("netherite", NETHERITE, true);
    public static final ItemDivingArmor COPPER_DIVING_HELMET = new ItemDivingArmor("copper", COPPER, EntityEquipmentSlot.HEAD, false);
    public static final ItemDivingArmor NETHERITE_DIVING_HELMET = new ItemDivingArmor("netherite", NETHERITE, EntityEquipmentSlot.HEAD, true);
    public static final ItemDivingArmor COPPER_DIVING_BOOTS = new ItemDivingArmor("copper", COPPER, EntityEquipmentSlot.FEET, false);
    public static final ItemDivingArmor NETHERITE_DIVING_BOOTS = new ItemDivingArmor("netherite", NETHERITE, EntityEquipmentSlot.FEET, true);
    public static final ItemExtendoGrip EXTENDO_GRIP = new ItemExtendoGrip();
    public static final ItemPotatoCannon POTATO_CANNON = new ItemPotatoCannon();
    public static final ItemSymmetryWand WAND_OF_SYMMETRY = new ItemSymmetryWand();
    public static final ItemCraftingBlueprint CRAFTING_BLUEPRINT = new ItemCraftingBlueprint();

    public static final BlockBacktank COPPER_BACKTANK_BLOCK = new BlockBacktank("copper", false);
    public static final BlockBacktank NETHERITE_BACKTANK_BLOCK = new BlockBacktank("netherite", true);
    public static final BlockToolbox[] TOOLBOXES = new BlockToolbox[16];
    public static final ItemBlockToolbox[] TOOLBOX_ITEMS = new ItemBlockToolbox[16];
    public static final BlockClipboard CLIPBOARD_BLOCK = new BlockClipboard();
    public static final ItemClipboard CLIPBOARD = new ItemClipboard(CLIPBOARD_BLOCK);

    static {
        COPPER_BACKTANK_BLOCK.item = COPPER_BACKTANK;
        NETHERITE_BACKTANK_BLOCK.item = NETHERITE_BACKTANK;
        COPPER_BACKTANK.block = COPPER_BACKTANK_BLOCK;
        NETHERITE_BACKTANK.block = NETHERITE_BACKTANK_BLOCK;
        for (EnumDyeColor c : EnumDyeColor.values()) {
            TOOLBOXES[c.getMetadata()] = new BlockToolbox(c);
            TOOLBOX_ITEMS[c.getMetadata()] = new ItemBlockToolbox(TOOLBOXES[c.getMetadata()]);
        }
    }

    private static Item[] items() {
        Item[] base = {COPPER_BACKTANK, NETHERITE_BACKTANK, COPPER_DIVING_HELMET, NETHERITE_DIVING_HELMET,
                COPPER_DIVING_BOOTS, NETHERITE_DIVING_BOOTS, EXTENDO_GRIP, POTATO_CANNON, WAND_OF_SYMMETRY, CLIPBOARD,
                CRAFTING_BLUEPRINT};
        Item[] all = new Item[base.length + 16];
        System.arraycopy(base, 0, all, 0, base.length);
        // Create lists brown first (the default toolbox)
        all[base.length] = TOOLBOX_ITEMS[EnumDyeColor.BROWN.getMetadata()];
        int k = base.length + 1;
        for (EnumDyeColor c : EnumDyeColor.values()) if (c != EnumDyeColor.BROWN) all[k++] = TOOLBOX_ITEMS[c.getMetadata()];
        return all;
    }

    @SubscribeEvent
    public static void registerBlocks(RegistryEvent.Register<Block> event) {
        event.getRegistry().registerAll(COPPER_BACKTANK_BLOCK, NETHERITE_BACKTANK_BLOCK, CLIPBOARD_BLOCK);
        event.getRegistry().registerAll(TOOLBOXES);
        GameRegistry.registerTileEntity(TileEntityBacktank.class, new ResourceLocation("create", "backtank"));
        GameRegistry.registerTileEntity(TileEntityToolbox.class, new ResourceLocation("create", "toolbox"));
        GameRegistry.registerTileEntity(TileEntityClipboard.class, new ResourceLocation("create", "clipboard"));
    }

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) {
        event.getRegistry().registerAll(items());
    }

    @SubscribeEvent
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        event.getRegistry().register(EntityEntryBuilder.create().entity(EntityPotatoProjectile.class)
                .factory(EntityPotatoProjectile::new).id("create:potato_projectile", 40).name("create.potato_projectile")
                .tracker(64, 1, true).build());
        event.getRegistry().register(EntityEntryBuilder.create().entity(EntityBlueprint.class)
                .factory(EntityBlueprint::new).id("create:crafting_blueprint", 41).name("create.crafting_blueprint")
                .tracker(64, Integer.MAX_VALUE, false).build());
        if (FMLCommonHandler.instance().getSide().isClient()) EquipmentClient.registerEntityRenderers();
    }

    @SubscribeEvent
    public static void registerRecipes(RegistryEvent.Register<IRecipe> event) {
        event.getRegistry().register(new RecipeToolboxDyeing().setRegistryName(new ResourceLocation("create", "toolbox_dyeing")));
    }

    /** Create's Stress.setImpact(4) on the backtank */
    @SubscribeEvent
    public static void stress(RegisterStressValuesEvent event) {
        event.registerStress(COPPER_BACKTANK_BLOCK, 4.0F);
        event.registerStress(NETHERITE_BACKTANK_BLOCK, 4.0F);
    }

    @SideOnly(Side.CLIENT)
    @SubscribeEvent
    public static void models(ModelRegistryEvent event) {
        for (Item item : items()) CreateLegacy.proxy.setItemModel(item);
    }

    private EquipmentInit() { }
}
