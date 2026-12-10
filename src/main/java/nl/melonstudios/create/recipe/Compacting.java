package nl.melonstudios.create.recipe;

import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityBasin;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Create's compacting (MIT logic): a Mechanical Press over a Basin presses what lies in it. Create's own compacting
 * recipes (1.12 items) plus Create's automatic compacting: every crafting recipe that is a full 2x2 or 3x3 of one
 * item (9 nuggets -> ingot, 9 ingots -> block, 4 snowballs -> snow ...) works in the basin too.
 */
public final class Compacting {
    private Compacting() { }

    public static final class Recipe {
        public final List<ItemStack> items = new ArrayList<>();      // each needs its count (meta WILDCARD ok)
        @Nullable public FluidStack fluid;
        public final ItemStack out;
        public Recipe(ItemStack out) { this.out = out; }
        public Recipe in(ItemStack s) { this.items.add(s); return this; }
        public Recipe fluid(String name, int mb) { this.fluid = FluidRegistry.getFluidStack(name, mb); return this; }
    }

    private static List<Recipe> table;
    /** add-on recipes (Loconautics cerisene block), added before the first lookup */
    public static final List<Recipe> EXTRA = new ArrayList<>();

    /** Create's compacting list + auto-compacting from the crafting table (built on first use, after all mods load) */
    public static List<Recipe> all() {
        if (table != null) return table;
        List<Recipe> t = new ArrayList<>();
        t.add(new Recipe(new ItemStack(Blocks.STONE, 1, 5)).in(new ItemStack(Items.FLINT, 2)).in(new ItemStack(Blocks.GRAVEL)).fluid("lava", 100));
        t.add(new Recipe(new ItemStack(Blocks.STONE, 1, 1)).in(new ItemStack(Items.FLINT, 2)).in(new ItemStack(Blocks.SAND, 1, 1)).fluid("lava", 100));
        // 1.12 has no calcite: diorite from flint + nether quartz (the vanilla diorite ingredient)
        t.add(new Recipe(new ItemStack(Blocks.STONE, 1, 3)).in(new ItemStack(Items.FLINT, 2)).in(new ItemStack(Items.QUARTZ)).fluid("lava", 100));
        t.add(new Recipe(new ItemStack(ItemInit.INGREDIENT, 1, 30)).in(new ItemStack(Items.EGG)).in(new ItemStack(Items.SUGAR)).in(new ItemStack(ItemInit.INGREDIENT, 1, 2)));
        t.add(new Recipe(new ItemStack(Blocks.ICE)).in(new ItemStack(Blocks.SNOW, 9)));
        net.minecraft.item.Item bar = net.minecraft.item.Item.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("create", "bar_of_chocolate"));
        if (bar != null) t.add(new Recipe(new ItemStack(bar)).fluid("chocolate", 250));
        t.addAll(EXTRA);
        t.removeIf(r -> r.fluid == null && r.items.isEmpty());
        for (IRecipe r : CraftingManager.REGISTRY) {                     // auto-compacting
            List<Ingredient> ing = r.getIngredients();
            if ((ing.size() != 4 && ing.size() != 9) || r.getRecipeOutput().isEmpty() || !r.canFit(ing.size() == 4 ? 2 : 3, ing.size() == 4 ? 2 : 3)) continue;
            ItemStack[] first = ing.get(0).getMatchingStacks();
            if (first.length == 0) continue;
            ItemStack one = first[0];
            boolean same = true;
            for (Ingredient i : ing) if (!i.apply(one)) { same = false; break; }
            if (!same) continue;
            ItemStack in = one.copy();
            in.setCount(ing.size());
            t.add(new Recipe(r.getRecipeOutput().copy()).in(in));
        }
        table = t;
        return t;
    }

    private static boolean match(ItemStack want, ItemStack have) {
        return have.getItem() == want.getItem() && (want.getMetadata() == OreDictionary.WILDCARD_VALUE || want.getMetadata() == have.getMetadata())
                && (!want.hasTagCompound() || ItemStack.areItemStackTagsEqual(want, have));
    }

    private static int count(TileEntityBasin b, ItemStack want) {
        int n = 0;
        for (ItemStack s : b.inventory) if (match(want, s)) n += s.getCount();
        return n;
    }

    @Nullable
    private static FluidTank tankWith(TileEntityBasin b, FluidStack f) {
        for (FluidTank t : b.fluid.getHandlers()) if (t.getFluid() != null && t.getFluid().isFluidEqual(f) && t.getFluidAmount() >= f.amount) return t;
        return null;
    }

    @Nullable
    public static Recipe find(@Nullable TileEntityBasin b) {
        if (b == null) return null;
        for (Recipe r : all()) {
            if (r.fluid != null && tankWith(b, r.fluid) == null) continue;
            boolean ok = true;
            for (ItemStack s : r.items) if (count(b, s) < s.getCount()) { ok = false; break; }
            if (ok && (r.fluid != null || !r.items.isEmpty())) return r;
        }
        return null;
    }

    /** use up one batch and put the result in the basin (falls out of the basin's output like a mixer result) */
    public static boolean apply(TileEntityBasin b, Recipe r) {
        if (find(b) != r) return false;
        if (r.fluid != null) tankWith(b, r.fluid).drainInternal(r.fluid.amount, true);
        for (ItemStack want : r.items) {
            int left = want.getCount();
            for (int i = 0; i < b.inventory.size() && left > 0; i++) {
                ItemStack s = b.inventory.get(i);
                if (!match(want, s)) continue;
                int take = Math.min(left, s.getCount());
                s.shrink(take);
                left -= take;
            }
            b.inventory.removeIf(ItemStack::isEmpty);
        }
        b.addOutput(r.out.copy());
        b.sync();
        return true;
    }
}
