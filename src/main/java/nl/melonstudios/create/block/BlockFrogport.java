package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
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
import nl.melonstudios.create.tileentity.TileEntityFrogport;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Package Frogport (Create 6, art from Create). Place it within 4 blocks of a chain conveyor, on top of a chest or a
 * Packager. Address = a sign on it. Catches its packages off the chain into the block below; sends packages from below.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockFrogport extends Block implements ITileEntityProvider {
    private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 14 / 16.0, 1);

    public BlockFrogport() {
        super(Material.IRON, MapColor.GREEN);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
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
        BlockPos c = TileEntityFrogport.conveyorFor(world, pos, placer.getHeldItem(hand));
        EnumFacing f = c == null ? placer.getHorizontalFacing().getOpposite()
                : EnumFacing.getFacingFromVector(c.getX() - pos.getX(), 0, c.getZ() - pos.getZ());
        if (f.getAxis().isVertical()) f = placer.getHorizontalFacing().getOpposite();
        return this.getDefaultState().withProperty(BlockHorizontal.FACING, f);
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityFrogport && !world.isRemote)
            ((TileEntityFrogport) te).setConveyor(TileEntityFrogport.conveyorFor(world, pos, stack));
        if (stack.hasTagCompound()) {   // Create clears the chosen target once the frog is down
            stack.getTagCompound().removeTag("FrogTarget");
            if (stack.getTagCompound().hasNoTags()) stack.setTagCompound(null);
        }
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityFrogport(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!player.getHeldItem(hand).isEmpty()) return false;
        if (!world.isRemote) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityFrogport) {
                TileEntityFrogport f = (TileEntityFrogport) te;
                String a = f.address();
                player.sendStatusMessage(new TextComponentString((a.isEmpty() ? "No address (put a sign on it)" : "Address: " + a)
                        + (f.conveyor == null ? " - no chain conveyor within 4 blocks" : " - linked to the chain")), true);
            }
        }
        return true;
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
