package nl.melonstudios.create.block.redstone;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.redstone.TileEntityRedstoneContact;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Redstone Contact, ported from Create's RedstoneContactBlock (MIT): two contacts facing each other both give a full
 * redstone signal on every side but their face. The tile entity is only the contraption actor (Create's
 * ContactMovementBehaviour): a moving contact switches on the stationary one it passes.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockRedstoneContact extends Block implements ITileEntityProvider, IWrenchable {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    public BlockRedstoneContact() {
        super(Material.ROCK, MapColor.GRAY);
        this.setHardness(2.0F);
        this.setSoundType(SoundType.STONE);
        this.setCreativeTab(ItemInit.TAB_CREATE);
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
    public IBlockState withRotation(IBlockState s, Rotation rot) { return s.withProperty(FACING, rot.rotate(s.getValue(FACING))); }

    @Override
    public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(FACING))); }

    public static boolean hasValidContact(IBlockAccess world, BlockPos pos, EnumFacing direction) {
        IBlockState s = world.getBlockState(pos.offset(direction));
        return s.getBlock() instanceof BlockRedstoneContact && s.getValue(FACING) == direction.getOpposite();
    }

    /** Create: face away from the player; face into the clicked block when sneaking or when that has a contact */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        IBlockState state = this.getDefaultState().withProperty(FACING, BlockSmartObserver.nearestLooking(placer)[0].getOpposite());
        EnumFacing placeDirection = side.getOpposite();
        if (placer.isSneaking() || hasValidContact(world, pos, placeDirection)) state = state.withProperty(FACING, placeDirection);
        return state.withProperty(POWERED, hasValidContact(world, pos, state.getValue(FACING)));
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
        EnumFacing facing = state.getValue(FACING);
        if (!fromPos.equals(pos.offset(facing))) return;
        boolean valid = hasValidContact(world, pos, facing);
        if (state.getValue(POWERED) != valid) world.setBlockState(pos, state.withProperty(POWERED, valid), 3);
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
        boolean valid = hasValidContact(world, pos, state.getValue(FACING));
        if (state.getValue(POWERED) != valid) world.setBlockState(pos, state.withProperty(POWERED, valid), 3);
    }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        EnumFacing f = state.getValue(FACING);
        EnumFacing next = side.getAxis() == f.getAxis() ? f.getOpposite() : f.rotateAround(side.getAxis());
        world.setBlockState(pos, state.withProperty(FACING, next).withProperty(POWERED, hasValidContact(world, pos, next)), 3);
        return true;
    }

    @Override
    public boolean canProvidePower(IBlockState state) { return state.getValue(POWERED); }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return state.getValue(POWERED) && side != state.getValue(FACING).getOpposite() ? 15 : 0;
    }

    @Override
    public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) {
        return side != null && state.getValue(FACING) != side.getOpposite();
    }

    /** Create: shouldCheckWeakPower false, a contact is never powered through */
    @Override
    public boolean shouldCheckWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return false; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityRedstoneContact(); }
}
