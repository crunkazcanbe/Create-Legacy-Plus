package nl.melonstudios.create.item;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Train Schedule (Create): right-click to write the stops, then use it on a station where a train stands. */
public class ItemSchedule extends Item {
    public ItemSchedule() {
        this.setRegistryName("schedule");
        this.setUnlocalizedName("create.schedule");
        this.setMaxStackSize(1);
        this.setCreativeTab(nl.melonstudios.create.init.ItemInit.TAB_CREATE);
    }

    public static List<String> stops(ItemStack s) {
        List<String> out = new ArrayList<>();
        if (s.hasTagCompound())
            for (String p : Arrays.asList(s.getTagCompound().getString("Stops").split(">")))
                if (!p.trim().isEmpty()) out.add(p.trim());
        return out;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        if (world.isRemote) nl.melonstudios.create.gui.GuiSchedule.open(hand, String.join(" > ", stops(player.getHeldItem(hand))));
        return new ActionResult<>(EnumActionResult.SUCCESS, player.getHeldItem(hand));
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        List<String> st = stops(stack);
        if (st.isEmpty()) tooltip.add("§7Right-click to write the stops");
        else for (int i = 0; i < st.size(); i++) {
            int[] w = nl.melonstudios.create.entity.EntityContraptionTrain.parseWait(st.get(i));
            String c = nl.melonstudios.create.entity.EntityContraptionTrain.CONDITIONS[w[0]];
            tooltip.add("§6" + (i + 1) + ". §f" + nl.melonstudios.create.entity.EntityContraptionTrain.stopName(st.get(i)) + " §7- " + c + (w[0] == 0 || w[0] == 5 ? " " + w[1] + "s" : w[0] == 1 ? " " + w[1] + ":00" : ""));
        }
    }
}
