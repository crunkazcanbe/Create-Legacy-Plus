package nl.melonstudios.create.recipe;

import net.minecraft.init.Items;
import net.minecraft.init.PotionTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.PotionUtils;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import nl.melonstudios.create.init.FluidInit;
import nl.melonstudios.create.tileentity.TileEntityBasin;

import javax.annotation.Nullable;

/**
 * Create's potion mixing (PotionMixingRecipes): every brewing-stand recipe also works in a HEATED basin under a
 * mixer, 1000 mB of potion (or water) + 1 ingredient -> 1000 mB of the brewed potion. Uses Forge's
 * BrewingRecipeRegistry, so other mods' brewing recipes come along.
 */
public final class PotionBrewing {
    private PotionBrewing() { }

    public static final String ID = "create:potion_brewing";
    public static final int AMOUNT = 1000, TIME = 300;

    public static final class Brew {
        public final FluidTank tank;
        public final int slot;
        public final FluidStack result;
        Brew(FluidTank tank, int slot, FluidStack result) { this.tank = tank; this.slot = slot; this.result = result; }
    }

    /** the bottle a basin fluid stands for, or EMPTY */
    public static ItemStack asBottle(@Nullable FluidStack f) {
        if (f == null) return ItemStack.EMPTY;
        if (f.getFluid() == FluidRegistry.WATER) return PotionUtils.addPotionToItemStack(new ItemStack(Items.POTIONITEM), PotionTypes.WATER);
        if (f.getFluid() == FluidInit.potion()) return FluidInit.PotionFluid.bottleOf(f);
        return ItemStack.EMPTY;
    }

    @Nullable
    public static FluidStack brew(@Nullable FluidStack in, ItemStack ingredient) {
        ItemStack bottle = asBottle(in);
        if (bottle.isEmpty() || ingredient.isEmpty() || !BrewingRecipeRegistry.isValidIngredient(ingredient)) return null;
        ItemStack out = BrewingRecipeRegistry.getOutput(bottle, ingredient);
        if (out.isEmpty() || ItemStack.areItemStacksEqual(out, bottle)) return null;
        FluidStack f = FluidInit.PotionFluid.of(out);
        if (f == null) return null;
        f.amount = AMOUNT;
        return f;
    }

    @Nullable
    public static Brew find(@Nullable TileEntityBasin basin) {
        if (basin == null || basin.getHeat() < 1) return null;
        for (FluidTank t : basin.fluid.getHandlers()) {
            FluidStack f = t.getFluid();
            if (f == null || f.amount < AMOUNT) continue;
            for (int i = 0; i < basin.inventory.size(); i++) {
                FluidStack r = brew(f, basin.inventory.get(i));
                if (r != null) return new Brew(t, i, r);
            }
        }
        return null;
    }

    /** use up the inputs and put the brewed potion in the basin */
    public static boolean apply(TileEntityBasin basin, Brew b) {
        FluidStack drained = b.tank.drainInternal(AMOUNT, false);
        if (drained == null || drained.amount < AMOUNT || b.slot >= basin.inventory.size()) return false;
        b.tank.drainInternal(AMOUNT, true);
        basin.inventory.get(b.slot).shrink(1);
        if (basin.inventory.get(b.slot).isEmpty()) basin.inventory.remove(b.slot);
        basin.fluid.fill(b.result.copy(), true);
        basin.sync();
        return true;
    }
}
