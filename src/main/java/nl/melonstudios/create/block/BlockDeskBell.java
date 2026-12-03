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
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.tileentity.TileEntityDeskBell;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Desk Bell (Create, art + sound from Create): ding! and a one-second redstone signal */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockDeskBell extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    public BlockDeskBell() {
        super(Material.IRON);
        this.setHardness(0.5F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(POWERED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POWERED); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(POWERED) ? 8 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)).withProperty(POWERED, (meta & 8) != 0);
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        return this.getDefaultState().withProperty(FACING, side);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (hand != EnumHand.MAIN_HAND) return true;
        world.playSound(player, pos, SoundInit.desk_bell, SoundCategory.BLOCKS, 1F, 1F);
        if (world.isRemote) return true;
        world.setBlockState(pos, state.withProperty(POWERED, true), 3);
        notify(world, pos, state);
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityDeskBell) ((TileEntityDeskBell) te).ding();
        return true;
    }

    public static void notify(World world, BlockPos pos, IBlockState state) {
        world.notifyNeighborsOfStateChange(pos, state.getBlock(), false);
        world.notifyNeighborsOfStateChange(pos.offset(state.getValue(FACING).getOpposite()), state.getBlock(), false);
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        super.breakBlock(world, pos, state);
        if (state.getValue(POWERED)) notify(world, pos, state);
    }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return state.getValue(POWERED) ? 15 : 0; }

    @Override
    public int getStrongPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return state.getValue(POWERED) && side == state.getValue(FACING) ? 15 : 0;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        switch (state.getValue(FACING)) {
            case UP: return new AxisAlignedBB(4 / 16D, 0, 4 / 16D, 12 / 16D, 7 / 16D, 12 / 16D);
            case DOWN: return new AxisAlignedBB(4 / 16D, 9 / 16D, 4 / 16D, 12 / 16D, 1, 12 / 16D);
            case NORTH: return new AxisAlignedBB(4 / 16D, 4 / 16D, 9 / 16D, 12 / 16D, 12 / 16D, 1);
            case SOUTH: return new AxisAlignedBB(4 / 16D, 4 / 16D, 0, 12 / 16D, 12 / 16D, 7 / 16D);
            case WEST: return new AxisAlignedBB(9 / 16D, 4 / 16D, 4 / 16D, 1, 12 / 16D, 12 / 16D);
            default: return new AxisAlignedBB(0, 4 / 16D, 4 / 16D, 7 / 16D, 12 / 16D, 12 / 16D);
        }
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityDeskBell(); }
}
