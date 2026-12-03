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
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.funnel.TileEntityFunnelBase;
import nl.melonstudios.create.tileentity.marker.IDepot;
import nl.melonstudios.create.tileentity.redstone.TileEntitySmartObserver;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Smart Observer (Create's content_observer, logic from SmartObserverBlock, MIT). FACING = the direction it watches.
 * Gives a 6-tick redstone pulse (weak, every side but the watched one) whenever the watched thing matches its filter.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSmartObserver extends Block implements ITileEntityProvider, IWrenchable {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    public BlockSmartObserver() {
        super(Material.ROCK, MapColor.BROWN_STAINED_HARDENED_CLAY);
        this.setHardness(2.5F);
        this.setSoundType(SoundType.WOOD);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(POWERED, false));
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

    /** the six directions ordered by how close they are to where the player looks (Create's getNearestLookingDirections) */
    public static EnumFacing[] nearestLooking(EntityLivingBase placer) {
        Vec3d look = placer.getLook(1F);
        EnumFacing[] dirs = EnumFacing.VALUES.clone();
        Arrays.sort(dirs, Comparator.comparingDouble(d -> -(look.x * d.getFrontOffsetX() + look.y * d.getFrontOffsetY() + look.z * d.getFrontOffsetZ())));
        return dirs;
    }

    public static boolean canDetect(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        if (te == null) return false;
        if (te instanceof IDepot || te instanceof TileEntityFunnelBase) return true;
        for (EnumFacing f : new EnumFacing[]{null, EnumFacing.UP}) {
            if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f)) return true;
            if (te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, f)) return true;
        }
        return false;
    }

    /** Create: face the first looked-at neighbour it can read; otherwise away from the player (towards when sneaking) */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        EnumFacing[] looking = nearestLooking(placer);
        EnumFacing facing = null;
        for (EnumFacing d : looking) if (canDetect(world, pos.offset(d))) { facing = d; break; }
        if (facing == null) facing = placer.isSneaking() ? looking[0] : looking[0].getOpposite();
        return this.getDefaultState().withProperty(FACING, facing);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (hand != EnumHand.MAIN_HAND) return false;
        return SubInteractionBox.handleInteraction(world, pos, player, false, player.isSneaking(), player.getHeldItem(hand), hitX, hitY, hitZ);
    }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        EnumFacing f = state.getValue(FACING);
        EnumFacing next = side.getAxis() == f.getAxis() ? f.getOpposite() : f.rotateAround(side.getAxis());
        world.setBlockState(pos, state.withProperty(FACING, next), 3);
        return true;
    }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return state.getValue(POWERED) && side != state.getValue(FACING).getOpposite() ? 15 : 0;
    }

    @Override
    public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) {
        return side == null || side != state.getValue(FACING).getOpposite();
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isNormalCube(IBlockState state, IBlockAccess world, BlockPos pos) { return false; }

    @Override
    public boolean isSideSolid(IBlockState base, IBlockAccess world, BlockPos pos, EnumFacing side) { return true; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntitySmartObserver(); }
}
