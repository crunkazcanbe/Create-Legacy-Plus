package nl.melonstudios.create.equipment;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's ClipboardBlockItem (MIT, simibubi/Create). R-click: open the clipboard (pages of checklist entries).
 * Sneak-R-click a surface: place it. R-click a supported block: copy its settings; L-click another: paste them
 * (see {@link ClipboardCopy}). Data: "Pages" [{Entries: [{Checked, Text}]}], "PreviousPage", "CopiedValues".
 */
public class ItemClipboard extends ItemBlock {
    public static final int MAX_PAGES = 50;

    public ItemClipboard(BlockClipboard block) {
        super(block);
        this.setRegistryName("clipboard");
        this.setUnlocalizedName("create.clipboard");
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setMaxStackSize(1);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        if (hand == EnumHand.OFF_HAND) return new ActionResult<>(EnumActionResult.PASS, held);
        player.getCooldownTracker().setCooldown(this, 10);
        if (world.isRemote) EquipmentClient.openClipboard(held, null, player.inventory.currentItem);
        return new ActionResult<>(EnumActionResult.SUCCESS, held);
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing face, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        if (!player.isSneaking()) {
            if (ClipboardCopy.canCopy(world.getTileEntity(pos))) {
                if (!world.isRemote) ClipboardCopy.copy(player, held, world, pos);
                return EnumActionResult.SUCCESS;
            }
            return this.onItemRightClick(world, player, hand).getType();
        }
        if (!world.getBlockState(pos).getBlock().isReplaceable(world, pos)) pos = pos.offset(face);
        if (!player.canPlayerEdit(pos, face, held) || !world.mayPlace(this.block, pos, false, face, player)) return EnumActionResult.FAIL;
        IBlockState state = this.block.getDefaultState();
        if (face == EnumFacing.UP) state = state.withProperty(BlockClipboard.ATTACH, BlockClipboard.Attach.FLOOR)
                .withProperty(BlockClipboard.FACING, player.getHorizontalFacing());
        else if (face == EnumFacing.DOWN) state = state.withProperty(BlockClipboard.ATTACH, BlockClipboard.Attach.CEILING)
                .withProperty(BlockClipboard.FACING, player.getHorizontalFacing());
        else state = state.withProperty(BlockClipboard.ATTACH, BlockClipboard.Attach.WALL).withProperty(BlockClipboard.FACING, face);
        if (!world.setBlockState(pos, state, 11)) return EnumActionResult.FAIL;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityClipboard && !world.isRemote) ((TileEntityClipboard) te).setItem(held);
        world.playSound(player, pos, net.minecraft.init.SoundEvents.BLOCK_WOOD_PLACE, SoundCategory.BLOCKS, 1F, 1F);
        if (!player.capabilities.isCreativeMode) held.shrink(1);
        return EnumActionResult.SUCCESS;
    }

    /** Create's "copy_other_clipboard": append the other clipboard's pages */
    public static void copyEntries(ItemStack from, ItemStack to) {
        NBTTagList src = from.hasTagCompound() ? from.getTagCompound().getTagList("Pages", 10) : new NBTTagList();
        if (!to.hasTagCompound()) to.setTagCompound(new NBTTagCompound());
        NBTTagList dst = to.getTagCompound().getTagList("Pages", 10);
        // drop trailing empty pages before appending
        while (dst.tagCount() > 0 && dst.getCompoundTagAt(dst.tagCount() - 1).getTagList("Entries", 10).tagCount() == 0)
            dst.removeTag(dst.tagCount() - 1);
        for (int i = 0; i < src.tagCount() && dst.tagCount() < MAX_PAGES; i++) dst.appendTag(src.getCompoundTagAt(i).copy());
        to.getTagCompound().setTag("Pages", dst);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        if (stack.hasTagCompound() && stack.getTagCompound().hasKey("CopiedValues"))
            tooltip.add(net.minecraft.util.text.TextFormatting.GOLD + "Settings of " + stack.getTagCompound().getCompoundTag("CopiedValues").getString("Source"));
        EquipTooltip.add("block.create.clipboard", tooltip);
    }
}
