package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.BlockChute;
import nl.melonstudios.create.tileentity.TileEntityChute;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;
import nl.melonstudios.create.util.filter.FilterHelper;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Create's SmartChuteBlock / SmartChuteBlockEntity (MIT): a full-size brass chute with a filter. It only pulls items
 * that pass the filter out of the inventory above, takes the set amount at a time (1-64, scroll with a wrench) and
 * stops pulling while powered. Right-click with an item / a filter to set it, empty sneak-right-click to clear.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSmartChute extends BlockChute {
    public BlockSmartChute() { super(); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) { return false; }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return FULL_BLOCK_AABB; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (hand != EnumHand.MAIN_HAND) return false;
        ItemStack held = player.getHeldItemMainhand();
        if (held.getItem() instanceof nl.melonstudios.create.item.ItemWrench) return false;
        if (held.isEmpty() && !player.isSneaking()) return false;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TE)) return false;
        if (world.isRemote) return true;
        ItemStack f = held.copy();
        if (!FilterHelper.isFilter(f)) f.setCount(1);
        ((TE) te).filter = f;
        te.markDirty();
        ((TE) te).sync();
        player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + (f.isEmpty() ? "Filter cleared" : "Filter: " + f.getDisplayName())), true);
        return true;
    }

    public static class TE extends TileEntityChute implements ITileEntityWithSubInteractions {
        public ItemStack filter = ItemStack.EMPTY;
        /** Create's extraction count: how many items per pull */
        public int count = 64;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public TE() {
            SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
                if (!(held.getItem() instanceof nl.melonstudios.create.item.ItemWrench)) return false;
                this.count = Math.max(1, Math.min(64, this.count + Integer.signum(direction) * (sneaking ? 8 : 1)));
                if (player != null && !this.world.isRemote)
                    player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Extraction amount: " + this.count), true);
                this.markDirty();
                return true;
            };
            for (EnumFacing side : EnumFacing.HORIZONTALS) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(side, 0.5F, scroll));
        }

        @Override
        public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        private boolean passes(ItemStack s) { return this.filter.isEmpty() || FilterHelper.test(this.filter, s); }

        @Override
        public void tickLazy() {
            boolean mod = false;
            if (!this.stack.isEmpty()) {
                IItemHandler below = this.getInv(this.pos.down(), EnumFacing.UP);
                if (below != null) {
                    for (int i = 0; i < below.getSlots() && !this.stack.isEmpty(); i++) {
                        ItemStack ret = below.insertItem(i, this.stack, false);
                        if (ret != this.stack) { mod = true; this.stack = ret; }
                    }
                    if (mod && below instanceof TileEntityChute) ((TileEntityChute) below).itemLocked = true;
                }
            }
            this.itemLocked = false;
            if (this.stack.isEmpty() && !this.world.isBlockPowered(this.pos)) {
                IItemHandler above = this.getInv(this.pos.up(), EnumFacing.DOWN);
                if (above != null) {
                    for (int i = 0; i < above.getSlots(); i++) {
                        ItemStack sim = above.extractItem(i, this.count, true);
                        if (sim.isEmpty() || !this.passes(sim)) continue;
                        this.stack = above.extractItem(i, this.count, false);
                        if (!this.stack.isEmpty()) { this.itemLocked = true; mod = true; break; }
                    }
                }
            }
            if (mod) this.sync();
        }

        /** items poured in from above (funnels, belts) must also pass the filter */
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return this.passes(stack) ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public int getSlotLimit(int slot) { return 64; }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            if (!this.filter.isEmpty()) nbt.setTag("Filter", this.filter.writeToNBT(new NBTTagCompound()));
            nbt.setInteger("Count", this.count);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.filter = nbt.hasKey("Filter") ? new ItemStack(nbt.getCompoundTag("Filter")) : ItemStack.EMPTY;
            this.count = nbt.hasKey("Count") ? nbt.getInteger("Count") : 64;
        }
    }
}
