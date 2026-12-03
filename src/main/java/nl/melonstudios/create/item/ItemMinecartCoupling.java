package nl.melonstudios.create.item;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/** Minecart Coupling (Create's MinecartCouplingItem, MIT): click two minecarts to link them; the wrench unlinks. */
public class ItemMinecartCoupling extends Item {
    public ItemMinecartCoupling() {
        this.setRegistryName("minecart_coupling");
        this.setUnlocalizedName("create.minecart_coupling");
        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + "Click two minecarts to couple them");
        tooltip.add(TextFormatting.GRAY + "Use a Wrench on a minecart to remove its couplings");
    }
}
