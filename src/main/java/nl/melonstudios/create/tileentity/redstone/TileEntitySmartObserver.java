package nl.melonstudios.create.tileentity.redstone;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.redstone.BlockSmartObserver;
import nl.melonstudios.create.tileentity.marker.IDepot;

/**
 * Smart Observer, ported from Create's SmartObserverBlockEntity (MIT, simibubi &amp; contributors): pulses when the
 * observed block matches its filter, when matching items sit on the belt / depot / inventory it looks at, when a
 * matching fluid is in the observed tank, or when a funnel it looks at moves a matching item.
 */
public class TileEntitySmartObserver extends TileEntityFilteredDetector implements ITickable {
    private static final int DEFAULT_DELAY = 6;
    public int turnOffTicks = 0;

    @Override
    public EnumFacing getTarget() {
        IBlockState s = this.world.getBlockState(this.pos);
        return s.getBlock() instanceof BlockSmartObserver ? s.getValue(BlockSmartObserver.FACING) : EnumFacing.NORTH;
    }

    @Override
    protected boolean hasSlotAtBottom() { return false; }

    @Override
    public void update() {
        if (this.world.isRemote) return;
        IBlockState state = this.world.getBlockState(this.pos);
        if (!(state.getBlock() instanceof BlockSmartObserver)) return;
        if (this.turnOffTicks > 0) {
            this.turnOffTicks--;
            if (this.turnOffTicks == 0 && state.getValue(BlockSmartObserver.POWERED)) {
                this.world.setBlockState(this.pos, state.withProperty(BlockSmartObserver.POWERED, false), 2);
                this.world.notifyNeighborsOfStateChange(this.pos, state.getBlock(), false);
            }
        }

        BlockPos targetPos = this.getTargetPos();
        IBlockState target = this.world.getBlockState(targetPos);
        Block block = target.getBlock();

        // the observed block itself matches the filter
        if (this.filter != null && !block.isAir(target, this.world, targetPos)) {
            ItemStack asItem = new ItemStack(net.minecraft.item.Item.getItemFromBlock(block), 1, block.damageDropped(target));
            if (!asItem.isEmpty() && this.test(asItem)) { this.activate(3); return; }
        }

        // depots and belts present their items: pulse while a matching one is there (Create: centred belt items)
        IDepot depot = IDepot.get(this.world, targetPos);
        if (depot != null) {
            ItemStack presented = depot.getPresentedItem();
            if (!presented.isEmpty() && this.test(presented)) this.activate();
            return;
        }

        // inventories (belts, vaults, chests, ...): any extractable matching stack
        // ponytail: scans every tick instead of Create's VersionedInventoryTracker; add a version check if huge vaults lag
        IItemHandler inv = this.targetItems();
        if (inv != null) {
            for (int i = 0; i < inv.getSlots(); i++) {
                ItemStack s = inv.getStackInSlot(i);
                if (!s.isEmpty() && this.test(s) && !inv.extractItem(i, s.getCount(), true).isEmpty()) {
                    this.activate();
                    return;
                }
            }
        }

        // tanks and pipes: any drainable matching fluid
        IFluidHandler tank = this.targetFluids();
        if (tank != null) {
            for (IFluidTankProperties p : tank.getTankProperties()) {
                FluidStack f = p.getContents();
                if (f != null && f.amount > 0 && p.canDrain() && this.test(f)) {
                    this.activate();
                    return;
                }
            }
        }
    }

    public void activate() { this.activate(DEFAULT_DELAY); }

    public void activate(int ticks) {
        IBlockState state = this.world.getBlockState(this.pos);
        this.turnOffTicks = ticks;
        if (!(state.getBlock() instanceof BlockSmartObserver) || state.getValue(BlockSmartObserver.POWERED)) return;
        this.world.setBlockState(this.pos, state.withProperty(BlockSmartObserver.POWERED, true), 2);
        this.world.notifyNeighborsOfStateChange(this.pos, state.getBlock(), false);
    }

    /** Create's SmartObserverBlock.onFunnelTransfer: funnels tell the observers looking at them what passed */
    public static void onFunnelTransfer(World world, BlockPos funnelPos, ItemStack transferred) {
        if (world.isRemote || transferred.isEmpty()) return;
        for (EnumFacing d : EnumFacing.VALUES) {
            BlockPos at = funnelPos.offset(d);
            IBlockState s = world.getBlockState(at);
            if (!(s.getBlock() instanceof BlockSmartObserver) || s.getValue(BlockSmartObserver.FACING) != d.getOpposite()) continue;
            net.minecraft.tileentity.TileEntity te = world.getTileEntity(at);
            if (te instanceof TileEntitySmartObserver && ((TileEntitySmartObserver) te).test(transferred))
                ((TileEntitySmartObserver) te).activate(4);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("TurnOff", this.turnOffTicks);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.turnOffTicks = nbt.getInteger("TurnOff");
    }
}
