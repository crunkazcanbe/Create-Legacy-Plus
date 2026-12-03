package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFenceGate;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.BlockStairs;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.block.fluid.BlockEncasedFluidPipe;
import nl.melonstudios.create.block.fluid.IPipe;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.TileEntityShaft;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Locale;
import java.util.Random;

/**
 * Decoration blocks of the group: stone tiles (+ slab, stairs, wall), industrial grating (block + panel) and the
 * industrial truss (+ shafts and fluid pipes run through it). Based on Create: Bits 'n' Bobs by Industrialists of
 * Create (MIT): BnbPaletteBlockPattern (tiles), GratingBlock / GratingPanelBlock, TrussBlock / TrussShaftBlock /
 * TrussFluidPipeBlock.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Deco {
    private Deco() { }

    // ------------------------------------------------------------------ tiles
    /** the stones this port has (calcite, deepslate, dripstone and tuff are not in 1.12 or this port) */
    public enum Stone implements IStringSerializable {
        ANDESITE, ASURINE, CRIMSITE, DIORITE, GRANITE, LIMESTONE, OCHRUM, SCORCHIA, SCORIA, VERIDIUM;

        @Override
        public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<Stone> STONE = PropertyEnum.create("stone", Stone.class);

    public static class Tiles extends Block {
        public Tiles() {
            super(Material.ROCK);
            this.setHardness(1.5F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 0);
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, STONE); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(STONE, Stone.values()[Math.min(meta, Stone.values().length - 1)]); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(STONE).ordinal(); }

        @Override
        public int damageDropped(IBlockState state) { return this.getMetaFromState(state); }

        @Override
        public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) {
            for (Stone s : Stone.values()) items.add(new ItemStack(this, 1, s.ordinal()));
        }
    }

    public static class TileItem extends ItemBlock {
        public TileItem(Block b) {
            super(b);
            this.setHasSubtypes(true);
        }

        @Override
        public int getMetadata(int damage) { return damage; }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return "tile.create." + Stone.values()[Math.min(stack.getMetadata(), Stone.values().length - 1)].getName() + "_tiles";
        }
    }

    /** Create 6 copper roofing (copper shingles / copper tiles): plain metal block, stairs and slabs (1.12: no oxidising) */
    public static class Roof extends Block {
        public Roof() {
            super(Material.IRON);
            this.setHardness(3.0F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.METAL);
            this.setHarvestLevel("pickaxe", 0);
        }
    }

    public static class RoofStairs extends BlockStairs {
        public RoofStairs(Block base) {
            super(base.getDefaultState());
            this.setSoundType(SoundType.METAL);
            this.useNeighborBrightness = true;
        }
    }

    public static class RoofSlab extends TileSlab {
        public RoofSlab() { this.setSoundType(SoundType.METAL); this.setHardness(3.0F); }
    }

    public static class TileStairs extends BlockStairs {
        public TileStairs(Stone stone) {
            super(BnbInit.TILES.getDefaultState().withProperty(STONE, stone));
            this.useNeighborBrightness = true;
        }
    }

    public enum SlabType implements IStringSerializable {
        BOTTOM, TOP, DOUBLE;

        @Override
        public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<SlabType> TYPE = PropertyEnum.create("type", SlabType.class);

    /** one block for bottom / top / double, like modern slabs */
    public static class TileSlab extends Block {
        public TileSlab() {
            super(Material.ROCK);
            this.setHardness(1.5F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 0);
            this.useNeighborBrightness = true;
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, TYPE); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(TYPE, SlabType.values()[Math.min(meta, 2)]); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(TYPE).ordinal(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
            return this.getDefaultState().withProperty(TYPE, side == EnumFacing.DOWN || side != EnumFacing.UP && y > 0.5 ? SlabType.TOP : SlabType.BOTTOM);
        }

        @Override
        public int quantityDropped(IBlockState state, int fortune, Random random) { return state.getValue(TYPE) == SlabType.DOUBLE ? 2 : 1; }

        @Override
        public int damageDropped(IBlockState state) { return 0; }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            switch (s.getValue(TYPE)) {
                case BOTTOM: return new AxisAlignedBB(0, 0, 0, 1, 0.5, 1);
                case TOP: return new AxisAlignedBB(0, 0.5, 0, 1, 1, 1);
                default: return FULL_BLOCK_AABB;
            }
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return s.getValue(TYPE) == SlabType.DOUBLE; }

        @Override
        public boolean isFullCube(IBlockState s) { return s.getValue(TYPE) == SlabType.DOUBLE; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            SlabType t = s.getValue(TYPE);
            return t == SlabType.DOUBLE || f == EnumFacing.UP && t == SlabType.TOP || f == EnumFacing.DOWN && t == SlabType.BOTTOM ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Override
        public boolean doesSideBlockRendering(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing face) {
            return this.getBlockFaceShape(w, s, pos, face) == BlockFaceShape.SOLID;
        }
    }

    /** a second slab used on a slab makes it double */
    public static class SlabItem extends ItemBlock {
        public SlabItem(Block b) { super(b); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing side, float x, float y, float z) {
            for (BlockPos target : new BlockPos[]{pos, pos.offset(side)}) {
                IBlockState s = w.getBlockState(target);
                if (s.getBlock() != this.block || s.getValue(TYPE) == SlabType.DOUBLE) continue;
                boolean fits = target.equals(pos) ? (s.getValue(TYPE) == SlabType.BOTTOM && side == EnumFacing.UP || s.getValue(TYPE) == SlabType.TOP && side == EnumFacing.DOWN) : true;
                if (!fits) continue;
                if (!w.checkNoEntityCollision(new AxisAlignedBB(target))) return EnumActionResult.FAIL;
                w.setBlockState(target, s.withProperty(TYPE, SlabType.DOUBLE), 3);
                SoundType st = this.block.getSoundType(s, w, target, p);
                w.playSound(p, target, st.getPlaceSound(), SoundCategory.BLOCKS, (st.getVolume() + 1) / 2F, st.getPitch() * 0.8F);
                if (!p.capabilities.isCreativeMode) p.getHeldItem(hand).shrink(1);
                return EnumActionResult.SUCCESS;
            }
            return super.onItemUse(p, w, pos, hand, side, x, y, z);
        }
    }

    public static final PropertyBool UP = PropertyBool.create("up"), NORTH = PropertyBool.create("north"), EAST = PropertyBool.create("east"),
            SOUTH = PropertyBool.create("south"), WEST = PropertyBool.create("west");

    /** BlockWall's connection rules without the cobblestone variant */
    public static class TileWall extends Block {
        private static final AxisAlignedBB[] BOXES = {
                new AxisAlignedBB(0.25, 0, 0.25, 0.75, 1, 0.75), new AxisAlignedBB(0.25, 0, 0.25, 0.75, 1, 1), new AxisAlignedBB(0, 0, 0.25, 0.75, 1, 0.75),
                new AxisAlignedBB(0, 0, 0.25, 0.75, 1, 1), new AxisAlignedBB(0.25, 0, 0, 0.75, 1, 0.75), new AxisAlignedBB(0.3125, 0, 0, 0.6875, 0.875, 1),
                new AxisAlignedBB(0, 0, 0, 0.75, 1, 0.75), new AxisAlignedBB(0, 0, 0, 0.75, 1, 1), new AxisAlignedBB(0.25, 0, 0.25, 1, 1, 0.75),
                new AxisAlignedBB(0.25, 0, 0.25, 1, 1, 1), new AxisAlignedBB(0, 0, 0.3125, 1, 0.875, 0.6875), new AxisAlignedBB(0, 0, 0.25, 1, 1, 1),
                new AxisAlignedBB(0.25, 0, 0, 1, 1, 0.75), new AxisAlignedBB(0.25, 0, 0, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 1, 1, 0.75), new AxisAlignedBB(0, 0, 0, 1, 1, 1)};

        public TileWall() {
            super(Material.ROCK);
            this.setHardness(1.5F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.STONE);
            this.setHarvestLevel("pickaxe", 0);
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, UP, NORTH, EAST, SOUTH, WEST); }

        @Override
        public int getMetaFromState(IBlockState state) { return 0; }

        private boolean connects(IBlockAccess w, BlockPos pos, EnumFacing f) {
            BlockPos o = pos.offset(f);
            IBlockState s = w.getBlockState(o);
            Block b = s.getBlock();
            BlockFaceShape shape = s.getBlockFaceShape(w, o, f.getOpposite());
            boolean wall = shape == BlockFaceShape.MIDDLE_POLE_THICK || shape == BlockFaceShape.MIDDLE_POLE && b instanceof BlockFenceGate || b instanceof TileWall;
            return wall || shape == BlockFaceShape.SOLID && !isExceptBlockForAttachWithPiston(b);
        }

        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            boolean n = this.connects(w, pos, EnumFacing.NORTH), e = this.connects(w, pos, EnumFacing.EAST), so = this.connects(w, pos, EnumFacing.SOUTH), we = this.connects(w, pos, EnumFacing.WEST);
            boolean straight = n && !e && so && !we || !n && e && !so && we;
            return s.withProperty(UP, !straight || !w.isAirBlock(pos.up())).withProperty(NORTH, n).withProperty(EAST, e).withProperty(SOUTH, so).withProperty(WEST, we);
        }

        private static int index(IBlockState s) {
            int i = 0;
            if (s.getValue(NORTH)) i |= 1 << EnumFacing.NORTH.getHorizontalIndex();
            if (s.getValue(EAST)) i |= 1 << EnumFacing.EAST.getHorizontalIndex();
            if (s.getValue(SOUTH)) i |= 1 << EnumFacing.SOUTH.getHorizontalIndex();
            if (s.getValue(WEST)) i |= 1 << EnumFacing.WEST.getHorizontalIndex();
            return i;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return BOXES[index(this.getActualState(s, w, pos))]; }

        @Nullable
        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            AxisAlignedBB b = BOXES[index(this.getActualState(s, w, pos))];
            return new AxisAlignedBB(b.minX, b.minY, b.minZ, b.maxX, 1.5, b.maxZ);
        }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f != EnumFacing.UP && f != EnumFacing.DOWN ? BlockFaceShape.MIDDLE_POLE_THICK : BlockFaceShape.CENTER_BIG;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public boolean canPlaceTorchOnTop(IBlockState state, IBlockAccess world, BlockPos pos) { return true; }
    }

    // ------------------------------------------------------------------ industrial grating
    public static class Grating extends Block {
        public Grating() {
            super(Material.IRON, MapColor.GRAY);
            this.setHardness(2.0F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.METAL);
            this.setHarvestLevel("pickaxe", 0);
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        /** GratingBlock#skipRendering: grating next to grating hides the shared face */
        @Override
        @SideOnly(Side.CLIENT)
        public boolean shouldSideBeRendered(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            return w.getBlockState(pos.offset(side)).getBlock() != this && super.shouldSideBeRendered(s, w, pos, side);
        }
    }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");

    /** grating panel: 3 px thick on a face; clicking a panel with a panel extends it in its plane (IGratingPanel helper) */
    public static class GratingPanel extends Block {
        public GratingPanel() {
            super(Material.IRON, MapColor.GRAY);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            ItemStack held = p.getHeldItem(hand);
            if (p.isSneaking() || held.getItem() != Item.getItemFromBlock(this)) return false;
            EnumFacing facing = state.getValue(FACING);
            if (f.getAxis() == facing.getAxis()) return false;
            BlockPos next = pos.offset(f);
            for (int i = 0; i < 16 && w.getBlockState(next).getBlock() == this && w.getBlockState(next).getValue(FACING) == facing; i++) next = next.offset(f);
            if (!w.getBlockState(next).getBlock().isReplaceable(w, next)) return false;
            if (!w.isRemote) {
                w.setBlockState(next, state, 3);
                SoundType st = this.getSoundType(state, w, next, p);
                w.playSound(null, next, st.getPlaceSound(), SoundCategory.BLOCKS, (st.getVolume() + 1) / 2F, st.getPitch() * 0.8F);
                if (!p.capabilities.isCreativeMode) held.shrink(1);
            }
            return true;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            return Lights.rotate(new AxisAlignedBB(0, 0, 0, 1, 3 / 16D, 1), s.getValue(FACING).getOpposite());
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == s.getValue(FACING).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    // ------------------------------------------------------------------ industrial truss
    public static class Truss extends BlockRotatedPillar {
        public Truss() {
            super(Material.IRON, MapColor.GRAY);
            this.setHardness(2.0F);
            this.setResistance(6.0F);
            this.setSoundType(SoundType.METAL);
            this.setHarvestLevel("pickaxe", 0);
        }

        /** a shaft or fluid pipe used on a truss runs through it */
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            ItemStack held = p.getHeldItem(hand);
            if (!(held.getItem() instanceof ItemBlock)) return false;
            Block b = ((ItemBlock) held.getItem()).getBlock();
            IBlockState into;
            if (b == BlockInit.SHAFT) into = BnbInit.TRUSS_SHAFT.getDefaultState().withProperty(TrussShaft.AXIS, state.getValue(AXIS));
            else if (b == BlockInit.FLUID_PIPE) into = BnbInit.TRUSS_PIPE.getDefaultState();
            else return false;
            if (!w.isRemote) {
                w.setBlockState(pos, into, 3);
                if (b == BlockInit.FLUID_PIPE) {
                    int mask = 0;
                    for (EnumFacing d : EnumFacing.VALUES) {
                        IBlockState n = w.getBlockState(pos.offset(d));
                        if (n.getBlock() instanceof IPipe && ((IPipe) n.getBlock()).connectsTowards(w, pos.offset(d), n, d.getOpposite())) mask |= 1 << d.getIndex();
                    }
                    if (mask == 0) mask = 1 << EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, state.getValue(AXIS)).getIndex()
                            | 1 << EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, state.getValue(AXIS)).getIndex();
                    BlockEncasedFluidPipe.setMask(w, pos, mask);
                }
                w.playSound(null, pos, SoundType.METAL.getPlaceSound(), SoundCategory.BLOCKS, 1F, 0.8F);
                if (!p.capabilities.isCreativeMode) held.shrink(1);
            }
            return true;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    /** a shaft inside a truss (TrussShaftBlock): the shaft renderer turns inside the lattice */
    public static class TrussShaft extends BlockEncasedShaftBase implements ITileEntityProvider {
        public TrussShaft() {
            super(MapColor.GRAY, SoundType.METAL);
            this.setHardness(2.0F);
            this.setCreativeTab(null);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.floorMod(meta, 3)]); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(AXIS).ordinal(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityShaft(); }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
            drops.add(new ItemStack(BnbInit.TRUSS));
            drops.add(new ItemStack(BlockInit.SHAFT));
        }

        @Override
        public ItemStack getPickBlock(IBlockState state, net.minecraft.util.math.RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
            return new ItemStack(BnbInit.TRUSS);
        }

        @Override
        public boolean onSneakWrenched(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
            if (!world.isRemote) {
                world.setBlockState(pos, BnbInit.TRUSS.getDefaultState().withProperty(BlockRotatedPillar.AXIS, state.getValue(AXIS)), 3);
                if (!player.capabilities.isCreativeMode) player.inventory.placeItemBackInInventory(world, new ItemStack(BlockInit.SHAFT));
            }
            return true;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    /** a fluid pipe inside a truss (TrussFluidPipeBlock): an encased pipe that drops the truss + pipe */
    public static class TrussPipe extends BlockEncasedFluidPipe {
        public TrussPipe() { this.setCreativeTab(null); }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Item.getItemFromBlock(BnbInit.TRUSS); }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
            drops.add(new ItemStack(BnbInit.TRUSS));
            drops.add(new ItemStack(BlockInit.FLUID_PIPE));
        }

        @Override
        public ItemStack getPickBlock(IBlockState state, net.minecraft.util.math.RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
            return new ItemStack(BnbInit.TRUSS);
        }

        @Override
        public boolean onSneakWrenched(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
            if (!world.isRemote) {
                world.setBlockState(pos, BnbInit.TRUSS.getDefaultState(), 3);
                if (!player.capabilities.isCreativeMode) player.inventory.placeItemBackInInventory(world, new ItemStack(BlockInit.FLUID_PIPE));
            }
            return true;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

}
