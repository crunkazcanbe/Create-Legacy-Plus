package nl.melonstudios.create.util.filter;

import net.minecraft.block.Block;
import net.minecraft.block.BlockShulkerBox;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLiving;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.init.Items;
import net.minecraft.item.*;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.oredict.OreDictionary;

import java.util.*;
import java.util.function.Predicate;

/**
 * Item attributes for the Attribute Filter - port of Create's ItemAttribute / AllItemAttributeTypes (MIT,
 * simibubi/Create) to 1.12: tags become ore dictionary names. Skipped (no 1.12 equivalent or client-only data):
 * washable/hauntable/crushable (recipe types), compostable, creative tab, dye colour.
 * An attribute is (type, value); singletons have an empty value. The list a reference item offers is built the same way
 * on client and server so the GUI can address attributes by index.
 */
public final class ItemAttribute {
    public final String type, value;

    private ItemAttribute(String type, String value) { this.type = type; this.value = value; }

    private static final Map<String, Predicate<ItemStack>> SINGLETONS = new LinkedHashMap<>();
    private static final Map<String, String> SINGLETON_TEXT = new HashMap<>();

    private static void singleton(String id, String text, Predicate<ItemStack> p) { SINGLETONS.put(id, p); SINGLETON_TEXT.put(id, text); }

    static {
        singleton("placeable", "is placeable", s -> s.getItem() instanceof ItemBlock || s.getItem() instanceof ItemBlockSpecial);
        singleton("consumable", "can be eaten", s -> s.getItem() instanceof ItemFood);
        singleton("fluid_container", "can store fluids", s -> FluidUtil.getFluidHandler(s.copy()) != null);
        singleton("enchanted", "is enchanted", ItemStack::isItemEnchanted);
        singleton("max_enchanted", "is enchanted at max level", ItemAttribute::maxEnchanted);
        singleton("renamed", "has a custom name", ItemStack::hasDisplayName);
        singleton("damaged", "is damaged", ItemStack::isItemDamaged);
        singleton("badly_damaged", "is heavily damaged", s -> s.isItemDamaged() && (float) s.getItemDamage() / s.getMaxDamage() > 3 / 4f);
        singleton("not_stackable", "does not stack", s -> !s.isStackable());
        singleton("equipable", "can be equipped", s -> EntityLiving.getSlotForItemStack(s).getSlotType() == EntityEquipmentSlot.Type.ARMOR);
        singleton("furnace_fuel", "is furnace fuel", TileEntityFurnace::isItemFuel);
        singleton("smeltable", "can be smelted", s -> !FurnaceRecipes.instance().getSmeltingResult(s).isEmpty());
        singleton("smokable", "can be smoked", s -> s.getItem() instanceof ItemFood && !FurnaceRecipes.instance().getSmeltingResult(s).isEmpty());
    }

    private static boolean maxEnchanted(ItemStack s) {
        for (Map.Entry<Enchantment, Integer> e : EnchantmentHelper.getEnchantments(s).entrySet())
            if (e.getKey().getMaxLevel() <= e.getValue()) return true;
        return false;
    }

    /** every attribute the stack has, in a stable order (Create: ItemAttributeType.getAllAttributes for each type) */
    public static List<ItemAttribute> listFor(ItemStack s) {
        List<ItemAttribute> l = new ArrayList<>();
        if (s.isEmpty()) return l;
        for (Map.Entry<String, Predicate<ItemStack>> e : SINGLETONS.entrySet())
            if (safe(e.getValue(), s)) l.add(new ItemAttribute(e.getKey(), ""));
        for (int id : OreDictionary.getOreIDs(s)) l.add(new ItemAttribute("in_tag", OreDictionary.getOreName(id)));
        if (s.getItem().getRegistryName() != null) l.add(new ItemAttribute("added_by", s.getItem().getRegistryName().getResourceDomain()));
        for (Enchantment ench : EnchantmentHelper.getEnchantments(s).keySet())
            if (ench.getRegistryName() != null) l.add(new ItemAttribute("has_enchant", ench.getRegistryName().toString()));
        Block b = Block.getBlockFromItem(s.getItem());
        if (b instanceof BlockShulkerBox) l.add(new ItemAttribute("shulker_fill_level", shulkerFill(s)));
        FluidStack fluid = fluidIn(s);
        if (fluid != null) l.add(new ItemAttribute("has_fluid", fluid.getFluid().getName()));
        if (s.hasDisplayName()) l.add(new ItemAttribute("has_name", s.getDisplayName()));
        if (s.getItem() == Items.WRITTEN_BOOK && s.hasTagCompound()) {
            l.add(new ItemAttribute("book_author", s.getTagCompound().getString("author")));
            l.add(new ItemAttribute("book_copy", String.valueOf(s.getTagCompound().getInteger("generation"))));
        }
        return l;
    }

    private static boolean safe(Predicate<ItemStack> p, ItemStack s) {
        try { return p.test(s); } catch (RuntimeException ex) { return false; }   // other mods' items can throw on odd queries
    }

    public boolean appliesTo(ItemStack s) {
        if (s.isEmpty()) return false;
        Predicate<ItemStack> single = SINGLETONS.get(this.type);
        if (single != null) return safe(single, s);
        switch (this.type) {
            case "in_tag":
                for (int id : OreDictionary.getOreIDs(s)) if (OreDictionary.getOreName(id).equals(this.value)) return true;
                return false;
            case "added_by": return s.getItem().getRegistryName() != null && s.getItem().getRegistryName().getResourceDomain().equals(this.value);
            case "has_enchant":
                for (Enchantment ench : EnchantmentHelper.getEnchantments(s).keySet())
                    if (ench.getRegistryName() != null && ench.getRegistryName().toString().equals(this.value)) return true;
                return false;
            case "shulker_fill_level": return Block.getBlockFromItem(s.getItem()) instanceof BlockShulkerBox && shulkerFill(s).equals(this.value);
            case "has_fluid": { FluidStack f = fluidIn(s); return f != null && f.getFluid().getName().equals(this.value); }
            case "has_name": return s.hasDisplayName() && s.getDisplayName().equals(this.value);
            case "book_author": return s.getItem() == Items.WRITTEN_BOOK && s.hasTagCompound() && s.getTagCompound().getString("author").equals(this.value);
            case "book_copy": return s.getItem() == Items.WRITTEN_BOOK && s.hasTagCompound() && String.valueOf(s.getTagCompound().getInteger("generation")).equals(this.value);
            default: return false;
        }
    }

    private static FluidStack fluidIn(ItemStack s) {
        IFluidHandlerItem h = FluidUtil.getFluidHandler(s.copy());
        if (h == null) return null;
        for (IFluidTankProperties p : h.getTankProperties()) if (p.getContents() != null && p.getContents().amount > 0) return p.getContents();
        return null;
    }

    private static String shulkerFill(ItemStack s) {
        NBTTagCompound bet = s.hasTagCompound() ? s.getTagCompound().getCompoundTag("BlockEntityTag") : new NBTTagCompound();
        NBTTagList items = bet.getTagList("Items", 10);
        if (items.tagCount() == 0) return "empty";
        int full = 0;
        for (int i = 0; i < items.tagCount(); i++) {
            ItemStack in = new ItemStack(items.getCompoundTagAt(i));
            if (!in.isEmpty() && in.getCount() >= in.getMaxStackSize()) full++;
        }
        return full >= 27 ? "full" : "partial";
    }

    /** Create's ItemAttribute.format: readable line, "not" when inverted */
    public String format(boolean inverted) {
        String t = SINGLETON_TEXT.get(this.type);
        if (t != null) return inverted ? t.replaceFirst("^(is|can|has|does not) ", m(t)) : t;
        String not = inverted ? "not " : "";
        switch (this.type) {
            case "in_tag": return "is " + not + "in #" + this.value;
            case "added_by": return "was " + not + "added by " + modName(this.value);
            case "has_enchant": {
                Enchantment e = Enchantment.getEnchantmentByLocation(this.value);
                return (inverted ? "is not enchanted with " : "is enchanted with ") + (e == null ? this.value : net.minecraft.util.text.translation.I18n.translateToLocal(e.getName()));
            }
            case "shulker_fill_level": return "is " + not + this.value;
            case "has_fluid": return (inverted ? "does not contain " : "contains ") + this.value;
            case "has_name": return (inverted ? "is not named " : "is named ") + this.value;
            case "book_author": return (inverted ? "was not written by " : "was written by ") + this.value;
            case "book_copy": return "is " + not + (this.value.equals("0") ? "an original" : this.value.equals("1") ? "a copy" : "a copy of a copy");
            default: return this.type;
        }
    }

    private static String m(String t) {
        if (t.startsWith("is ")) return "is not ";
        if (t.startsWith("can ")) return "cannot ";
        if (t.startsWith("has ")) return "does not have ";
        return "does ";   // "does not stack" -> "does stack"
    }

    private static String modName(String modid) {
        net.minecraftforge.fml.common.ModContainer mc = net.minecraftforge.fml.common.Loader.instance().getIndexedModList().get(modid);
        return mc == null ? modid : mc.getName();
    }

    public NBTTagCompound write(NBTTagCompound nbt) { nbt.setString("T", this.type); nbt.setString("V", this.value); return nbt; }

    public static ItemAttribute read(NBTTagCompound nbt) { return new ItemAttribute(nbt.getString("T"), nbt.getString("V")); }

    @Override
    public boolean equals(Object o) { return o instanceof ItemAttribute && ((ItemAttribute) o).type.equals(this.type) && ((ItemAttribute) o).value.equals(this.value); }

    @Override
    public int hashCode() { return this.type.hashCode() * 31 + this.value.hashCode(); }
}
