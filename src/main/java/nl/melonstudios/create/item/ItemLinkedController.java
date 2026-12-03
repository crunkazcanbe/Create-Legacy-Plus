package nl.melonstudios.create.item;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.block.redstone.BlockLectern;
import nl.melonstudios.create.block.redstone.BlockRedstoneLinker;
import nl.melonstudios.create.gui.CreateGuiHandler;
import nl.melonstudios.create.savedata.WorldRedstoneSignals;
import nl.melonstudios.create.tileentity.redstone.TileEntityLecternController;
import nl.melonstudios.create.util.filter.FilterHelper;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's LinkedControllerItem (MIT, simibubi/Create): a remote with 6 buttons (forward, left, back, right, jump,
 * sneak), each sending on a Redstone Link frequency (2 frequency items per button, set in its screen).
 * Right-click: use it (your movement keys press its buttons). Sneak-right-click: frequency screen.
 * Right-click a Redstone Link: bind mode - the next key you press takes that link's frequency.
 * Right-click a Lectern: put it on the lectern; sneak-right-click a lectern with a controller: swap.
 */
public class ItemLinkedController extends Item {
    public static final String[] KEYS = {"Forward", "Left", "Back", "Right", "Jump", "Sneak"};

    public ItemLinkedController() {
        this.setRegistryName("linked_controller");
        this.setUnlocalizedName("create.linked_controller");
        this.setMaxStackSize(1);
        this.setCreativeTab(nl.melonstudios.create.init.ItemInit.TAB_CREATE);
        this.addPropertyOverride(new ResourceLocation("create", "active"), (stack, world, entity) ->
                nl.melonstudios.create.event.LinkedControllerClient.lecternMask >= 0
                || entity instanceof EntityPlayer && world != null && world.isRemote && nl.melonstudios.create.event.LinkedControllerClient.isActive(stack) ? 1F : 0F);
        // which buttons are held: the model with those buttons pressed in (models/item/linked_controller/pressed_<mask>)
        this.addPropertyOverride(new ResourceLocation("create", "buttons"), (stack, world, entity) ->
                (nl.melonstudios.create.event.LinkedControllerClient.buttons(stack) + 0.5F) / 64F);
    }

    /** Create's getFrequencyItems: 12 ghost items, button i uses slots 2i and 2i+1 */
    public static ItemStackHandler frequencyItems(ItemStack stack) {
        ItemStackHandler h = FilterHelper.items(stack, 12);
        if (stack.hasTagCompound() && stack.getTagCompound().hasKey("Buttons")) {      // our first WIP format
            NBTTagList l = stack.getTagCompound().getTagList("Buttons", 10);
            for (int i = 0; i < Math.min(6, l.tagCount()); i++) {
                NBTTagCompound c = l.getCompoundTagAt(i);
                if (c.hasNoTags()) continue;
                WorldRedstoneSignals.LinkFrequency f = WorldRedstoneSignals.LinkFrequency.read(c);
                if (f == WorldRedstoneSignals.LinkFrequency.EMPTY) continue;
                h.setStackInSlot(i * 2, stackOf(f.first));
                h.setStackInSlot(i * 2 + 1, stackOf(f.second));
            }
        }
        return h;
    }

    private static ItemStack stackOf(com.melonstudios.melonlib.misc.MetaItem m) {
        return m == null || m.isAir() ? ItemStack.EMPTY : new ItemStack(m.getItem(), 1, m.getMetadata());
    }

    /** Create's toFrequency */
    public static WorldRedstoneSignals.LinkFrequency frequency(ItemStack stack, int button) {
        ItemStackHandler h = frequencyItems(stack);
        return WorldRedstoneSignals.LinkFrequency.get(h.getStackInSlot(button * 2), h.getStackInSlot(button * 2 + 1));
    }

    /** Create's LinkedControllerBindPacket: give button the frequency of the link at pos */
    public static void bind(ItemStack stack, int button, WorldRedstoneSignals.LinkFrequency f) {
        ItemStackHandler h = frequencyItems(stack);
        h.setStackInSlot(button * 2, stackOf(f.first));
        h.setStackInSlot(button * 2 + 1, stackOf(f.second));
        if (stack.hasTagCompound()) stack.getTagCompound().removeTag("Buttons");
        FilterHelper.saveItems(stack, h);
    }

    /** Create's onItemUseFirst: links, lecterns */
    @Override
    public EnumActionResult onItemUseFirst(EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, EnumHand hand) {
        if (!player.isAllowEdit()) return EnumActionResult.PASS;
        ItemStack stack = player.getHeldItem(hand);
        IBlockState state = world.getBlockState(pos);
        TileEntity te = world.getTileEntity(pos);
        if (player.isSneaking()) {
            if (te instanceof TileEntityLecternController && ((TileEntityLecternController) te).hasController()) {
                if (!world.isRemote) ((TileEntityLecternController) te).swapControllers(stack, player, hand);
                return EnumActionResult.SUCCESS;
            }
            return EnumActionResult.PASS;
        }
        if (te instanceof nl.melonstudios.create.util.LinkBindTarget && ((nl.melonstudios.create.util.LinkBindTarget) te).bindFrequency(side, hx, hy, hz) != null) {
            if (world.isRemote) nl.melonstudios.create.event.LinkedControllerClient.toggleBindMode(pos, side, hx, hy, hz);
            player.getCooldownTracker().setCooldown(this, 2);
            return EnumActionResult.SUCCESS;
        }
        if (state.getBlock() instanceof BlockRedstoneLinker) {
            if (world.isRemote) nl.melonstudios.create.event.LinkedControllerClient.toggleBindMode(pos);
            player.getCooldownTracker().setCooldown(this, 2);
            return EnumActionResult.SUCCESS;
        }
        if (state.getBlock() instanceof BlockLectern && te instanceof TileEntityLecternController) {
            TileEntityLecternController lectern = (TileEntityLecternController) te;
            if (lectern.hasController()) return EnumActionResult.PASS;          // the lectern block starts using it
            if (!world.isRemote) {
                ItemStack put = player.capabilities.isCreativeMode ? stack.copy() : stack.splitStack(1);
                put.setCount(1);
                lectern.setController(put);
            }
            return EnumActionResult.SUCCESS;
        }
        return EnumActionResult.PASS;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        if (player.isSneaking() && hand == EnumHand.MAIN_HAND) {
            if (!world.isRemote && player.isAllowEdit()) player.openGui("create", CreateGuiHandler.LINKED_CONTROLLER, world, 0, 0, 0);
            return new ActionResult<>(EnumActionResult.SUCCESS, held);
        }
        if (!player.isSneaking()) {
            if (world.isRemote) nl.melonstudios.create.event.LinkedControllerClient.toggle();
            player.getCooldownTracker().setCooldown(this, 2);
        }
        return new ActionResult<>(EnumActionResult.PASS, held);
    }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        for (int i = 0; i < KEYS.length; i++) {
            WorldRedstoneSignals.LinkFrequency f = frequency(stack, i);
            if (f == WorldRedstoneSignals.LinkFrequency.EMPTY) continue;
            ItemStack a = stackOf(f.first), b = stackOf(f.second);
            tooltip.add(TextFormatting.GOLD + KEYS[i] + ": " + TextFormatting.GRAY + (a.isEmpty() ? "-" : a.getDisplayName())
                    + " + " + (b.isEmpty() ? "-" : b.getDisplayName()));
        }
    }
}
