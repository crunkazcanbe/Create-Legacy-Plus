package nl.melonstudios.create.util.filter;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.item.ItemFilter;

/**
 * Create's FilterItemStack.test / FilterItem.testDirect (MIT, simibubi/Create) for 1.12 ItemStacks.
 * Any block with a filter slot calls {@link #test}: a plain item matches by item (+meta unless damageable),
 * a Filter matches its 18-item list (allow/deny, respect NBT, nested filters), an Attribute Filter its attribute list.
 * Funnels, deployers and saws already route through ItemFilterExact, which delegates here.
 */
public final class FilterHelper {
    public static final String ITEMS = "Items", RESPECT_NBT = "RespectNBT", BLACKLIST = "Blacklist",
            ATTRIBUTES = "Attributes", MODE = "WhitelistMode";
    /** AttributeFilterWhitelistMode */
    public static final int WHITELIST_DISJ = 0, WHITELIST_CONJ = 1, ATTR_BLACKLIST = 2;

    private FilterHelper() { }

    public static boolean isFilter(ItemStack s) { return s.getItem() instanceof ItemFilter || s.getItem() instanceof nl.melonstudios.create.legacyplus.LPLogistics.PackageFilter; }

    public static boolean test(ItemStack filter, ItemStack stack) { return test(filter, stack, false, 0); }

    private static boolean test(ItemStack filter, ItemStack stack, boolean matchNBT, int depth) {
        if (filter.isEmpty()) return true;
        if (filter.getItem() instanceof nl.melonstudios.create.legacyplus.LPLogistics.PackageFilter)   // Create's PackageFilterItem
            return nl.melonstudios.create.legacyplus.LPLogistics.PackageFilter.test(filter, stack);
        if (!(filter.getItem() instanceof ItemFilter) || depth > 8 || !filter.hasTagCompound()) return testDirect(filter, stack, matchNBT);
        NBTTagCompound tag = filter.getTagCompound();
        if (((ItemFilter) filter.getItem()).attribute) return testAttributes(filter, tag, stack);
        if (!tag.hasKey(ITEMS)) return testDirect(filter, stack, matchNBT);
        boolean respect = tag.getBoolean(RESPECT_NBT), blacklist = tag.getBoolean(BLACKLIST);
        ItemStackHandler items = items(filter, 18);
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack in = items.getStackInSlot(i);
            if (!in.isEmpty() && test(in, stack, respect, depth + 1)) return !blacklist;
        }
        return blacklist;
    }

    private static boolean testAttributes(ItemStack filter, NBTTagCompound tag, ItemStack stack) {
        NBTTagList list = tag.getTagList(ATTRIBUTES, 10);
        if (list.tagCount() == 0) return testDirect(filter, stack, false);
        int mode = tag.getInteger(MODE);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound c = list.getCompoundTagAt(i);
            boolean matches = ItemAttribute.read(c).appliesTo(stack) != c.getBoolean("Inverted");
            if (matches) {
                if (mode == ATTR_BLACKLIST) return false;
                if (mode == WHITELIST_DISJ) return true;
            } else if (mode == WHITELIST_CONJ) return false;
        }
        return mode != WHITELIST_DISJ;
    }

    /** Create's FilterItem.testDirect: same item (and data when matchNBT) */
    public static boolean testDirect(ItemStack filter, ItemStack stack, boolean matchNBT) {
        if (stack.isEmpty() || filter.getItem() != stack.getItem()) return false;
        if (!stack.isItemStackDamageable() && filter.getMetadata() != stack.getMetadata()) return false;
        if (!matchNBT) return true;
        return stack.getItemDamage() == filter.getItemDamage() && ItemStack.areItemStackTagsEqual(filter, stack);
    }

    /** the ghost item list a Filter / Linked Controller keeps in its NBT ("Items", ItemStackHandler format) */
    public static ItemStackHandler items(ItemStack holder, int size) {
        ItemStackHandler h = new ItemStackHandler(size);
        if (holder.hasTagCompound() && holder.getTagCompound().hasKey(ITEMS, 10)) {
            h.deserializeNBT(holder.getTagCompound().getCompoundTag(ITEMS));
            if (h.getSlots() != size) {                 // older data with another size: copy what fits
                ItemStackHandler fixed = new ItemStackHandler(size);
                for (int i = 0; i < Math.min(size, h.getSlots()); i++) fixed.setStackInSlot(i, h.getStackInSlot(i));
                h = fixed;
            }
        }
        return h;
    }

    /** Create's ItemHelper.containerContentsFromHandler: drop the tag when the list is empty */
    public static void saveItems(ItemStack holder, ItemStackHandler h) {
        boolean any = false;
        for (int i = 0; i < h.getSlots(); i++) any |= !h.getStackInSlot(i).isEmpty();
        if (any) tag(holder).setTag(ITEMS, h.serializeNBT());
        else if (holder.hasTagCompound()) holder.getTagCompound().removeTag(ITEMS);
        cleanup(holder);
    }

    /** an empty tag would stop the item stacking with fresh ones */
    public static void cleanup(ItemStack s) {
        if (s.hasTagCompound() && s.getTagCompound().hasNoTags()) s.setTagCompound(null);
    }

    public static NBTTagCompound tag(ItemStack s) {
        if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
        return s.getTagCompound();
    }
}
