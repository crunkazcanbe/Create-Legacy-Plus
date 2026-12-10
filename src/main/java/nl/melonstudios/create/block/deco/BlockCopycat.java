package nl.melonstudios.create.block.deco;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.fluid.TileEntityCopycat;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Copycat Panel / Copycat Step (port of Create's CopycatBlock / CopycatPanelBlock / CopycatStepBlock, MIT, simibubi).
 * Right-click with a full, plain block to make it take on that block's look (the block is used up, comes back when the
 * copycat is broken or wrenched). The look is the material's own baked model cropped to the copycat's shape, done in
 * client/CopycatModel. Panel: 3 px against the face it was placed on. Step: half-height half-depth, top or bottom.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public abstract class BlockCopycat extends Block implements ITileEntityProvider, IWrenchable {
    public static final IUnlistedProperty<IBlockState> MATERIAL = new IUnlistedProperty<IBlockState>() {
        @Override public String getName() { return "material"; }
        @Override public boolean isValid(IBlockState value) { return true; }
        @Override public Class<IBlockState> getType() { return IBlockState.class; }
        @Override public String valueToString(IBlockState value) { return value.toString(); }
    };

    protected BlockCopycat(String name) {
        super(Material.IRON, MapColor.GRAY);
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(SoundType.METAL);
        this.setHardness(1.5F);
        this.setResistance(6.0F);
        this.setHarvestLevel("pickaxe", 0);
        this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
    }

    protected abstract IProperty<?>[] listed();

    @Override
    protected BlockStateContainer createBlockState() {
        return new ExtendedBlockState(this, this.listed(), new IUnlistedProperty<?>[]{MATERIAL});
    }

    /** the copycat's box in block space; the client model crops the material to it */
    public abstract AxisAlignedBB box(IBlockState state);

    /** every box of the shape (bars: post + arms); the client model crops the material to each */
    public java.util.List<AxisAlignedBB> boxes(IBlockState state) { return java.util.Collections.singletonList(this.box(state)); }

    @Nullable
    public static IBlockState material(IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityCopycat ? ((TileEntityCopycat) te).material : null;
    }

    @Override
    public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
        IBlockState m = material(world, pos);
        return m == null ? state : ((IExtendedBlockState) state).withProperty(MATERIAL, m);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityCopycat(); }

    /** Create's CopycatBlock#getAcceptedBlockState: full, plain blocks only (no tile entities, no copycats) */
    @Nullable
    private static IBlockState accepted(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ItemBlock)) return null;
        Block b = ((ItemBlock) stack.getItem()).getBlock();
        if (b instanceof BlockCopycat) return null;
        IBlockState s = b.getStateFromMeta(stack.getItem().getMetadata(stack.getMetadata()));
        if (!s.isFullCube() || b.hasTileEntity(s) || s.getRenderType() != EnumBlockRenderType.MODEL) return null;
        return s;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        IBlockState m = accepted(held);
        TileEntity te = world.getTileEntity(pos);
        if (m == null || !(te instanceof TileEntityCopycat)) return false;
        TileEntityCopycat cc = (TileEntityCopycat) te;
        if (m == cc.material) return true;
        if (!world.isRemote) {
            this.giveBack(world, pos, player, cc);
            cc.material = m;
            cc.consumed = held.copy();
            cc.consumed.setCount(1);
            if (!player.capabilities.isCreativeMode) held.shrink(1);
            SoundType st = m.getBlock().getSoundType(m, world, pos, player);
            world.playSound(null, pos, st.getPlaceSound(), SoundCategory.BLOCKS, 1.0F, 0.75F);
            cc.syncToClient();
        }
        return true;
    }

    private void giveBack(World world, BlockPos pos, @Nullable EntityPlayer player, TileEntityCopycat cc) {
        if (cc.consumed.isEmpty()) return;
        if (player == null) spawnAsEntity(world, pos, cc.consumed);
        else if (!player.capabilities.isCreativeMode && !player.inventory.addItemStackToInventory(cc.consumed))
            spawnAsEntity(world, pos, cc.consumed);
        cc.consumed = ItemStack.EMPTY;
    }

    /** Create: wrenching a copycat takes the material out again */
    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityCopycat) || ((TileEntityCopycat) te).material == null) return false;
        if (!world.isRemote) {
            TileEntityCopycat cc = (TileEntityCopycat) te;
            this.giveBack(world, pos, null, cc);
            cc.material = null;
            cc.syncToClient();
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityCopycat && !((TileEntityCopycat) te).consumed.isEmpty())
            spawnAsEntity(world, pos, ((TileEntityCopycat) te).consumed);
        super.breakBlock(world, pos, state);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return this.box(state); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    // ================================================================ the two shapes
    public static class Panel extends BlockCopycat {
        public static final PropertyDirection FACING = BlockStateProperties.FACING;

        public Panel() { super("copycat_panel"); }

        @Override
        protected IProperty<?>[] listed() { return new IProperty<?>[]{FACING}; }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta)); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                                int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, facing);
        }

        /** Create's CASING_3PX: 3 px thick, lying against the block it was placed on */
        @Override
        public AxisAlignedBB box(IBlockState state) {
            EnumFacing f = state.getValue(FACING);
            double t = 3 / 16.0;
            double[] min = {0, 0, 0}, max = {1, 1, 1};
            int a = f.getAxis().ordinal();
            if (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE) max[a] = t;
            else min[a] = 1 - t;
            return new AxisAlignedBB(min[0], min[1], min[2], max[0], max[1], max[2]);
        }

        @Override
        public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
            return side == state.getValue(FACING).getOpposite();
        }
    }

    /**
     * Copycat Bars (Create 6 CopycatBarsBlock): connects like iron bars; with a material it is the bars in that
     * material (post + arms cropped out of the block's texture).
     */
    public static class Bars extends BlockCopycat {
        public static final net.minecraft.block.properties.PropertyBool NORTH = net.minecraft.block.properties.PropertyBool.create("north"),
                EAST = net.minecraft.block.properties.PropertyBool.create("east"), SOUTH = net.minecraft.block.properties.PropertyBool.create("south"),
                WEST = net.minecraft.block.properties.PropertyBool.create("west");

        public Bars() { super("copycat_bars"); }

        @Override
        protected IProperty<?>[] listed() { return new IProperty<?>[]{NORTH, EAST, SOUTH, WEST}; }

        @Override public int getMetaFromState(IBlockState state) { return 0; }
        @Override public IBlockState getStateFromMeta(int meta) { return this.getDefaultState(); }

        static boolean attaches(IBlockAccess w, BlockPos p, EnumFacing f) {
            IBlockState o = w.getBlockState(p.offset(f));
            Block b = o.getBlock();
            return b instanceof Bars || b instanceof net.minecraft.block.BlockPane || o.getBlockFaceShape(w, p.offset(f), f.getOpposite()) == net.minecraft.block.state.BlockFaceShape.SOLID;
        }

        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.withProperty(NORTH, attaches(w, p, EnumFacing.NORTH)).withProperty(EAST, attaches(w, p, EnumFacing.EAST))
                    .withProperty(SOUTH, attaches(w, p, EnumFacing.SOUTH)).withProperty(WEST, attaches(w, p, EnumFacing.WEST));
        }

        static final double A = 7 / 16.0, B = 9 / 16.0;

        @Override
        public AxisAlignedBB box(IBlockState s) {
            double x0 = s.getValue(WEST) ? 0 : A, x1 = s.getValue(EAST) ? 1 : B, z0 = s.getValue(NORTH) ? 0 : A, z1 = s.getValue(SOUTH) ? 1 : B;
            return new AxisAlignedBB(x0, 0, z0, x1, 1, z1);
        }

        @Override
        public java.util.List<AxisAlignedBB> boxes(IBlockState s) {
            java.util.List<AxisAlignedBB> out = new java.util.ArrayList<>();
            out.add(new AxisAlignedBB(A, 0, A, B, 1, B));
            if (s.getValue(NORTH)) out.add(new AxisAlignedBB(A, 0, 0, B, 1, A));
            if (s.getValue(SOUTH)) out.add(new AxisAlignedBB(A, 0, B, B, 1, 1));
            if (s.getValue(WEST)) out.add(new AxisAlignedBB(0, 0, A, A, 1, B));
            if (s.getValue(EAST)) out.add(new AxisAlignedBB(B, 0, A, 1, 1, B));
            return out;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return this.box(state.getActualState(source, pos)); }

        @Override
        public void addCollisionBoxToList(IBlockState s, World w, BlockPos pos, AxisAlignedBB entityBox, java.util.List<AxisAlignedBB> out, @Nullable net.minecraft.entity.Entity e, boolean actual) {
            if (!actual) s = s.getActualState(w, pos);
            for (AxisAlignedBB b : this.boxes(s)) addCollisionBoxToList(pos, entityBox, out, b);
        }

        @Override
        public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return false; }

        @Override
        public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f.getAxis() == EnumFacing.Axis.Y ? net.minecraft.block.state.BlockFaceShape.CENTER_SMALL : net.minecraft.block.state.BlockFaceShape.MIDDLE_POLE_THIN;
        }
    }

    public enum Half implements IStringSerializable {
        BOTTOM, TOP;
        @Override public String getName() { return this.name().toLowerCase(); }
    }

    public static class Step extends BlockCopycat {
        public static final PropertyDirection FACING = BlockHorizontal.FACING;
        public static final PropertyEnum<Half> HALF = PropertyEnum.create("half", Half.class);

        public Step() { super("copycat_step"); }

        @Override
        protected IProperty<?>[] listed() { return new IProperty<?>[]{FACING, HALF}; }

        @Override
        public int getMetaFromState(IBlockState state) {
            return state.getValue(FACING).getHorizontalIndex() | (state.getValue(HALF) == Half.TOP ? 4 : 0);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(HALF, (meta & 4) != 0 ? Half.TOP : Half.BOTTOM);
        }

        /** Create's CopycatStepBlock: faces away from the player, top half when placed high on a face or under a ceiling */
        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                                int meta, EntityLivingBase placer, EnumHand hand) {
            boolean top = facing == EnumFacing.DOWN || (facing != EnumFacing.UP && hitY > 0.5F);
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing()).withProperty(HALF, top ? Half.TOP : Half.BOTTOM);
        }

        /** Create's STEP_BOTTOM / STEP_TOP: (0,0,8)-(16,8,16) for facing south */
        @Override
        public AxisAlignedBB box(IBlockState state) {
            EnumFacing f = state.getValue(FACING);
            double y0 = state.getValue(HALF) == Half.TOP ? 0.5 : 0;
            double[] min = {0, y0, 0}, max = {1, y0 + 0.5, 1};
            int a = f.getAxis().ordinal();
            if (f.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE) min[a] = 0.5;
            else max[a] = 0.5;
            return new AxisAlignedBB(min[0], min[1], min[2], max[0], max[1], max[2]);
        }

        @Override
        public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return false; }
    }
}
