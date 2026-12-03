package nl.melonstudios.create.block.actor;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityWeightedEjector;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Weighted Ejector (Create, art + launch math from Create). Shaft from below winds it up; it flings whatever lands on
 * its plate (items, mobs, you) in an arc toward its target. Empty hand: +1 distance; sneak: +1 height (cycles).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockWeightedEjector extends BlockKineticBase implements ITileEntityProvider {
    private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 13 / 16.0, 1);

    public BlockWeightedEjector() {
        super(Material.IRON, MapColor.STONE);
        this.setHardness(2.0F);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockHorizontal.FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockHorizontal.FACING); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(BlockHorizontal.FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.getHorizontal(meta)); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(BlockHorizontal.FACING, placer.getHorizontalFacing());
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityWeightedEjector(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == EnumFacing.DOWN; }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return EnumFacing.Axis.Y; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityWeightedEjector)) return false;
        TileEntityWeightedEjector e = (TileEntityWeightedEjector) te;
        ItemStack held = player.getHeldItem(hand);
        if (!held.isEmpty()) {                       // drop the held stack onto the plate
            if (!world.isRemote && e.held.isEmpty()) { e.held = held.splitStack(held.getCount()); e.changed(); }
            return true;
        }
        if (!world.isRemote) {
            if (player.isSneaking()) e.setTarget(e.launcher.horizontal(), e.launcher.vertical() >= 16 ? -8 : e.launcher.vertical() + 1);
            else e.setTarget(e.launcher.horizontal() >= 32 ? 1 : e.launcher.horizontal() + 1, e.launcher.vertical());
            player.sendStatusMessage(new TextComponentString("Ejector target: " + e.launcher.horizontal() + " blocks out, "
                    + (e.launcher.vertical() >= 0 ? "+" : "") + e.launcher.vertical() + " up"), true);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityWeightedEjector) InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY() + 1, pos.getZ(), ((TileEntityWeightedEjector) te).held);
        super.breakBlock(world, pos, state);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return BOX; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
