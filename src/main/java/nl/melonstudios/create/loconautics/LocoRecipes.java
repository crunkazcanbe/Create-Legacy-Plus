package nl.melonstudios.create.loconautics;

import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.recipe.Compacting;
import nl.melonstudios.create.recipe.MixingRecipe;
import nl.melonstudios.create.recipe.server.MixingRecipes;

/** Loconautics' processing recipes (MIT data): cerisene from cinder flour + glowstone + lava, compacted, melted superheated */
final class LocoRecipes {
    private LocoRecipes() { }

    static void register() {
        MixingRecipes mix = MixingRecipes.instance;
        mix.addRecipe("create:raw_cerisene", MixingRecipe.builder()
                .setItemInputs(new ItemStack(ItemInit.INGREDIENT, 1, 2), new ItemStack(ItemInit.INGREDIENT, 1, 2), new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.GLOWSTONE_DUST))
                .setFluidInputs(new FluidStack(FluidRegistry.LAVA, 100))
                .setItemOutputs(new ItemStack(LocoExtras.RAW_CERISENE)).setProcessingTime64RPM(200).build());
        mix.addRecipe("create:cerisene_from_raw", MixingRecipe.builder()
                .setItemInputs(new ItemStack(LocoExtras.RAW_CERISENE, 4)).setFluidInputs(new FluidStack(FluidRegistry.WATER, 250))
                .setFluidOutputs(new FluidStack(LocoExtras.CERISENE, 1000)).setRequiredHeat(2).setProcessingTime64RPM(200).build());
        mix.addRecipe("create:cerisene_from_block", MixingRecipe.builder()
                .setItemInputs(new ItemStack(LocoExtras.CERISENE_BLOCK)).setFluidInputs(new FluidStack(FluidRegistry.WATER, 250))
                .setFluidOutputs(new FluidStack(LocoExtras.CERISENE, 1000)).setRequiredHeat(2).setProcessingTime64RPM(200).build());
        Compacting.EXTRA.add(new Compacting.Recipe(new ItemStack(LocoExtras.CERISENE_BLOCK)).in(new ItemStack(LocoExtras.RAW_CERISENE, 4)));
    }
}
