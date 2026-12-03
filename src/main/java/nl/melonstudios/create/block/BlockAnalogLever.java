package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityAnalogLever;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Analog Lever (Create, art from Create): right-click +1, sneak-right-click -1; gives that redstone strength (0-15) */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockAnalogLever extends Block implements ITileEntityProvider {
    public enum Face implements IStringSerializable {
        FLOOR, WALL, CEILING;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Face> FACE = PropertyEnum.create("face", Face.class);
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

    public BlockAnalogLever() {
        super(Material.CIRCUITS);
        this.setHardness(0.5F);
        this.setSoundType(SoundType.WOOD);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACE, Face.FLOOR).withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACE, FACING); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACE).ordinal() * 4 + s.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACE, Face.values()[Math.min(2, meta / 4)]).withProperty(FACING, EnumFacing.getHorizontal(meta & 3));
    }

    /** like Create (face-attached): on a wall it faces out of the wall, on floor/ceiling the way you look */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        if (side == EnumFacing.UP) return this.getDefaultState().withProperty(FACE, Face.FLOOR).withProperty(FACING, placer.getHorizontalFacing());
        if (side == EnumFacing.DOWN) return this.getDefaultState().withProperty(FACE, Face.CEILING).withProperty(FACING, placer.getHorizontalFacing());
        return this.getDefaultState().withProperty(FACE, Face.WALL).withProperty(FACING, side);
    }

    /** the side of the block we hang on */
    public static EnumFacing attachedTo(IBlockState s) {
        switch (s.getValue(FACE)) {
            case FLOOR: return EnumFacing.DOWN;
            case CEILING: return EnumFacing.UP;
            default: return s.getValue(FACING).getOpposite();
        }
    }

    @Override
    public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing side) {
        return world.getBlockState(pos.offset(side.getOpposite())).getBlockFaceShape(world, pos.offset(side.getOpposite()), side) == BlockFaceShape.SOLID;
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        EnumFacing a = attachedTo(state);
        if (world.getBlockState(pos.offset(a)).getBlockFaceShape(world, pos.offset(a), a.getOpposite()) != BlockFaceShape.SOLID) {
            this.dropBlockAsItem(world, pos, state, 0);
            world.setBlockToAir(pos);
        }
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (hand != EnumHand.MAIN_HAND) return true;
        TileEntity te = world.getTileEntity(pos);
        if (!world.isRemote && te instanceof TileEntityAnalogLever) {
            TileEntityAnalogLever l = (TileEntityAnalogLever) te;
            int was = l.state;
            l.state = MathHelper.clamp(l.state + (player.isSneaking() ? -1 : 1), 0, 15);
            if (l.state != was) {
                l.sync();
                world.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.3F, 0.5F + l.state / 30F);
                world.notifyNeighborsOfStateChange(pos, this, false);
                world.notifyNeighborsOfStateChange(pos.offset(attachedTo(state)), this, false);
            }
            player.sendStatusMessage(new TextComponentString("Signal strength: " + l.state), true);
        }
        return true;
    }

    private static int power(IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityAnalogLever ? ((TileEntityAnalogLever) te).state : 0;
    }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return power(world, pos); }

    @Override
    public int getStrongPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return side == attachedTo(state).getOpposite() ? power(world, pos) : 0;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        super.breakBlock(world, pos, state);
        world.notifyNeighborsOfStateChange(pos, this, false);
        world.notifyNeighborsOfStateChange(pos.offset(attachedTo(state)), this, false);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        switch (attachedTo(state)) {
            case DOWN: return new AxisAlignedBB(0.25, 0, 0.25, 0.75, 0.25, 0.75);
            case UP: return new AxisAlignedBB(0.25, 0.75, 0.25, 0.75, 1, 0.75);
            case NORTH: return new AxisAlignedBB(0.25, 0.25, 0, 0.75, 0.75, 0.25);
            case SOUTH: return new AxisAlignedBB(0.25, 0.25, 0.75, 0.75, 0.75, 1);
            case WEST: return new AxisAlignedBB(0, 0.25, 0.25, 0.25, 0.75, 0.75);
            default: return new AxisAlignedBB(0.75, 0.25, 0.25, 1, 0.75, 0.75);
        }
    }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return NULL_AABB; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityAnalogLever(); }
}
