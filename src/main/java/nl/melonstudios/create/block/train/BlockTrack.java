package nl.melonstudios.create.block.train;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.ParametersAreNonnullByDefault;

/** Train Track (Create, art from Create). v1: straight north-south / east-west pieces; continues the track you build onto. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockTrack extends Block {
    public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class, EnumFacing.Axis.X, EnumFacing.Axis.Z);
    private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 6 / 16.0, 1);

    public BlockTrack() {
        super(Material.IRON, MapColor.STONE);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Z));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(AXIS) == EnumFacing.Axis.X ? 1 : 0; }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(AXIS, meta == 1 ? EnumFacing.Axis.X : EnumFacing.Axis.Z); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        for (EnumFacing f : EnumFacing.HORIZONTALS) {
            IBlockState n = world.getBlockState(pos.offset(f));
            if (n.getBlock() == this && n.getValue(AXIS) == f.getAxis()) return this.getDefaultState().withProperty(AXIS, f.getAxis());
        }
        return this.getDefaultState().withProperty(AXIS, placer.getHorizontalFacing().getAxis());
    }

    public static boolean isTrack(IBlockAccess w, BlockPos p, EnumFacing.Axis axis) {
        IBlockState s = w.getBlockState(p);
        return s.getBlock() instanceof BlockTrack && ((BlockTrack) s.getBlock()).runsAlong(s, axis);
    }

    /** Create Legacy+ hook (add-ons): can a train run through this cell along this axis? (a crossing runs both ways) */
    public boolean runsAlong(IBlockState s, EnumFacing.Axis axis) { return s.getValue(AXIS) == axis; }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return BOX; }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return new AxisAlignedBB(0, 0, 0, 1, 2 / 16.0, 1); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT_MIPPED; }
}
