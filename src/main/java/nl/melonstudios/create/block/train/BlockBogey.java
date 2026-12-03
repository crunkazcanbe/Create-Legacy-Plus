package nl.melonstudios.create.block.train;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.train.TileEntityBogey;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Small Bogey (Create, art from Create): sits on a track block; glue your train onto it. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockBogey extends Block implements ITileEntityProvider {
    /** Create Legacy+: Create's large bogey (bigger wheels, same track rules) */
    public final boolean large;

    public BlockBogey() { this(false); }

    public BlockBogey(boolean large) {
        super(Material.IRON, MapColor.BROWN);
        this.large = large;
        this.setHardness(2.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockTrack.AXIS, EnumFacing.Axis.Z).withProperty(UPSIDE_DOWN, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockTrack.AXIS, UPSIDE_DOWN); }

    /** Create's upside-down bogeys: hang under the track, so the train hangs below it (gondolas, cable cars) */
    public static final net.minecraft.block.properties.PropertyBool UPSIDE_DOWN = net.minecraft.block.properties.PropertyBool.create("upside_down");

    @Override
    public int getMetaFromState(IBlockState s) { return (s.getValue(BlockTrack.AXIS) == EnumFacing.Axis.X ? 1 : 0) | (s.getValue(UPSIDE_DOWN) ? 2 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(BlockTrack.AXIS, (meta & 1) == 1 ? EnumFacing.Axis.X : EnumFacing.Axis.Z).withProperty(UPSIDE_DOWN, (meta & 2) != 0);
    }

    /** lines up with the track underneath */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        IBlockState below = world.getBlockState(pos.down()), above = world.getBlockState(pos.up());
        boolean hang = !(below.getBlock() instanceof BlockTrack) && above.getBlock() instanceof BlockTrack;
        IBlockState t = hang ? above : below;
        EnumFacing.Axis a = t.getBlock() instanceof BlockTrack ? t.getValue(BlockTrack.AXIS) : placer.getHorizontalFacing().getAxis();
        return this.getDefaultState().withProperty(BlockTrack.AXIS, a).withProperty(UPSIDE_DOWN, hang);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityBogey(); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
