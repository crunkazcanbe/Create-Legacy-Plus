package nl.melonstudios.create.tileentity.redstone;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.filter.IItemFilter;
import nl.melonstudios.create.util.filter.ItemFilterExact;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Shared base of the Smart Observer and the Threshold Switch: a block that looks at one neighbour ("target"),
 * carries one item filter (Create's FilteringBehaviour + FilteredDetectorFilterSlot, MIT) and reads that neighbour's
 * inventory / tank with sidedness bypassed (Create's InvManipulationBehaviour.bypassSidedness()).
 */
public abstract class TileEntityFilteredDetector extends TileEntity implements ITileEntityWithSubInteractions {
    @Nullable
    public IItemFilter filter;
    private Collection<SubInteractionBox> boxes;

    /** the direction this block observes */
    public abstract EnumFacing getTarget();

    /** Create's FilteredDetectorFilterSlot: never on the target face, always on the back; plus top (or bottom/sides) */
    protected abstract boolean hasSlotAtBottom();

    protected void onFilterChanged() { }

    // ---- FILTER HOOK -------------------------------------------------------------------------------------------
    // Create's filtering.test(): an empty filter lets everything through. ItemFilterExact hands Filter / Attribute
    // Filter items to util.filter.FilterHelper, so lists and attributes work in these slots too.
    public boolean test(ItemStack stack) { return this.filter == null || this.filter.matches(stack); }
    public boolean test(FluidStack fluid) { return this.filter == null || this.filter.matches(fluid); }
    // -------------------------------------------------------------------------------------------------------------

    public BlockPos getTargetPos() { return this.pos.offset(this.getTarget()); }

    /** item handler of the target, sides bypassed (null side first, then the face pointing at us) */
    @Nullable
    public IItemHandler targetItems() {
        TileEntity te = this.world.getTileEntity(this.getTargetPos());
        if (te == null) return null;
        EnumFacing face = this.getTarget().getOpposite();
        if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null)) {
            IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
            if (h != null) return h;
        }
        return te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face) ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face) : null;
    }

    @Nullable
    public IFluidHandler targetFluids() {
        TileEntity te = this.world.getTileEntity(this.getTargetPos());
        if (te == null) return null;
        EnumFacing face = this.getTarget().getOpposite();
        if (te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)) {
            IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
            if (h != null) return h;
        }
        return te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face) ? te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face) : null;
    }

    /** faces carrying a filter slot (Create's FilteredDetectorFilterSlot.isSideActive) */
    public List<EnumFacing> slotSides() {
        EnumFacing target = this.getTarget();
        List<EnumFacing> out = new ArrayList<>();
        for (EnumFacing d : EnumFacing.VALUES) {
            if (d == target) continue;
            if (d == target.getOpposite()) { out.add(d); continue; }
            if (target.getAxis() != EnumFacing.Axis.Y) {
                if (d == EnumFacing.UP || (d == EnumFacing.DOWN && this.hasSlotAtBottom())) out.add(d);
            } else if (this.hasSlotAtBottom() && d.getAxis() != EnumFacing.Axis.Y) out.add(d);
        }
        return out;
    }

    @Override
    public Collection<SubInteractionBox> getSubInteractionBoxes() {
        if (this.boxes == null) {
            this.boxes = new ArrayList<>();
            for (EnumFacing side : this.slotSides())
                this.boxes.add(SubInteractionBox.Helper.createCenteredSide(side, 0.375F, this::interactFilter));
        }
        return this.boxes;
    }

    @Override
    public void updateContainingBlockInfo() {
        super.updateContainingBlockInfo();
        this.boxes = null;
    }

    /** Create's filter slot: click with an item to set it, empty hand to clear */
    private boolean interactFilter(@Nullable EntityPlayer player, boolean sneaking, ItemStack held) {
        if (this.world.isRemote) return true;
        if (held.isEmpty()) {
            if (this.filter == null) return false;
            this.filter = null;
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_REMOVE_ITEM, SoundCategory.BLOCKS, 1F, 1F);
        } else {
            this.filter = new ItemFilterExact(held);
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 1F, 1F);
        }
        this.onFilterChanged();
        this.sync();
        return true;
    }

    public void sync() {
        this.markDirty();
        if (this.world != null && !this.world.isRemote) {
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        if (this.filter != null) nbt.setTag("Filter", this.filter.serialize(new NBTTagCompound()));
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.filter = nbt.hasKey("Filter", 10) ? IItemFilter.deserialize(nbt.getCompoundTag("Filter")) : null;
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
