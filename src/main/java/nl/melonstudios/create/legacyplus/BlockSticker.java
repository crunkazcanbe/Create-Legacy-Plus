package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.extensions.IExtensionBlock;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * Create's StickerBlock (MIT): a redstone-switched glue. While powered its face extends and the block in front of it
 * sticks to it, so it is moved along by pistons, bearings, pulleys, gantries and carts; unpowered it lets go.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSticker extends Block implements IExtensionBlock, IWrenchable {
    public static final PropertyBool EXTENDED = PropertyBool.create("extended");

    public BlockSticker() {
        super(Material.ROCK, MapColor.STONE);
        this.setSoundType(SoundType.STONE);
        this.setHardness(1.5F);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockDirectional.FACING, EnumFacing.UP).withProperty(EXTENDED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockDirectional.FACING, EXTENDED); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(BlockDirectional.FACING).getIndex() | (s.getValue(EXTENDED) ? 8 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(BlockDirectional.FACING, EnumFacing.getFront(meta & 7)).withProperty(EXTENDED, (meta & 8) != 0);
    }

    /** Create: faces away from the player's look, so you place it against the block it should grab */
    @Override
    public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(BlockDirectional.FACING, EnumFacing.getDirectionFromEntityLiving(pos, placer).getOpposite())
                .withProperty(EXTENDED, w.isBlockPowered(pos));
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (world.isRemote) return;
        boolean powered = world.isBlockPowered(pos);
        if (powered == state.getValue(EXTENDED)) return;
        world.setBlockState(pos, state.withProperty(EXTENDED, powered), 3);
        world.playSound(null, pos, powered ? SoundEvents.BLOCK_SLIME_PLACE : SoundEvents.BLOCK_SLIME_BREAK, SoundCategory.BLOCKS, 0.35F, powered ? 0.75F : 1.0F);
    }

    @Override
    public boolean create$isSideSticky(IBlockState state, EnumFacing side) {
        return state.getValue(EXTENDED) && side == state.getValue(BlockDirectional.FACING);
    }

    @Override
    public void create$addStickyLocations(World world, BlockPos pos, IBlockState state, List<BlockPos> positions) {
        if (state.getValue(EXTENDED)) positions.add(pos.offset(state.getValue(BlockDirectional.FACING)));
    }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) {
        EnumFacing f = state.getValue(BlockDirectional.FACING);
        EnumFacing next = f == side ? side.getOpposite() : side;
        world.setBlockState(pos, state.withProperty(BlockDirectional.FACING, next), 3);
        return true;
    }

    @Override
    public IBlockState withRotation(IBlockState s, Rotation rot) { return s.withProperty(BlockDirectional.FACING, rot.rotate(s.getValue(BlockDirectional.FACING))); }

    @Override
    public IBlockState withMirror(IBlockState s, Mirror m) { return s.withProperty(BlockDirectional.FACING, m.mirror(s.getValue(BlockDirectional.FACING))); }

    private static final AxisAlignedBB[] SHAPES = new AxisAlignedBB[6];
    static {
        for (EnumFacing f : EnumFacing.VALUES) {
            double x0 = 0, y0 = 0, z0 = 0, x1 = 1, y1 = 1, z1 = 1;
            switch (f) {
                case UP: y1 = 0.75; break;
                case DOWN: y0 = 0.25; break;
                case NORTH: z0 = 0.25; break;
                case SOUTH: z1 = 0.75; break;
                case WEST: x0 = 0.25; break;
                default: x1 = 0.75; break;
            }
            SHAPES[f.getIndex()] = new AxisAlignedBB(x0, y0, z0, x1, y1, z1);
        }
    }

    /** Create's sticker is a 3/4 block that grows to full when the face extends */
    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return state.getValue(EXTENDED) ? FULL_BLOCK_AABB : SHAPES[state.getValue(BlockDirectional.FACING).getIndex()];
    }

    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
        return f == s.getValue(BlockDirectional.FACING).getOpposite() || s.getValue(EXTENDED) ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }
}
