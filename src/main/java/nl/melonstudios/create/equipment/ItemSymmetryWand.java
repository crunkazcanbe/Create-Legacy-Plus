package nl.melonstudios.create.equipment;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.network.CreateLegacyPacketManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Create's SymmetryWandItem (MIT, simibubi/Create). R-click a block: place / move the mirror there (plane orientation
 * from where you look). R-click air: turn the mirror off; Sneak-R-click air: configuration screen. While a wand with
 * an active mirror is in the hotbar, blocks you place or break within 50 blocks of it are mirrored.
 */
public class ItemSymmetryWand extends Item {
    /** Create's CEquipment.maxSymmetryWandRange default */
    public static final int RANGE = 50;
    static boolean simulating;

    public ItemSymmetryWand() {
        this.setRegistryName("wand_of_symmetry");
        this.setUnlocalizedName("create.wand_of_symmetry");
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setMaxStackSize(1);
        this.setFull3D();
    }

    public static SymmetryMirror mirror(ItemStack wand) { return SymmetryMirror.read(wand.getTagCompound()); }

    public static void save(ItemStack wand, SymmetryMirror m) {
        if (!wand.hasTagCompound()) wand.setTagCompound(new NBTTagCompound());
        m.write(wand.getTagCompound());
    }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (player.isSneaking()) {
            if (world.isRemote) EquipmentClient.openSymmetryWand(hand);
            player.getCooldownTracker().setCooldown(this, 5);
            return EnumActionResult.SUCCESS;
        }
        player.getCooldownTracker().setCooldown(this, 5);
        ItemStack wand = player.getHeldItem(hand);
        SymmetryMirror m = mirror(wand);
        boolean ns = player.getHorizontalFacing().getAxis() == EnumFacing.Axis.Z;
        m.pos = pos.offset(facing);
        if (m.type == SymmetryMirror.EMPTY) {
            m.type = SymmetryMirror.PLANE;
            m.orientation = ns ? 0 : 1;
        } else if (m.type == SymmetryMirror.PLANE) m.orientation = ns ? 0 : 1;
        else if (m.type == SymmetryMirror.CROSS) {
            float abs = Math.abs(player.rotationYawHead % 90);
            m.orientation = abs > 22 && abs < 45 + 22 ? 1 : 0;
        }
        m.enabled = true;
        save(wand, m);
        return EnumActionResult.SUCCESS;
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack wand = player.getHeldItem(hand);
        if (player.isSneaking()) {
            if (world.isRemote) EquipmentClient.openSymmetryWand(hand);
            player.getCooldownTracker().setCooldown(this, 5);
            return new ActionResult<>(EnumActionResult.SUCCESS, wand);
        }
        SymmetryMirror m = mirror(wand);
        m.enabled = false;
        save(wand, m);
        return new ActionResult<>(EnumActionResult.SUCCESS, wand);
    }

    public static boolean isEnabled(ItemStack wand) {
        SymmetryMirror m = mirror(wand);
        return m.enabled && m.type != SymmetryMirror.EMPTY && !simulating;
    }

    /** Create's apply: place the mirrored copies (pays a block each in survival) */
    public static void apply(World world, ItemStack wand, EntityPlayer player, BlockPos pos, IBlockState block) {
        if (!isEnabled(wand)) return;
        if (Item.getItemFromBlock(block.getBlock()) == net.minecraft.init.Items.AIR) return;
        SymmetryMirror m = mirror(wand);
        if (m.pos.distanceSq(pos) > RANGE * RANGE) return;
        List<BlockPos> targets = new ArrayList<>();
        targets.add(pos);
        for (Map.Entry<BlockPos, IBlockState> e : m.process(pos, block).entrySet()) {
            BlockPos at = e.getKey();
            IBlockState state = e.getValue();
            if (!world.isBlockLoaded(at) || at.getY() < 0 || at.getY() >= world.getHeight()) continue;
            net.minecraft.util.math.AxisAlignedBB bb = state.getCollisionBoundingBox(world, at);
            if (bb != null && !world.checkNoEntityCollision(bb.offset(at))) continue;
            if (player.isCreative()) {
                world.setBlockState(at, state, 3);
                targets.add(at);
                continue;
            }
            IBlockState there = world.getBlockState(at);
            if (!there.getBlock().isReplaceable(world, at) || there.getBlockHardness(world, at) == -1) continue;
            if (!takeFromInventory(player, state, world, at)) continue;
            BlockSnapshot snap = BlockSnapshot.getBlockSnapshot(world, at);
            world.setBlockState(at, state, 3);
            simulating = true;
            boolean cancelled;
            try {
                cancelled = ForgeEventFactory.onPlayerBlockPlace(player, snap, EnumFacing.UP, EnumHand.MAIN_HAND).isCanceled();
            } finally { simulating = false; }
            if (cancelled) { snap.restore(true, false); continue; }
            targets.add(at);
        }
        sendEffect(player, m.pos, targets);
    }

    /** Create's BlockHelper.findAndRemoveInInventory for the block's pick-item */
    private static boolean takeFromInventory(EntityPlayer player, IBlockState state, World world, BlockPos at) {
        ItemStack need;
        try { need = state.getBlock().getPickBlock(state, null, world, at, player); } catch (Exception e) { need = ItemStack.EMPTY; }
        if (need.isEmpty()) need = new ItemStack(state.getBlock(), 1, state.getBlock().damageDropped(state));
        if (need.isEmpty()) return false;
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack s = player.inventory.getStackInSlot(i);
            if (s.getItem() == need.getItem() && (!need.getHasSubtypes() || s.getMetadata() == need.getMetadata())) {
                s.shrink(1);
                return true;
            }
        }
        return false;
    }

    /** Create's remove: break the mirrored copies of the same block */
    public static void remove(World world, ItemStack wand, EntityPlayer player, BlockPos pos, IBlockState original) {
        if (!isEnabled(wand)) return;
        SymmetryMirror m = mirror(wand);
        if (m.pos.distanceSq(pos) > RANGE * RANGE) return;
        List<BlockPos> targets = new ArrayList<>();
        targets.add(pos);
        for (BlockPos at : m.process(pos, net.minecraft.init.Blocks.AIR.getDefaultState()).keySet()) {
            IBlockState state = world.getBlockState(at);
            if (state.getBlock().isAir(state, world, at)) continue;
            if (!player.isCreative() && state.getBlock() != original.getBlock()) continue;
            if (state.getBlockHardness(world, at) < 0) continue;
            targets.add(at);
            world.playEvent(2001, at, net.minecraft.block.Block.getStateId(state));
            if (!player.isCreative()) state.getBlock().dropBlockAsItem(world, at, state, 0);
            world.setBlockToAir(at);
        }
        sendEffect(player, m.pos, targets);
    }

    private static void sendEffect(EntityPlayer player, BlockPos mirror, List<BlockPos> targets) {
        if (targets.size() < 2 || !(player instanceof EntityPlayerMP)) return;
        CreateLegacyPacketManager.sendToAllAround(EquipmentPackets.SYMMETRY_EFFECT.create(mirror, targets),
                new NetworkRegistry.TargetPoint(player.dimension, player.posX, player.posY, player.posZ, 64));
    }

    public static boolean presentInHotbar(EntityPlayer player) {
        for (int i = 0; i < 9; i++) if (player.inventory.getStackInSlot(i).getItem() instanceof ItemSymmetryWand) return true;
        return false;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        EquipTooltip.add("item.create.wand_of_symmetry", tooltip);
    }
}
