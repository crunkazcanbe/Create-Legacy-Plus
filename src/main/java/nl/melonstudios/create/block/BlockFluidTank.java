package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityFluidTank;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Fluid Tank (Pride addition, art from Create). Tanks stacked on top of each other look and act as one tall tank:
 * fluid fills from the bottom block up and drains from the top. 8 buckets per block. Buckets/containers work on it.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockFluidTank extends Block implements ITileEntityProvider {
    public enum Shape implements IStringSerializable {
        SINGLE, BOTTOM, MIDDLE, TOP;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Shape> SHAPE = PropertyEnum.create("shape", Shape.class);

    public BlockFluidTank() {
        super(Material.IRON, MapColor.ADOBE);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(SHAPE, Shape.SINGLE));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SHAPE); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        boolean up = world.getBlockState(pos.up()).getBlock() == this, down = world.getBlockState(pos.down()).getBlock() == this;
        return state.withProperty(SHAPE, up && down ? Shape.MIDDLE : up ? Shape.BOTTOM : down ? Shape.TOP : Shape.SINGLE);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityFluidTank(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing,
                                    float hitX, float hitY, float hitZ) {
        if (player.getHeldItem(hand).isEmpty()) return false;
        return FluidUtil.interactWithFluidHandler(player, hand, world, pos, facing);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) { return true; }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityFluidTank ? ((TileEntityFluidTank) te).comparator() : 0;
    }
}
