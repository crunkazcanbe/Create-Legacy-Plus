package nl.melonstudios.create.block.redstone;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.BlockRailPowered;
import net.minecraft.block.SoundType;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.item.EntityMinecartFurnace;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.redstone.TileEntityControllerRail;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Controller Rail, ported from Create's ControllerRailBlock (MIT, simibubi &amp; contributors): a one-way powered rail
 * whose speed follows the redstone strength (0 = brake to a stop in the middle), the signal also travelling up to 8
 * rails along a line of controller rails (weighted by distance between two powered ends). POWER lives in a tile
 * entity (no room in the meta); its colour tint and the comparator output read it.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockControllerRail extends BlockRailBase implements IWrenchable {
    public static final PropertyEnum<EnumRailDirection> SHAPE = PropertyEnum.create("shape", EnumRailDirection.class,
            d -> d != EnumRailDirection.NORTH_EAST && d != EnumRailDirection.NORTH_WEST && d != EnumRailDirection.SOUTH_EAST && d != EnumRailDirection.SOUTH_WEST);
    public static final PropertyBool BACKWARDS = PropertyBool.create("backwards");

    public BlockControllerRail() {
        super(true);
        this.setHardness(0.7F);
        this.setSoundType(SoundType.METAL);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setDefaultState(this.blockState.getBaseState().withProperty(SHAPE, EnumRailDirection.NORTH_SOUTH).withProperty(BACKWARDS, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SHAPE, BACKWARDS); }

    @Override
    public IProperty<EnumRailDirection> getShapeProperty() { return SHAPE; }

    private static final EnumRailDirection[] SHAPES = {EnumRailDirection.NORTH_SOUTH, EnumRailDirection.EAST_WEST,
            EnumRailDirection.ASCENDING_EAST, EnumRailDirection.ASCENDING_WEST, EnumRailDirection.ASCENDING_NORTH, EnumRailDirection.ASCENDING_SOUTH};

    @Override
    public int getMetaFromState(IBlockState s) {
        int i = 0;
        while (SHAPES[i] != s.getValue(SHAPE)) i++;
        return i | (s.getValue(BACKWARDS) ? 8 : 0);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(SHAPE, SHAPES[Math.min(5, meta & 7)]).withProperty(BACKWARDS, (meta & 8) != 0);
    }

    // ---- Create's direction helpers ----
    public static EnumFacing getPointingTowards(EnumRailDirection shape) {
        switch (shape) {
            case ASCENDING_WEST: case EAST_WEST: return EnumFacing.WEST;
            case ASCENDING_EAST: return EnumFacing.EAST;
            case ASCENDING_SOUTH: return EnumFacing.SOUTH;
            default: return EnumFacing.NORTH;
        }
    }

    public static boolean isReversedSlope(EnumRailDirection shape) {
        return shape == EnumRailDirection.ASCENDING_SOUTH || shape == EnumRailDirection.ASCENDING_EAST;
    }

    /** the way carts are pushed: the rail's pointing direction, flipped by BACKWARDS (and by south/east slopes) */
    public static EnumFacing getAcceleration(EnumRailDirection shape, boolean backwards) {
        EnumFacing p = getPointingTowards(shape);
        return backwards ^ isReversedSlope(shape) ? p.getOpposite() : p;
    }

    public static Vec3i getAccelerationVector(IBlockState state) {
        return getAcceleration(state.getValue(SHAPE), state.getValue(BACKWARDS)).getDirectionVec();
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        EnumFacing dir = placer.getHorizontalFacing();
        return this.getDefaultState().withProperty(SHAPE, dir.getAxis() == EnumFacing.Axis.X ? EnumRailDirection.EAST_WEST : EnumRailDirection.NORTH_SOUTH)
                .withProperty(BACKWARDS, dir.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE);
    }

    /** Create's decelerateCart: pull it to the middle of the rail and let it settle */
    public static void decelerateCart(BlockPos pos, EntityMinecart cart) {
        cart.motionX = (pos.getX() + 0.5 - cart.posX) / 16F;
        cart.motionY = 0;
        cart.motionZ = (pos.getZ() + 0.5 - cart.posZ) / 16F;
        if (cart instanceof EntityMinecartFurnace) ((EntityMinecartFurnace) cart).pushX = ((EntityMinecartFurnace) cart).pushZ = 0;
    }

    public static int getPower(IBlockAccess world, BlockPos pos) {
        TileEntity te = world instanceof net.minecraft.world.ChunkCache
                ? ((net.minecraft.world.ChunkCache) world).getTileEntity(pos, net.minecraft.world.chunk.Chunk.EnumCreateEntityType.CHECK) : world.getTileEntity(pos);
        return te instanceof TileEntityControllerRail ? ((TileEntityControllerRail) te).power : 0;
    }

    @Override
    public void onMinecartPass(World world, EntityMinecart cart, BlockPos pos) {
        if (world.isRemote) return;
        IBlockState state = world.getBlockState(pos);
        Vec3i acc = getAccelerationVector(state);
        double maxSpeed = Math.min(cart.getMaxCartSpeedOnRail(), this.getRailMaxSpeed(world, cart, pos));
        double targetSpeed = maxSpeed * getPower(world, pos) / 15F;
        if (cart instanceof EntityMinecartFurnace) {
            ((EntityMinecartFurnace) cart).pushX = acc.getX();
            ((EntityMinecartFurnace) cart).pushZ = acc.getZ();
        }
        double dot = cart.motionX * acc.getX() + cart.motionY * acc.getY() + cart.motionZ * acc.getZ();
        double lenSq = cart.motionX * cart.motionX + cart.motionY * cart.motionY + cart.motionZ * cart.motionZ;
        if ((dot >= 0 || lenSq < 0.0001) && targetSpeed > 0) {
            cart.motionX = acc.getX() * targetSpeed;
            cart.motionY = acc.getY() * targetSpeed;
            cart.motionZ = acc.getZ() * targetSpeed;
        } else decelerateCart(pos, cart);
    }

    /** vanilla calls this when a neighbour changed and the rail still stands: recompute POWER */
    @Override
    protected void updateState(IBlockState state, World world, BlockPos pos, Block blockIn) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityControllerRail) ((TileEntityControllerRail) te).setPower(calculatePower(world, pos));
    }

    /** the tile entity only exists after onBlockAdded, so the first POWER is worked out here */
    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, net.minecraft.item.ItemStack stack) {
        if (!world.isRemote) this.updateState(world.getBlockState(pos), world, pos, this);
    }

    /** Create's calculatePower: own signal, else the nearest powered rail(s) within 8 along the line */
    public static int calculatePower(World world, BlockPos pos) {
        int newPower = world.isBlockIndirectlyGettingPowered(pos);
        if (newPower != 0) return newPower;
        int forwardDistance = 0, backwardsDistance = 0, forwardPower = 0, backwardsPower = 0;
        BlockPos lastForward = pos, lastBackwards = pos;
        for (int i = 0; i < 15; i++) {
            BlockPos test = findNextRail(lastForward, world, false);
            if (test == null) break;
            forwardDistance++;
            lastForward = test;
            forwardPower = world.isBlockIndirectlyGettingPowered(test);
            if (forwardPower != 0) break;
        }
        for (int i = 0; i < 15; i++) {
            BlockPos test = findNextRail(lastBackwards, world, true);
            if (test == null) break;
            backwardsDistance++;
            lastBackwards = test;
            backwardsPower = world.isBlockIndirectlyGettingPowered(test);
            if (backwardsPower != 0) break;
        }
        if (forwardDistance > 8 && backwardsDistance > 8) return 0;
        if (backwardsPower == 0 && forwardDistance <= 8) return forwardPower;
        if (forwardPower == 0 && backwardsDistance <= 8) return backwardsPower;
        if (backwardsPower != 0 && forwardPower != 0)
            return (int) Math.ceil((backwardsPower * forwardDistance + forwardPower * backwardsDistance) / (double) (forwardDistance + backwardsDistance));
        return 0;
    }

    @Nullable
    private static BlockPos findNextRail(BlockPos from, IBlockAccess world, boolean reversed) {
        IBlockState current = world.getBlockState(from);
        if (!(current.getBlock() instanceof BlockControllerRail)) return null;
        Vec3i acc = getAccelerationVector(current);
        BlockPos base = reversed ? from.subtract(acc) : from.add(acc);
        for (BlockPos test : new BlockPos[]{base, base.down(), base.up()}) {
            if (test.getY() > from.getY() && !current.getValue(SHAPE).isAscending()) continue;
            IBlockState s = world.getBlockState(test);
            if (s.getBlock() instanceof BlockControllerRail && getAccelerationVector(s).equals(acc)) return test;
        }
        return null;
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) { return true; }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) { return getPower(world, pos); }

    private static boolean isStableWith(IBlockState s, IBlockAccess world, BlockPos pos) {
        return world.getBlockState(pos.down()).isSideSolid(world, pos.down(), EnumFacing.UP) && (!s.getValue(SHAPE).isAscending()
                || world.getBlockState(pos.offset(getPointingTowards(s.getValue(SHAPE)))).isSideSolid(world, pos.offset(getPointingTowards(s.getValue(SHAPE))), EnumFacing.UP));
    }

    /** Create's onWrenched: turn by 90 (180, 270) until the rail would stand, else just flip its direction */
    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (world.isRemote) return true;
        for (Rotation r : new Rotation[]{Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180, Rotation.COUNTERCLOCKWISE_90}) {
            IBlockState test = this.withRotation(state, r);
            if (isStableWith(test, world, pos)) { this.placeAndNotify(test, pos, world); return true; }
        }
        IBlockState test = state.withProperty(BACKWARDS, !state.getValue(BACKWARDS));
        if (isStableWith(test, world, pos)) this.placeAndNotify(test, pos, world);
        return true;
    }

    private void placeAndNotify(IBlockState state, BlockPos pos, World world) {
        world.setBlockState(pos, state, 3);
        world.notifyNeighborsOfStateChange(pos.down(), this, false);
        if (state.getValue(SHAPE).isAscending()) world.notifyNeighborsOfStateChange(pos.up(), this, false);
        this.updateState(state, world, pos, this);
    }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rotation) {
        if (rotation == Rotation.NONE) return state;
        EnumRailDirection shape = Blocks.GOLDEN_RAIL.getDefaultState().withProperty(BlockRailPowered.SHAPE, state.getValue(SHAPE))
                .withRotation(rotation).getValue(BlockRailPowered.SHAPE);
        state = state.withProperty(SHAPE, shape);
        if (rotation == Rotation.CLOCKWISE_180 || (getPointingTowards(shape).getAxis() == EnumFacing.Axis.Z) == (rotation == Rotation.COUNTERCLOCKWISE_90))
            return state.cycleProperty(BACKWARDS);
        return state;
    }

    @Override
    public IBlockState withMirror(IBlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        EnumRailDirection shape = Blocks.GOLDEN_RAIL.getDefaultState().withProperty(BlockRailPowered.SHAPE, state.getValue(SHAPE))
                .withMirror(mirror).getValue(BlockRailPowered.SHAPE);
        state = state.withProperty(SHAPE, shape);
        if ((getPointingTowards(shape).getAxis() == EnumFacing.Axis.Z) == (mirror == Mirror.LEFT_RIGHT)) return state.cycleProperty(BACKWARDS);
        return state;
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new TileEntityControllerRail(); }
}
