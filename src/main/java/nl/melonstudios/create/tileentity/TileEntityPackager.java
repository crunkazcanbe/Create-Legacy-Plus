package nl.melonstudios.create.tileentity;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.block.BlockPackager;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.item.ItemPackage;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

public class TileEntityPackager extends TileEntity implements ITickable {
    public ItemStack held = ItemStack.EMPTY;
    private final List<ItemStack> outbox = new ArrayList<>();      // packages ordered from a Stock Ticker, waiting to go out

    /** box these items up for the stock system; they leave one package at a time */
    public void queue(List<ItemStack> items, String address) {
        this.outbox.add(ItemPackage.make(ItemInit.PACKAGE, new ArrayList<>(items), address, this.world.rand));
        this.markDirty();
    }
    private final IItemHandler handler = new Handler();

    /** Create's PackageOrderWithCrafts: the package also carries the 3x3 arrangement for Mechanical Crafters */
    public void queueCraft(List<ItemStack> items, String address, List<ItemStack> craft) {
        ItemStack box = ItemPackage.make(ItemInit.PACKAGE, new ArrayList<>(items), address, this.world.rand);
        net.minecraft.nbt.NBTTagList l = new net.minecraft.nbt.NBTTagList();
        for (int i = 0; i < 9; i++) l.appendTag((i < craft.size() ? craft.get(i) : ItemStack.EMPTY).writeToNBT(new NBTTagCompound()));
        box.getTagCompound().setTag("Craft", l);
        this.outbox.add(box);
        this.markDirty();
    }

    /**
     * Create's crafter unpacking: a package with an arrangement unboxes straight into the 3x3 crafter grid behind
     * (one ingredient per crafter, in recipe order) and starts it; refused while any crafter of the grid is busy.
     */
    private boolean unpackCraft(ItemStack box, boolean simulate) {
        TileEntity te = this.world.getTileEntity(this.pos.offset(this.front().getOpposite()));
        if (!(te instanceof nl.melonstudios.create.tileentity.actor.TileEntityCrafter)) return false;
        nl.melonstudios.create.tileentity.actor.TileEntityCrafter c = (nl.melonstudios.create.tileentity.actor.TileEntityCrafter) te;
        java.util.Set<nl.melonstudios.create.tileentity.actor.TileEntityCrafter> set = new java.util.HashSet<>();
        c.getConnectedCrafters(set, this.world, new BlockPos.MutableBlockPos());
        if (set.size() != 9) return false;
        nl.melonstudios.create.tileentity.actor.TileEntityCrafter[][] grid =
                nl.melonstudios.create.tileentity.actor.TileEntityCrafter.convertToGrid(new ArrayList<>(set), c.getFacing());
        if (grid.length != 3 || grid[0].length != 3) return false;
        for (nl.melonstudios.create.tileentity.actor.TileEntityCrafter k : set) if (!k.containedItem.isEmpty() || k.crafterContext != null) return false;
        if (simulate) return true;
        net.minecraft.nbt.NBTTagList l = box.getTagCompound().getTagList("Craft", 10);
        nl.melonstudios.create.tileentity.actor.TileEntityCrafter any = null;
        for (int i = 0; i < 9 && i < l.tagCount(); i++) {
            ItemStack s = new ItemStack(l.getCompoundTagAt(i));
            if (s.isEmpty()) continue;
            nl.melonstudios.create.tileentity.actor.TileEntityCrafter k = grid[i % 3][i / 3];   // convertToGrid: [column][row], row 0 = top
            k.containedItem = ItemHandlerHelper.copyStackWithSize(s, 1);
            k.sync();
            any = k;
        }
        if (any != null) any.startCraftingIfReady(true);
        this.world.playSound(null, this.pos, SoundEvents.BLOCK_CLOTH_BREAK, SoundCategory.BLOCKS, 1, 1.1F);
        return true;
    }

    public EnumFacing front() { return this.world.getBlockState(this.pos).getValue(BlockPackager.FACING); }

    @Nullable
    private IItemHandler inv(BlockPos p, EnumFacing side) {
        TileEntity te = this.world.getTileEntity(p);
        return te != null && !(te instanceof TileEntityPackager) && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side)
                ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, side) : null;
    }

    @Nullable
    public IItemHandler back() { return this.inv(this.pos.offset(this.front().getOpposite()), this.front()); }

    /** address = text of a sign on any side of the packager */
    public String address() {
        for (EnumFacing f : EnumFacing.VALUES) {
            TileEntity te = this.world.getTileEntity(this.pos.offset(f));
            if (!(te instanceof TileEntitySign)) continue;
            StringBuilder sb = new StringBuilder();
            for (ITextComponent line : ((TileEntitySign) te).signText) {
                String s = line == null ? "" : line.getUnformattedText().trim();
                if (!s.isEmpty()) sb.append(sb.length() > 0 ? " " : "").append(s);
            }
            if (sb.length() > 0) return sb.toString();
        }
        return "";
    }

    /** redstone pulse: box up to 9 stacks from the inventory behind */
    public void pack() {
        if (!this.held.isEmpty()) { this.output(); if (!this.held.isEmpty()) return; }
        IItemHandler inv = this.back();
        if (inv == null) return;
        List<ItemStack> taken = new ArrayList<>();
        for (int i = 0; i < inv.getSlots() && taken.size() < ItemPackage.SLOTS; i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (s.isEmpty() || s.getItem() instanceof ItemPackage) continue;
            ItemStack got = inv.extractItem(i, s.getCount(), false);
            if (!got.isEmpty()) taken.add(got);
        }
        if (taken.isEmpty()) return;
        this.held = ItemPackage.make(ItemInit.PACKAGE, taken, this.address(), this.world.rand);
        this.world.playSound(null, this.pos, SoundEvents.BLOCK_CLOTH_PLACE, SoundCategory.BLOCKS, 1, 0.8F);
        this.markDirty();
        this.output();
    }

    /** push the package out the front: into an inventory there, or onto the floor */
    private void output() {
        if (this.held.isEmpty()) return;
        BlockPos out = this.pos.offset(this.front());
        IItemHandler dst = this.inv(out, this.front().getOpposite());
        if (dst != null) {
            this.held = ItemHandlerHelper.insertItem(dst, this.held, false);
        } else if (this.world.isAirBlock(out)) {
            EntityItem e = new EntityItem(this.world, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5, this.held);
            e.motionX = this.front().getFrontOffsetX() * 0.1; e.motionY = 0; e.motionZ = this.front().getFrontOffsetZ() * 0.1;
            this.world.spawnEntity(e);
            this.held = ItemStack.EMPTY;
        }
        this.markDirty();
    }

    /** unbox a package into the inventory behind, only if everything fits */
    public boolean unpack(ItemStack box, boolean simulate) {
        if (box.hasTagCompound() && box.getTagCompound().hasKey("Craft")) return this.unpackCraft(box, simulate);
        IItemHandler inv = this.back();
        if (inv == null) return false;
        List<ItemStack> c = ItemPackage.contents(box);
        // ponytail: fit-check inserts one stack at a time into a simulated view; exact for distinct items, may over-promise when two stacks share one slot.
        for (ItemStack s : c) if (!ItemHandlerHelper.insertItemStacked(inv, s.copy(), true).isEmpty()) return false;
        if (!simulate) {
            for (ItemStack s : c) ItemHandlerHelper.insertItemStacked(inv, s.copy(), false);
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_CLOTH_BREAK, SoundCategory.BLOCKS, 1, 1.1F);
        }
        return true;
    }

    @Override
    public void update() {
        if (this.world.isRemote || this.world.getTotalWorldTime() % 10 != 0) return;
        if (this.held.isEmpty() && !this.outbox.isEmpty()) { this.held = this.outbox.remove(0); this.markDirty(); }
        if (!this.held.isEmpty()) this.output();
    }

    private class Handler implements IItemHandler {
        public int getSlots() { return 1; }
        public ItemStack getStackInSlot(int slot) { return held; }
        public int getSlotLimit(int slot) { return 1; }

        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!(stack.getItem() instanceof ItemPackage)) return stack;
            return unpack(stack, simulate) ? ItemStack.EMPTY : stack;
        }

        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (amount <= 0 || held.isEmpty()) return ItemStack.EMPTY;
            ItemStack out = held;
            if (!simulate) { held = ItemStack.EMPTY; markDirty(); }
            return out.copy();
        }
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, side);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.handler : super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setTag("Held", this.held.writeToNBT(new NBTTagCompound()));
        net.minecraft.nbt.NBTTagList ob = new net.minecraft.nbt.NBTTagList();
        for (ItemStack s : this.outbox) ob.appendTag(s.writeToNBT(new NBTTagCompound()));
        nbt.setTag("Outbox", ob);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.held = new ItemStack(nbt.getCompoundTag("Held"));
        this.outbox.clear();
        net.minecraft.nbt.NBTTagList ob = nbt.getTagList("Outbox", 10);
        for (int i = 0; i < ob.tagCount(); i++) this.outbox.add(new ItemStack(ob.getCompoundTagAt(i)));
    }
}
