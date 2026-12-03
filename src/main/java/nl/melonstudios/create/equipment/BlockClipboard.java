package nl.melonstudios.create.equipment;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/**
 * Create's ClipboardBlock (MIT): a placed clipboard on a floor, wall or ceiling. R-click opens it for editing,
 * R-click with another clipboard copies its entries over, breaking it gives the written clipboard back.
 */
@SuppressWarnings("deprecation")
public class BlockClipboard extends Block implements ITileEntityProvider {
    public enum Attach implements IStringSerializable {
        FLOOR, WALL, CEILING;
        @Override public String getName() { return this.name().toLowerCase(java.util.Locale.ROOT); }
    }

    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyEnum<Attach> ATTACH = PropertyEnum.create("attach", Attach.class);

    public BlockClipboard() {
        super(Material.WOOD);
        this.setRegistryName("clipboard");
        this.setUnlocalizedName("create.clipboard");
        this.setHardness(0.5F);
        this.setSoundType(SoundType.WOOD);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(ATTACH, Attach.WALL));
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityClipboard(); }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ATTACH); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(ATTACH, Attach.values()[Math.min(2, meta >> 2)]);
    }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | s.getValue(ATTACH).ordinal() << 2; }

    /** wall model: board against the block behind it (the side opposite FACING) */
    @Override
    public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
        switch (s.getValue(ATTACH)) {
            case FLOOR: return new AxisAlignedBB(2 / 16D, 0, 2 / 16D, 14 / 16D, 1 / 16D, 14 / 16D);
            case CEILING: return new AxisAlignedBB(2 / 16D, 15 / 16D, 2 / 16D, 14 / 16D, 1, 14 / 16D);
            default:
        }
        switch (s.getValue(FACING)) {
            case SOUTH: return new AxisAlignedBB(2 / 16D, 0, 0, 14 / 16D, 15 / 16D, 1 / 16D);
            case WEST: return new AxisAlignedBB(15 / 16D, 0, 2 / 16D, 1, 15 / 16D, 14 / 16D);
            case EAST: return new AxisAlignedBB(0, 0, 2 / 16D, 1 / 16D, 15 / 16D, 14 / 16D);
            default: return new AxisAlignedBB(2 / 16D, 0, 15 / 16D, 14 / 16D, 15 / 16D, 1);
        }
    }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }

    @Override public boolean isOpaqueCube(IBlockState s) { return false; }
    @Override public boolean isFullCube(IBlockState s) { return false; }
    @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    /** the face of the supporting block */
    static EnumFacing supportSide(IBlockState s) {
        switch (s.getValue(ATTACH)) {
            case FLOOR: return EnumFacing.DOWN;
            case CEILING: return EnumFacing.UP;
            default: return s.getValue(FACING).getOpposite();
        }
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        EnumFacing side = supportSide(state);
        if (world.getBlockState(pos.offset(side)).getBlockFaceShape(world, pos.offset(side), side.getOpposite()) == BlockFaceShape.UNDEFINED
                && world.isAirBlock(pos.offset(side))) {
            this.dropBlockAsItem(world, pos, state, 0);
            world.setBlockToAir(pos);
        }
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (player.isSneaking()) return false;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityClipboard)) return false;
        ItemStack held = player.getHeldItem(hand);
        if (held.getItem() instanceof ItemClipboard) {      // Create: copy the placed clipboard's entries
            if (!world.isRemote && ((TileEntityClipboard) te).item.hasTagCompound()) {
                ItemClipboard.copyEntries(((TileEntityClipboard) te).item, held);
                player.sendStatusMessage(new net.minecraft.util.text.TextComponentTranslation("create.clipboard.copied_from_clipboard"), true);
            }
            return true;
        }
        if (world.isRemote) EquipmentClient.openClipboard(((TileEntityClipboard) te).item, pos, -1);
        return true;
    }

    @Override
    public boolean removedByPlayer(IBlockState state, World world, BlockPos pos, EntityPlayer player, boolean willHarvest) {
        if (willHarvest) return true;
        return super.removedByPlayer(state, world, pos, player, false);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, @Nullable TileEntity te, ItemStack tool) {
        super.harvestBlock(world, player, pos, state, te, tool);
        world.setBlockToAir(pos);
    }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        TileEntity te = world.getTileEntity(pos);
        drops.add(te instanceof TileEntityClipboard && !((TileEntityClipboard) te).item.isEmpty()
                ? ((TileEntityClipboard) te).item.copy() : new ItemStack(EquipmentInit.CLIPBOARD));
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        NonNullList<ItemStack> l = NonNullList.create();
        this.getDrops(l, world, pos, state, 0);
        return l.get(0);
    }
}
