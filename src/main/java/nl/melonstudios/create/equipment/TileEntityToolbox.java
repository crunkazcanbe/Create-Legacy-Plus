package nl.melonstudios.create.equipment;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.SoundCategory;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.tileentity.TileEntityOptimizedBase;

import javax.annotation.Nonnull;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Create's ToolboxBlockEntity + ToolboxInventory (MIT, simibubi/Create): 8 compartments of 4 stacks of one item type
 * each (the first item put in sets the compartment's filter). Players link hotbar slots to a compartment through the
 * radial menu; while in range the box keeps that slot topped up to half a stack (and takes extras back).
 */
public class TileEntityToolbox extends TileEntityOptimizedBase {
    public static final int STACKS_PER_COMPARTMENT = 4;
    public final Inventory inventory = new Inventory();
    public final ItemStack[] filters = new ItemStack[8];
    /** compartment -> player -> hotbar slot */
    final Map<Integer, WeakHashMap<EntityPlayer, Integer>> connectedPlayers = new HashMap<>();
    public UUID uniqueId;
    public String customName;
    public int openCount;
    private boolean dirty;

    public TileEntityToolbox() {
        for (int i = 0; i < 8; i++) this.filters[i] = ItemStack.EMPTY;
    }

    public EnumDyeColor getColor() {
        return this.getBlockType() instanceof BlockToolbox ? ((BlockToolbox) this.getBlockType()).color : EnumDyeColor.BROWN;
    }

    public class Inventory extends ItemStackHandler {
        boolean limited, settling;

        Inventory() { super(8 * STACKS_PER_COMPARTMENT); }

        @Override
        public boolean isItemValid(int slot, @Nonnull ItemStack stack) {
            if (stack.getItem() instanceof ItemBlockToolbox) return false;     // Create: canFitInsideContainerItems
            if (slot < 0 || slot >= this.getSlots()) return false;
            ItemStack filter = filters[slot / STACKS_PER_COMPARTMENT];
            if (this.limited && filter.isEmpty()) return false;
            return filter.isEmpty() || canShare(filter, stack);
        }

        @Override
        public void setStackInSlot(int slot, @Nonnull ItemStack stack) {
            super.setStackInSlot(slot, stack);
            int c = slot / STACKS_PER_COMPARTMENT;
            if (!stack.isEmpty() && filters[c].isEmpty()) filters[c] = one(stack);
        }

        @Nonnull
        @Override
        public ItemStack insertItem(int slot, @Nonnull ItemStack stack, boolean simulate) {
            if (!this.isItemValid(slot, stack)) return stack;
            ItemStack rest = super.insertItem(slot, stack, simulate);
            int c = slot / STACKS_PER_COMPARTMENT;
            if (!simulate && rest.getCount() != stack.getCount() && filters[c].isEmpty()) filters[c] = one(stack);
            return rest;
        }

        @Override
        protected void onContentsChanged(int slot) {
            if (!this.settling) settle(slot / STACKS_PER_COMPARTMENT);
            TileEntityToolbox.this.dirty = true;
        }

        /** Create's settle: keep a compartment packed into its first stacks */
        void settle(int c) {
            int total = 0;
            ItemStack sample = ItemStack.EMPTY;
            boolean valid = true, shouldBeEmpty = false;
            for (int i = 0; i < STACKS_PER_COMPARTMENT; i++) {
                ItemStack s = this.getStackInSlot(c * STACKS_PER_COMPARTMENT + i);
                total += s.getCount();
                if (!shouldBeEmpty) shouldBeEmpty = s.isEmpty() || s.getCount() != s.getMaxStackSize();
                else if (!s.isEmpty()) { valid = false; sample = s; }
            }
            if (valid) return;
            this.settling = true;
            if (!sample.isStackable()) {
                for (int i = 0; i < STACKS_PER_COMPARTMENT; i++) {
                    if (!this.getStackInSlot(c * STACKS_PER_COMPARTMENT + i).isEmpty()) continue;
                    for (int j = i + 1; j < STACKS_PER_COMPARTMENT; j++) {
                        ItemStack s = this.getStackInSlot(c * STACKS_PER_COMPARTMENT + j);
                        if (s.isEmpty()) continue;
                        super.setStackInSlot(c * STACKS_PER_COMPARTMENT + i, s);
                        super.setStackInSlot(c * STACKS_PER_COMPARTMENT + j, ItemStack.EMPTY);
                        break;
                    }
                }
            } else {
                sample = sample.copy();
                for (int i = 0; i < STACKS_PER_COMPARTMENT; i++) {
                    ItemStack copy = ItemStack.EMPTY;
                    if (total > 0) { copy = sample.copy(); copy.setCount(Math.min(total, sample.getMaxStackSize())); }
                    super.setStackInSlot(c * STACKS_PER_COMPARTMENT + i, copy);
                    total -= copy.getCount();
                }
            }
            this.settling = false;
        }
    }

    static ItemStack one(ItemStack s) { ItemStack c = s.copy(); c.setCount(1); return c; }

    /** Create's canItemsShareCompartment: same item, meta and data */
    public static boolean canShare(ItemStack a, ItemStack b) {
        if (!a.isStackable() && !b.isStackable() && a.isItemStackDamageable()) return a.getItem() == b.getItem();
        return ItemStack.areItemsEqual(a, b) && ItemStack.areItemStackTagsEqual(a, b);
    }

    public int count(int compartment) {
        int n = 0;
        for (int i = 0; i < STACKS_PER_COMPARTMENT; i++) n += this.inventory.getStackInSlot(compartment * STACKS_PER_COMPARTMENT + i).getCount();
        return n;
    }

    /** take up to amount from a compartment (Create's takeFromCompartment) */
    public ItemStack take(int amount, int compartment, boolean simulate) {
        ItemStack out = ItemStack.EMPTY;
        for (int i = STACKS_PER_COMPARTMENT - 1; i >= 0 && amount > 0; i--) {
            int slot = compartment * STACKS_PER_COMPARTMENT + i;
            ItemStack got = this.inventory.extractItem(slot, amount, simulate);
            if (got.isEmpty()) continue;
            if (out.isEmpty()) out = got.copy();
            else out.grow(got.getCount());
            amount -= got.getCount();
        }
        return out;
    }

    /** put into a compartment, returns the remainder (Create's distributeToCompartment) */
    public ItemStack distribute(ItemStack stack, int compartment, boolean simulate) {
        if (stack.isEmpty()) return stack;
        ItemStack filter = this.filters[compartment];
        if (!filter.isEmpty() && !canShare(filter, stack)) return stack;
        for (int i = 0; i < STACKS_PER_COMPARTMENT && !stack.isEmpty(); i++)
            stack = this.inventory.insertItem(compartment * STACKS_PER_COMPARTMENT + i, stack, simulate);
        return stack;
    }

    /** Create's "limited mode" insertItemStacked: only into compartments that already hold this item */
    public ItemStack insertLimited(ItemStack stack) {
        for (int c = 0; c < 8 && !stack.isEmpty(); c++)
            if (!this.filters[c].isEmpty() && canShare(this.filters[c], stack)) stack = this.distribute(stack, c, false);
        return stack;
    }

    public void clearFilter(int compartment) {
        if (this.count(compartment) == 0) { this.filters[compartment] = ItemStack.EMPTY; this.dirty = true; }
    }

    public void connectPlayer(int compartment, EntityPlayer player, int hotbarSlot) {
        if (this.world.isRemote) return;
        WeakHashMap<EntityPlayer, Integer> map = this.connectedPlayers.get(compartment);
        if (map == null) this.connectedPlayers.put(compartment, map = new WeakHashMap<>());
        map.put(player, hotbarSlot);
    }

    public void unequip(int compartment, EntityPlayer player, int hotbarSlot, boolean keepItems) {
        WeakHashMap<EntityPlayer, Integer> map = this.connectedPlayers.get(compartment);
        if (map == null) return;
        map.remove(player);
        if (keepItems) return;
        ItemStack held = player.inventory.getStackInSlot(hotbarSlot);
        ItemStack rest = this.distribute(held.copy(), compartment, false);
        if (rest.getCount() != held.getCount()) player.inventory.setInventorySlotContents(hotbarSlot, rest);
    }

    public void unequipTracked() {
        if (this.world == null || this.world.isRemote) return;
        java.util.Set<EntityPlayer> affected = new java.util.HashSet<>();
        for (Map.Entry<Integer, WeakHashMap<EntityPlayer, Integer>> e : this.connectedPlayers.entrySet())
            for (Map.Entry<EntityPlayer, Integer> p : e.getValue().entrySet()) {
                ToolboxHandler.unequip(p.getKey(), p.getValue(), false);
                affected.add(p.getKey());
            }
        for (EntityPlayer p : affected) ToolboxHandler.syncData(p);
        this.connectedPlayers.clear();
    }

    @Override
    public void tick() {
        if (this.world.isRemote) return;
        this.tickPlayers();
        if (this.dirty) { this.dirty = false; this.sync(); }
    }

    /** Create's tickPlayers: refill / drain every linked hotbar slot towards half a stack */
    private void tickPlayers() {
        for (Iterator<Map.Entry<Integer, WeakHashMap<EntityPlayer, Integer>>> slots = this.connectedPlayers.entrySet().iterator(); slots.hasNext(); ) {
            Map.Entry<Integer, WeakHashMap<EntityPlayer, Integer>> entry = slots.next();
            int compartment = entry.getKey();
            ItemStack reference = this.filters[compartment];
            boolean clear = reference.isEmpty();
            for (Iterator<Map.Entry<EntityPlayer, Integer>> players = entry.getValue().entrySet().iterator(); players.hasNext(); ) {
                Map.Entry<EntityPlayer, Integer> pe = players.next();
                EntityPlayer player = pe.getKey();
                int hotbar = pe.getValue();
                if (!clear && !ToolboxHandler.withinRange(player, this)) continue;
                ItemStack held = player.inventory.getStackInSlot(hotbar);
                if (clear || !held.isEmpty() && !canShare(held, reference)) {
                    ToolboxHandler.data(player).removeTag(String.valueOf(hotbar));
                    players.remove();
                    ToolboxHandler.syncData(player);
                    continue;
                }
                int count = held.getCount(), target = (reference.getMaxStackSize() + 1) / 2;
                boolean open = player.openContainer instanceof ContainerToolbox && ((ContainerToolbox) player.openContainer).te == this;
                if (count < target) {
                    if (open && !this.take(target - count, compartment, true).isEmpty()) {
                        ToolboxHandler.unequip(player, hotbar, false);
                        ToolboxHandler.syncData(player);
                        continue;
                    }
                    ItemStack got = this.take(target - count, compartment, false);
                    if (!got.isEmpty()) {
                        ItemStack template = (held.isEmpty() ? got : held).copy();
                        template.setCount(count + got.getCount());
                        player.inventory.setInventorySlotContents(hotbar, template);
                    }
                }
                if (count > target) {
                    ItemStack extra = held.copy();
                    extra.setCount(count - target);
                    if (open && this.distribute(extra.copy(), compartment, true).getCount() < extra.getCount()) {
                        ToolboxHandler.unequip(player, hotbar, true);
                        ToolboxHandler.syncData(player);
                        continue;
                    }
                    int deposited = extra.getCount() - this.distribute(extra, compartment, false).getCount();
                    if (deposited > 0) {
                        ItemStack left = held.copy();
                        left.setCount(count - deposited);
                        player.inventory.setInventorySlotContents(hotbar, left);
                    }
                }
            }
            if (clear) slots.remove();
        }
    }

    public void startOpen(EntityPlayer player) {
        if (this.openCount++ == 0) this.world.playSound(null, this.pos, SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, SoundCategory.BLOCKS, .25F, this.world.rand.nextFloat() * .1F + 1.2F);
        this.world.playSound(null, this.pos, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, .1F, this.world.rand.nextFloat() * .1F + 1.1F);
    }

    public void stopOpen(EntityPlayer player) {
        if (--this.openCount <= 0) {
            this.openCount = 0;
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, .25F, this.world.rand.nextFloat() * .1F + 1.2F);
        }
    }

    @Override
    public void tickLazy() { }

    @Override
    public void remove() { this.unequipTracked(); }

    public String boxName() {
        if (this.customName != null) return this.customName;
        return net.minecraft.util.text.translation.I18n.translateToLocal("tile.create." + this.getColor().getName() + "_toolbox.name");
    }

    public NBTTagCompound writeContents(NBTTagCompound c) {
        c.setTag("Inventory", this.inventory.serializeNBT());
        NBTTagList f = new NBTTagList();
        for (ItemStack s : this.filters) f.appendTag(s.writeToNBT(new NBTTagCompound()));
        c.setTag("Compartments", f);
        return c;
    }

    public void readContents(NBTTagCompound c) {
        if (c.hasKey("Inventory")) {
            this.inventory.settling = true;
            this.inventory.deserializeNBT(c.getCompoundTag("Inventory"));
            this.inventory.settling = false;
        }
        NBTTagList f = c.getTagList("Compartments", 10);
        for (int i = 0; i < 8; i++) this.filters[i] = i < f.tagCount() ? new ItemStack(f.getCompoundTagAt(i)) : ItemStack.EMPTY;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        if (this.uniqueId == null) this.uniqueId = UUID.randomUUID();
        this.writeContents(c);
        c.setUniqueId("UniqueId", this.uniqueId);
        if (this.customName != null) c.setString("CustomName", this.customName);
        return c;
    }

    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        this.readContents(c);
        if (c.hasUniqueId("UniqueId")) this.uniqueId = c.getUniqueId("UniqueId");
        this.customName = c.hasKey("CustomName") ? c.getString("CustomName") : null;
    }

    @Override
    public void writePacket(TrackedByteBuf buf) {
        ByteBuf temp = Unpooled.buffer();
        NBTTagCompound c = this.writeContents(new NBTTagCompound());
        if (this.customName != null) c.setString("CustomName", this.customName);
        new PacketBuffer(temp).writeCompoundTag(c);
        buf.writeInt(temp.readableBytes());
        buf.writeBytes(temp);
    }

    @Override
    public void readPacket(ByteBuf buf) {
        int n = buf.readInt();
        try {
            NBTTagCompound c = new PacketBuffer(buf.readSlice(n)).readCompoundTag();
            if (c != null) {
                this.readContents(c);
                this.customName = c.hasKey("CustomName") ? c.getString("CustomName") : null;
            }
        } catch (IOException ignored) { }
    }
}
