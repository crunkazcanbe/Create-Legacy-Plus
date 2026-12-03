package nl.melonstudios.create.equipment;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockKineticBase;

import javax.annotation.Nullable;

/**
 * Create's BacktankBlock (MIT): the placed backtank. A shaft from above fills it with air (see
 * {@link TileEntityBacktank}); breaking it gives the backtank item back with its air. Comparators read the fill level.
 */
@SuppressWarnings("deprecation")
public class BlockBacktank extends BlockKineticBase implements net.minecraft.block.ITileEntityProvider {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    private static final AxisAlignedBB BOX = new AxisAlignedBB(3 / 16D, 0, 3 / 16D, 13 / 16D, 14 / 16D, 13 / 16D);
    public final boolean netherite;
    ItemBacktank item;

    public BlockBacktank(String material, boolean netherite) {
        super(Material.IRON, netherite ? MapColor.BLACK : MapColor.ADOBE);
        this.netherite = netherite;
        this.setRegistryName(material + "_backtank");
        this.setUnlocalizedName("create." + material + "_backtank");
        this.setSoundType(SoundType.METAL);
        this.setCreativeTab(null);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == EnumFacing.UP; }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return EnumFacing.Axis.Y; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityBacktank(); }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return BOX; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) { return true; }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityBacktank)) return 0;
        int air = ((TileEntityBacktank) te).air;
        return air <= 0 ? 0 : 1 + Math.round(air / (float) AirUtil.MAX_AIR * 14);
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityBacktank) ((TileEntityBacktank) te).readFromItem(stack);
    }

    /** keep the tile until the drops are made so the item keeps its air */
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
        drops.add(this.stackOf(world.getTileEntity(pos)));
    }

    private ItemStack stackOf(@Nullable TileEntity te) {
        ItemStack s = new ItemStack(this.item);
        if (te instanceof TileEntityBacktank) ((TileEntityBacktank) te).writeToItem(s);
        return s;
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return this.stackOf(world.getTileEntity(pos));
    }

}
