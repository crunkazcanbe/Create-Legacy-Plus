package nl.melonstudios.create.legacyplus;

import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.item.ItemPackage;

import javax.annotation.Nullable;

/**
 * Create 6 Postbox (MIT logic, our own model/art): a package port for trains. Its address is a sign on it (like our
 * frogport); it holds 9 packages (funnels / hoppers / chutes / your hand put them in and take them out). A train that
 * stands at a station within {@link #RANGE} blocks drops the packages addressed to the postbox into it and picks up
 * every package in it that is addressed somewhere else - the train needs storage (chest / vault / barrel) on board.
 */
public final class Postbox {
    private Postbox() { }

    public static final int RANGE = 6;

    public static class PostboxBlock extends Block implements ITileEntityProvider {
        public static final net.minecraft.block.properties.PropertyDirection FACING = BlockHorizontal.FACING;
        public final EnumDyeColor color;

        public PostboxBlock(EnumDyeColor color) {
            super(Material.IRON, MapColor.getBlockColor(color));
            this.color = color;
            this.setSoundType(SoundType.METAL);
            this.setHardness(1.5F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }
        @Override public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta)); }
        @Override public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
        @Override public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(FACING))); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());   // slot faces you
        }

        private static final AxisAlignedBB SHAPE = new AxisAlignedBB(2 / 16.0, 0, 2 / 16.0, 14 / 16.0, 1, 14 / 16.0);
        @Override public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return SHAPE; }
        @Override public boolean isFullCube(IBlockState state) { return false; }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.CENTER : BlockFaceShape.UNDEFINED; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity t = world.getTileEntity(pos);
            if (!(t instanceof TE) || hand != EnumHand.MAIN_HAND) return false;
            if (world.isRemote) return true;
            TE te = (TE) t;
            ItemStack held = player.getHeldItem(hand);
            if (held.getItem() instanceof ItemPackage) {                          // post a package
                ItemStack rest = held;
                for (int i = 0; i < te.items.getSlots() && !rest.isEmpty(); i++) rest = te.items.insertItem(i, rest, false);
                player.setHeldItem(hand, rest);
                world.playSound(null, pos, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.6F, 1.4F);
                return true;
            }
            if (held.isEmpty() && player.isSneaking()) {                          // take one out
                for (int i = 0; i < te.items.getSlots(); i++) {
                    ItemStack s = te.items.extractItem(i, 64, false);
                    if (s.isEmpty()) continue;
                    player.setHeldItem(hand, s);
                    world.playSound(null, pos, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.BLOCKS, 0.6F, 1.0F);
                    return true;
                }
            }
            int n = 0;
            for (int i = 0; i < te.items.getSlots(); i++) n += te.items.getStackInSlot(i).getCount();
            String a = te.address();
            player.sendStatusMessage(a.isEmpty() ? new TextComponentTranslation("create.postbox.no_address", n)
                    : new TextComponentTranslation("create.postbox.status", a, n), true);
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TE) for (int i = 0; i < ((TE) te).items.getSlots(); i++) spawnAsEntity(world, pos, ((TE) te).items.getStackInSlot(i));
            super.breakBlock(world, pos, state);
        }

        @Override public boolean hasComparatorInputOverride(IBlockState state) { return true; }

        @Override
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof TE ? net.minecraftforge.items.ItemHandlerHelper.calcRedstoneFromInventory(((TE) te).items) : 0;
        }
    }

    public static class TE extends LPTileBase {
        public final ItemStackHandler items = new ItemStackHandler(9) {
            @Override public boolean isItemValid(int slot, ItemStack stack) { return stack.getItem() instanceof ItemPackage; }
            @Override protected void onContentsChanged(int slot) { TE.this.markDirty(); }
        };

        /** the sign on it (any side), like a frogport */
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

        @Override protected void save(NBTTagCompound tag) { tag.setTag("Items", this.items.serializeNBT()); }
        @Override protected void load(NBTTagCompound tag) { this.items.deserializeNBT(tag.getCompoundTag("Items")); }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, side);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.items : super.getCapability(cap, side);
        }
    }

    /**
     * A train standing at `station` swaps packages with the postboxes near it (one stack per postbox per call):
     * delivers the train's packages addressed to a postbox, then picks up the postbox's packages for elsewhere.
     * Returns true when something moved (the train keeps standing while mail moves).
     */
    public static boolean trainAtStation(World world, @Nullable BlockPos station, IItemHandler train) {
        if (station == null || train.getSlots() == 0) return false;
        boolean moved = false;
        for (int cx = (station.getX() - RANGE) >> 4; cx <= (station.getX() + RANGE) >> 4; cx++)
            for (int cz = (station.getZ() - RANGE) >> 4; cz <= (station.getZ() + RANGE) >> 4; cz++) {
                if (!world.isBlockLoaded(new BlockPos(cx << 4, 0, cz << 4))) continue;
                Chunk c = world.getChunkFromChunkCoords(cx, cz);
                for (TileEntity t : c.getTileEntityMap().values()) {
                    if (!(t instanceof TE) || t.isInvalid() || t.getPos().distanceSq(station) > RANGE * RANGE) continue;
                    moved |= swap((TE) t, train);
                }
            }
        return moved;
    }

    private static boolean swap(TE box, IItemHandler train) {
        String here = box.address();
        if (here.isEmpty()) return false;
        for (int i = 0; i < train.getSlots(); i++) {                       // deliver
            ItemStack s = train.getStackInSlot(i);
            if (!(s.getItem() instanceof ItemPackage) || !ItemPackage.matches(ItemPackage.address(s), here)) continue;
            ItemStack one = train.extractItem(i, s.getCount(), true);
            ItemStack rest = insert(box.items, one, true);
            int n = one.getCount() - rest.getCount();
            if (n <= 0) continue;
            insert(box.items, train.extractItem(i, n, false), false);
            sound(box);
            return true;
        }
        for (int i = 0; i < box.items.getSlots(); i++) {                   // pick up
            ItemStack s = box.items.getStackInSlot(i);
            if (s.isEmpty() || ItemPackage.address(s).isEmpty() || ItemPackage.matches(ItemPackage.address(s), here)) continue;
            ItemStack rest = insert(train, s.copy(), true);
            int n = s.getCount() - rest.getCount();
            if (n <= 0) continue;
            insert(train, box.items.extractItem(i, n, false), false);
            sound(box);
            return true;
        }
        return false;
    }

    private static ItemStack insert(IItemHandler inv, ItemStack s, boolean simulate) {
        for (int i = 0; i < inv.getSlots() && !s.isEmpty(); i++) s = inv.insertItem(i, s, simulate);
        return s;
    }

    private static void sound(TE box) {
        box.getWorld().playSound(null, box.getPos(), SoundEvents.BLOCK_CHEST_CLOSE, SoundCategory.BLOCKS, 0.4F, 1.6F);
    }
}
