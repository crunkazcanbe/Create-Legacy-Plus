package nl.melonstudios.create.compat.jei;

import com.melonstudios.melonlib.misc.Localizer;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGuiFluidStackGroup;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.recipe.IRecipeCategory;

/** Plain-background category shared by the Create machines that had no JEI page (inputs left, outputs right). */
public class ProcessCategory implements IRecipeCategory<JEIProcessRecipe> {
    private final String uid;
    private final IDrawable background;
    private final IDrawable slot;

    public ProcessCategory(IGuiHelper helper, String uid) {
        this.uid = uid;
        this.background = helper.createBlankDrawable(170, 60);
        this.slot = helper.getSlotDrawable();
    }

    @Override public String getUid() { return this.uid; }
    @Override public String getTitle() { return Localizer.translate("recipe." + this.uid); }
    @Override public String getModName() { return "create"; }
    @Override public IDrawable getBackground() { return this.background; }

    @Override
    public void setRecipe(IRecipeLayout layout, JEIProcessRecipe recipe, IIngredients ingredients) {
        IGuiItemStackGroup items = layout.getItemStacks();
        IGuiFluidStackGroup fluids = layout.getFluidStacks();
        int idx = 0, cell = 0;
        for (int i = 0; i < recipe.inputs.size() && cell < 10; i++, cell++) {
            items.init(idx, true, (cell % 5) * 18, (cell / 5) * 18);
            items.setBackground(idx, this.slot);
            items.set(idx++, recipe.inputs.get(i));
        }
        int f = 0;
        for (int i = 0; i < recipe.fluidInputs.size() && cell < 10; i++, cell++) {
            fluids.init(f, true, (cell % 5) * 18 + 1, (cell / 5) * 18 + 1, 16, 16, Math.max(1000, recipe.fluidInputs.get(i).amount), false, null);
            fluids.set(f++, recipe.fluidInputs.get(i));
        }
        final int firstOut = idx;
        for (int i = 0; i < recipe.outputs.size() && i < 8; i++) {
            items.init(idx, false, 110 + (i % 3) * 18, (i / 3) * 18);
            items.setBackground(idx, this.slot);
            items.set(idx++, recipe.outputs.get(i));
        }
        for (int i = 0; i < recipe.fluidOutputs.size(); i++) {
            fluids.init(f, false, 111 + ((recipe.outputs.size() + i) % 3) * 18, ((recipe.outputs.size() + i) / 3) * 18 + 1, 16, 16, Math.max(1000, recipe.fluidOutputs.get(i).amount), false, null);
            fluids.set(f++, recipe.fluidOutputs.get(i));
        }
        items.addTooltipCallback((slotIndex, input, stack, tooltip) -> {
            int o = slotIndex - firstOut;
            if (!input && o >= 0 && o < recipe.chances.size() && recipe.chances.get(o) < 1F)
                tooltip.add(String.format("Chance: %.1f%%", recipe.chances.get(o) * 100F));
        });
    }
}
