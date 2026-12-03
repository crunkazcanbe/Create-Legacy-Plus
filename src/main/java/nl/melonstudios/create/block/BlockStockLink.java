package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityStockLink;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Stock Link (Create 6, art from Create): stick it on a Packager to share that Packager's chest with a stock network. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockStockLink extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    private static final AxisAlignedBB[] BOXES = {
            new AxisAlignedBB(0, 10 / 16.0, 0, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 1, 6 / 16.0, 1),
            new AxisAlignedBB(0, 0, 10 / 16.0, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 1, 1, 6 / 16.0),
            new AxisAlignedBB(10 / 16.0, 0, 0, 1, 1, 1), new AxisAlignedBB(0, 0, 0, 6 / 16.0, 1, 1)};

    public BlockStockLink() {
        super(Material.IRON, MapColor.YELLOW);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(FACING, facing);
    }

    /** a thin plate against the block it sits on */
    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return BOXES[state.getValue(FACING).getOpposite().getIndex()];
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityStockLink(); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
