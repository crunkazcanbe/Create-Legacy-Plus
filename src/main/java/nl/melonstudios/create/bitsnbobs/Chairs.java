package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.deco.BlockPouf;
import nl.melonstudios.create.entity.EntityPouf;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * Chairs (16 colours): a seat with a back and armrests that turns into corners, flat backs (against chairs or full
 * blocks) and inverted corners next to other chairs; sit with an empty hand, wrench forces a flat back, dye recolours.
 * Rides along on contraptions like a seat. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): ChairBlock
 * and ChairBlockStateGen.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class Chairs extends BlockHorizontal implements IWrenchable {
    public static final PropertyBool LEFT_ARM = PropertyBool.create("left_arm");
    public static final PropertyBool RIGHT_ARM = PropertyBool.create("right_arm");
    public static final PropertyBool BACK_FLAT = PropertyBool.create("back_flat");
    public static final PropertyBool FORCED_BACK_FLAT = PropertyBool.create("forced_back_flat");
    public static final PropertyBool INVERTED_CORNER = PropertyBool.create("inverted_corner");
    public static final PropertyBool CORNER = PropertyBool.create("corner");

    private static final AxisAlignedBB SEAT = new AxisAlignedBB(0, 0, 0, 1, 0.5, 1);

    public final EnumDyeColor color;

    public Chairs(EnumDyeColor color) {
        super(Material.WOOD);
        this.color = color;
        this.setSoundType(SoundType.WOOD);
        this.setHardness(2.0F);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LEFT_ARM, true).withProperty(RIGHT_ARM, true)
                .withProperty(CORNER, false).withProperty(BACK_FLAT, false).withProperty(FORCED_BACK_FLAT, false).withProperty(INVERTED_CORNER, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LEFT_ARM, RIGHT_ARM, CORNER, BACK_FLAT, FORCED_BACK_FLAT, INVERTED_CORNER); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(FORCED_BACK_FLAT, (meta & 4) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(FORCED_BACK_FLAT) ? 4 : 0); }

    @Override
    public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer) {
        return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    /** ChairBlock#calculateShape */
    @Override
    public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
        EnumFacing facing = s.getValue(FACING);
        IBlockState left = w.getBlockState(pos.offset(facing.rotateY()));
        IBlockState right = w.getBlockState(pos.offset(facing.rotateYCCW()));
        IBlockState front = w.getBlockState(pos.offset(facing));
        boolean hasLeft = left.getBlock() instanceof BlockPouf || left.getBlock() instanceof Chairs
                && (left.getValue(FACING) == facing || left.getValue(FACING) == facing.rotateYCCW() || invertedCorner(w, pos.offset(facing.rotateY()), left));
        boolean hasRight = right.getBlock() instanceof BlockPouf || right.getBlock() instanceof Chairs
                && (right.getValue(FACING) == facing || right.getValue(FACING) == facing.rotateY() || invertedCorner(w, pos.offset(facing.rotateYCCW()), right));
        boolean hasFront = front.getBlock() instanceof Chairs && (front.getValue(FACING) == facing.rotateYCCW() || front.getValue(FACING) == facing.rotateY());

        BlockPos backPos = pos.offset(facing.getOpposite());
        IBlockState back = w.getBlockState(backPos);
        boolean flat = back.getBlock() instanceof Chairs || back.getBlockFaceShape(w, backPos, facing) == BlockFaceShape.SOLID && back.isFullCube();
        boolean backCorner = back.getBlock() instanceof Chairs && corner(w, backPos, back);
        boolean inverted = back.getBlock() instanceof Chairs && back.getValue(FACING).getAxis() != facing.getAxis()
                && (hasLeft != hasRight) && !backCorner;
        boolean isCorner = hasFront && (hasLeft != hasRight);
        if (hasFront) {
            BlockPos cornerPos = pos.offset(hasLeft ? facing.rotateYCCW() : facing.rotateY());
            IBlockState cs = w.getBlockState(cornerPos);
            flat = flat || isCorner && (cs.getBlock() instanceof Chairs || cs.isFullCube());
        }
        return s.withProperty(LEFT_ARM, !hasLeft).withProperty(RIGHT_ARM, !hasRight).withProperty(CORNER, isCorner)
                .withProperty(BACK_FLAT, flat).withProperty(INVERTED_CORNER, inverted);
    }

    /** corner / inverted corner of a neighbour, without recursing into its neighbours' neighbours */
    private static boolean corner(IBlockAccess w, BlockPos p, IBlockState s) {
        EnumFacing f = s.getValue(FACING);
        IBlockState front = w.getBlockState(p.offset(f));
        boolean hasFront = front.getBlock() instanceof Chairs && front.getValue(FACING).getAxis() != f.getAxis();
        IBlockState l = w.getBlockState(p.offset(f.rotateY())), r = w.getBlockState(p.offset(f.rotateYCCW()));
        boolean hl = l.getBlock() instanceof Chairs && (l.getValue(FACING) == f || l.getValue(FACING) == f.rotateYCCW());
        boolean hr = r.getBlock() instanceof Chairs && (r.getValue(FACING) == f || r.getValue(FACING) == f.rotateY());
        return hasFront && hl != hr;
    }

    private static boolean invertedCorner(IBlockAccess w, BlockPos p, IBlockState s) {
        EnumFacing f = s.getValue(FACING);
        IBlockState back = w.getBlockState(p.offset(f.getOpposite()));
        return back.getBlock() instanceof Chairs && back.getValue(FACING).getAxis() != f.getAxis();
    }

    @Override
    public boolean onWrenched(World w, BlockPos pos, IBlockState state, EnumFacing side, float x, float y, float z) {
        if (w.isRemote) return true;
        IBlockState n = state.cycleProperty(FORCED_BACK_FLAT);
        w.setBlockState(pos, n, 3);
        w.playSound(null, pos, n.getValue(FORCED_BACK_FLAT) ? SoundEvents.BLOCK_WOODEN_TRAPDOOR_CLOSE : SoundEvents.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.BLOCKS, 1F, 1F);
        return true;
    }

    @Override
    public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
        if (p.isSneaking()) return false;
        ItemStack held = p.getHeldItem(hand);
        if (held.getItem() == nl.melonstudios.create.init.ItemInit.WRENCH) return false;
        EnumDyeColor dye = Lights.dyeOf(held);
        if (dye != null && dye != this.color) {
            if (!w.isRemote) w.setBlockState(pos, BnbInit.CHAIRS[dye.getMetadata()].getDefaultState()
                    .withProperty(FACING, state.getValue(FACING)).withProperty(FORCED_BACK_FLAT, state.getValue(FORCED_BACK_FLAT)), 3);
            return true;
        }
        if (!held.isEmpty()) return false;
        if (w.isRemote) return true;
        List<EntityPouf> seats = w.getEntitiesWithinAABB(EntityPouf.class, new AxisAlignedBB(pos));
        seats.removeIf(s -> !s.blockBased);
        if (!seats.isEmpty()) {
            EntityPouf seat = seats.get(0);
            List<Entity> riders = seat.getPassengers();
            if (!riders.isEmpty() && riders.get(0) instanceof EntityPlayer) return false;
            seat.removePassengers();
            p.startRiding(seat);
            return true;
        }
        EntityPouf seat = new EntityPouf(w, pos);
        w.spawnEntity(seat);
        p.startRiding(seat);
        return true;
    }

    @Override
    public void breakBlock(World w, BlockPos pos, IBlockState state) {
        List<EntityPouf> seats = w.getEntitiesWithinAABB(EntityPouf.class, new AxisAlignedBB(pos));
        seats.removeIf(s -> !s.blockBased);
        seats.forEach(Entity::setDead);
        super.breakBlock(w, pos, state);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return SEAT; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

    @Override
    public int getFlammability(IBlockAccess world, BlockPos pos, EnumFacing face) { return 20; }

    @Override
    public int getFireSpreadSpeed(IBlockAccess world, BlockPos pos, EnumFacing face) { return 5; }
}
