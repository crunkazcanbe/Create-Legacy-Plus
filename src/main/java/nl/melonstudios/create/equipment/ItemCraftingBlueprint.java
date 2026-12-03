package nl.melonstudios.create.equipment;

import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/** Create's BlueprintItem (MIT): hangs an {@link EntityBlueprint} on the clicked wall, like a painting */
public class ItemCraftingBlueprint extends Item {
    public ItemCraftingBlueprint() {
        this.setRegistryName("crafting_blueprint");
        this.setUnlocalizedName("create.crafting_blueprint");
        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack stack = player.getHeldItem(hand);
        BlockPos at = pos.offset(facing);
        if (facing.getAxis() == EnumFacing.Axis.Y || !player.canPlayerEdit(at, facing, stack)) return EnumActionResult.FAIL;
        EntityBlueprint bp = new EntityBlueprint(world, at, facing);
        if (!bp.onValidSurface()) return EnumActionResult.FAIL;
        if (!world.isRemote) {
            bp.playPlaceSound();
            world.spawnEntity(bp);
        }
        stack.shrink(1);
        return EnumActionResult.SUCCESS;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        EquipTooltip.add("item.create.crafting_blueprint", tooltip);
    }
}
