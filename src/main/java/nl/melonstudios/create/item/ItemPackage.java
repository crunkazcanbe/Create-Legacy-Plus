package nl.melonstudios.create.item;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Create 6 package (art from Create). Holds up to 9 stacks plus an address. Meta = box style (0-7).
 * Right-click to open it.
 */
public class ItemPackage extends Item {
    public static final String[] STYLES = {"cardboard_12x12", "cardboard_10x12", "cardboard_12x10", "cardboard_10x8",
            "rigging_12x12", "rigging_10x12", "rigging_12x10", "rigging_10x8"};
    public static final int SLOTS = 9;

    public ItemPackage() {
        this.setMaxStackSize(1);
        this.setMaxDamage(0);
        this.setHasSubtypes(true);
        this.setRegistryName("package");
        this.setUnlocalizedName("create.package");
    }

    public static ItemStack make(Item item, List<ItemStack> contents, String address, Random rand) {
        ItemStack box = new ItemStack(item, 1, rand.nextInt(STYLES.length));
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        for (ItemStack s : contents) if (!s.isEmpty()) list.appendTag(s.writeToNBT(new NBTTagCompound()));
        tag.setTag("Items", list);
        tag.setString("Address", address == null ? "" : address);
        box.setTagCompound(tag);
        return box;
    }

    public static List<ItemStack> contents(ItemStack box) {
        List<ItemStack> l = new ArrayList<>();
        if (!box.hasTagCompound()) return l;
        NBTTagList list = box.getTagCompound().getTagList("Items", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            ItemStack s = new ItemStack(list.getCompoundTagAt(i));
            if (!s.isEmpty()) l.add(s);
        }
        return l;
    }

    public static String address(ItemStack box) {
        return box.hasTagCompound() ? box.getTagCompound().getString("Address") : "";
    }

    /** Create-style address filter: '*' matches anything, case-insensitive; an empty filter matches nothing */
    public static boolean matches(String address, String filter) {
        if (filter == null || filter.trim().isEmpty() || address == null) return false;
        String rx = ("\\Q" + filter.trim().toLowerCase().replace("*", "\\E.*\\Q") + "\\E");
        return address.trim().toLowerCase().matches(rx);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack box = player.getHeldItem(hand);
        if (!world.isRemote) {
            for (ItemStack s : contents(box))
                if (!player.inventory.addItemStackToInventory(s)) player.dropItem(s, false);
            world.playSound(null, player.posX, player.posY, player.posZ, SoundEvents.BLOCK_CLOTH_BREAK, SoundCategory.PLAYERS, 1, 1);
        }
        box.shrink(1);
        return new ActionResult<>(EnumActionResult.SUCCESS, box);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        String a = address(stack);
        if (!a.isEmpty()) tooltip.add(TextFormatting.GOLD + "→ " + a);
        int shown = 0;
        List<ItemStack> c = contents(stack);
        for (ItemStack s : c) {
            if (shown++ == 5) { tooltip.add(TextFormatting.GRAY + "...and " + (c.size() - 5) + " more"); break; }
            tooltip.add(TextFormatting.GRAY + s.getDisplayName() + " x" + s.getCount());
        }
        if (c.isEmpty()) tooltip.add(TextFormatting.DARK_GRAY + "Empty");
    }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (this.isInCreativeTab(tab)) items.add(new ItemStack(this, 1, 0));
    }
}
