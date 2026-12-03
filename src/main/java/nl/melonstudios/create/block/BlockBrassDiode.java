package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.TileEntityBrassDiode;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Pulse Repeater / Pulse Extender / Pulse Timer (Create, art from Create).
 * Input from the back like a vanilla repeater, output to the front. Scroll on top to set the time, wrench to invert.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockBrassDiode extends Block implements ITileEntityProvider {
    public enum Kind { REPEATER, EXTENDER, TIMER }
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyBool POWERED = PropertyBool.create("powered");
    public static final PropertyBool POWERING = PropertyBool.create("powering");
    public static final PropertyBool INVERTED = PropertyBool.create("inverted");   // kept in the tile entity (meta is full)
    private static final AxisAlignedBB SHAPE = new AxisAlignedBB(0, 0, 0, 1, 2 / 16D, 1);
    public final Kind kind;

    public BlockBrassDiode(Kind kind) {
        super(Material.CIRCUITS);
        this.kind = kind;
        this.setHardness(0.0F);
        this.setSoundType(SoundType.WOOD);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH)
                .withProperty(POWERED, false).withProperty(POWERING, false).withProperty(INVERTED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POWERED, POWERING, INVERTED); }

    @Override
    public int getMetaFromState(IBlockState s) {
        return s.getValue(FACING).getHorizontalIndex() | (s.getValue(POWERED) ? 4 : 0) | (s.getValue(POWERING) ? 8 : 0);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3))
                .withProperty(POWERED, (meta & 4) != 0).withProperty(POWERING, (meta & 8) != 0);
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return state.withProperty(INVERTED, te instanceof TileEntityBrassDiode && ((TileEntityBrassDiode) te).inverted);
    }

    /** like a vanilla repeater: the back faces you */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public boolean canPlaceBlockAt(World world, BlockPos pos) {
        return world.getBlockState(pos.down()).isTopSolid() && super.canPlaceBlockAt(world, pos);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (!world.getBlockState(pos.down()).isTopSolid()) { this.dropBlockAsItem(world, pos, state, 0); world.setBlockToAir(pos); }
    }

    /** redstone strength arriving at our back */
    public static int input(World world, BlockPos pos, IBlockState state) {
        EnumFacing f = state.getValue(FACING);
        BlockPos back = pos.offset(f);
        IBlockState b = world.getBlockState(back);
        int p = world.getRedstonePower(back, f);
        if (b.getBlock() == Blocks.REDSTONE_WIRE) p = Math.max(p, b.getValue(net.minecraft.block.BlockRedstoneWire.POWER));
        return p;
    }

    public static boolean outputOn(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        boolean inv = te instanceof TileEntityBrassDiode && ((TileEntityBrassDiode) te).inverted;
        return state.getValue(POWERING) ^ inv;
    }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return side == state.getValue(FACING) && world instanceof World && outputOn((World) world, pos, state) ? 15 : 0;
    }

    @Override
    public int getStrongPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return this.getWeakPower(state, world, pos, side); }

    @Override
    public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) {
        return side != null && side.getAxis() == state.getValue(FACING).getAxis();
    }

    /** tell the block in front (and its neighbours) that our output changed */
    public static void notifyFront(World world, BlockPos pos, IBlockState state) {
        EnumFacing f = state.getValue(FACING);
        BlockPos front = pos.offset(f.getOpposite());
        world.neighborChanged(front, state.getBlock(), pos);
        world.notifyNeighborsOfStateExcept(front, state.getBlock(), f);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (player.getHeldItem(hand).getItem() != ItemInit.WRENCH) return false;
        TileEntity te = world.getTileEntity(pos);
        if (!world.isRemote && te instanceof TileEntityBrassDiode) {
            TileEntityBrassDiode d = (TileEntityBrassDiode) te;
            d.inverted = !d.inverted;
            d.sync();
            world.playSound(null, pos, SoundEvents.BLOCK_COMPARATOR_CLICK, SoundCategory.BLOCKS, 0.3F, d.inverted ? 0.5F : 0.6F);
            world.markBlockRangeForRenderUpdate(pos, pos);
            notifyFront(world, pos, state);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        super.breakBlock(world, pos, state);
        notifyFront(world, pos, state);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return SHAPE; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityBrassDiode(); }
}
