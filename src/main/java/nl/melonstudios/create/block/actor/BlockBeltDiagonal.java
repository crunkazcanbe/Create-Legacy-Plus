package nl.melonstudios.create.block.actor;

import com.melonstudios.melonlib.misc.AABB;
import com.melonstudios.melonlib.misc.BlockStateProperties;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.state.EnumBeltPart;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltBase;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltDiagonal;

import javax.annotation.Nullable;

/**
 * Create's sloped belt (BeltSlope.UPWARD / DOWNWARD): every segment of a belt between two shafts that are as far
 * apart vertically as horizontally is a 45 degree segment. ASCENDING = the belt rises towards the positive end of
 * AXIS. Items ride it with the same lane logic as a flat belt, the TE just steps up/down a block per segment.
 * CASING (actual state, from the TE) bakes Create's diagonal belt casing into the chunk model.
 */
@SuppressWarnings("deprecation")
public class BlockBeltDiagonal extends BlockBeltBase {
    public static final PropertyEnum<EnumFacing.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final PropertyBool ASCENDING = PropertyBool.create("ascending");
    /** 0 none, 1 andesite, 2 brass (TileEntityBeltBase.casing) */
    public static final PropertyInteger CASING = PropertyInteger.create("casing", 0, 2);
    private static final AxisAlignedBB AABB_LOW = AABB.create(0, 0, 0, 16, 8, 16);

    public BlockBeltDiagonal() {
        super();
        this.setDefaultState(this.getDefaultState().withProperty(PART, EnumBeltPart.MIDDLE)
                .withProperty(AXIS, EnumFacing.Axis.X).withProperty(ASCENDING, true).withProperty(CASING, 0));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, PART, AXIS, ASCENDING, CASING);
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return state.withProperty(CASING, te instanceof TileEntityBeltBase ? Math.max(0, Math.min(2, ((TileEntityBeltBase) te).casing)) : 0);
    }

    @Nullable
    @Override
    public TileEntityBeltBase createNewTileEntity(World worldIn, int meta) {
        return new TileEntityBeltDiagonal();
    }

    @Override
    public EnumFacing.Axis getTransportAxis(IBlockState state) { return state.getValue(AXIS); }

    @Override
    public boolean isFunctional(IBlockState state) { return true; }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(PART, EnumBeltPart.byId(meta & 3))
                .withProperty(ASCENDING, ((meta >> 2) & 1) != 0)
                .withProperty(AXIS, ((meta >> 3) & 1) != 0 ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(PART).getId() | (state.getValue(ASCENDING) ? 4 : 0) | (state.getValue(AXIS) != EnumFacing.Axis.X ? 8 : 0);
    }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) {
        return state.getValue(AXIS) == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return AABB_LOW; }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }

    /** walkable like a stair: a half slab plus a raised half on the uphill side, so feet step up 0.5 at a time */
    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB box, java.util.List<AxisAlignedBB> out, @Nullable net.minecraft.entity.Entity entity, boolean actual) {
        addCollisionBoxToList(pos, box, out, AABB_LOW);
        boolean x = state.getValue(AXIS) == EnumFacing.Axis.X, upPositive = state.getValue(ASCENDING);
        AxisAlignedBB high = x ? new AxisAlignedBB(upPositive ? .5 : 0, .5, 0, upPositive ? 1 : .5, 1, 1)
                : new AxisAlignedBB(0, .5, upPositive ? .5 : 0, 1, 1, upPositive ? 1 : .5);
        addCollisionBoxToList(pos, box, out, high);
    }

    /** Create: a moving slope carries players and mobs standing on it along (and so up/down) the belt */
    @Override
    public void onEntityCollidedWithBlock(World world, BlockPos pos, IBlockState state, net.minecraft.entity.Entity entity) {
        super.onEntityCollidedWithBlock(world, pos, state, entity);
        this.carry(world, pos, state, entity);
    }

    /** mobs stand on top of the half-step collision box, outside the block, so only onEntityWalk reaches them */
    @Override
    public void onEntityWalk(World world, BlockPos pos, net.minecraft.entity.Entity entity) {
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() == this) this.carry(world, pos, state, entity);
    }

    private static final java.util.Map<net.minecraft.entity.Entity, Long> MOVED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private void carry(World world, BlockPos pos, IBlockState state, net.minecraft.entity.Entity entity) {
        if (entity instanceof net.minecraft.entity.item.EntityItem || !entity.onGround || entity.isSneaking() || !entity.isEntityAlive()) return;
        Long last = MOVED.put(entity, world.getTotalWorldTime());
        if (last != null && last == world.getTotalWorldTime()) return;   // collided + walked: once a tick
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityBeltBase)) return;
        double speed = ((TileEntityBeltBase) te).getSpeed() * 0.0625 * 0.025;
        if (speed == 0) return;
        // same direction rule as the flat belt (BlockBeltStraight): positive speed moves towards -X / +Z
        EnumFacing dir = state.getValue(AXIS) == EnumFacing.Axis.X ? EnumFacing.WEST : EnumFacing.SOUTH;
        entity.move(net.minecraft.entity.MoverType.SHULKER_BOX, dir.getFrontOffsetX() * speed, 0, dir.getFrontOffsetZ() * speed);
    }

    /** the next segment towards +axis (dir 1) or -axis (dir -1) */
    public static BlockPos next(IBlockState state, BlockPos pos, int dir) {
        EnumFacing f = EnumFacing.getFacingFromAxis(dir > 0 ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, state.getValue(AXIS));
        boolean up = state.getValue(ASCENDING) == dir > 0;
        return pos.offset(f).offset(up ? EnumFacing.UP : EnumFacing.DOWN);
    }

    @Override
    public void breakBlock(World worldIn, BlockPos pos, IBlockState state) {
        super.breakBlock(worldIn, pos, state);
        EnumBeltPart part = state.getValue(PART);
        if (part != EnumBeltPart.END) this.unlink(worldIn, next(state, pos, 1));
        if (part != EnumBeltPart.START) this.unlink(worldIn, next(state, pos, -1));
    }

    private void unlink(World w, BlockPos p) {
        if (w.getBlockState(p).getBlock() == this) w.setBlockState(p, Blocks.AIR.getDefaultState());
    }
}
