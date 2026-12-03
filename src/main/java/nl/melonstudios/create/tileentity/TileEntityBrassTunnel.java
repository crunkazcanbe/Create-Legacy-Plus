package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.misc.StackUtil;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.BlockBeltTunnel;
import nl.melonstudios.create.block.BlockBrassTunnel;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.tileentity.marker.ITopOpenInventory;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.filter.IItemFilter;
import nl.melonstudios.create.util.filter.ItemFilterExact;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.*;

/**
 * Brass Tunnel. Port of Create's BrassTunnelBlockEntity (MIT, simibubi):
 * <ul>
 *     <li>a filter slot on every open side - inbound filters block items, outbound filters sort them
 *     (an {@link ItemFilterExact}, so a Filter / Attribute Filter item in the slot works through FilterHelper)</li>
 *     <li>brass tunnels on parallel belts next to each other form one group and share their outputs</li>
 *     <li>distribution modes (scroll with a wrench on the top slot): split, forced split, round robin,
 *     forced round robin, prefer nearest, randomize, synchronize</li>
 * </ul>
 */
public class TileEntityBrassTunnel extends TileEntityBeltTunnel implements ITileEntityWithSubInteractions {
    public enum SelectionMode {
        SPLIT, FORCED_SPLIT, ROUND_ROBIN, FORCED_ROUND_ROBIN, PREFER_NEAREST, RANDOMIZE, SYNCHRONIZE;

        public String getTranslationKey() {
            return "create.tunnel.selection_mode." + this.name().toLowerCase(Locale.ROOT);
        }
    }

    /** Create's brassTunnelTimer config default */
    public static final int TIMER = 10;

    public ItemStack stackToDistribute = ItemStack.EMPTY;
    @Nullable EnumFacing stackEnteredFrom;
    int distributionProgress = -1;
    int previousOutputIndex;
    boolean syncedOutputActive;
    boolean newItemArrived;
    public SelectionMode mode = SelectionMode.SPLIT;
    /** per horizontal side (EnumFacing#getHorizontalIndex) */
    public final IItemFilter[] filters = new IItemFilter[4];

    /** index 0 = targets behind a non-empty filter (served first), 1 = the rest */
    private final List<List<TargetPos>> distributionTargets = Arrays.asList(new ArrayList<>(), new ArrayList<>());
    private final Set<TileEntityBrassTunnel> syncSet = new HashSet<>();
    private final IItemHandler tunnelCapability = new TunnelItemHandler();

    private static final class TargetPos {
        final BlockPos pos;
        final EnumFacing side;

        TargetPos(BlockPos pos, EnumFacing side) {
            this.pos = pos;
            this.side = side;
        }
    }

    private static final class Target {
        final TileEntityBrassTunnel tunnel;
        final EnumFacing side;

        Target(TileEntityBrassTunnel tunnel, EnumFacing side) {
            this.tunnel = tunnel;
            this.side = side;
        }
    }

    // ------------------------------------------------------------------ belt hooks
    @Override
    protected boolean canItemPass(TileEntityBeltBase belt, ItemStack stack, EnumFacing movement) {
        if (!this.canInsert(movement.getOpposite(), stack)) return false;
        return !this.hasDistributionBehaviour() || this.canTakeItems();
    }

    @Override
    protected ItemStack handlePassingItem(TileEntityBeltBase belt, ItemStack stack, EnumFacing movement) {
        if (!this.hasDistributionBehaviour() || !this.canTakeItems()) return stack;
        this.setStackToDistribute(stack, movement.getOpposite());
        belt.sync();
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ distribution (Create's tick / distribute)
    @Override
    public void tick() {
        super.tick();
        if (this.world.isRemote) return;
        TileEntityBeltBase below = this.getBelt();

        if (this.distributionProgress > 0) this.distributionProgress--;
        if (below == null || below.getSpeed() == 0.0F) return;
        if (this.stackToDistribute.isEmpty() && !this.syncedOutputActive) return;

        if (this.distributionProgress == -1) {
            for (List<TargetPos> l : this.distributionTargets) l.clear();
            this.syncSet.clear();
            List<Target> validOutputs = this.gatherValidOutputs();
            if (this.mode == SelectionMode.SYNCHRONIZE) {
                boolean allEmpty = true;
                boolean allFull = true;
                for (TileEntityBrassTunnel te : this.syncSet) {
                    boolean hasStack = !te.stackToDistribute.isEmpty();
                    allEmpty &= !hasStack;
                    allFull &= hasStack;
                }
                if (allFull || allEmpty) for (TileEntityBrassTunnel te : this.syncSet) te.syncedOutputActive = !allEmpty;
            }

            if (validOutputs == null || this.stackToDistribute.isEmpty()) return;

            for (Target t : validOutputs) {
                if (this.insertIntoTunnel(t.tunnel, t.side, this.stackToDistribute, true) == null) continue;
                this.distributionTargets.get(t.tunnel.flapFilterEmpty(t.side) ? 1 : 0).add(new TargetPos(t.tunnel.getPos(), t.side));
            }
            if (this.distributionTargets.get(0).isEmpty() && this.distributionTargets.get(1).isEmpty()) return;

            if (this.newItemArrived) {
                this.newItemArrived = false;
                this.distributionProgress = 2;
            } else {
                if (this.mode != SelectionMode.SYNCHRONIZE || this.syncedOutputActive) {
                    this.distributionProgress = TIMER;
                    this.sync();
                }
                return;
            }
        }

        if (this.distributionProgress != 0) return;

        for (List<TargetPos> list : this.distributionTargets) {
            if (this.stackToDistribute.isEmpty()) break;
            List<Target> validTargets = new ArrayList<>();
            for (TargetPos tp : list) {
                if (tp.pos.equals(this.pos) && tp.side == this.stackEnteredFrom) continue;
                TileEntity te = this.world.getTileEntity(tp.pos);
                if (!(te instanceof TileEntityBrassTunnel)) continue;
                validTargets.add(new Target((TileEntityBrassTunnel) te, tp.side));
            }
            this.distribute(validTargets);
            this.distributionProgress = -1;
        }
    }

    private static final Map<Target, ItemStack> distributed = new IdentityHashMap<>();
    private static final Set<Target> full = Collections.newSetFromMap(new IdentityHashMap<>());

    private static ItemStack copyWithCount(ItemStack stack, int count) {
        ItemStack copy = stack.copy();
        copy.setCount(count);
        return copy;
    }

    private void distribute(List<Target> validTargets) {
        int amountTargets = validTargets.size();
        if (amountTargets == 0) return;

        distributed.clear();
        full.clear();

        int indexStart = this.previousOutputIndex % amountTargets;
        SelectionMode mode = this.mode;
        boolean force = mode == SelectionMode.FORCED_ROUND_ROBIN || mode == SelectionMode.FORCED_SPLIT;
        boolean split = mode == SelectionMode.FORCED_SPLIT || mode == SelectionMode.SPLIT;
        boolean robin = mode == SelectionMode.FORCED_ROUND_ROBIN || mode == SelectionMode.ROUND_ROBIN;

        if (mode == SelectionMode.RANDOMIZE) indexStart = this.world.rand.nextInt(amountTargets);
        if (mode == SelectionMode.PREFER_NEAREST || mode == SelectionMode.SYNCHRONIZE) indexStart = 0;

        ItemStack toDistribute = this.stackToDistribute.copy();
        for (boolean distributeAgain : new boolean[]{true, false}) {
            ItemStack toDistributeThisCycle = null;
            int remainingOutputs = amountTargets;
            int leftovers = 0;

            for (boolean simulate : new boolean[]{true, false}) {
                if (remainingOutputs == 0) break;

                leftovers = 0;
                int index = indexStart;
                int stackSize = toDistribute.getCount();
                int splitStackSize = stackSize / remainingOutputs;
                int splitRemainder = stackSize % remainingOutputs;
                int visited = 0;

                toDistributeThisCycle = toDistribute.copy();
                if (!(force || split) && simulate) continue;

                while (visited < amountTargets) {
                    Target pair = validTargets.get(index);
                    index = (index + 1) % amountTargets;
                    visited++;

                    if (full.contains(pair)) {
                        if (split && simulate) remainingOutputs--;
                        continue;
                    }

                    int count = split ? splitStackSize + (splitRemainder > 0 ? 1 : 0) : stackSize;
                    ItemStack toOutput = copyWithCount(toDistributeThisCycle, count);

                    // grow by what this target already got, to see if it is full even after that transfer
                    boolean testWithIncreasedCount = distributed.containsKey(pair);
                    int increasedCount = testWithIncreasedCount ? distributed.get(pair).getCount() : 0;
                    if (testWithIncreasedCount) toOutput.grow(increasedCount);

                    ItemStack remainder = this.insertIntoTunnel(pair.tunnel, pair.side, toOutput, true);

                    if (remainder == null || remainder.getCount() == (testWithIncreasedCount ? count + 1 : count)) {
                        if (force) return;
                        if (split && simulate) remainingOutputs--;
                        if (!simulate) full.add(pair);
                        if (robin) break;
                        continue;
                    } else if (!remainder.isEmpty() && !simulate) {
                        full.add(pair);
                    }

                    if (!simulate) {
                        toOutput.shrink(remainder.getCount());
                        distributed.put(pair, toOutput);
                    }

                    leftovers += remainder.getCount();
                    toDistributeThisCycle.shrink(count);
                    if (toDistributeThisCycle.isEmpty()) break;
                    splitRemainder--;
                    if (!split) break;
                }
            }

            toDistribute.setCount(toDistributeThisCycle.getCount() + leftovers);
            if (leftovers == 0 && distributeAgain) break;
            if (!split) break;
        }

        int failedTransferrals = 0;
        for (Map.Entry<Target, ItemStack> entry : distributed.entrySet()) {
            ItemStack r = this.insertIntoTunnel(entry.getKey().tunnel, entry.getKey().side, entry.getValue(), false);
            failedTransferrals += r == null ? entry.getValue().getCount() : r.getCount();
        }

        toDistribute.grow(failedTransferrals);
        this.stackToDistribute = toDistribute.getCount() <= 0 ? ItemStack.EMPTY : copyWithCount(this.stackToDistribute, toDistribute.getCount());
        if (this.stackToDistribute.isEmpty()) this.stackEnteredFrom = null;
        this.previousOutputIndex++;
        this.previousOutputIndex %= amountTargets;
        this.sync();
    }

    public void setStackToDistribute(ItemStack stack, @Nullable EnumFacing enteredFrom) {
        this.stackToDistribute = stack;
        this.stackEnteredFrom = enteredFrom;
        this.distributionProgress = -1;
        if (!stack.isEmpty()) this.newItemArrived = true;
        this.sync();
    }

    /** null = this output can't take the stack at all, otherwise the remainder (Create's insertIntoTunnel) */
    @Nullable
    protected ItemStack insertIntoTunnel(TileEntityBrassTunnel tunnel, EnumFacing side, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) return stack;
        if (!tunnel.testFlapFilter(side, stack)) return null;

        TileEntityBeltBase below = tunnel.getBelt();
        if (below == null) return null;
        BlockPos offset = tunnel.getPos().down().offset(side);
        TileEntity te = this.world.getTileEntity(offset);
        if (te instanceof ITopOpenInventory) {
            if (!canInsertFromSide(te, side)) return null;
            ITopOpenInventory inv = (ITopOpenInventory) te;
            if (simulate) return inv.isInsertionSlotEmpty(stack) ? ItemStack.EMPTY : stack;
            ItemStack result = inv.tryInsertItem(stack.copy(), side.getOpposite());
            if (result.isEmpty()) tunnel.flap(side, false);
            return result;
        }

        EnumFacing movement = movementOf(below);
        if (side == movement && !this.world.isSideSolid(offset, side.getOpposite(), false)) {
            if (!simulate) {
                tunnel.flap(side, true);
                float speed = Math.max(Math.abs(below.getSpeed()) * 0.0625F * 0.05F, 0.125F);
                BlockPos b = below.getPos();
                StackUtil.spawnItemWithVelocity(this.world,
                        b.getX() + 0.5 + side.getFrontOffsetX() * 0.6, b.getY() + 0.85, b.getZ() + 0.5 + side.getFrontOffsetZ() * 0.6,
                        stack.copy(), side.getFrontOffsetX() * speed, 0.125, side.getFrontOffsetZ() * speed);
            }
            return ItemStack.EMPTY;
        }
        return null;
    }

    // ------------------------------------------------------------------ filters
    @Nullable
    public IItemFilter getFilter(EnumFacing side) {
        return side.getAxis() == EnumFacing.Axis.Y ? null : this.filters[side.getHorizontalIndex()];
    }

    public boolean testFlapFilter(EnumFacing side, ItemStack stack) {
        IItemFilter filter = this.getFilter(side);
        return filter == null || filter.matches(stack);
    }

    public boolean flapFilterEmpty(EnumFacing side) {
        return this.getFilter(side) == null;
    }

    public boolean canInsert(EnumFacing side, ItemStack stack) {
        if (!this.testFlapFilter(side, stack)) return false;
        if (!this.hasDistributionBehaviour()) return true;
        return this.stackToDistribute.isEmpty();
    }

    public boolean canTakeItems() {
        return this.stackToDistribute.isEmpty() && !this.syncedOutputActive;
    }

    public boolean hasDistributionBehaviour() {
        Set<EnumFacing> flaps = this.getFlaps();
        if (flaps.isEmpty()) return false;
        if (this.isConnected(true) || this.isConnected(false)) return true;
        IBlockState state = this.tunnelState();
        if (!(state.getBlock() instanceof BlockBrassTunnel)) return false;
        EnumFacing.Axis axis = state.getValue(BlockBeltTunnel.AXIS);
        for (EnumFacing d : flaps) if (d.getAxis() != axis) return true;
        return false;
    }

    // ------------------------------------------------------------------ groups
    @Nullable
    private List<Target> gatherValidOutputs() {
        List<Target> validOutputs = new ArrayList<>();
        this.addValidOutputsOf(this, validOutputs);
        for (boolean left : new boolean[]{true, false}) {
            TileEntityBrassTunnel adjacent = this;
            while (adjacent != null) {
                if (!this.world.isBlockLoaded(adjacent.getPos())) return null;
                adjacent = adjacent.getAdjacent(left);
                if (adjacent == null) continue;
                this.addValidOutputsOf(adjacent, validOutputs);
            }
        }
        if (!this.syncedOutputActive && this.mode == SelectionMode.SYNCHRONIZE) return null;
        return validOutputs;
    }

    private void addValidOutputsOf(TileEntityBrassTunnel tunnel, List<Target> validOutputs) {
        this.syncSet.add(tunnel);
        TileEntityBeltBase below = tunnel.getBelt();
        if (below == null) return;
        EnumFacing movement = movementOf(below);
        boolean prioritizeSides = tunnel == this;
        Set<EnumFacing> sides = tunnel.getSides();

        for (boolean sidePass : new boolean[]{true, false}) {
            if (!prioritizeSides && sidePass) continue;
            for (EnumFacing direction : EnumFacing.HORIZONTALS) {
                if (direction == movement && below.getSpeed() == 0.0F) continue;
                if (prioritizeSides && sidePass == (direction.getAxis() == movement.getAxis())) continue;
                if (direction == movement.getOpposite()) continue;
                if (!sides.contains(direction)) continue;

                BlockPos offset = tunnel.getPos().down().offset(direction);
                TileEntity te = this.world.getTileEntity(offset);
                if (!(te instanceof ITopOpenInventory)) {
                    if (direction == movement && !this.world.isSideSolid(offset, direction.getOpposite(), false))
                        validOutputs.add(new Target(tunnel, direction));
                    continue;
                }
                if (canInsertFromSide(te, direction)) validOutputs.add(new Target(tunnel, direction));
            }
        }
    }

    public boolean isConnected(boolean leftSide) {
        TileEntityBrassTunnel adjacent = this.getAdjacent(leftSide);
        return adjacent != null && !this.getFlaps().isEmpty() && !adjacent.getFlaps().isEmpty();
    }

    @Nullable
    public TileEntityBrassTunnel getAdjacent(boolean leftSide) {
        if (this.world == null) return null;
        IBlockState state = this.tunnelState();
        if (!(state.getBlock() instanceof BlockBrassTunnel)) return null;
        EnumFacing.Axis axis = state.getValue(BlockBeltTunnel.AXIS);
        EnumFacing base = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis);
        EnumFacing direction = leftSide ? base.rotateYCCW() : base.rotateY();
        BlockPos adjacentPos = this.pos.offset(direction);
        IBlockState adjacentState = this.world.getBlockState(adjacentPos);
        if (!(adjacentState.getBlock() instanceof BlockBrassTunnel)) return null;
        if (adjacentState.getValue(BlockBeltTunnel.AXIS) != axis) return null;
        TileEntity te = this.world.getTileEntity(adjacentPos);
        if (!(te instanceof TileEntityBrassTunnel) || te.isInvalid()) return null;
        return (TileEntityBrassTunnel) te;
    }

    /** Create's grabAllStacksOfGroup(simulate = true), for goggles */
    public List<ItemStack> getGroupContents() {
        List<ItemStack> list = new ArrayList<>();
        if (!this.stackToDistribute.isEmpty()) list.add(this.stackToDistribute);
        for (boolean left : new boolean[]{true, false}) {
            TileEntityBrassTunnel adjacent = this.getAdjacent(left);
            int guard = 0;
            while (adjacent != null && guard++ < 64) {
                if (!adjacent.stackToDistribute.isEmpty()) list.add(adjacent.stackToDistribute);
                adjacent = adjacent.getAdjacent(left);
            }
        }
        return list;
    }

    /** the mode is shared by the whole group (Create's selectionMode callback) */
    public void setModeForGroup(SelectionMode mode) {
        this.mode = mode;
        this.sync();
        for (boolean left : new boolean[]{true, false}) {
            TileEntityBrassTunnel adjacent = this.getAdjacent(left);
            int guard = 0;
            while (adjacent != null && guard++ < 64) {
                adjacent.mode = mode;
                adjacent.sync();
                adjacent = adjacent.getAdjacent(left);
            }
        }
    }

    // ------------------------------------------------------------------ value boxes: mode on top, filter on each open side
    private List<SubInteractionBox> boxes = null;
    private int boxesMeta = -1;
    private final SubInteractionBox.ScrollInteraction modeInteraction = new SubInteractionBox.ScrollInteraction() {
        @Override
        public boolean interact(@Nullable EntityPlayer player, boolean sneaking, ItemStack held) {
            if (sneaking || held.isEmpty() || held.getItem() != ItemInit.WRENCH) return false;
            TileEntityBrassTunnel.this.cycleMode(player, 1);
            return true;
        }

        @Override
        public boolean scroll(EntityPlayer player, boolean sneaking, ItemStack held, int direction) {
            if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneaking)) return false;
            TileEntityBrassTunnel.this.cycleMode(player, direction > 0 ? 1 : -1);
            return true;
        }
    };

    private void cycleMode(@Nullable EntityPlayer player, int dir) {
        if (this.world.isRemote) return;
        SelectionMode[] modes = SelectionMode.values();
        SelectionMode next = modes[Math.floorMod(this.mode.ordinal() + dir, modes.length)];
        this.setModeForGroup(next);
        this.world.playSound(null, this.pos, SoundEvents.UI_BUTTON_CLICK, SoundCategory.BLOCKS, 0.25F, 1.2F);
        if (player != null) player.sendStatusMessage(new TextComponentTranslation("create.logistics.when_multiple_outputs_available")
                .appendText(": ").appendSibling(new TextComponentTranslation(next.getTranslationKey())
                        .setStyle(new net.minecraft.util.text.Style().setColor(TextFormatting.GOLD))), true);
    }

    private SubInteractionBox.Interaction filterInteraction(EnumFacing side) {
        return (player, sneaking, held) -> {
            if (sneaking) return false;
            if (!held.isEmpty() && held.getItem() == ItemInit.WRENCH) return false;
            if (this.world.isRemote) return true;
            int i = side.getHorizontalIndex();
            if (held.isEmpty()) {
                if (this.filters[i] == null) return false;
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_REMOVE_ITEM, SoundCategory.BLOCKS, 1.0F, 1.0F);
                this.filters[i] = null;
            } else {
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 1.0F, 1.0F);
                this.filters[i] = new ItemFilterExact(held);
            }
            this.sync();
            return true;
        };
    }

    /** where the filter of a side sits (block-relative), shared with the renderer */
    public static float[] filterSlot(EnumFacing side) {
        return new float[]{0.5F + side.getFrontOffsetX() * 0.42F, 11.0F / 16.0F, 0.5F + side.getFrontOffsetZ() * 0.42F};
    }

    @Override
    public Collection<SubInteractionBox> getSubInteractionBoxes() {
        int meta = this.getBlockMetadata();
        if (this.boxes == null || meta != this.boxesMeta) {
            this.boxesMeta = meta;
            this.boxes = new ArrayList<>();
            this.boxes.add(SubInteractionBox.Helper.createDefaultAt(0.5F, 0.75F, 0.5F, this.modeInteraction));
            IBlockState state = this.getBlockType().getStateFromMeta(meta);
            if (state.getBlock() instanceof BlockBeltTunnel) {
                for (EnumFacing side : BlockBeltTunnel.getSides(state)) {
                    float[] p = filterSlot(side);
                    this.boxes.add(SubInteractionBox.Helper.createDefaultAt(p[0], p[1], p[2], this.filterInteraction(side)));
                }
            }
        }
        return this.boxes;
    }

    @Override
    public void updateContainingBlockInfo() {
        super.updateContainingBlockInfo();
        this.boxes = null;
    }

    public List<String> getGoggleLines() {
        List<String> lines = new ArrayList<>();
        lines.add(new TextComponentTranslation("create.logistics.when_multiple_outputs_available").getFormattedText() + ": "
                + TextFormatting.GOLD + new TextComponentTranslation(this.mode.getTranslationKey()).getFormattedText());
        List<ItemStack> all = this.getGroupContents();
        if (!all.isEmpty()) {
            lines.add(TextFormatting.WHITE + new TextComponentTranslation("create.tooltip.brass_tunnel.contains").getFormattedText());
            for (ItemStack s : all) lines.add(TextFormatting.GRAY + " " + s.getDisplayName() + " x" + s.getCount());
        }
        return lines;
    }

    // ------------------------------------------------------------------ inventory (Create's BrassTunnelItemHandler)
    private class TunnelItemHandler implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return TileEntityBrassTunnel.this.stackToDistribute;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            TileEntityBrassTunnel te = TileEntityBrassTunnel.this;
            if (!te.hasDistributionBehaviour()) {
                TileEntityBeltBase belt = te.getBelt();
                IItemHandler beltInv = belt == null ? null : belt.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
                return beltInv == null ? stack : beltInv.insertItem(slot, stack, simulate);
            }
            if (!te.canTakeItems()) return stack;
            if (!simulate) te.setStackToDistribute(stack.copy(), null);
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            TileEntityBrassTunnel te = TileEntityBrassTunnel.this;
            if (te.stackToDistribute.isEmpty() || amount <= 0) return ItemStack.EMPTY;
            ItemStack copy = te.stackToDistribute.copy();
            ItemStack out = copy.splitStack(amount);
            if (!simulate) te.setStackToDistribute(copy.isEmpty() ? ItemStack.EMPTY : copy, te.stackEnteredFrom);
            return out;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }
    }

    @Override
    public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
        return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(capability, facing);
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return (T) this.tunnelCapability;
        return super.getCapability(capability, facing);
    }

    // ------------------------------------------------------------------ saving / syncing
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setByte("Mode", (byte) this.mode.ordinal());
        nbt.setBoolean("SyncedOutput", this.syncedOutputActive);
        if (!this.stackToDistribute.isEmpty()) nbt.setTag("StackToDistribute", this.stackToDistribute.writeToNBT(new NBTTagCompound()));
        if (this.stackEnteredFrom != null) nbt.setByte("StackEnteredFrom", (byte) this.stackEnteredFrom.getIndex());
        nbt.setInteger("PreviousIndex", this.previousOutputIndex);
        for (int i = 0; i < 4; i++) {
            if (this.filters[i] != null) nbt.setTag("Filter" + i, this.filters[i].serialize(new NBTTagCompound()));
        }
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        SelectionMode[] modes = SelectionMode.values();
        this.mode = modes[Math.floorMod(nbt.getByte("Mode"), modes.length)];
        this.syncedOutputActive = nbt.getBoolean("SyncedOutput");
        this.stackToDistribute = nbt.hasKey("StackToDistribute", 10) ? new ItemStack(nbt.getCompoundTag("StackToDistribute")) : ItemStack.EMPTY;
        this.stackEnteredFrom = nbt.hasKey("StackEnteredFrom") ? EnumFacing.getFront(nbt.getByte("StackEnteredFrom")) : null;
        this.previousOutputIndex = nbt.getInteger("PreviousIndex");
        for (int i = 0; i < 4; i++) {
            this.filters[i] = nbt.hasKey("Filter" + i, 10) ? IItemFilter.deserialize(nbt.getCompoundTag("Filter" + i)) : null;
        }
        this.distributionProgress = -1;
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        buf.writeByte(this.mode.ordinal());
        buf.writeBoolean(this.syncedOutputActive);
        if (this.stackToDistribute.isEmpty()) buf.writeBoolean(false);
        else {
            buf.writeBoolean(true);
            StackUtil.writeItemStack(this.stackToDistribute, buf, true, true);
        }
        for (int i = 0; i < 4; i++) {
            if (this.filters[i] == null) buf.writeBoolean(false);
            else {
                buf.writeBoolean(true);
                this.filters[i].serialize(buf);
            }
        }
    }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        SelectionMode[] modes = SelectionMode.values();
        this.mode = modes[Math.floorMod(buf.readByte(), modes.length)];
        this.syncedOutputActive = buf.readBoolean();
        this.stackToDistribute = buf.readBoolean() ? StackUtil.readItemStack(buf, true, true) : ItemStack.EMPTY;
        for (int i = 0; i < 4; i++) this.filters[i] = buf.readBoolean() ? IItemFilter.deserialize(buf) : null;
    }

    /** drop what is in the tunnel when it is broken (Create's destroy) */
    public void dropContents() {
        if (!this.stackToDistribute.isEmpty()) StackUtil.dropItemsAt(this.world, this.pos, this.stackToDistribute);
        this.stackToDistribute = ItemStack.EMPTY;
    }
}
