package nl.melonstudios.create.item;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.gui.CreateGuiHandler;
import nl.melonstudios.create.util.filter.FilterHelper;
import nl.melonstudios.create.util.filter.ItemAttribute;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's Filter / Attribute Filter (ListFilterItem / AttributeFilterItem, MIT simibubi/Create): right-click to
 * configure; put it in any filter slot (funnel, deployer, saw...) and FilterHelper does the matching.
 */
public class ItemFilter extends Item {
    public final boolean attribute;

    public ItemFilter(boolean attribute) {
        this.attribute = attribute;
        String name = attribute ? "attribute_filter" : "filter";
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setMaxStackSize(64);
        this.setCreativeTab(nl.melonstudios.create.init.ItemInit.TAB_CREATE);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        return this.onItemRightClick(world, player, hand).getType();
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        if (player.isSneaking() || hand != EnumHand.MAIN_HAND) return new ActionResult<>(EnumActionResult.PASS, held);
        if (!world.isRemote) player.openGui("create", this.attribute ? CreateGuiHandler.ATTRIBUTE_FILTER : CreateGuiHandler.FILTER, world, 0, 0, 0);
        return new ActionResult<>(EnumActionResult.SUCCESS, held);
    }

    /** Create's makeSummary */
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        if (!stack.hasTagCompound()) return;
        NBTTagCompound tag = stack.getTagCompound();
        if (this.attribute) {
            NBTTagList l = tag.getTagList(FilterHelper.ATTRIBUTES, 10);
            if (l.tagCount() == 0) return;
            int mode = tag.getInteger(FilterHelper.MODE);
            tooltip.add("");
            tooltip.add(TextFormatting.GOLD + (mode == FilterHelper.WHITELIST_DISJ ? "Allow-list (Any)" : mode == FilterHelper.WHITELIST_CONJ ? "Allow-list (All)" : "Deny-list"));
            for (int i = 0; i < l.tagCount(); i++) {
                if (i > 3) { tooltip.add(TextFormatting.DARK_GRAY + "- ..."); break; }
                tooltip.add(TextFormatting.GRAY + "- " + ItemAttribute.read(l.getCompoundTagAt(i)).format(l.getCompoundTagAt(i).getBoolean("Inverted")));
            }
            return;
        }
        ItemStackHandler items = FilterHelper.items(stack, 18);
        int count = 0;
        for (int i = 0; i < items.getSlots(); i++) {
            ItemStack in = items.getStackInSlot(i);
            if (in.isEmpty()) continue;
            if (count == 0) { tooltip.add(""); tooltip.add(TextFormatting.GOLD + (tag.getBoolean(FilterHelper.BLACKLIST) ? "Deny-list" : "Allow-list")); }
            if (count > 3) { tooltip.add(TextFormatting.DARK_GRAY + "- ..."); break; }
            tooltip.add(TextFormatting.GRAY + "- " + in.getDisplayName());
            count++;
        }
    }
}
