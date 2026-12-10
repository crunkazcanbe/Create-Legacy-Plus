package nl.melonstudios.create.block.funnel;

import com.melonstudios.melonlib.misc.AABB;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.state.EnumFunnelState;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.funnel.TileEntityFunnelBase;
import nl.melonstudios.create.tileentity.funnel.TileEntityFunnelVertical;
import nl.melonstudios.create.tileentity.funnel.TileEntityFunnelVerticalAdvanced;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Create's funnel on the floor (FACING up: on top of an inventory, takes in items dropped on it / spits items out on
 * top) or under a block (FACING down: feeds the inventory above from items below / drops items out underneath).
 * Same meta layout as the wall funnel (bit 0 facing, bit 2 state, bit 3 powered) so the wall funnel TE logic reads it.
 */
@SuppressWarnings("deprecation")
public class BlockFunnelVertical extends BlockFunnelBase implements IWrenchable {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.VERTICAL);
    public static final PropertyEnum<EnumFunnelState> FUNNEL_STATE = EnumFunnelState.STATE_PROPERTY;
    private static final AxisAlignedBB UP_BOX = AABB.create(0, 0, 0, 16, 10, 16), DOWN_BOX = AABB.create(0, 6, 0, 16, 16, 16);

    public BlockFunnelVertical(String set, boolean advanced) {
        super(set, advanced);
    }

    @Override
    protected void addStateProperties(List<IProperty<?>> properties) {
        super.addStateProperties(properties);
        properties.add(FACING);
        properties.add(FUNNEL_STATE);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return state.getValue(FACING) == EnumFacing.UP ? UP_BOX : DOWN_BOX;
    }

    @Nullable
    @Override
    public TileEntityFunnelBase createNewTileEntity(World worldIn, int meta) {
        return this.isAdvanced ? new TileEntityFunnelVerticalAdvanced() : new TileEntityFunnelVertical();
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState()
                .withProperty(FACING, (meta & 1) != 0 ? EnumFacing.DOWN : EnumFacing.UP)
                .withProperty(FUNNEL_STATE, (meta & 0b0100) != 0 ? EnumFunnelState.EXTRACTING : EnumFunnelState.INSERTING)
                .withProperty(POWERED, (meta & 0b1000) != 0);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return (state.getValue(FACING) == EnumFacing.DOWN ? 1 : 0) | (state.getValue(FUNNEL_STATE).getId() << 2) | (state.getValue(POWERED) ? 0b1000 : 0);
    }

    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        world.setBlockState(pos, state.cycleProperty(FUNNEL_STATE));
        return true;
    }
}
