package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import nl.melonstudios.create.block.BlockBeltTunnel;
import nl.melonstudios.create.block.actor.BlockBeltBase;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltBase;
import nl.melonstudios.create.tileentity.marker.ITopOpenInventory;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.Set;

/**
 * Andesite tunnel tile entity + the belt side of all tunnels.
 * Port of Create's BeltTunnelBlockEntity and BeltTunnelInteractionHandler (MIT, simibubi).
 * Items cross the tunnel's belt segment at its centre: an andesite tunnel with side outputs splits exactly one item
 * of a passing stack off to every side output; a brass tunnel takes the stack and distributes it
 * ({@link TileEntityBrassTunnel}). Flaps swing when items pass the tunnel's openings (synced with block events).
 */
public class TileEntityBeltTunnel extends TileEntityOptimizedBase {
    /** block event id for "flap this side"; param = horizontal index | 4 when inward */
    public static final int FLAP_EVENT = 1;

    private final float[] flaps = new float[4];
    private final float[] flapsPrev = new float[4];

    public TileEntityBeltTunnel() {
        this.setTickRateLazy(10);
    }

    // ------------------------------------------------------------------ helpers
    public IBlockState tunnelState() {
        return this.world.getBlockState(this.pos);
    }

    @Nullable
    public TileEntityBeltBase getBelt() {
        return BlockBeltTunnel.getBelt(this.world, this.pos);
    }

    /** Create's "sides" */
    public Set<EnumFacing> getSides() {
        IBlockState state = this.tunnelState();
        if (!(state.getBlock() instanceof BlockBeltTunnel)) return EnumSet.noneOf(EnumFacing.class);
        return BlockBeltTunnel.getSides(state);
    }

    /** Create's "flaps": open sides not covered by a neighbouring tunnel */
    public Set<EnumFacing> getFlaps() {
        Set<EnumFacing> sides = this.getSides();
        sides.removeIf(d -> this.world.getBlockState(this.pos.offset(d)).getBlock() instanceof BlockBeltTunnel);
        return sides;
    }

    /** direction the items on this belt move in */
    public static EnumFacing movementOf(TileEntityBeltBase belt) {
        IBlockState state = belt.getState();
        EnumFacing.Axis axis = ((BlockBeltBase) state.getBlock()).getTransportAxis(state);
        return EnumFacing.getFacingFromAxis(belt.getFlag() ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, axis);
    }

    /** Create's DirectBeltInputBehaviour#canInsertFromSide for our "slide it on top" inventories. side = from us towards te */
    public static boolean canInsertFromSide(@Nullable TileEntity te, EnumFacing side) {
        if (!(te instanceof ITopOpenInventory)) return false;
        if (te instanceof TileEntityBeltBase) {
            TileEntityBeltBase belt = (TileEntityBeltBase) te;
            IBlockState state = belt.getState();
            if (!BlockBeltTunnel.isValidBelt(state) || belt.getSpeed() == 0.0F) return false;
            return movementOf(belt) != side.getOpposite();
        }
        return true;
    }

    @Nullable
    public static TileEntityBeltTunnel getTunnelOn(World world, BlockPos beltPos) {
        TileEntity te = world.getTileEntity(beltPos.up());
        return te instanceof TileEntityBeltTunnel && !te.isInvalid() ? (TileEntityBeltTunnel) te : null;
    }

    // ------------------------------------------------------------------ belt hooks (called by TileEntityBeltBase)
    /** Create's stuckAtTunnel + the andesite "wait for the side outputs" check */
    public static boolean canPass(TileEntityBeltBase belt, ItemStack stack, EnumFacing movement) {
        TileEntityBeltTunnel tunnel = getTunnelOn(belt.getWorld(), belt.getPos());
        if (tunnel == null) return true;
        return tunnel.canItemPass(belt, stack, movement);
    }

    /** server side: an item crosses the centre of the belt segment under a tunnel. Returns what stays on the belt. */
    public static ItemStack onPass(TileEntityBeltBase belt, ItemStack stack, EnumFacing movement) {
        if (belt.getWorld().isRemote || stack.isEmpty()) return stack;
        TileEntityBeltTunnel tunnel = getTunnelOn(belt.getWorld(), belt.getPos());
        if (tunnel == null) return stack;
        return tunnel.handlePassingItem(belt, stack, movement);
    }

    /** server side: flap the tunnel above a belt segment (if any) */
    public static void flapAt(World world, BlockPos beltPos, EnumFacing side, boolean inward) {
        if (world.isRemote) return;
        TileEntityBeltTunnel tunnel = getTunnelOn(world, beltPos);
        if (tunnel != null) tunnel.flap(side, inward);
    }

    protected boolean canItemPass(TileEntityBeltBase belt, ItemStack stack, EnumFacing movement) {
        IBlockState state = this.tunnelState();
        if (!(state.getBlock() instanceof BlockBeltTunnel)) return true;
        if (stack.getCount() <= 1 || !BlockBeltTunnel.isJunction(state)) return true;
        EnumFacing.Axis axis = state.getValue(BlockBeltTunnel.AXIS);
        for (EnumFacing d : this.getFlaps()) {
            if (d.getAxis() == axis) continue;
            TileEntity out = this.world.getTileEntity(belt.getPos().offset(d));
            if (!canInsertFromSide(out, d)) continue;
            if (!((ITopOpenInventory) out).isInsertionSlotEmpty(stack)) return false;
        }
        return true;
    }

    /** Andesite: split exactly one item off to each side output, the rest continues */
    protected ItemStack handlePassingItem(TileEntityBeltBase belt, ItemStack stack, EnumFacing movement) {
        IBlockState state = this.tunnelState();
        if (!(state.getBlock() instanceof BlockBeltTunnel)) return stack;
        EnumFacing.Axis axis = state.getValue(BlockBeltTunnel.AXIS);
        if (stack.getCount() <= 1 || !BlockBeltTunnel.isJunction(state) || movement.getAxis() != axis) return stack;
        Set<EnumFacing> flaps = this.getFlaps();
        for (EnumFacing d : EnumFacing.HORIZONTALS) {
            if (d.getAxis() == axis || !flaps.contains(d)) continue;
            TileEntity out = this.world.getTileEntity(belt.getPos().offset(d));
            if (!canInsertFromSide(out, d)) continue;
            ItemStack one = stack.copy();
            one.setCount(1);
            if (!((ITopOpenInventory) out).tryInsertItem(one, d.getOpposite()).isEmpty()) break;
            this.flap(d, false);
            stack.shrink(1);
            belt.sync();
            if (stack.getCount() <= 1) break;
        }
        return stack;
    }

    // ------------------------------------------------------------------ flaps
    public void flap(EnumFacing side, boolean inward) {
        if (side.getAxis() == EnumFacing.Axis.Y) return;
        if (this.world.isRemote) {
            this.setFlapClient(side, inward);
            return;
        }
        this.world.addBlockEvent(this.pos, this.getBlockType(), FLAP_EVENT, side.getHorizontalIndex() | (inward ? 4 : 0));
    }

    public void setFlapClient(EnumFacing side, boolean inward) {
        this.flaps[side.getHorizontalIndex()] = inward ? -1.0F : 1.0F;
    }

    public float getFlap(EnumFacing side, float pt) {
        int i = side.getHorizontalIndex();
        return this.flapsPrev[i] + (this.flaps[i] - this.flapsPrev[i]) * pt;
    }

    /** Create's FlapStuffs#flapAngle (MIT) */
    public static float flapAngle(float flapness, int segment) {
        float intensity = segment == 3 ? 1.5F : segment + 1;
        float abs = Math.abs(flapness);
        float angle = MathHelper.sin((float) ((1 - abs) * Math.PI * intensity)) * 30.0F * flapness;
        if (flapness < 0) angle *= 0.5F;
        return angle;
    }

    @Override
    public void tick() {
        if (!this.world.isRemote) return;
        for (int i = 0; i < 4; i++) {
            this.flapsPrev[i] = this.flaps[i];
            // LerpedFloat chase(0, .05, EXP)
            this.flaps[i] += (0.0F - this.flaps[i]) * 0.05F;
            if (Math.abs(this.flaps[i]) < 1.0F / 512.0F) this.flaps[i] = 0.0F;
        }
    }

    @Override
    public void tickLazy() {
        if (this.world == null || this.world.isRemote) return;
        IBlockState state = this.tunnelState();
        if (state.getBlock() instanceof BlockBeltTunnel) ((BlockBeltTunnel) state.getBlock()).updateTunnel(this.world, this.pos);
    }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    // ------------------------------------------------------------------ inventory: andesite tunnels hand items to the belt below
    @Override
    public boolean hasCapability(Capability<?> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            TileEntityBeltBase belt = this.getBelt();
            return belt != null && belt.hasCapability(capability, EnumFacing.UP);
        }
        return super.hasCapability(capability, facing);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> capability, @Nullable EnumFacing facing) {
        if (capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) {
            TileEntityBeltBase belt = this.getBelt();
            return belt == null ? null : belt.getCapability(capability, EnumFacing.UP);
        }
        return super.getCapability(capability, facing);
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
    }

    @Override
    public void readPacket(ByteBuf buf) throws java.io.IOException {
    }
}
