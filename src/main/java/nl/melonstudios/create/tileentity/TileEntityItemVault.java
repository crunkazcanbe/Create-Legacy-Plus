package nl.melonstudios.create.tileentity;

import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.wrapper.CombinedInvWrapper;
import nl.melonstudios.create.init.BlockInit;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Item Vault like Create's ItemVaultBlock: vault blocks with the same axis that fill a box with a square 2x2 or 3x3
 * cross-section (length up to 3x the width) are ONE vault - one shared inventory and one big lock wheel per end
 * (drawn by TESRItemVault on the controller = the box's lowest corner). Anything else falls back to rows along the
 * axis (1-wide vaults, up to 8 long), each row one inventory with a small wheel on both ends.
 */
public class TileEntityItemVault extends TileEntity {
    public static final int SLOTS = 20, MAX_LENGTH = 8, MAX_WIDTH = 3;
    public final ItemStackHandler items = new ItemStackHandler(SLOTS) {
        @Override
        protected void onContentsChanged(int slot) { TileEntityItemVault.this.markDirty(); }
    };

    /** the vault this block belongs to; cached for one tick (funnels ask every tick) */
    public static final class Group {
        public final EnumFacing.Axis axis;
        public final BlockPos min, max;     // inclusive corners
        public final int width;             // 1 = row vault, 2 or 3 = box vault
        public final List<BlockPos> members;
        Group(EnumFacing.Axis axis, BlockPos min, BlockPos max, int width, List<BlockPos> members) {
            this.axis = axis; this.min = min; this.max = max; this.width = width; this.members = members;
        }
        public BlockPos controller() { return this.min; }
    }

    private Group cached;
    private long cachedAt = Long.MIN_VALUE;

    @Nullable
    public Group group() {
        if (this.world == null) return null;
        long now = this.world.getTotalWorldTime();
        if (this.cached != null && this.cachedAt == now) return this.cached;
        IBlockState s = this.world.getBlockState(this.pos);
        if (s.getBlock() != BlockInit.ITEM_VAULT) return null;
        EnumFacing.Axis axis = s.getValue(BlockRotatedPillar.AXIS);
        Group g = this.box(axis);
        if (g == null) g = this.row(axis);
        this.cached = g;
        this.cachedAt = now;
        return g;
    }

    /** connected same-axis vault blocks; a full box with a square 2x2 / 3x3 cross-section and length <= 3x width */
    @Nullable
    private Group box(EnumFacing.Axis axis) {
        int cap = MAX_WIDTH * MAX_WIDTH * MAX_WIDTH * 3;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        seen.add(this.pos);
        todo.add(this.pos);
        int x0 = this.pos.getX(), y0 = this.pos.getY(), z0 = this.pos.getZ(), x1 = x0, y1 = y0, z1 = z0;
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (seen.contains(n) || !this.same(n, axis)) continue;
                if (seen.size() >= cap) return null;
                seen.add(n);
                todo.add(n);
                x0 = Math.min(x0, n.getX()); y0 = Math.min(y0, n.getY()); z0 = Math.min(z0, n.getZ());
                x1 = Math.max(x1, n.getX()); y1 = Math.max(y1, n.getY()); z1 = Math.max(z1, n.getZ());
            }
        }
        int dx = x1 - x0 + 1, dy = y1 - y0 + 1, dz = z1 - z0 + 1;
        if (seen.size() != dx * dy * dz) return null;
        int len = axis == EnumFacing.Axis.X ? dx : axis == EnumFacing.Axis.Y ? dy : dz;
        int a = axis == EnumFacing.Axis.X ? dy : dx, b = axis == EnumFacing.Axis.Z ? dy : dz;
        if (a != b || a < 2 || a > MAX_WIDTH || len > 3 * a) return null;
        List<BlockPos> members = new ArrayList<>(seen);
        members.sort(Comparator.comparingInt(BlockPos::getY).thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        return new Group(axis, new BlockPos(x0, y0, z0), new BlockPos(x1, y1, z1), a, members);
    }

    /** the old 1-wide behaviour: this row along the axis, first end first */
    private Group row(EnumFacing.Axis axis) {
        EnumFacing back = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, axis);
        BlockPos start = this.pos;
        for (int i = 0; i < MAX_LENGTH && this.same(start.offset(back), axis); i++) start = start.offset(back);
        List<BlockPos> run = new ArrayList<>();
        BlockPos end = start;
        for (BlockPos p = start; run.size() < MAX_LENGTH && this.same(p, axis); p = p.offset(back.getOpposite())) {
            run.add(p);
            end = p;
        }
        if (run.isEmpty()) run.add(this.pos);
        return new Group(axis, start, end, 1, run);
    }

    /** every vault block of this vault: one shared inventory */
    public IItemHandlerModifiable whole() {
        Group g = this.group();
        if (g == null) return this.items;
        List<IItemHandlerModifiable> inv = new ArrayList<>();
        for (BlockPos p : g.members) {
            TileEntity te = this.world.getTileEntity(p);
            if (te instanceof TileEntityItemVault) inv.add(((TileEntityItemVault) te).items);
        }
        return inv.isEmpty() ? this.items : new CombinedInvWrapper(inv.toArray(new IItemHandlerModifiable[0]));
    }

    private boolean same(BlockPos p, EnumFacing.Axis axis) {
        IBlockState s = this.world.getBlockState(p);
        return s.getBlock() == BlockInit.ITEM_VAULT && s.getValue(BlockRotatedPillar.AXIS) == axis && this.world.getTileEntity(p) instanceof TileEntityItemVault;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() {
        Group g = this.group();
        if (g == null || !g.controller().equals(this.pos)) return super.getRenderBoundingBox();
        return new AxisAlignedBB(g.min, g.max.add(1, 1, 1)).grow(0.1);
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, side);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.whole() : super.getCapability(cap, side);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setTag("Inventory", this.items.serializeNBT()); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.items.deserializeNBT(nbt.getCompoundTag("Inventory")); }
}
