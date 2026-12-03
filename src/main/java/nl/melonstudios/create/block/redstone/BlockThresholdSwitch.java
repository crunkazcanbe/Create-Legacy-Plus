package nl.melonstudios.create.block.redstone;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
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
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.redstone.TileEntityThresholdSwitch;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Threshold Switch (Create's stockpile_switch, logic from ThresholdSwitchBlock, MIT). FACING = the container it reads;
 * LEVEL (0-5, the fill bar on its face) lives in the tile entity. Right-click opens the Create-style config screen,
 * the filter slots take a click with an item.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockThresholdSwitch extends Block implements ITileEntityProvider, IWrenchable {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyInteger LEVEL = PropertyInteger.create("level", 0, 5);

    public BlockThresholdSwitch() {
        super(Material.ROCK, MapColor.BROWN_STAINED_HARDENED_CLAY);
        this.setHardness(2.5F);
        this.setSoundType(SoundType.WOOD);
        this.setCreativeTab(ItemInit.TAB_CREATE);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(LEVEL, 0));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, LEVEL); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        TileEntity te = world instanceof net.minecraft.world.ChunkCache ? ((net.minecraft.world.ChunkCache) world).getTileEntity(pos, net.minecraft.world.chunk.Chunk.EnumCreateEntityType.CHECK) : world.getTileEntity(pos);
        return te instanceof TileEntityThresholdSwitch ? state.withProperty(LEVEL, Math.max(0, Math.min(5, ((TileEntityThresholdSwitch) te).displayLevel))) : state;
    }

    @Override
    public IBlockState withRotation(IBlockState s, Rotation rot) { return s.withProperty(FACING, rot.rotate(s.getValue(FACING))); }

    @Override
    public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(FACING))); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        EnumFacing[] looking = BlockSmartObserver.nearestLooking(placer);
        EnumFacing facing = null;
        for (EnumFacing d : looking) if (BlockSmartObserver.canDetect(world, pos.offset(d))) { facing = d; break; }
        if (facing == null) facing = placer.isSneaking() ? looking[0] : looking[0].getOpposite();
        return this.getDefaultState().withProperty(FACING, facing);
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, net.minecraft.item.ItemStack stack) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityThresholdSwitch) ((TileEntityThresholdSwitch) te).updateCurrentLevel();
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (hand != EnumHand.MAIN_HAND) return false;
        if (player.getHeldItem(hand).getItem() == ItemInit.WRENCH) return false;
        if (SubInteractionBox.handleInteraction(world, pos, player, false, player.isSneaking(), player.getHeldItem(hand), hitX, hitY, hitZ)) return true;
        TileEntity te = world.getTileEntity(pos);
        if (world.isRemote && te instanceof TileEntityThresholdSwitch)
            nl.melonstudios.create.gui.GuiThresholdSwitch.open((TileEntityThresholdSwitch) te);
        return true;
    }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        EnumFacing f = state.getValue(FACING);
        EnumFacing next = side.getAxis() == f.getAxis() ? f.getOpposite() : f.rotateAround(side.getAxis());
        world.setBlockState(pos, state.withProperty(FACING, next), 3);
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityThresholdSwitch) {
            te.updateContainingBlockInfo();
            ((TileEntityThresholdSwitch) te).updateCurrentLevel();
        }
        return true;
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
        if (!fromPos.equals(pos.offset(state.getValue(FACING)))) return;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityThresholdSwitch) ((TileEntityThresholdSwitch) te).updateCurrentLevel();
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityThresholdSwitch) ((TileEntityThresholdSwitch) te).updatePowerAfterDelay();
    }

    @Override
    public boolean canProvidePower(IBlockState state) { return true; }

    @Override
    public int getWeakPower(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        if (side == state.getValue(FACING).getOpposite()) return 0;
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityThresholdSwitch && ((TileEntityThresholdSwitch) te).isPowered() ? 15 : 0;
    }

    @Override
    public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) {
        return side != null && side != state.getValue(FACING).getOpposite();
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isNormalCube(IBlockState state, IBlockAccess world, BlockPos pos) { return false; }

    @Override
    public boolean isSideSolid(IBlockState base, IBlockAccess world, BlockPos pos, EnumFacing side) { return true; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityThresholdSwitch(); }
}
