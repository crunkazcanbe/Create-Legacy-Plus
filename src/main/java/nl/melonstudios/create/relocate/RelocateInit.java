package nl.melonstudios.create.relocate;

import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Train relocation (Create's TrainRelocator, MIT: wrench a stopped train, click a track) + our own Creative Mover wand
 * (pick up any contraption, turn it, set it down). Registers itself like the Loconautics / Legacy+ groups.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class RelocateInit {
    private RelocateInit() { }

    public static final Item CREATIVE_MOVER = new Item() {
        @Override
        public EnumRarity getRarity(ItemStack stack) { return EnumRarity.EPIC; }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            for (int i = 1; i <= 4; i++) tooltip.add(TextFormatting.GRAY + I18n.format("item.create.creative_mover.tooltip." + i));
        }
    }.setMaxStackSize(1).setRegistryName("create", "creative_mover").setUnlocalizedName("create.creative_mover").setCreativeTab(ItemInit.TAB_CREATE);

    @SubscribeEvent
    public static void registerItems(RegistryEvent.Register<Item> event) { event.getRegistry().register(CREATIVE_MOVER); }
}
