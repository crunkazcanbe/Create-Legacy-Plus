package nl.melonstudios.create.equipment;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemDye;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.CreateLegacy;
import nl.melonstudios.create.gui.CreateGuiHandler;

import javax.annotation.Nullable;

/**
 * Create's ToolboxBlock (MIT): one block per dye colour (create:{colour}_toolbox like Create), facing the player.
 * R-click opens it, R-click with a dye recolours it, breaking keeps the contents on the item.
 */
@SuppressWarnings("deprecation")
public class BlockToolbox extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    private static final AxisAlignedBB BOX_NS = new AxisAlignedBB(1 / 16D, 0, 3 / 16D, 15 / 16D, 12 / 16D, 13 / 16D),
            BOX_EW = new AxisAlignedBB(3 / 16D, 0, 1 / 16D, 13 / 16D, 12 / 16D, 15 / 16D);
    public final EnumDyeColor color;

    public BlockToolbox(EnumDyeColor color) {
        super(Material.WOOD);
        this.color = color;
        this.setRegistryName(color.getName() + "_toolbox");
        this.setUnlocalizedName("create." + color.getName() + "_toolbox");
        this.setHardness(1F);
        this.setResistance(5F);
        this.setSoundType(SoundType.WOOD);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityToolbox(); }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer) {
        return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return state.getValue(FACING).getAxis() == EnumFacing.Axis.Z ? BOX_NS : BOX_EW;
    }

    @Override public boolean isOpaqueCube(IBlockState state) { return false; }
    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (player.isSneaking()) return false;
        ItemStack held = player.getHeldItem(hand);
        EnumDyeColor dye = dyeOf(held);
        if (dye != null) {
            if (dye != this.color && !world.isRemote) recolor(world, pos, state, dye);
            return true;
        }
        if (!world.isRemote) player.openGui(CreateLegacy.MODID, CreateGuiHandler.TOOLBOX, world, pos.getX(), pos.getY(), pos.getZ());
        return true;
    }

    @Nullable
    public static EnumDyeColor dyeOf(ItemStack s) {
        if (s.isEmpty()) return null;
        if (s.getItem() instanceof ItemDye) return EnumDyeColor.byDyeDamage(s.getMetadata());
        for (int id : OreDictionary.getOreIDs(s)) {
            String n = OreDictionary.getOreName(id);
            for (EnumDyeColor c : EnumDyeColor.values()) {
                String name = c.getUnlocalizedName();
                if (n.equalsIgnoreCase("dye" + Character.toUpperCase(name.charAt(0)) + name.substring(1))) return c;
            }
        }
        return null;
    }

    /** swap to the other colour's block, keeping the contents and links */
    static void recolor(World world, BlockPos pos, IBlockState state, EnumDyeColor dye) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityToolbox)) return;
        net.minecraft.nbt.NBTTagCompound tag = te.writeToNBT(new net.minecraft.nbt.NBTTagCompound());
        ((TileEntityToolbox) te).preventNextRemoval();
        world.setBlockState(pos, EquipmentInit.TOOLBOXES[dye.getMetadata()].getDefaultState().withProperty(FACING, state.getValue(FACING)), 3);
        TileEntity now = world.getTileEntity(pos);
        if (now instanceof TileEntityToolbox) {
            now.readFromNBT(tag);
            now.setPos(pos);
            ((TileEntityToolbox) now).sync();
        }
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityToolbox)) return;
        TileEntityToolbox box = (TileEntityToolbox) te;
        if (stack.hasTagCompound()) box.readContents(stack.getTagCompound());
        if (stack.hasDisplayName()) box.customName = stack.getDisplayName();
        box.sync();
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
        drops.add(this.stackOf(world.getTileEntity(pos)));
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return this.stackOf(world.getTileEntity(pos));
    }

    ItemStack stackOf(@Nullable TileEntity te) {
        ItemStack s = new ItemStack(this);
        if (te instanceof TileEntityToolbox) {
            TileEntityToolbox box = (TileEntityToolbox) te;
            boolean any = false;
            for (ItemStack f : box.filters) any |= !f.isEmpty();
            if (any) s.setTagCompound(box.writeContents(new net.minecraft.nbt.NBTTagCompound()));
            if (box.customName != null) s.setStackDisplayName(box.customName);
        }
        return s;
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) { return true; }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityToolbox ? net.minecraftforge.items.ItemHandlerHelper.calcRedstoneFromInventory(((TileEntityToolbox) te).inventory) : 0;
    }
}
