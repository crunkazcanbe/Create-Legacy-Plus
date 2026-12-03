package nl.melonstudios.create.block;

import com.melonstudios.melonlib.misc.AABB;
import com.melonstudios.melonlib.misc.BlockStateProperties;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockBeltBase;
import nl.melonstudios.create.block.actor.BlockBeltStraight;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.TileEntityBeltTunnel;
import nl.melonstudios.create.tileentity.actor.TileEntityBeltBase;
import nl.melonstudios.create.tileentity.marker.ITopOpenInventory;
import nl.melonstudios.create.util.BlockProperties;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.Set;

/**
 * Andesite Tunnel. Port of Create's BeltTunnelBlock (MIT, simibubi): sits on top of a horizontal belt, picks its shape
 * from what is next to the belt below (T / cross when there are side outputs, window when between two tunnels),
 * wrench toggles the window. The item handling lives in {@link TileEntityBeltTunnel}.
 */
@SuppressWarnings("deprecation")
public class BlockBeltTunnel extends Block implements ITileEntityProvider, IWrenchable {
    public enum Shape implements IStringSerializable {
        STRAIGHT, WINDOW, CLOSED, T_LEFT, T_RIGHT, CROSS;

        private final String name = this.toString().toLowerCase();

        @Override
        public String getName() {
            return this.name;
        }
    }

    public static final PropertyEnum<EnumFacing.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final PropertyEnum<Shape> SHAPE = PropertyEnum.create("shape", Shape.class);
    private static final AxisAlignedBB AABB_TUNNEL = AABB.create(0, 0, 0, 16, 12, 16);

    public BlockBeltTunnel(String material, MapColor color) {
        super(Material.ROCK, color);
        this.blockSoundType = SoundType.WOOD;
        this.setRegistryName(material + "_tunnel");
        this.setUnlocalizedName("create." + material + "_tunnel");
        this.setHardness(BlockProperties.WOOD_HARDNESS);
        this.setResistance(BlockProperties.WOOD_RESISTANCE);
        this.setHarvestLevel("pickaxe", 0);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.X).withProperty(SHAPE, Shape.STRAIGHT));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, AXIS, SHAPE);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(SHAPE).ordinal() | (state.getValue(AXIS) == EnumFacing.Axis.Z ? 8 : 0);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        Shape[] shapes = Shape.values();
        return this.getDefaultState()
                .withProperty(SHAPE, shapes[(meta & 7) % shapes.length])
                .withProperty(AXIS, (meta & 8) != 0 ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TileEntityBeltTunnel();
    }

    // ------------------------------------------------------------------ shape logic (Create's BeltTunnelBlock)
    public static boolean hasWindow(IBlockState state) {
        return state.getValue(SHAPE) == Shape.WINDOW || state.getValue(SHAPE) == Shape.CLOSED;
    }

    public static boolean isStraight(IBlockState state) {
        return hasWindow(state) || state.getValue(SHAPE) == Shape.STRAIGHT;
    }

    public static boolean isJunction(IBlockState state) {
        Shape shape = state.getValue(SHAPE);
        return shape == Shape.CROSS || shape == Shape.T_LEFT || shape == Shape.T_RIGHT;
    }

    /** "left" of a tunnel, as in Create: clockwise from the positive axis direction */
    public static EnumFacing left(EnumFacing.Axis axis) {
        return EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis).rotateY();
    }

    /** all horizontal sides that are open (have an opening / flap slot) for this shape - Create's BeltTunnelBlockEntity#sides */
    public static Set<EnumFacing> getSides(IBlockState state) {
        EnumFacing.Axis axis = state.getValue(AXIS);
        Set<EnumFacing> sides = EnumSet.of(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis),
                EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, axis));
        Shape shape = state.getValue(SHAPE);
        if (shape == Shape.T_LEFT || shape == Shape.CROSS) sides.add(left(axis));
        if (shape == Shape.T_RIGHT || shape == Shape.CROSS) sides.add(left(axis).getOpposite());
        return sides;
    }

    /** a horizontal, working belt segment */
    public static boolean isValidBelt(IBlockState belt) {
        return belt.getBlock() instanceof BlockBeltStraight && !belt.getValue(BlockBeltStraight.VERTICAL);
    }

    public boolean isValidPosition(IBlockAccess world, BlockPos pos) {
        return isValidBelt(world.getBlockState(pos.down()));
    }

    /** Create's hasValidOutput: a belt leading away to the side, or anything that takes items from a belt */
    public static boolean hasValidOutput(IBlockAccess world, BlockPos beltPos, EnumFacing side) {
        BlockPos p = beltPos.offset(side);
        IBlockState state = world.getBlockState(p);
        if (state.getBlock() instanceof BlockBeltBase) {
            return isValidBelt(state) && ((BlockBeltBase) state.getBlock()).getTransportAxis(state) == side.getAxis();
        }
        return world.getTileEntity(p) instanceof ITopOpenInventory;
    }

    protected boolean canHaveWindow(IBlockAccess world, BlockPos pos, EnumFacing.Axis axis) {
        EnumFacing fw = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis);
        return world.getBlockState(pos.offset(fw)).getBlock() instanceof BlockBeltTunnel
                && world.getBlockState(pos.offset(fw.getOpposite())).getBlock() instanceof BlockBeltTunnel;
    }

    public IBlockState getTunnelState(IBlockAccess world, BlockPos pos) {
        IBlockState state = this.getDefaultState();
        IBlockState belt = world.getBlockState(pos.down());
        if (belt.getBlock() instanceof BlockBeltBase)
            state = state.withProperty(AXIS, ((BlockBeltBase) belt.getBlock()).getTransportAxis(belt));
        EnumFacing.Axis axis = state.getValue(AXIS);

        EnumFacing left = left(axis);
        boolean onLeft = hasValidOutput(world, pos.down(), left);
        boolean onRight = hasValidOutput(world, pos.down(), left.getOpposite());
        if (onLeft && onRight) state = state.withProperty(SHAPE, Shape.CROSS);
        else if (onLeft) state = state.withProperty(SHAPE, Shape.T_LEFT);
        else if (onRight) state = state.withProperty(SHAPE, Shape.T_RIGHT);

        if (state.getValue(SHAPE) == Shape.STRAIGHT && this.canHaveWindow(world, pos, axis))
            state = state.withProperty(SHAPE, Shape.WINDOW);
        return state;
    }

    /** Create's updateShape: re-evaluate, but keep a wrench-closed window closed */
    public void updateTunnel(World world, BlockPos pos) {
        if (world.isRemote) return;
        IBlockState state = world.getBlockState(pos);
        if (state.getBlock() != this) return;
        IBlockState fresh = this.getTunnelState(world, pos);
        if (fresh.getValue(AXIS) == state.getValue(AXIS) && hasWindow(fresh) == hasWindow(state)) return;
        if (fresh != state) world.setBlockState(pos, fresh, 3);
    }

    // ------------------------------------------------------------------ block behaviour
    @Override
    public boolean canPlaceBlockAt(World worldIn, BlockPos pos) {
        return super.canPlaceBlockAt(worldIn, pos) && this.isValidPosition(worldIn, pos);
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ,
                                            int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getTunnelState(world, pos);
    }

    @Override
    public void onBlockAdded(World worldIn, BlockPos pos, IBlockState state) {
        super.onBlockAdded(worldIn, pos, state);
        for (EnumFacing side : EnumFacing.HORIZONTALS) {
            IBlockState n = worldIn.getBlockState(pos.offset(side));
            if (n.getBlock() instanceof BlockBeltTunnel) ((BlockBeltTunnel) n.getBlock()).updateTunnel(worldIn, pos.offset(side));
        }
    }

    @Override
    public void neighborChanged(IBlockState state, World worldIn, BlockPos pos, Block blockIn, BlockPos fromPos) {
        if (worldIn.isRemote) return;
        if (!this.isValidPosition(worldIn, pos)) {
            this.dropBlockAsItem(worldIn, pos, state, 0);
            worldIn.setBlockToAir(pos);
            return;
        }
        this.updateTunnel(worldIn, pos);
    }

    /** flap animation, sent by TileEntityBeltTunnel#flap as a block event (replaces Create's TunnelFlapPacket) */
    @Override
    public boolean eventReceived(IBlockState state, World worldIn, BlockPos pos, int id, int param) {
        if (id != TileEntityBeltTunnel.FLAP_EVENT) return super.eventReceived(state, worldIn, pos, id, param);
        if (worldIn.isRemote) {
            TileEntity te = worldIn.getTileEntity(pos);
            if (te instanceof TileEntityBeltTunnel)
                ((TileEntityBeltTunnel) te).setFlapClient(EnumFacing.getHorizontal(param & 3), (param & 4) != 0);
        }
        return true;
    }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (!hasWindow(state)) return false;
        if (!world.isRemote) world.setBlockState(pos, state.withProperty(SHAPE,
                state.getValue(SHAPE) == Shape.CLOSED ? Shape.WINDOW : Shape.CLOSED), 3);
        return true;
    }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rot) {
        if (rot == Rotation.CLOCKWISE_90 || rot == Rotation.COUNTERCLOCKWISE_90)
            return state.withProperty(AXIS, state.getValue(AXIS) == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
        return state;
    }

    /** item hoppers / funnels can push into an andesite tunnel, it hands them to the belt below (Create) */
    @Nullable
    public static TileEntityBeltBase getBelt(IBlockAccess world, BlockPos tunnelPos) {
        TileEntity te = world.getTileEntity(tunnelPos.down());
        return te instanceof TileEntityBeltBase ? (TileEntityBeltBase) te : null;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return AABB_TUNNEL;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) {
        return false;
    }

    @Override
    public boolean isFullCube(IBlockState state) {
        return false;
    }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess worldIn, IBlockState state, BlockPos pos, EnumFacing face) {
        return face == EnumFacing.UP ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    @Override
    public boolean isToolEffective(String type, IBlockState state) {
        return "pickaxe".equals(type) || "axe".equals(type);
    }
}
