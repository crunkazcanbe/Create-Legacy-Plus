package nl.melonstudios.create.compat.jei;

import com.melonstudios.melonlib.recipe.FluidIngredient;
import com.melonstudios.melonlib.recipe.Ingredient;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Tuple;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.recipe.DeployerRecipe;
import nl.melonstudios.create.recipe.MixingRecipe;
import nl.melonstudios.create.recipe.PulverizationRecipe;
import nl.melonstudios.create.recipe.sequence.SequenceRecipe;
import nl.melonstudios.create.recipe.sequence.SequenceStep;
import nl.melonstudios.create.recipe.sequence.SequencedRecipes;
import nl.melonstudios.create.recipe.server.DeployerRecipes;
import nl.melonstudios.create.recipe.server.MillingRecipes;
import nl.melonstudios.create.recipe.server.MixingRecipes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** JEI pages for the machine recipes that were only in code (players could not look them up). */
final class ProcessRecipes {
    private ProcessRecipes() {}

    static List<JEIProcessRecipe> mixing() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        for (MixingRecipe m : MixingRecipes.instance.recipes.values()) {
            JEIProcessRecipe r = new JEIProcessRecipe();
            for (Ingredient i : m.itemInputs) r.in(i.getDisplayItems());
            for (FluidIngredient f : m.fluidInputs) if (!f.getDisplayFluids().isEmpty()) r.fluidInputs.add(f.getDisplayFluids().get(0));
            for (ItemStack o : m.itemOutputs) r.out(o, 1F);
            r.fluidOutputs.addAll(m.fluidOutputs);
            r.note = m.requiredHeat > 1 ? "Superheated (blaze burner + blaze cake)" : m.requiredHeat == 1 ? "Heated (blaze burner under the basin)" : "Mechanical mixer over a basin";
            list.add(r);
        }
        return list;
    }

    static List<JEIProcessRecipe> milling() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        for (PulverizationRecipe p : MillingRecipes.instance.getAllRecipes()) {
            if (p.input.getDisplayItems().isEmpty()) continue;        // compat ore that no mod adds
            JEIProcessRecipe r = new JEIProcessRecipe().in(p.input.getDisplayItems());
            for (Tuple<ItemStack, Float> t : p.results) r.out(t.getFirst(), t.getSecond());
            r.note = "Millstone or crushing wheels";
            list.add(r);
        }
        return list;
    }

    static List<JEIProcessRecipe> deploying() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        for (DeployerRecipe d : DeployerRecipes.instance.getAllRecipes()) {
            JEIProcessRecipe r = new JEIProcessRecipe().in(d.input.getDisplayItems()).in(d.applied.getDisplayItems()).out(d.result, 1F);
            r.note = "Item on a depot/belt, 2nd item in the deployer's hand";
            list.add(r);
        }
        return list;
    }

    static List<JEIProcessRecipe> assembly() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        for (java.util.Map.Entry<String, SequenceRecipe> e : SequencedRecipes.instance.recipes.entrySet()) {
            SequenceRecipe s = e.getValue();
            JEIProcessRecipe r = new JEIProcessRecipe().in(s.input.getDisplayItems());
            StringBuilder steps = new StringBuilder();
            for (SequenceStep step : s.steps) {
                if (steps.length() > 0) steps.append(", ");
                steps.append(step.name);
                if (step.data.hasKey("Applied")) r.in(Ingredient.read(step.data.getCompoundTag("Applied")).getDisplayItems());
            }
            r.out(s.result.expected, s.result.chance >= 100F ? 1F : s.result.chance / 100F);
            r.note = "Steps: " + steps + " (x" + s.repetitions + ")";
            list.add(r);
        }
        return list;
    }

    /** Mirrors TileEntityEncasedFan washing (water behind the fan). */
    static List<JEIProcessRecipe> washing() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        wash(list, OreDictionary.getOres("crushedIron"), new ItemStack(Items.IRON_NUGGET, 9), 1F);
        wash(list, OreDictionary.getOres("crushedGold"), new ItemStack(Items.GOLD_NUGGET, 9), 1F);
        wash(list, OreDictionary.getOres("crushedCopper"), new ItemStack(ItemInit.INGREDIENT, 9, 19), 1F);
        wash(list, OreDictionary.getOres("crushedZinc"), new ItemStack(ItemInit.INGREDIENT, 9, 20), 1F);
        for (String metal : nl.melonstudios.create.item.ItemIngredient.COMPAT_METALS) {
            List<ItemStack> nug = OreDictionary.getOres("nugget" + metal, false);
            if (nug.isEmpty() || OreDictionary.getOres("crushed" + metal, false).isEmpty()) continue;
            int meta = OreDictionary.getOres("crushed" + metal, false).get(0).getMetadata();
            if (!nl.melonstudios.create.item.ItemIngredient.compatPresent(meta)) continue;
            ItemStack o = nug.get(0).copy(); o.setCount(9);
            wash(list, OreDictionary.getOres("crushed" + metal), o, 1F);
        }
        wash(list, Collections.singletonList(new ItemStack(Blocks.GRAVEL)), new ItemStack(Items.FLINT), 0.25F).out(new ItemStack(Items.IRON_NUGGET), 0.125F);
        wash(list, Collections.singletonList(new ItemStack(Blocks.SAND)), new ItemStack(Items.CLAY_BALL), 0.25F);
        wash(list, Collections.singletonList(new ItemStack(Blocks.SAND, 1, 1)), new ItemStack(Items.GOLD_NUGGET), 0.125F);
        wash(list, Collections.singletonList(new ItemStack(Blocks.SOUL_SAND)), new ItemStack(Items.QUARTZ), 0.1F).out(new ItemStack(Items.GOLD_NUGGET), 0.02F);
        List<ItemStack> wool = new ArrayList<>();
        for (int i = 1; i < 16; i++) wool.add(new ItemStack(Blocks.WOOL, 1, i));
        wash(list, wool, new ItemStack(Blocks.WOOL), 1F);
        // Bits 'n' Bobs weathering (BnbInit.washing)
        for (net.minecraft.block.Block b : new net.minecraft.block.Block[]{nl.melonstudios.create.init.BlockInit.METAL_GIRDER,
                nl.melonstudios.create.bitsnbobs.BnbInit.GIRDER_STRUT, nl.melonstudios.create.init.BlockInit.METAL_BRACKET}) {
            ItemStack in = new ItemStack(b);
            ItemStack out = nl.melonstudios.create.bitsnbobs.BnbInit.washing(in);
            if (!out.isEmpty()) wash(list, Collections.singletonList(in), out, 1F).note = "Encased fan blowing through water: weathers it";
        }
        return list;
    }

    /** Create's compacting: press over a basin (Compacting: Create's list + full 2x2 / 3x3 crafting recipes) */
    static List<JEIProcessRecipe> compacting() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        for (nl.melonstudios.create.recipe.Compacting.Recipe c : nl.melonstudios.create.recipe.Compacting.all()) {
            JEIProcessRecipe r = new JEIProcessRecipe();
            for (ItemStack s : c.items) r.in(Collections.singletonList(s.copy()));
            if (c.fluid != null) r.fluidInputs.add(c.fluid.copy());
            r.out(c.out.copy(), 1F);
            r.note = "Mechanical press over a basin";
            list.add(r);
        }
        return list;
    }

    /** Create's haunting: fan blowing through fire on soul sand or a soul-lit blaze burner */
    static List<JEIProcessRecipe> haunting() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        for (Object[] row : nl.melonstudios.create.tileentity.actor.TileEntityEncasedFan.hauntingTable()) {
            JEIProcessRecipe r = new JEIProcessRecipe().in(Collections.singletonList((ItemStack) row[0]));
            for (int i = 1; i + 1 < row.length; i += 2) r.out((ItemStack) row[i], (Float) row[i + 1]);
            r.note = "Encased fan through soul fire (fire on soul sand, or a soul-lit blaze burner)";
            list.add(r);
        }
        return list;
    }

    /** Spout filling (LPInit.FILLING: Create's FillingRecipeGen foods) */
    static List<JEIProcessRecipe> filling() {
        List<JEIProcessRecipe> list = new ArrayList<>();
        for (Object[] row : nl.melonstudios.create.legacyplus.LPInit.FILLING) {
            FluidStack fluid = net.minecraftforge.fluids.FluidRegistry.getFluidStack((String) row[0], (Integer) row[1]);
            net.minecraft.item.Item out = net.minecraft.item.Item.REGISTRY.getObject(new net.minecraft.util.ResourceLocation("create", (String) row[3]));
            List<ItemStack> in = row[2] instanceof net.minecraft.item.Item ? Collections.singletonList(new ItemStack((net.minecraft.item.Item) row[2]))
                    : new ArrayList<>(OreDictionary.getOres((String) row[2]));
            if (fluid == null || out == null || in.isEmpty()) continue;
            JEIProcessRecipe r = new JEIProcessRecipe().in(in).out(new ItemStack(out), 1F);
            r.fluidInputs.add(fluid);
            r.note = "Spout over a depot or belt (" + row[1] + " mB)";
            list.add(r);
        }
        return list;
    }

    private static JEIProcessRecipe wash(List<JEIProcessRecipe> list, List<ItemStack> in, ItemStack out, float chance) {
        JEIProcessRecipe r = new JEIProcessRecipe().in(new ArrayList<>(in)).out(out, chance);
        r.note = "Encased fan blowing through water";
        if (!in.isEmpty()) list.add(r);
        return r;
    }
}
