package nl.melonstudios.create.block.fluid;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;

/** Never placed: only gives a TESR a baked model to draw (the fluid valve handle), picked by AXIS. */
public class BlockModelOnly extends Block {
    public static final PropertyEnum<EnumFacing.Axis> AXIS = BlockStateProperties.AXIS;

    public BlockModelOnly() {
        super(Material.IRON);
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(AXIS).ordinal(); }

    @Override
    @SuppressWarnings("deprecation")
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, meta & 3)]);
    }
}
