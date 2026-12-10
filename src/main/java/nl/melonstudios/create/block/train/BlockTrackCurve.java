package nl.melonstudios.create.block.train;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurve;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurveEnd;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Curved Train Track: a radius-3 quarter turn (Create's track drawn along the arc) that is also a junction. Place it at
 * the end of a straight track: it turns right (sneak = left); its end marker appears 3 ahead + 3 to the side. Lay straight
 * track past it too and it becomes a switch: redstone = straight on, no signal = take the turn.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockTrackCurve extends Block implements ITileEntityProvider {
    public enum Turn implements IStringSerializable {
        LEFT, RIGHT;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    public static final PropertyEnum<Turn> TURN = PropertyEnum.create("turn", Turn.class);

    public BlockTrackCurve() {
        super(Material.IRON, MapColor.STONE);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(TURN, Turn.RIGHT));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, TURN); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(TURN) == Turn.LEFT ? 4 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(TURN, (meta & 4) != 0 ? Turn.LEFT : Turn.RIGHT);
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        EnumFacing d1 = placer.getHorizontalFacing();
        for (EnumFacing f : EnumFacing.HORIZONTALS) {           // continue the straight track behind us
            IBlockState n = world.getBlockState(pos.offset(f));
            if (n.getBlock() instanceof BlockTrack && n.getValue(BlockTrack.AXIS) == f.getAxis()) { d1 = f.getOpposite(); break; }
        }
        return this.getDefaultState().withProperty(FACING, d1).withProperty(TURN, placer.isSneaking() ? Turn.LEFT : Turn.RIGHT);
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        if (world.isRemote) return;
        BlockPos end = TrackPath.endOf(world, pos, state);
        if (world.isAirBlock(end) || world.getBlockState(end).getBlock().isReplaceable(world, end)) {
            world.setBlockState(end, BlockInit.TRACK_CURVE_END.getDefaultState());
            TileEntity te = world.getTileEntity(end);
            if (te instanceof TileEntityTrackCurveEnd) { ((TileEntityTrackCurveEnd) te).curve = pos; te.markDirty(); }
        }
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        BlockPos end = TrackPath.endOf(world, pos, state);
        if (world.getBlockState(end).getBlock() == BlockInit.TRACK_CURVE_END) world.setBlockToAir(end);
        super.breakBlock(world, pos, state);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityTrackCurve(); }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return new AxisAlignedBB(0, 0, 0, 1, 4 / 16.0, 1); }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return new AxisAlignedBB(0, 0, 0, 1, 2 / 16.0, 1); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
