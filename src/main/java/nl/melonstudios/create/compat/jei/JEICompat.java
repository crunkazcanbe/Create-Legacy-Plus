package nl.melonstudios.create.compat.jei;

import mcp.MethodsReturnNonnullByDefault;
import mezz.jei.api.*;
import mezz.jei.api.ingredients.IIngredientRegistry;
import mezz.jei.api.recipe.IRecipeCategoryRegistration;
import mezz.jei.api.recipe.transfer.IRecipeTransferRegistry;
import net.minecraft.item.ItemStack;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.ParametersAreNonnullByDefault;

@JEIPlugin
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class JEICompat implements IModPlugin {
    @Override
    public void registerItemSubtypes(ISubtypeRegistry registry) {
        registry.registerSubtypeInterpreter(BlockInit.SAIL_ITEM, (stack) -> ISubtypeRegistry.ISubtypeInterpreter.NONE);
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registry) {
        final IJeiHelpers helpers = registry.getJeiHelpers();
        final IGuiHelper gui = helpers.getGuiHelper();

        registry.addRecipeCategories(new PressingRecipeCategory(gui));
        registry.addRecipeCategories(new SandingRecipeCategory(gui));
        registry.addRecipeCategories(new CuttingRecipeCategory(gui));
        for (String uid : new String[]{"create.mixing", "create.milling", "create.deploying", "create.sequenced_assembly", "create.fan_washing", "create.filling", "create.packing", "create.fan_haunting"})
            registry.addRecipeCategories(new ProcessCategory(gui, uid));
    }

    @Override
    public void register(IModRegistry registry) {
        final IIngredientRegistry ingredientRegistry = registry.getIngredientRegistry();
        final IJeiHelpers jeiHelpers = registry.getJeiHelpers();

        IRecipeTransferRegistry recipeTransfer = registry.getRecipeTransferRegistry();

        registry.addRecipes(RecipeMaker.getPressingRecipes(jeiHelpers), "create.pressing");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.PRESS), "create.pressing");

        registry.addRecipes(RecipeMaker.getSandingRecipes(jeiHelpers), "create.sanding");
        registry.addRecipeCatalyst(new ItemStack(ItemInit.SANDPAPER), "create.sanding");

        registry.addRecipes(RecipeMaker.getCuttingRecipes(jeiHelpers), "create.cutting");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.SAW), "create.cutting");

        registry.addRecipes(ProcessRecipes.mixing(), "create.mixing");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.MIXER), "create.mixing");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.BASIN), "create.mixing");
        registry.addRecipes(ProcessRecipes.milling(), "create.milling");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.MILLSTONE), "create.milling");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.CRUSHING_WHEEL), "create.milling");
        registry.addRecipes(ProcessRecipes.deploying(), "create.deploying");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.DEPLOYER), "create.deploying");
        registry.addRecipes(ProcessRecipes.assembly(), "create.sequenced_assembly");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.PRESS), "create.sequenced_assembly");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.DEPLOYER), "create.sequenced_assembly");
        registry.addRecipes(ProcessRecipes.washing(), "create.fan_washing");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.ENCASED_FAN), "create.fan_washing");
        registry.addRecipes(ProcessRecipes.compacting(), "create.packing");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.PRESS), "create.packing");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.BASIN), "create.packing");
        registry.addRecipes(ProcessRecipes.haunting(), "create.fan_haunting");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.ENCASED_FAN), "create.fan_haunting");
        registry.addRecipes(ProcessRecipes.filling(), "create.filling");
        registry.addRecipeCatalyst(new ItemStack(BlockInit.SPOUT), "create.filling");
        // toolbox dyeing is a dynamic recipe JEI cannot see: one display recipe per colour (brown toolbox + dye)
        String[] dyes = {"Black", "Red", "Green", "Brown", "Blue", "Purple", "Cyan", "LightGray", "Gray", "Pink", "Lime", "Yellow", "LightBlue", "Magenta", "Orange", "White"};
        java.util.List<net.minecraft.item.crafting.IRecipe> dyeing = new java.util.ArrayList<>();
        ItemStack brown = new ItemStack(nl.melonstudios.create.equipment.EquipmentInit.TOOLBOX_ITEMS[net.minecraft.item.EnumDyeColor.BROWN.getMetadata()]);
        for (net.minecraft.item.EnumDyeColor c : net.minecraft.item.EnumDyeColor.values())
            if (c != net.minecraft.item.EnumDyeColor.BROWN)
                dyeing.add(new net.minecraftforge.oredict.ShapelessOreRecipe(null,
                        new ItemStack(nl.melonstudios.create.equipment.EquipmentInit.TOOLBOX_ITEMS[c.getMetadata()]), brown, "dye" + dyes[c.getDyeDamage()]));
        registry.addRecipes(dyeing, mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING);
        JEIRecipeAudit.ingredients = ingredientRegistry;
        net.minecraftforge.client.ClientCommandHandler.instance.registerCommand(new JEIRecipeAudit());
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        JEIRecipeAudit.runtime = jeiRuntime;
    }
}
