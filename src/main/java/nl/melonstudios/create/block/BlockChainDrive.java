package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityChainDrive;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Encased Chain Drive (Create, art from Create): drives placed side by side with the same shaft axis are chained
 * together and all turn at the same speed. The chain's direction and each block's part are worked out from the
 * neighbours with Create's rules (one straight line along the first free coordinate).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockChainDrive extends BlockEncasedShaftBase implements ITileEntityProvider {
    public enum Part implements IStringSerializable {
        START, MIDDLE, END, NONE;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);
    public static final PropertyBool ALONG_FIRST = PropertyBool.create("axis_along_first");

    public BlockChainDrive() {
        super(MapColor.STONE, SoundType.WOOD);
        this.setHardness(1.5F);
        this.setDefaultState(this.getDefaultState().withProperty(PART, Part.NONE).withProperty(ALONG_FIRST, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, PART, ALONG_FIRST); }

    /** Create's getConnectionAxis */
    public static EnumFacing.Axis connectionAxis(EnumFacing.Axis axis, boolean first) {
        return first ? (axis == EnumFacing.Axis.X ? EnumFacing.Axis.Y : EnumFacing.Axis.X) : (axis == EnumFacing.Axis.Z ? EnumFacing.Axis.Y : EnumFacing.Axis.Z);
    }

    private static boolean isDrive(IBlockAccess w, BlockPos p, EnumFacing.Axis axis) {
        IBlockState s = w.getBlockState(p);
        return s.getBlock() instanceof BlockChainDrive && s.getValue(AXIS) == axis;
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        EnumFacing.Axis axis = state.getValue(AXIS);
        for (boolean first : new boolean[]{true, false}) {
            EnumFacing.Axis c = connectionAxis(axis, first);
            boolean pos1 = isDrive(world, pos.offset(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, c)), axis);
            boolean neg = isDrive(world, pos.offset(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, c)), axis);
            if (pos1 || neg)
                return state.withProperty(ALONG_FIRST, first).withProperty(PART, pos1 && neg ? Part.MIDDLE : pos1 ? Part.START : Part.END);
        }
        return state.withProperty(ALONG_FIRST, false).withProperty(PART, Part.NONE);
    }

    /** is the drive at pos chained to the one next to it on side d? (Create's areBlocksConnected, both ways) */
    public static boolean connected(IBlockAccess w, BlockPos pos, EnumFacing d) {
        IBlockState a = w.getBlockState(pos), b = w.getBlockState(pos.offset(d));
        if (!(a.getBlock() instanceof BlockChainDrive) || !(b.getBlock() instanceof BlockChainDrive)) return false;
        a = a.getActualState(w, pos);
        b = b.getActualState(w, pos.offset(d));
        if (a.getValue(AXIS) != b.getValue(AXIS)) return false;
        EnumFacing.Axis ca = connectionAxis(a.getValue(AXIS), a.getValue(ALONG_FIRST));
        if (ca != connectionAxis(b.getValue(AXIS), b.getValue(ALONG_FIRST)) || d.getAxis() != ca) return false;
        Part p = a.getValue(PART);
        return d.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? (p == Part.MIDDLE || p == Part.START) : (p == Part.MIDDLE || p == Part.END);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        super.neighborChanged(state, world, pos, block, from);
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityChainDrive) ((TileEntityChainDrive) te).neighbourChanged();
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityChainDrive(); }
}
