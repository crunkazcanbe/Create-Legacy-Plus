package nl.melonstudios.create.compat.jei;

import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;

import java.util.ArrayList;
import java.util.List;

/** One machine recipe for the shared Create process categories (mixing, milling, deploying, washing, assembly). */
public class JEIProcessRecipe implements IRecipeWrapper {
    public final List<List<ItemStack>> inputs = new ArrayList<>();
    public final List<FluidStack> fluidInputs = new ArrayList<>();
    public final List<ItemStack> outputs = new ArrayList<>();
    public final List<Float> chances = new ArrayList<>();
    public final List<FluidStack> fluidOutputs = new ArrayList<>();
    public String note = "";

    public JEIProcessRecipe in(List<ItemStack> options) { if (!options.isEmpty()) this.inputs.add(options); return this; }
    public JEIProcessRecipe out(ItemStack stack, float chance) { if (!stack.isEmpty()) { this.outputs.add(stack); this.chances.add(chance); } return this; }

    @Override
    public void getIngredients(IIngredients ingredients) {
        ingredients.setInputLists(VanillaTypes.ITEM, this.inputs);
        if (!this.fluidInputs.isEmpty()) ingredients.setInputs(VanillaTypes.FLUID, this.fluidInputs);
        ingredients.setOutputs(VanillaTypes.ITEM, this.outputs);
        if (!this.fluidOutputs.isEmpty()) ingredients.setOutputs(VanillaTypes.FLUID, this.fluidOutputs);
    }

    @Override
    public void drawInfo(Minecraft mc, int width, int height, int mouseX, int mouseY) {
        mc.fontRenderer.drawString("→", 96, 5, 0x404040);
        if (!this.note.isEmpty()) mc.fontRenderer.drawSplitString(this.note, 0, 38, width, 0x404040);
    }
}
