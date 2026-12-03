package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumRarity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Create's creative crate (CreativeCrateBlockEntity + BottomlessItemHandler) and creative fluid tank
 * (CreativeFluidTankBlockEntity, MIT): an endless supply of whatever is set, and a void for anything put in.
 * Right-click with an item / a filled fluid container to set it, sneak-right-click with an empty hand to clear.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockCreativeStorage extends Block implements ITileEntityProvider {
    private final boolean fluid;

    public BlockCreativeStorage(boolean fluid) {
        super(fluid ? Material.GLASS : Material.IRON, MapColor.PURPLE);
        this.fluid = fluid;
        this.setSoundType(fluid ? SoundType.GLASS : SoundType.METAL);
        this.setHardness(-1F);
        this.setResistance(3600000F);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return this.fluid ? new TankTE() : new CrateTE(); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return !this.fluid; }

    @Override
    public boolean isFullCube(IBlockState state) { return !this.fluid; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return this.fluid ? BlockRenderLayer.CUTOUT : BlockRenderLayer.SOLID; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (hand != EnumHand.MAIN_HAND) return false;
        TileEntity te = world.getTileEntity(pos);
        ItemStack held = player.getHeldItemMainhand();
        if (held.isEmpty() && !player.isSneaking()) return false;
        if (world.isRemote) return true;
        if (te instanceof CrateTE) {
            ItemStack f = held.copy();
            f.setCount(1);
            ((CrateTE) te).filter = f;
            ((CrateTE) te).sync();
        } else if (te instanceof TankTE) {
            FluidStack fs = held.isEmpty() ? null : FluidUtil.getFluidContained(held);
            if (fs == null && !held.isEmpty()) return true;
            ((TankTE) te).fluid = fs == null ? null : new FluidStack(fs, 1000);
            ((TankTE) te).sync();
        }
        world.playSound(null, pos, net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, SoundCategory.BLOCKS, 0.3F, 1.2F);
        return true;
    }

    public static class CrateTE extends LPTileBase implements IItemHandler {
        public ItemStack filter = ItemStack.EMPTY;

        @Override protected void save(NBTTagCompound t) { if (!this.filter.isEmpty()) t.setTag("Filter", this.filter.writeToNBT(new NBTTagCompound())); }
        @Override protected void load(NBTTagCompound t) { this.filter = t.hasKey("Filter") ? new ItemStack(t.getCompoundTag("Filter")) : ItemStack.EMPTY; }

        // Create's BottomlessItemHandler: slot 0 always holds a full stack, slot 1 swallows everything
        @Override public int getSlots() { return 2; }

        @Override
        public ItemStack getStackInSlot(int slot) {
            if (slot != 0 || this.filter.isEmpty()) return ItemStack.EMPTY;
            return ItemHandlerHelper.copyStackWithSize(this.filter, this.filter.getMaxStackSize());
        }

        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return ItemStack.EMPTY; }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (slot != 0 || this.filter.isEmpty() || amount <= 0) return ItemStack.EMPTY;
            return ItemHandlerHelper.copyStackWithSize(this.filter, Math.min(amount, this.filter.getMaxStackSize()));
        }

        @Override public int getSlotLimit(int slot) { return 64; }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing f) { return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, f); }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing f) { return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this : super.getCapability(cap, f); }
    }

    public static class TankTE extends LPTileBase implements IFluidHandler {
        @Nullable public FluidStack fluid;

        @Override protected void save(NBTTagCompound t) { if (this.fluid != null) t.setTag("Fluid", this.fluid.writeToNBT(new NBTTagCompound())); }
        @Override protected void load(NBTTagCompound t) { this.fluid = t.hasKey("Fluid") ? FluidStack.loadFluidStackFromNBT(t.getCompoundTag("Fluid")) : null; }

        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[]{new FluidTankProperties(this.fluid == null ? null : new FluidStack(this.fluid, Integer.MAX_VALUE / 2), Integer.MAX_VALUE / 2)};
        }

        /** Create: anything poured in is voided */
        @Override public int fill(FluidStack resource, boolean doFill) { return resource == null ? 0 : resource.amount; }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            return this.fluid != null && resource != null && this.fluid.isFluidEqual(resource) ? new FluidStack(this.fluid, resource.amount) : null;
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) { return this.fluid == null || maxDrain <= 0 ? null : new FluidStack(this.fluid, maxDrain); }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing f) { return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, f); }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing f) { return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? (T) this : super.getCapability(cap, f); }
    }

    public static class ItemCreative extends net.minecraft.item.ItemBlock {
        public ItemCreative(Block b) { super(b); }

        @Override
        public EnumRarity getRarity(ItemStack stack) { return EnumRarity.EPIC; }
    }
}
