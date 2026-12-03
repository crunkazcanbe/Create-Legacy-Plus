package nl.melonstudios.create.item;

import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import nl.melonstudios.create.init.ItemInit;

public final class ItemIngredient extends Item {
    public ItemIngredient() {
        this.setRegistryName("ingredient");
        this.setUnlocalizedName("create.ingredient");

        this.setHasSubtypes(true);
        this.setMaxDamage(0);

        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    public static final String[] NAME_LOOKUP = {
            "wheat_flour", "dough", "cinder_flour", "rose_quartz", "polished_rose_quartz", "powdered_obsidian",
            "sturdy_sheet", "propeller", "whisk", "brass_hand", "electron_tube", "transmitter", "pulp",
            "cardboard", "precision_mechanism", "andesite_alloy", "copper_ingot", "zinc_ingot", "brass_ingot",
            "copper_nugget", "zinc_nugget", "brass_nugget", "copper_sheet", "brass_sheet", "iron_sheet",
            "gold_sheet", "crushed_iron_ore", "crushed_gold_ore", "crushed_copper_ore", "crushed_zinc_ore",
            "blazecake_base", "blazecake",
            "refined_radiance", "shadow_steel",   // 32, 33 (Create Legacy+; no recipe, like Create 0.5+)
            // 34..42: Create 6 compat crushed ores for other mods' metals (shown only when that ore exists)
            "crushed_aluminum_ore", "crushed_lead_ore", "crushed_nickel_ore", "crushed_osmium_ore", "crushed_platinum_ore",
            "crushed_quicksilver_ore", "crushed_silver_ore", "crushed_tin_ore", "crushed_uranium_ore"
    };
    public static final int COMPAT_CRUSHED = 34;
    /** compat metal (oredict suffix) per meta 34.., and the ore that crushes into it */
    public static final String[] COMPAT_METALS = {"Aluminum", "Lead", "Nickel", "Osmium", "Platinum", "Quicksilver", "Silver", "Tin", "Uranium"};
    public static final String[][] COMPAT_ORES = {{"oreAluminum", "oreAluminium"}, {"oreLead"}, {"oreNickel"}, {"oreOsmium"}, {"orePlatinum"},
            {"oreCinnabar", "oreQuicksilver"}, {"oreSilver"}, {"oreTin"}, {"oreUranium"}};

    /** a compat crushed ore is only worth showing when some mod adds its ore */
    public static boolean compatPresent(int meta) {
        if (meta < COMPAT_CRUSHED || meta >= COMPAT_CRUSHED + COMPAT_METALS.length) return true;
        for (String ore : COMPAT_ORES[meta - COMPAT_CRUSHED]) if (!net.minecraftforge.oredict.OreDictionary.getOres(ore, false).isEmpty()) return true;
        return false;
    }

    @Override
    public String getUnlocalizedName(ItemStack stack) {
        int metadata = stack.getMetadata();
        return metadata < NAME_LOOKUP.length ? "item.create." + NAME_LOOKUP[metadata] : "item.create.ingredient";
    }

    @Override
    protected boolean isInCreativeTab(CreativeTabs targetTab) {
        return targetTab == ItemInit.TAB_CREATE || targetTab == CreativeTabs.SEARCH;
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (this.isInCreativeTab(tab)) {
            for (int i = 0; i < NAME_LOOKUP.length; i++) if (compatPresent(i)) items.add(new ItemStack(this, 1, i));
        }
    }
}
