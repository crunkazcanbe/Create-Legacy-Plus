package nl.melonstudios.create.equipment;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/** the toolbox as an item: keeps its 8 compartments (tag "Inventory" + "Compartments"), stacks to 1 like Create */
public class ItemBlockToolbox extends ItemBlock {
    public ItemBlockToolbox(BlockToolbox block) {
        super(block);
        this.setRegistryName(block.getRegistryName());
        this.setUnlocalizedName(block.getUnlocalizedName().substring(5));
        this.setMaxStackSize(1);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        block.setCreativeTab(ItemInit.TAB_CREATE);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        if (!stack.hasTagCompound()) return;
        NBTTagList f = stack.getTagCompound().getTagList("Compartments", 10);
        int shown = 0;
        for (int i = 0; i < f.tagCount(); i++) {
            ItemStack s = new ItemStack(f.getCompoundTagAt(i));
            if (s.isEmpty()) continue;
            if (shown++ == 5) { tooltip.add(TextFormatting.GRAY + "" + TextFormatting.ITALIC + "..."); break; }
            tooltip.add(TextFormatting.GRAY + s.getDisplayName());
        }
    }
}
