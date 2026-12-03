package nl.melonstudios.create.newage;

import mcp.MethodsReturnNonnullByDefault;
import mezz.jei.api.IGuiHelper;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.JEIPlugin;
import mezz.jei.api.gui.IDrawable;
import mezz.jei.api.gui.IGuiItemStackGroup;
import mezz.jei.api.gui.IRecipeLayout;
import mezz.jei.api.ingredients.IIngredients;
import mezz.jei.api.ingredients.VanillaTypes;
import mezz.jei.api.recipe.IRecipeCategory;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import mezz.jei.api.recipe.IRecipeWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * JEI: Create: New Age's "Energizing" category (EnergisingJeiCategory) - input on a depot under an energiser,
 * result, energy needed. Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
@JEIPlugin
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class NAJei implements IModPlugin {
    static final String UID = "create.energising";

    @Override
    public void registerCategories(IRecipeCategoryRegistration registry) {
        registry.addRecipeCategories(new Category(registry.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void register(IModRegistry registry) {
        List<Wrapper> list = new ArrayList<>();
        for (Energising.Recipe r : Energising.Server.instance.recipes.values()) list.add(new Wrapper(r.input.getDisplayItems(), r.result, r.energy));
        registry.addRecipes(list, UID);
        registry.addRecipeCatalyst(new ItemStack(NAInit.BASIC_ENERGISER), UID);
        registry.addRecipeCatalyst(new ItemStack(NAInit.ADVANCED_ENERGISER), UID);
        registry.addRecipeCatalyst(new ItemStack(NAInit.REINFORCED_ENERGISER), UID);
    }

    static final class Wrapper implements IRecipeWrapper {
        final List<ItemStack> in;
        final ItemStack out;
        final int energy;

        Wrapper(List<ItemStack> in, ItemStack out, int energy) {
            this.in = in;
            this.out = out;
            this.energy = energy;
        }

        @Override
        public void getIngredients(IIngredients ing) {
            ing.setInputLists(VanillaTypes.ITEM, Collections.singletonList(this.in));
            ing.setOutput(VanillaTypes.ITEM, this.out);
        }

        @Override
        public void drawInfo(Minecraft mc, int w, int h, int mx, int my) {
            String s = String.format(Locale.ROOT, "%,d FE", this.energy);
            mc.fontRenderer.drawString(s, (w - mc.fontRenderer.getStringWidth(s)) / 2, 28, 0x3F76E4);
            mc.fontRenderer.drawString("→", w / 2 - 3, 9, 0x555555);
        }
    }

    static final class Category implements IRecipeCategory<Wrapper> {
        private final IDrawable background, slot, icon;

        Category(IGuiHelper gui) {
            this.background = gui.createBlankDrawable(120, 40);
            this.slot = gui.getSlotDrawable();
            this.icon = gui.createDrawableIngredient(new ItemStack(NAInit.BASIC_ENERGISER));
        }

        @Override
        public String getUid() { return UID; }

        @Override
        public String getTitle() { return NAInit.tr("recipe.create.energising"); }

        @Override
        public String getModName() { return "create"; }

        @Override
        public IDrawable getBackground() { return this.background; }

        @Nullable
        @Override
        public IDrawable getIcon() { return this.icon; }

        @Override
        public void drawExtras(Minecraft mc) {
            this.slot.draw(mc, 25, 4);
            this.slot.draw(mc, 77, 4);
        }

        @Override
        public void setRecipe(IRecipeLayout layout, Wrapper w, IIngredients ing) {
            IGuiItemStackGroup g = layout.getItemStacks();
            g.init(0, true, 25, 4);
            g.init(1, false, 77, 4);
            g.set(ing);
        }
    }
}
