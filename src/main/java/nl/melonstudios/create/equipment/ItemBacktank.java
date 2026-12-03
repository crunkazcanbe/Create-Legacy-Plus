package nl.melonstudios.create.equipment;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's BacktankItem (MIT): a chestplate that stores pressurized air (shown as the item bar) and places as a
 * {@link BlockBacktank} when used on a block, keeping its air.
 */
public class ItemBacktank extends ItemArmor {
    public final String material;
    public final boolean netherite;
    BlockBacktank block;

    public ItemBacktank(String material, ArmorMaterial mat, boolean netherite) {
        super(mat, 0, EntityEquipmentSlot.CHEST);
        this.material = material;
        this.netherite = netherite;
        this.setRegistryName(material + "_backtank");
        this.setUnlocalizedName("create." + material + "_backtank");
        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing,
                                      float hitX, float hitY, float hitZ) {
        ItemStack stack = player.getHeldItem(hand);
        if (!world.getBlockState(pos).getBlock().isReplaceable(world, pos)) pos = pos.offset(facing);
        if (!player.canPlayerEdit(pos, facing, stack) || !world.mayPlace(this.block, pos, false, facing, player))
            return EnumActionResult.FAIL;
        IBlockState state = this.block.getDefaultState().withProperty(BlockBacktank.FACING, player.getHorizontalFacing().getOpposite());
        if (!world.setBlockState(pos, state, 11)) return EnumActionResult.FAIL;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityBacktank) ((TileEntityBacktank) te).readFromItem(stack);
        world.playSound(player, pos, state.getBlock().getSoundType(state, world, pos, player).getPlaceSound(),
                SoundCategory.BLOCKS, 1F, 0.8F);
        if (!player.capabilities.isCreativeMode) stack.shrink(1);
        return EnumActionResult.SUCCESS;
    }

    @Override
    public boolean showDurabilityBar(ItemStack stack) { return true; }

    @Override
    public double getDurabilityForDisplay(ItemStack stack) { return 1 - AirUtil.getAir(stack) / (double) AirUtil.MAX_AIR; }

    @Override
    public int getRGBDurabilityForDisplay(ItemStack stack) { return 0xEFEFEF; }

    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        if (!this.isInCreativeTab(tab)) return;
        items.add(new ItemStack(this));
        ItemStack full = new ItemStack(this);
        AirUtil.setAir(full, AirUtil.MAX_AIR);
        items.add(full);
    }

    @Nullable
    @Override
    public String getArmorTexture(ItemStack stack, Entity entity, EntityEquipmentSlot slot, String type) {
        return "create:textures/armor/" + this.material + "_backtank.png";
    }

    @Nullable
    @Override
    @SideOnly(Side.CLIENT)
    public ModelBiped getArmorModel(EntityLivingBase entity, ItemStack stack, EntityEquipmentSlot slot, ModelBiped _default) {
        return EquipmentClient.backtankModel(_default);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(net.minecraft.util.text.TextFormatting.GRAY + "Pressurized Air: " + net.minecraft.util.text.TextFormatting.AQUA
                + AirUtil.getAir(stack) + net.minecraft.util.text.TextFormatting.DARK_GRAY + " / " + AirUtil.MAX_AIR);
        EquipTooltip.add("item.create." + this.material + "_backtank", tooltip);
    }
}
