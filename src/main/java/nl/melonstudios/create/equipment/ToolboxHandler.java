package nl.melonstudios.create.equipment;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.network.CreateLegacyPacketManager;

/**
 * Create's ToolboxHandler + ToolboxEquipPacket + ToolboxDisposeAllPacket logic (MIT, simibubi/Create). Links live in
 * the player's persistent data "CreateToolboxData": hotbar slot -> {Pos, Slot}.
 */
public final class ToolboxHandler {
    /** Create's CEquipment.toolboxRange default */
    public static final double RANGE = 10;
    public static final String KEY = "CreateToolboxData";

    public static NBTTagCompound data(EntityPlayer player) {
        NBTTagCompound all = player.getEntityData();
        if (!all.hasKey(KEY, 10)) all.setTag(KEY, new NBTTagCompound());
        return all.getCompoundTag(KEY);
    }

    public static double distanceSq(EntityPlayer p, BlockPos pos) { return p.getDistanceSq(pos.getX() + .5, pos.getY(), pos.getZ() + .5); }

    public static boolean withinRange(EntityPlayer player, TileEntityToolbox box) {
        return player.world == box.getWorld() && distanceSq(player, box.getPos()) < RANGE * RANGE;
    }

    public static void syncData(EntityPlayer player) {
        if (player instanceof EntityPlayerMP)
            CreateLegacyPacketManager.sendTo(EquipmentPackets.TOOLBOX_DATA.create(data(player)), (EntityPlayerMP) player);
    }

    public static void unequip(EntityPlayer player, int hotbarSlot, boolean keepItems) {
        NBTTagCompound data = data(player);
        String key = String.valueOf(hotbarSlot);
        if (!data.hasKey(key)) return;
        NBTTagCompound link = data.getCompoundTag(key);
        TileEntity te = player.world.getTileEntity(NBTUtil.getPosFromTag(link.getCompoundTag("Pos")));
        if (te instanceof TileEntityToolbox) {
            TileEntityToolbox box = (TileEntityToolbox) te;
            box.unequip(link.getInteger("Slot"), player, hotbarSlot, keepItems || !withinRange(player, box));
        }
        data.removeTag(key);
    }

    /** ToolboxEquipPacket: link the hotbar slot to a compartment (pos null = just unequip) */
    public static void equip(EntityPlayer player, BlockPos pos, int slot, int hotbarSlot) {
        if (hotbarSlot < 0 || hotbarSlot > 8) return;
        if (pos == null) { unequip(player, hotbarSlot, false); syncData(player); return; }
        if (distanceSq(player, pos) > RANGE * RANGE) return;
        TileEntity te = player.world.getTileEntity(pos);
        if (!(te instanceof TileEntityToolbox)) return;
        TileEntityToolbox box = (TileEntityToolbox) te;
        unequip(player, hotbarSlot, false);
        if (slot < 0 || slot >= 8) { syncData(player); return; }

        ItemStack held = player.inventory.getStackInSlot(hotbarSlot);
        if (!held.isEmpty() && !TileEntityToolbox.canShare(held, box.filters[slot])) {
            ItemStack rest = box.insertLimited(held.copy());
            if (!rest.isEmpty()) rest = returnToInventory(player, rest);
            if (rest.getCount() != held.getCount()) player.inventory.setInventorySlotContents(hotbarSlot, rest);
        }
        NBTTagCompound link = new NBTTagCompound();
        link.setInteger("Slot", slot);
        link.setTag("Pos", NBTUtil.createPosTag(pos));
        data(player).setTag(String.valueOf(hotbarSlot), link);
        box.connectPlayer(slot, player, hotbarSlot);
        syncData(player);
    }

    /** Create's ItemReturnInvWrapper: back into the main inventory, never the hotbar */
    private static ItemStack returnToInventory(EntityPlayer player, ItemStack stack) {
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++)
            for (int i = 9; i < 36 && !stack.isEmpty(); i++) {
                ItemStack in = player.inventory.getStackInSlot(i);
                if (pass == 0 && !in.isEmpty() && ItemStack.areItemsEqual(in, stack) && ItemStack.areItemStackTagsEqual(in, stack)) {
                    int move = Math.min(stack.getCount(), in.getMaxStackSize() - in.getCount());
                    in.grow(move);
                    stack.shrink(move);
                } else if (pass == 1 && in.isEmpty()) {
                    player.inventory.setInventorySlotContents(i, stack.copy());
                    stack = ItemStack.EMPTY;
                }
            }
        return stack;
    }

    /** ToolboxDisposeAllPacket: everything that fits goes back into the box */
    public static void disposeAll(EntityPlayer player, BlockPos pos) {
        if (distanceSq(player, pos) > RANGE * RANGE) return;
        TileEntity te = player.world.getTileEntity(pos);
        if (!(te instanceof TileEntityToolbox)) return;
        TileEntityToolbox box = (TileEntityToolbox) te;
        NBTTagCompound data = data(player);
        boolean sync = false;
        for (int i = 0; i < 36; i++) {
            String key = String.valueOf(i);
            if (data.hasKey(key) && NBTUtil.getPosFromTag(data.getCompoundTag(key).getCompoundTag("Pos")).equals(pos)) {
                unequip(player, i, true);
                sync = true;
            }
            ItemStack s = player.inventory.getStackInSlot(i);
            if (s.isEmpty()) continue;
            ItemStack rest = box.insertLimited(s.copy());
            if (rest.getCount() != s.getCount()) player.inventory.setInventorySlotContents(i, rest);
        }
        if (sync) syncData(player);
    }

    /** Create's entityTick validation, every 20 ticks: re-attach links to loaded boxes, drop links to removed ones */
    public static void validate(EntityPlayer player) {
        World world = player.world;
        if (!player.getEntityData().hasKey(KEY)) return;
        NBTTagCompound data = data(player);
        boolean sync = false;
        for (int i = 0; i < 9; i++) {
            String key = String.valueOf(i);
            if (!data.hasKey(key)) continue;
            NBTTagCompound link = data.getCompoundTag(key);
            BlockPos pos = NBTUtil.getPosFromTag(link.getCompoundTag("Pos"));
            if (!world.isBlockLoaded(pos)) continue;
            if (!(world.getBlockState(pos).getBlock() instanceof BlockToolbox)) {
                data.removeTag(key);
                sync = true;
                continue;
            }
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityToolbox) ((TileEntityToolbox) te).connectPlayer(link.getInteger("Slot"), player, i);
        }
        if (sync) syncData(player);
    }

    private ToolboxHandler() { }
}
