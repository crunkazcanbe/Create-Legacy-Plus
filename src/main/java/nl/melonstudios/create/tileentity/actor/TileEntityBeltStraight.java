package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.actor.BlockBeltStraight;
import nl.melonstudios.create.block.state.EnumBeltPart;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.marker.IDepot;
import nl.melonstudios.create.tileentity.marker.IHaltBeltContents;

public class TileEntityBeltStraight extends TileEntityBeltBase implements IDepot {
    public TileEntityBeltStraight() {
        super();
    }

    @Override
    public void tick() {
        super.tick();
    }

    @Override
    public float propagateRotationTo(TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff, boolean connectedViaAxes, boolean connectedViaCogs) {
        if (target instanceof TileEntityBeltStraight && !connectedViaAxes) {
            if (stateFrom.getValue(BlockBeltStraight.AXIS) != stateTo.getValue(BlockBeltStraight.AXIS)) return 0.0F;
            if (stateFrom.getValue(BlockBeltStraight.VERTICAL) != stateTo.getValue(BlockBeltStraight.VERTICAL)) return 0.0F;
            EnumFacing.Axis axis = stateFrom.getValue(BlockBeltStraight.AXIS);
            boolean vertical = stateFrom.getValue(BlockBeltStraight.VERTICAL);
            EnumBeltPart part = stateFrom.getValue(BlockBeltStraight.PART);
            if (diff.getX() != 0) {
                if (axis != EnumFacing.Axis.X || vertical) return 0.0F;
                if (diff.getX() > 0 && part == EnumBeltPart.END) return 0.0F;
                if (diff.getX() < 0 && part == EnumBeltPart.START) return 0.0F;
                return 1.0F;
            }
            if (diff.getZ() != 0) {
                if (axis != EnumFacing.Axis.Z || vertical) return 0.0F;
                if (diff.getZ() > 0 && part == EnumBeltPart.END) return 0.0F;
                if (diff.getZ() < 0 && part == EnumBeltPart.START) return 0.0F;
                return 1.0F;
            }
            if (diff.getY() != 0) {
                if (!vertical) return 0.0F;
                if (diff.getZ() > 0 && part == EnumBeltPart.END) return 0.0F;
                if (diff.getZ() < 0 && part == EnumBeltPart.START) return 0.0F;
                return 1.0F;
            }
        }
        return 0.0F;
    }

    @Override
    protected boolean flipped() {
        return this.getState().getValue(BlockBeltStraight.AXIS) == EnumFacing.Axis.X;
    }

    protected final BlockPos.MutableBlockPos actorPos = new BlockPos.MutableBlockPos();
    protected TileEntity actor = null;
    @Override
    protected boolean allowItemToPass(ItemStack stack) {
        EnumFacing movement = EnumFacing.getFacingFromAxis(this.getFlag() ? EnumFacing.AxisDirection.POSITIVE
                : EnumFacing.AxisDirection.NEGATIVE, this.getState().getValue(BlockBeltStraight.AXIS));
        if (!nl.melonstudios.create.tileentity.TileEntityBeltTunnel.canPass(this, stack, movement)) return false; // tunnels (Create Legacy+)
        if (this.actor == null || this.actor.isInvalid() || !this.actorPos.equals(this.actor.getPos())) {
            this.actorPos.setPos(this.pos.getX(), this.pos.getY() + 2, this.pos.getZ());
            this.actor = this.world.getTileEntity(this.actorPos);
            if (!this.world.isBlockLoaded(this.actorPos, false)) return false;
        }
        if (this.actor instanceof IHaltBeltContents) {
            IHaltBeltContents halt = (IHaltBeltContents) this.actor;
            return !halt.shouldHaltItem(stack);
        }
        return true;
    }

    /** the stack a processor above works on: the one held at the centre, else the one nearest the centre (within a quarter block) */
    @javax.annotation.Nullable
    private TransportedItemStack presented() {
        if (this.getSpeed() == 0.0F) return null;
        TransportedItemStack best = null;
        float bestDist = 0.25F;
        for (TransportedItemStack t : this.items) {
            if (t.stack.isEmpty()) continue;
            if (t.locked) return t;
            float d = Math.abs(t.beltPosition - 0.5F);
            if (d <= bestDist) {
                bestDist = d;
                best = t;
            }
        }
        return best;
    }

    @Override
    public ItemStack getPresentedItem() {
        TransportedItemStack t = this.presented();
        return t == null ? ItemStack.EMPTY : t.stack;
    }

    @Override
    public void setPresentedItem(ItemStack stack) {
        TransportedItemStack t = this.presented();
        if (t == null) return;
        t.stack = stack;
        if (stack.isEmpty()) this.items.remove(t);
        this.sync();
    }

    /** Create's processing hand-off: one of the held stack is used up, the result continues from the centre */
    @Override
    public void decreasePresentedAndAddOutput(ItemStack output) {
        TransportedItemStack held = this.presented();
        output = output.copy();
        if (held != null) {
            held.stack.shrink(1);
            if (held.stack.isEmpty()) this.items.remove(held);
        }
        if (!output.isEmpty()) {
            float at = 0.5F + (this.getFlag() ? 1 : -1) / 512.0F;
            for (TransportedItemStack t : this.items) {   // stack onto the previous result while it hasn't left yet
                if (t.locked || Math.abs(t.beltPosition - at) > 0.25F || !ItemStack.areItemsEqual(t.stack, output)
                        || !ItemStack.areItemStackTagsEqual(t.stack, output) || t.stack.getCount() + output.getCount() > t.stack.getMaxStackSize()) continue;
                t.stack.grow(output.getCount());
                output = ItemStack.EMPTY;
                break;
            }
            if (!output.isEmpty()) {
                TransportedItemStack t = new TransportedItemStack(output);
                t.beltPosition = t.prevBeltPosition = at;
                if (held != null) {
                    t.angle = held.angle;
                    t.sideOffset = t.prevSideOffset = held.sideOffset;
                }
                t.insertedAt = this.pos.toLong();
                this.items.add(t);
            }
        }
        this.sync();
    }

    @Override
    public double getItemHeight() {
        return 0.75;
    }

    @Override
    public boolean isWool() {
        return true;
    }

    @Override
    public ItemStack takePresented(int count) {
        TransportedItemStack t = this.presented();
        if (t == null) return ItemStack.EMPTY;
        ItemStack out = t.stack.splitStack(count);
        if (t.stack.isEmpty()) this.items.remove(t);
        this.sync();
        return out;
    }

    @Override
    public boolean allowTaking() {
        return false;
    }
}
