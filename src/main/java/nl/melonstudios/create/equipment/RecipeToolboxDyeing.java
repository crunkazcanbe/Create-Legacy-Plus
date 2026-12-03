package nl.melonstudios.create.equipment;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.world.World;
import net.minecraftforge.registries.IForgeRegistryEntry;

/** Create's ToolboxDyeingRecipe (MIT): toolbox + dye = that colour's toolbox, contents kept */
public class RecipeToolboxDyeing extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {
    @Override
    public boolean matches(InventoryCrafting inv, World world) { return !this.getCraftingResult(inv).isEmpty(); }

    @Override
    public ItemStack getCraftingResult(InventoryCrafting inv) {
        ItemStack box = ItemStack.EMPTY;
        EnumDyeColor dye = null;
        for (int i = 0; i < inv.getSizeInventory(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s.isEmpty()) continue;
            if (s.getItem() instanceof ItemBlockToolbox) {
                if (!box.isEmpty()) return ItemStack.EMPTY;
                box = s;
                continue;
            }
            EnumDyeColor c = BlockToolbox.dyeOf(s);
            if (c == null || dye != null) return ItemStack.EMPTY;
            dye = c;
        }
        if (box.isEmpty() || dye == null || ((BlockToolbox) ((ItemBlockToolbox) box.getItem()).getBlock()).color == dye) return ItemStack.EMPTY;
        ItemStack out = new ItemStack(EquipmentInit.TOOLBOX_ITEMS[dye.getMetadata()]);
        if (box.hasTagCompound()) out.setTagCompound(box.getTagCompound().copy());
        return out;
    }

    @Override
    public boolean canFit(int w, int h) { return w * h >= 2; }

    @Override
    public ItemStack getRecipeOutput() { return ItemStack.EMPTY; }

    @Override
    public boolean isDynamic() { return true; }
}
