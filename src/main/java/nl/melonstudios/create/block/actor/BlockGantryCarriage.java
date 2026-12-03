package nl.melonstudios.create.block.actor;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.actor.TileEntityGantryCarriage;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Gantry Carriage (Create, art from Create): place it on the side of a gantry shaft; glue things to it to carry them */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockGantryCarriage extends Block implements ITileEntityProvider {
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyBool ALONG_FIRST = PropertyBool.create("axis_along_first");

    public BlockGantryCarriage() {
        super(Material.WOOD);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.WOOD);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(ALONG_FIRST, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ALONG_FIRST); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(ALONG_FIRST) ? 8 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]).withProperty(ALONG_FIRST, (meta & 8) != 0);
    }

    /** Create's DirectionalAxisKineticBlock axis for a facing + flag */
    public static EnumFacing.Axis axisOf(EnumFacing facing, boolean first) {
        switch (facing.getAxis()) {
            case X: return first ? EnumFacing.Axis.Y : EnumFacing.Axis.Z;
            case Y: return first ? EnumFacing.Axis.X : EnumFacing.Axis.Z;
            default: return first ? EnumFacing.Axis.X : EnumFacing.Axis.Y;
        }
    }

    /** face away from the shaft it sits on; turn the pinion across the shaft line (Create's cycleAxisIfNecessary) */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        IBlockState s = this.getDefaultState().withProperty(FACING, side);
        IBlockState shaft = world.getBlockState(pos.offset(side.getOpposite()));
        if (shaft.getBlock() instanceof BlockGantryShaft) {
            EnumFacing.Axis line = shaft.getValue(BlockGantryShaft.FACING).getAxis();
            if (axisOf(side, false) == line) s = s.withProperty(ALONG_FIRST, true);
        }
        return s;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityGantryCarriage(); }
}
