package nl.melonstudios.create.equipment;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's ExtendoGripItem (MIT): +3 reach while held in either hand, +5 with one in each hand. Each long-range
 * action costs one use (1/1000 of a backtank, or 1 of its 200 durability). Range logic: {@link EquipmentEvents}
 * (attribute) and {@link EquipmentClient} (entity picking past vanilla's 3 blocks).
 */
public class ItemExtendoGrip extends Item {
    public static final int MAX_DAMAGE = 200;
    public static final double SINGLE_RANGE = 3, DOUBLE_RANGE = 5;

    public ItemExtendoGrip() {
        this.setRegistryName("extendo_grip");
        this.setUnlocalizedName("create.extendo_grip");
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setMaxStackSize(1);
        this.setMaxDamage(MAX_DAMAGE);
        this.setFull3D();
    }

    public static boolean isHolding(EntityPlayer p) {
        return p.getHeldItemMainhand().getItem() instanceof ItemExtendoGrip || p.getHeldItemOffhand().getItem() instanceof ItemExtendoGrip;
    }

    public static double bonus(EntityPlayer p) {
        boolean main = p.getHeldItemMainhand().getItem() instanceof ItemExtendoGrip, off = p.getHeldItemOffhand().getItem() instanceof ItemExtendoGrip;
        return main && off ? DOUBLE_RANGE : main || off ? SINGLE_RANGE : 0;
    }

    /** Create's findAndDamageExtendoGrip */
    public static void use(EntityPlayer player) {
        if (player == null || player.world.isRemote) return;
        ItemStack grip = player.getHeldItemMainhand();
        if (!(grip.getItem() instanceof ItemExtendoGrip)) grip = player.getHeldItemOffhand();
        if (!(grip.getItem() instanceof ItemExtendoGrip)) return;
        if (!AirUtil.canAbsorbDamage(player, AirUtil.GRIP_USES)) grip.damageItem(1, player);
    }

    @Override
    public boolean doesSneakBypassUse(ItemStack stack, IBlockAccess world, BlockPos pos, EntityPlayer player) { return true; }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean showDurabilityBar(ItemStack stack) { return AirUtil.showBar(stack); }

    @Override
    @SideOnly(Side.CLIENT)
    public double getDurabilityForDisplay(ItemStack stack) { return AirUtil.barFraction(stack); }

    @Override
    @SideOnly(Side.CLIENT)
    public int getRGBDurabilityForDisplay(ItemStack stack) { return AirUtil.barColor(stack); }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        EquipTooltip.add("item.create.extendo_grip", tooltip);
    }
}
