package nl.melonstudios.create.tileentity.actor;

import com.melonstudios.melonlib.misc.StackUtil;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.actor.BlockBeltBase;
import nl.melonstudios.create.block.actor.BlockBeltStraight;
import nl.melonstudios.create.block.state.EnumBeltPart;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.funnel.TileEntityFunnelWall;
import nl.melonstudios.create.tileentity.marker.ITopOpenInventory;

import net.minecraft.entity.item.EntityItem;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public abstract class TileEntityBeltBase extends TileEntityKinetic implements ITopOpenInventory {
    public EnumDyeColor color = null;
    /** Bits 'n' Bobs glowing belt (glowstone dust): drawn full bright */
    public boolean glowing = false;
    /** Create's belt casing: 0 none, 1 andesite, 2 brass (right-click with a casing, wrench removes it) */
    public byte casing = 0;

    public void setCasing(int type) {
        if (this.casing == type) return;
        this.casing = (byte) type;
        this.markDirty();
        this.sync();
    }

    public void applyColor(@Nullable EnumDyeColor color) {
        this.applyColorInternal(color, this.pos);
    }

    private void applyColorInternal(@Nullable EnumDyeColor color, BlockPos src) {
        this.color = color;
        this.sync();
        EnumBeltPart part = this.getState().getValue(BlockBeltBase.PART);
        if (this.block() instanceof BlockBeltStraight && this.getState().getValue(BlockBeltStraight.VERTICAL)) {
            if (part != EnumBeltPart.END) {
                BlockPos p = this.pos.up();
                if (!src.equals(p)) {
                    TileEntity te = this.world.getTileEntity(p);
                    if (te instanceof TileEntityBeltBase) {
                        ((TileEntityBeltBase) te).applyColorInternal(color, this.pos);
                    }
                }
            }
            if (part != EnumBeltPart.START) {
                BlockPos n = this.pos.down();
                if (!src.equals(n)) {
                    TileEntity te = this.world.getTileEntity(n);
                    if (te instanceof TileEntityBeltBase) {
                        ((TileEntityBeltBase) te).applyColorInternal(color, this.pos);
                    }
                }
            }
        } else {
            EnumFacing.Axis axis = this.block().getTransportAxis(this.getState());
            if (part != EnumBeltPart.END) {
                BlockPos p = this.getOffsetPosition(this.pos, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis));
                if (!src.equals(p)) {
                    TileEntity te = this.world.getTileEntity(p);
                    if (te instanceof TileEntityBeltBase) {
                        ((TileEntityBeltBase) te).applyColorInternal(color, this.pos);
                    }
                }
            }
            if (part != EnumBeltPart.START) {
                BlockPos n = this.getOffsetPosition(this.pos, EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, axis));
                if (!src.equals(n)) {
                    TileEntity te = this.world.getTileEntity(n);
                    if (te instanceof TileEntityBeltBase) {
                        ((TileEntityBeltBase) te).applyColorInternal(color, this.pos);
                    }
                }
            }
        }
    }

    /**
     * Create's BeltInventory (MIT, commit 6cd9c9be), kept per belt block instead of on the controller:
     * every stack rides at a continuous position, at least one block behind the stack in front of it
     * (looking into the next segment too), and is handed to the next segment when it crosses the block edge.
     * The server owns hand-overs; clients move items the same way but only up to half a block past the edge,
     * until the server's sync moves them over.
     */
    public final List<TransportedItemStack> items = new ArrayList<>();
    private final IItemHandler inventory = new BeltItemHandler();
    private int resyncTimer;

    public TileEntityBeltBase() {
    }

    protected BlockBeltBase block() {
        return (BlockBeltBase) this.getBlockType();
    }

    /** blocks per tick along the belt's +axis (Create BeltBlockEntity: rpm / 480) */
    public float beltVelocity() {
        float s = Math.abs(this.getSpeed()) / 480.0F;
        return this.getFlag() ? s : -s;
    }

    public EnumFacing movementFacing() {
        return EnumFacing.getFacingFromAxis(this.getFlag() ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE,
                this.block().getTransportAxis(this.getState()));
    }

    /** the next segment of this belt in direction f, null at the belt's end or if it isn't loaded */
    @Nullable
    protected TileEntityBeltBase nextInChain(EnumFacing f) {
        EnumBeltPart part = this.getState().getValue(BlockBeltBase.PART);
        if (part == (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? EnumBeltPart.END : EnumBeltPart.START)) return null;
        BlockPos p = this.getOffsetPosition(this.pos, f);
        if (!this.world.isBlockLoaded(p)) return null;
        TileEntity te = this.world.getTileEntity(p);
        return te instanceof TileEntityBeltBase && !te.isInvalid() ? (TileEntityBeltBase) te : null;
    }

    private boolean isChainEnd(EnumFacing f) {
        return this.getState().getValue(BlockBeltBase.PART) == (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? EnumBeltPart.END : EnumBeltPart.START);
    }

    private static final Comparator<TransportedItemStack> FRONT_POSITIVE = (a, b) -> Float.compare(b.beltPosition, a.beltPosition);
    private static final Comparator<TransportedItemStack> FRONT_NEGATIVE = (a, b) -> Float.compare(a.beltPosition, b.beltPosition);

    /** Create's BeltInventory.Ending: how far before the belt's end items stop */
    private static final int EJECT = 0, INSERT = 1, BLOCKED = 2;
    private static final float[] MARGIN = {0.0F, 0.25F, 0.45F};

    private int resolveEnding(EnumFacing f) {
        BlockPos p = this.getOffsetPosition(this.pos, f);
        if (!this.world.isBlockLoaded(p)) return BLOCKED;
        if (this.world.getTileEntity(p) instanceof ITopOpenInventory) return INSERT;
        return this.world.getBlockState(p).isSideSolid(this.world, p, f.getOpposite()) ? BLOCKED : EJECT;
    }

    public long lastUpdateTick = -1;
    @Override
    public void tick() {
        this.lastUpdateTick = this.world.getTotalWorldTime();
        super.tick();

        for (TransportedItemStack t : this.items) {
            t.prevBeltPosition = t.beltPosition;
            t.prevSideOffset = t.sideOffset;
        }
        if (this.items.isEmpty()) return;
        boolean remote = this.world.isRemote;
        if (!remote && ++this.resyncTimer >= 20) {   // clients run ahead on their own: correct them every second
            this.resyncTimer = 0;
            this.sync();
        }
        float v = this.beltVelocity();
        if (v == 0.0F || !this.block().isFunctional(this.getState())) return;
        if (!remote) this.markDirty();

        boolean positive = v > 0;
        float dir = positive ? 1.0F : -1.0F;
        this.items.sort(positive ? FRONT_POSITIVE : FRONT_NEGATIVE);
        EnumFacing mf = this.movementFacing();
        boolean chainEnd = this.isChainEnd(mf);
        TileEntityBeltBase next = chainEnd ? null : this.nextInChain(mf);
        float nextRear = Float.NaN;   // the hindmost stack of the next segment, in our coordinates
        if (next != null) {
            for (TransportedItemStack o : next.items)
                if (Float.isNaN(nextRear) || (positive ? o.beltPosition + 1 < nextRear : o.beltPosition - 1 > nextRear))
                    nextRear = o.beltPosition + dir;
        }
        int ending = chainEnd ? this.resolveEnding(mf) : BLOCKED;
        float end = next != null ? (remote ? 0.5F + dir : Float.NaN)        // clients wait half a block past the edge for the hand-over
                : positive ? 1.0F - (chainEnd ? MARGIN[ending] : 0) : (chainEnd ? MARGIN[ending] : 0);

        float front = nextRear;   // position of the stack in front of the current one
        for (int i = 0; i < this.items.size(); i++) {
            TransportedItemStack t = this.items.get(i);
            if (t.stack.isEmpty()) {
                this.items.remove(i--);
                continue;
            }
            if (remote && t.locked) {
                front = t.beltPosition;
                continue;
            }

            // don't move if other items are waiting in front (Create: 1 block spacing)
            float movement = v;
            if (!Float.isNaN(front)) {
                float diff = front - t.beltPosition;
                if (Math.abs(diff) <= 1.0F) {
                    front = t.beltPosition;
                    continue;
                }
                movement = positive ? Math.min(movement, diff - 1) : Math.max(movement, diff + 1);
            }
            // don't move beyond the edge
            boolean limited = false;
            if (!Float.isNaN(end)) {
                float toEnd = end - t.beltPosition;
                if (positive ? toEnd <= movement : toEnd >= movement) {
                    movement = positive ? Math.max(0, toEnd) : Math.min(0, toEnd);
                    limited = true;
                }
            }
            float nextPos = t.beltPosition + movement;

            // the segment centre: processing and tunnels (Create: handleBeltProcessing / flapTunnelsAndCheckIfStuck)
            boolean crossing = positive ? t.beltPosition <= 0.5F && nextPos > 0.5F : t.beltPosition >= 0.5F && nextPos < 0.5F;
            if (crossing) {
                if (!this.allowItemToPass(t.stack)) {
                    t.beltPosition = 0.5F;
                    if (!remote && !t.locked) {
                        t.locked = true;
                        this.sync();
                    }
                    front = t.beltPosition;
                    continue;
                }
                if (t.locked) {
                    t.locked = false;
                    this.sync();
                }
            }
            // belt funnels take everything past the centre (Create: checkForFunnels, every tick once crossed)
            if (positive ? nextPos > 0.5F : nextPos < 0.5F) {
                int funnel = this.checkFunnel(t, mf);
                if (funnel == FUNNEL_TOOK_ALL) {
                    this.items.remove(i--);
                    continue;
                }
                if (funnel == FUNNEL_BLOCKS) {
                    if (crossing) t.beltPosition = 0.5F;
                    front = t.beltPosition;
                    continue;
                }
            }
            if (crossing && !remote) {
                ItemStack before = t.stack;
                int count = before.getCount();
                t.stack = nl.melonstudios.create.tileentity.TileEntityBeltTunnel.onPass(this, t.stack, mf); // tunnels split / take items here
                if (t.stack != before || t.stack.getCount() != count) this.sync();
                if (t.stack.isEmpty()) {
                    this.items.remove(i--);
                    continue;
                }
            }

            t.beltPosition = nextPos;
            float diffToMiddle = t.getTargetSideOffset() - t.sideOffset;
            t.sideOffset += MathHelper.clamp(diffToMiddle * Math.abs(movement) * 6.0F, -Math.abs(diffToMiddle), Math.abs(diffToMiddle));
            front = t.beltPosition;
            if (remote) continue;

            // hand over to the next segment
            if (next != null && (positive ? t.beltPosition >= 1.0F : t.beltPosition < 0.0F)) {
                this.items.remove(i--);
                front = t.beltPosition;
                t.beltPosition -= dir;
                t.prevBeltPosition -= dir;
                if (next.lastUpdateTick != this.lastUpdateTick) t.beltPosition -= movement;   // it moves again when the next segment ticks
                next.items.add(t);
                nl.melonstudios.create.tileentity.TileEntityBeltTunnel.flapAt(this.world, this.pos, mf, false);
                nl.melonstudios.create.tileentity.TileEntityBeltTunnel.flapAt(this.world, next.pos, mf.getOpposite(), true);
                next.sync();
                this.syncNextTick();   // the next segment's packet must not arrive after ours, or the item blinks
                continue;
            }
            // end of the belt reached
            if (!chainEnd || !limited) continue;
            BlockPos np = this.getOffsetPosition(this.pos, mf);
            if (ending == INSERT) {
                TileEntity te = this.world.getTileEntity(np);
                if (!(te instanceof ITopOpenInventory)) continue;
                ItemStack rest = ((ITopOpenInventory) te).tryInsertItem(t.stack.copy(), mf.getOpposite());
                if (ItemStack.areItemStacksEqual(rest, t.stack)) continue;
                nl.melonstudios.create.tileentity.TileEntityBeltTunnel.flapAt(this.world, this.pos, mf, false);
                t.stack = rest;
                if (rest.isEmpty()) this.items.remove(i--);
                this.sync();
            } else if (ending == EJECT) {
                float speed = Math.max(Math.abs(v), 1.0F / 8.0F);
                EntityItem entity = new EntityItem(this.world,
                        this.pos.getX() + 0.5 + mf.getFrontOffsetX() * 0.5, this.pos.getY() + 0.75 + 0.1, this.pos.getZ() + 0.5 + mf.getFrontOffsetZ() * 0.5,
                        t.stack);
                entity.motionX = mf.getFrontOffsetX() * speed;
                entity.motionY = 1.0F / 8.0F;
                entity.motionZ = mf.getFrontOffsetZ() * speed;
                entity.setDefaultPickupDelay();
                this.world.spawnEntity(entity);
                this.items.remove(i--);
                nl.melonstudios.create.tileentity.TileEntityBeltTunnel.flapAt(this.world, this.pos, mf, false);
                this.sync();
            }
        }
    }

    private static final int FUNNEL_PASS = 0, FUNNEL_BLOCKS = 1, FUNNEL_TOOK_ALL = 2;

    /** Create's BeltFunnelInteractionHandler: an inserting funnel above the segment takes items as they cross the centre;
     *  one facing against the flow holds what it can't take */
    private int checkFunnel(TransportedItemStack t, EnumFacing mf) {
        TileEntity te = this.world.getTileEntity(this.pos.up());
        if (!(te instanceof TileEntityFunnelWall)) return FUNNEL_PASS;
        TileEntityFunnelWall funnel = (TileEntityFunnelWall) te;
        EnumFacing facing = funnel.getFacing(funnel.getBlockMetadata());
        if (facing == EnumFacing.UP || !funnel.allowsInsertionFromBelt()) return FUNNEL_PASS;   // a floor funnel's inventory is this belt
        if (facing == mf) return FUNNEL_PASS;   // Create: items pass under a funnel facing the way they move
        boolean blocking = facing == mf.getOpposite();
        if (this.world.isRemote || funnel.isPowered()) return blocking ? FUNNEL_BLOCKS : FUNNEL_PASS;
        ItemStack before = t.stack.copy();
        ItemStack rest = funnel.insertIntoFunnel(t.stack.copy(), false);
        if (!ItemStack.areItemStacksEqual(rest, t.stack)) {
            nl.melonstudios.create.tileentity.redstone.TileEntitySmartObserver.onFunnelTransfer(this.world, funnel.getPos(), before);
            t.stack = rest;
            this.sync();
        }
        if (t.stack.isEmpty()) return FUNNEL_TOOK_ALL;
        return blocking ? FUNNEL_BLOCKS : FUNNEL_PASS;
    }

    // ------------------------------------------------------------------ insertion (Create's tryInsertingFromSide / canInsertAtFromSide)

    /**
     * Puts a stack on this segment. face = the face it comes in through (null or UP = dropped on top).
     * Returns what didn't fit.
     */
    public ItemStack insert(ItemStack stack, @Nullable EnumFacing face, boolean simulate) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        if (!this.block().isFunctional(this.getState()) || this.getSpeed() == 0.0F) return stack;
        EnumFacing mf = this.movementFacing();
        EnumFacing moving = face == null || face.getAxis() == EnumFacing.Axis.Y ? EnumFacing.UP : face.getOpposite();
        if (moving == mf.getOpposite()) return stack;   // Create: nothing goes in against the flow
        if (!this.canInsertFrom(moving)) return stack;
        if (simulate) return ItemStack.EMPTY;

        boolean positive = this.getFlag();
        TransportedItemStack t = new TransportedItemStack(stack.copy());
        t.beltPosition = 0.5F - (positive ? 1 : -1) / 16.0F;
        if (moving == mf) {
            // Create: a stack coming off the belt behind starts a quarter block back, so the hand-over is seamless
            float extra = this.world.getTileEntity(this.pos.offset(mf.getOpposite())) instanceof TileEntityBeltBase ? 0.26F : 0.0F;
            t.beltPosition = positive ? -extra : 1 + extra;
        } else if (moving != EnumFacing.UP) {
            t.sideOffset = -moving.getAxisDirection().getOffset() * 0.675F;   // slides in from the side it came from
        }
        t.prevBeltPosition = t.beltPosition;
        t.prevSideOffset = t.sideOffset;
        t.insertedAt = this.pos.toLong();
        t.insertedFrom = moving;
        this.items.add(t);
        nl.melonstudios.create.tileentity.TileEntityBeltTunnel.flapAt(this.world, this.pos, moving.getOpposite(), true);
        this.sync();
        return ItemStack.EMPTY;
    }

    /** Create: blocked only while the last stack put in here from the same side hasn't moved a block on */
    public boolean canInsertFrom(EnumFacing moving) {
        EnumFacing mf = this.movementFacing();
        if (moving == mf.getOpposite()) return false;
        boolean positive = this.getFlag();
        float segmentPos = 0;
        if (moving != mf) segmentPos += 0.5F;
        else if (!positive) segmentPos += 1.0F;
        long here = this.pos.toLong();
        for (TransportedItemStack t : this.items)
            if (this.blocking(t, 0, here, moving, segmentPos, positive)) return false;
        TileEntityBeltBase next = this.isChainEnd(mf) ? null : this.nextInChain(mf);
        if (next != null)
            for (TransportedItemStack t : next.items)
                if (this.blocking(t, positive ? 1 : -1, here, moving, segmentPos, positive)) return false;
        return true;
    }

    private boolean blocking(TransportedItemStack t, float shift, long here, EnumFacing moving, float segmentPos, boolean positive) {
        float p = t.beltPosition + shift;
        return t.insertedAt == here && t.insertedFrom == moving && (positive ? p <= segmentPos + 1 : p >= segmentPos - 1);
    }

    @Override
    public ItemStack tryInsertItem(ItemStack stack) {
        return this.insert(stack, null, false);
    }

    @Override
    public boolean isInsertionSlotEmpty(ItemStack stack) {
        return this.block().isFunctional(this.getState()) && this.getSpeed() != 0.0F && this.canInsertFrom(EnumFacing.UP);
    }

    @Override
    public ItemStack tryInsertItem(ItemStack stack, @Nullable EnumFacing side) {
        return this.insert(stack, side, false);
    }

    /** the stacks on this segment go to the player (Create: right-click an empty hand on a belt) */
    public List<ItemStack> takeAll() {
        List<ItemStack> out = new ArrayList<>();
        for (TransportedItemStack t : this.items) if (!t.stack.isEmpty()) out.add(t.stack);
        this.items.clear();
        this.sync();
        return out;
    }

    @Override
    public void destroy() {
        for (TransportedItemStack t : this.items) StackUtil.dropItemsAt(this.world, this.pos, t.stack);
        this.items.clear();
        if (this.getState().getValue(BlockBeltBase.PART) != EnumBeltPart.MIDDLE) {
            StackUtil.dropItemsAt(this.world, this.pos, new ItemStack(BlockInit.SHAFT)); //TODO: simply have it place the original shaft
        }
    }

    @Override
    public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return this.block().isFunctional(this.getState());
        return super.hasCapability(capability, facing);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && this.block().isFunctional(this.getState())) {
            return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.inventory);
        }
        return super.getCapability(capability, facing);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        return new AxisAlignedBB(this.pos.add(-1, -1, -1), this.pos.add(2, 2, 2));   // items ride up to half a block past the edge
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);

        NBTTagList list = new NBTTagList();
        for (TransportedItemStack t : this.items) list.appendTag(t.write());
        nbt.setTag("Items", list);

        if (this.glowing) nbt.setBoolean("Glowing", true);
        if (this.casing != 0) nbt.setByte("Casing", this.casing);
        if (this.color != null) {
            nbt.setInteger("color", this.color.getMetadata());
        }

        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);

        this.items.clear();
        if (nbt.hasKey("Items", 9)) {
            NBTTagList list = nbt.getTagList("Items", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                TransportedItemStack t = TransportedItemStack.read(list.getCompoundTagAt(i));
                if (!t.stack.isEmpty()) this.items.add(t);
            }
        } else {
            // one-time migration from the old two half-block slots: left lane = 0..0.5, right lane = 0.5..1 along +axis
            if (nbt.hasKey("LeftItem", 10)) this.migrateSlot(nbt.getCompoundTag("LeftItem"), 0.0F);
            if (nbt.hasKey("RightItem", 10)) this.migrateSlot(nbt.getCompoundTag("RightItem"), 0.5F);
        }

        this.glowing = nbt.getBoolean("Glowing");
        this.casing = nbt.getByte("Casing");
        if (nbt.hasKey("color")) this.color = EnumDyeColor.byMetadata(nbt.getInteger("color"));
        else this.color = null;
    }

    private void migrateSlot(NBTTagCompound tag, float lane) {
        TransportedItemStack t = new TransportedItemStack(new ItemStack(tag));
        if (t.stack.isEmpty()) return;
        t.beltPosition = t.prevBeltPosition = lane + (float) MathHelper.clamp(tag.getDouble("pos"), 0.0, 1.0) * 0.5F;
        this.items.add(t);
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);

        buf.writeShort(this.items.size());
        for (TransportedItemStack t : this.items) {
            StackUtil.writeItemStack(t.stack, buf, true, true);
            buf.writeFloat(t.beltPosition);
            buf.writeFloat(t.prevBeltPosition);
            buf.writeFloat(t.sideOffset);
            buf.writeFloat(t.prevSideOffset);
            buf.writeShort(t.angle);
            buf.writeBoolean(t.locked);
        }

        buf.writeByte(this.color != null ? this.color.getMetadata() : -1);
        buf.writeBoolean(this.glowing);
        buf.writeByte(this.casing);
    }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);

        int n = buf.readShort();
        this.items.clear();
        for (int i = 0; i < n; i++) {
            TransportedItemStack t = new TransportedItemStack(StackUtil.readItemStack(buf, true, true));
            t.beltPosition = buf.readFloat();
            t.prevBeltPosition = buf.readFloat();
            t.sideOffset = buf.readFloat();
            t.prevSideOffset = buf.readFloat();
            t.angle = buf.readShort();
            t.locked = buf.readBoolean();
            this.items.add(t);
        }

        byte color = buf.readByte();
        this.glowing = buf.readBoolean();
        this.casing = buf.readByte();
        this.color = color == -1 ? null : EnumDyeColor.byMetadata(color);
    }

    protected boolean flipped() {
        return false;
    }
    public final boolean getFlag() {
        return this.getSpeed() > 0.0F != this.flipped();
    }

    protected BlockPos getOffsetPosition(BlockPos pos, EnumFacing side) {
        return pos.offset(side);
    }

    /** may a stack cross this segment's centre (tunnels, processors above) */
    protected boolean allowItemToPass(ItemStack stack) {
        return true;
    }

    /** Create's ItemHandlerBeltSegment: one slot, the first stack on the segment; inserts drop on top at the centre */
    private class BeltItemHandler implements IItemHandler {
        @Nullable
        private TransportedItemStack first() {
            for (TransportedItemStack t : TileEntityBeltBase.this.items) if (!t.stack.isEmpty()) return t;
            return null;
        }

        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            TransportedItemStack t = this.first();
            return t == null ? ItemStack.EMPTY : t.stack;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return TileEntityBeltBase.this.insert(stack, null, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            TransportedItemStack t = this.first();
            if (t == null || amount <= 0) return ItemStack.EMPTY;
            ItemStack out = t.stack.copy();
            out.setCount(Math.min(amount, out.getCount()));
            if (simulate) return out;
            t.stack.shrink(out.getCount());
            if (t.stack.isEmpty()) TileEntityBeltBase.this.items.remove(t);
            TileEntityBeltBase.this.sync();
            return out;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }
    }
}
