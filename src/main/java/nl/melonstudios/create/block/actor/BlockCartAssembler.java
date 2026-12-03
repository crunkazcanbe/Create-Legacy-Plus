package nl.melonstudios.create.block.actor;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.SoundType;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import nl.melonstudios.create.block.redstone.BlockControllerRail;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.actor.TileEntityCartAssembler;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * Cart Assembler, ported from Create's CartAssemblerBlock (MIT, simibubi &amp; contributors): a rail frame that mounts
 * the blocks above it onto passing minecarts (powered) or takes them back off (unpowered), its behaviour depending on
 * the rail laid in it (regular / powered / detector / activator / controller). RAIL_TYPE and movement mode live in
 * the tile entity (no room in the meta); shape, backwards and powered in the meta.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockCartAssembler extends BlockRailBase implements IWrenchable {
    public static final PropertyEnum<EnumRailDirection> SHAPE = PropertyEnum.create("shape", EnumRailDirection.class,
            EnumRailDirection.NORTH_SOUTH, EnumRailDirection.EAST_WEST);
    public static final PropertyBool POWERED = PropertyBool.create("powered");
    public static final PropertyBool BACKWARDS = PropertyBool.create("backwards");
    public static final PropertyEnum<RailType> RAIL_TYPE = PropertyEnum.create("rail_type", RailType.class);

    /** Create's CartAssembleRailType */
    public enum RailType implements IStringSerializable {
        REGULAR, POWERED_RAIL, DETECTOR_RAIL, ACTIVATOR_RAIL, CONTROLLER_RAIL;

        public Block getBlock() {
            switch (this) {
                case POWERED_RAIL: return Blocks.GOLDEN_RAIL;
                case DETECTOR_RAIL: return Blocks.DETECTOR_RAIL;
                case ACTIVATOR_RAIL: return Blocks.ACTIVATOR_RAIL;
                case CONTROLLER_RAIL: return BlockInit.CONTROLLER_RAIL;
                default: return Blocks.RAIL;
            }
        }

        public Item getItem() { return Item.getItemFromBlock(this.getBlock()); }

        @Nullable
        public static RailType of(Block b) {
            for (RailType t : values()) if (t.getBlock() == b) return t;
            return null;
        }

        @Override
        public String getName() { return this.name().toLowerCase(); }
    }

    public BlockCartAssembler() {
        super(true);
        this.setHardness(2.0F);
        this.setSoundType(SoundType.WOOD);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setDefaultState(this.blockState.getBaseState().withProperty(SHAPE, EnumRailDirection.NORTH_SOUTH)
                .withProperty(POWERED, false).withProperty(BACKWARDS, false).withProperty(RAIL_TYPE, RailType.POWERED_RAIL));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SHAPE, POWERED, BACKWARDS, RAIL_TYPE); }

    @Override
    public IProperty<EnumRailDirection> getShapeProperty() { return SHAPE; }

    @Override
    public int getMetaFromState(IBlockState s) {
        return (s.getValue(SHAPE) == EnumRailDirection.EAST_WEST ? 1 : 0) | (s.getValue(POWERED) ? 2 : 0) | (s.getValue(BACKWARDS) ? 4 : 0);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(SHAPE, (meta & 1) != 0 ? EnumRailDirection.EAST_WEST : EnumRailDirection.NORTH_SOUTH)
                .withProperty(POWERED, (meta & 2) != 0).withProperty(BACKWARDS, (meta & 4) != 0);
    }

    @Nullable
    private static TileEntityCartAssembler te(IBlockAccess world, BlockPos pos) {
        TileEntity te = world instanceof ChunkCache ? ((ChunkCache) world).getTileEntity(pos, Chunk.EnumCreateEntityType.CHECK) : world.getTileEntity(pos);
        return te instanceof TileEntityCartAssembler ? (TileEntityCartAssembler) te : null;
    }

    public static RailType getRailType(IBlockAccess world, BlockPos pos) {
        TileEntityCartAssembler te = te(world, pos);
        return te != null ? te.railType : RailType.POWERED_RAIL;
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) { return state.withProperty(RAIL_TYPE, getRailType(world, pos)); }

    /** the rail block this assembler stands for (Create's getRailBlock): dropped / restored with it */
    public static IBlockState getRailBlock(IBlockState state, RailType type) {
        Block b = type.getBlock();
        if (b instanceof BlockControllerRail)
            return b.getDefaultState().withProperty(BlockControllerRail.SHAPE, state.getValue(SHAPE)).withProperty(BlockControllerRail.BACKWARDS, state.getValue(BACKWARDS));
        IBlockState rail = b.getDefaultState();
        return rail.withProperty(((BlockRailBase) b).getShapeProperty(), state.getValue(SHAPE));
    }

    @Override
    public boolean canMakeSlopes(IBlockAccess world, BlockPos pos) { return false; }

    @Override
    public boolean isFlexibleRail(IBlockAccess world, BlockPos pos) { return false; }

    /** Create's canAssembleTo: rideable, furnace and chest minecarts */
    public static boolean canAssembleTo(EntityMinecart cart) {
        EntityMinecart.Type t = cart.getType();
        return t == EntityMinecart.Type.RIDEABLE || t == EntityMinecart.Type.FURNACE || t == EntityMinecart.Type.CHEST;
    }

    @Override
    public void onMinecartPass(World world, EntityMinecart cart, BlockPos pos) {
        if (world.isRemote || !canAssembleTo(cart)) return;
        TileEntityCartAssembler te = te(world, pos);
        if (te != null) te.assembleNextTick(cart);
    }

    public enum Action {
        ASSEMBLE, DISASSEMBLE, ASSEMBLE_ACCELERATE, DISASSEMBLE_BRAKE, ASSEMBLE_ACCELERATE_DIRECTIONAL, PASS;

        public boolean shouldAssemble() { return this == ASSEMBLE || this == ASSEMBLE_ACCELERATE || this == ASSEMBLE_ACCELERATE_DIRECTIONAL; }
        public boolean shouldDisassemble() { return this == DISASSEMBLE || this == DISASSEMBLE_BRAKE; }
    }

    /** Create's getActionForCart */
    public static Action getActionForCart(IBlockState state, RailType type, EntityMinecart cart) {
        boolean powered = state.getValue(POWERED);
        switch (type) {
            case ACTIVATOR_RAIL: return powered ? Action.DISASSEMBLE : Action.PASS;
            case CONTROLLER_RAIL: return powered ? Action.ASSEMBLE_ACCELERATE_DIRECTIONAL : Action.DISASSEMBLE_BRAKE;
            case DETECTOR_RAIL: return cart.getPassengers().isEmpty() ? Action.ASSEMBLE_ACCELERATE : Action.DISASSEMBLE;
            case POWERED_RAIL: return powered ? Action.ASSEMBLE_ACCELERATE : Action.DISASSEMBLE_BRAKE;
            default: return powered ? Action.ASSEMBLE : Action.DISASSEMBLE;
        }
    }

    /** the side the contraption's front faces (Create's getHorizontalDirection) */
    public static EnumFacing getHorizontalDirection(IBlockState state) {
        if (!(state.getBlock() instanceof BlockCartAssembler)) return EnumFacing.SOUTH;
        EnumFacing pointing = BlockControllerRail.getPointingTowards(state.getValue(SHAPE));
        return state.getValue(BACKWARDS) ? pointing.getOpposite() : pointing;
    }

    /** swap the rail by right-clicking with another rail item (Create: the old one comes back) */
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
        ItemStack held = player.getHeldItem(hand);
        TileEntityCartAssembler te = te(world, pos);
        if (te == null) return false;
        if (SubInteractionBox.handleInteraction(world, pos, player, false, player.isSneaking(), held, hitX, hitY, hitZ)) return true;
        RailType newType = held.isEmpty() ? null : RailType.of(Block.getBlockFromItem(held.getItem()));
        if (newType == null || newType == te.railType) return false;
        if (world.isRemote) return true;
        Item previous = te.railType.getItem();
        world.playSound(null, pos, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 1F, 1F);
        te.setRailType(newType);
        if (!player.capabilities.isCreativeMode) {
            held.shrink(1);
            ItemStack back = new ItemStack(previous);
            if (!player.inventory.addItemStackToInventory(back)) player.dropItem(back, false);
        }
        return true;
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
        if (world.isRemote) return;
        boolean powered = world.isBlockPowered(pos);
        if (state.getValue(POWERED) != powered) world.setBlockState(pos, state.withProperty(POWERED, powered), 2);
        super.neighborChanged(state, world, pos, blockIn, fromPos);
    }

    @Override
    public void onBlockAdded(World world, BlockPos pos, IBlockState state) {
        // no super: assemblers never re-shape like rails do
        if (!world.isRemote && world.isBlockPowered(pos) != state.getValue(POWERED))
            world.setBlockState(pos, state.withProperty(POWERED, !state.getValue(POWERED)), 2);
    }

    /** drop the laid-in rail along with the assembler (the tile entity is still there in breakBlock) */
    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntityCartAssembler te = te(world, pos);
        if (te != null && !world.isRemote) spawnAsEntity(world, pos, new ItemStack(te.railType.getItem()));
        super.breakBlock(world, pos, state);
    }

    @Override
    public Item getItemDropped(IBlockState state, java.util.Random rand, int fortune) { return Item.getItemFromBlock(this); }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (world.isRemote) return true;
        world.setBlockState(pos, this.withRotation(state, Rotation.CLOCKWISE_90), 3);
        world.notifyNeighborsOfStateChange(pos.down(), this, false);
        return true;
    }

    @Override
    public IBlockState withRotation(IBlockState state, Rotation rotation) {
        if (rotation == Rotation.NONE) return state;
        IBlockState base = BlockInit.CONTROLLER_RAIL.getDefaultState().withProperty(BlockControllerRail.SHAPE, state.getValue(SHAPE))
                .withProperty(BlockControllerRail.BACKWARDS, state.getValue(BACKWARDS));
        base = BlockInit.CONTROLLER_RAIL.withRotation(base, rotation);
        return state.withProperty(SHAPE, base.getValue(BlockControllerRail.SHAPE)).withProperty(BACKWARDS, base.getValue(BlockControllerRail.BACKWARDS));
    }

    @Override
    public IBlockState withMirror(IBlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        IBlockState base = BlockInit.CONTROLLER_RAIL.getDefaultState().withProperty(BlockControllerRail.SHAPE, state.getValue(SHAPE))
                .withProperty(BlockControllerRail.BACKWARDS, state.getValue(BACKWARDS));
        base = BlockInit.CONTROLLER_RAIL.withMirror(base, mirror);
        return state.withProperty(BACKWARDS, base.getValue(BlockControllerRail.BACKWARDS));
    }

    // ---- shape: a frame the cart runs through. Carts don't collide with it, players walk on its side walls ----
    private static final AxisAlignedBB FULL = new AxisAlignedBB(0, 0, 0, 1, 12 / 16D, 1);
    private static final AxisAlignedBB WALL_W = new AxisAlignedBB(0, 0, 0, 2 / 16D, 12 / 16D, 1), WALL_E = new AxisAlignedBB(14 / 16D, 0, 0, 1, 12 / 16D, 1);
    private static final AxisAlignedBB WALL_N = new AxisAlignedBB(0, 0, 0, 1, 12 / 16D, 2 / 16D), WALL_S = new AxisAlignedBB(0, 0, 14 / 16D, 1, 12 / 16D, 1);

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return FULL; }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return NULL_AABB; }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox, List<AxisAlignedBB> out, @Nullable Entity entity, boolean actual) {
        if (entity instanceof EntityMinecart || entity == null) return;
        boolean ns = state.getValue(SHAPE) == EnumRailDirection.NORTH_SOUTH;
        addCollisionBoxToList(pos, entityBox, out, ns ? WALL_W : WALL_N);
        addCollisionBoxToList(pos, entityBox, out, ns ? WALL_E : WALL_S);
    }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Nullable
    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new TileEntityCartAssembler(); }
}
