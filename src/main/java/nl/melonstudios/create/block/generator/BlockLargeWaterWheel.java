package nl.melonstudios.create.block.generator;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.tileentity.generator.TileEntityLargeWaterWheel;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Large Water Wheel (Create, art from Create): water flowing past its rim turns it - half the speed, more power */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockLargeWaterWheel extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
    public BlockLargeWaterWheel() {
        super(Material.WOOD, MapColor.WOOD);
        this.setHardness(2.0F);
        this.setSoundType(SoundType.WOOD);
    }

    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(AXIS); }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(AXIS); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityLargeWaterWheel(); }
}
