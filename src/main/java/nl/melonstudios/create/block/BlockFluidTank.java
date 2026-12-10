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
    /** Create's FluidTankBlock.Shape: which window (if any) this block of the tank shows */
    public enum Shape implements IStringSerializable {
        PLAIN, WINDOW, WINDOW_NW, WINDOW_SW, WINDOW_NE, WINDOW_SE;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Shape> SHAPE = PropertyEnum.create("shape", Shape.class);
    public static final net.minecraft.block.properties.PropertyBool TOP = net.minecraft.block.properties.PropertyBool.create("top"),
            BOTTOM = net.minecraft.block.properties.PropertyBool.create("bottom");

    public BlockFluidTank() {
        super(Material.IRON, MapColor.ADOBE);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(SHAPE, Shape.WINDOW).withProperty(TOP, true).withProperty(BOTTOM, true));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SHAPE, TOP, BOTTOM); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    /** Create's FluidTankBlockEntity.setWindows: 1 wide = windows all round, 2x2 = a corner window per block, 3x3 = windows on the edge middles */
    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        int[] sq = nl.melonstudios.create.tileentity.TileEntityFluidTank.square(world, pos);
        int ox = pos.getX() - sq[1], oz = pos.getZ() - sq[2];
        Shape shape = Shape.PLAIN;
        if (sq[0] == 1) shape = Shape.WINDOW;
        else if (sq[0] == 2) shape = ox == 0 ? oz == 0 ? Shape.WINDOW_NW : Shape.WINDOW_SW : oz == 0 ? Shape.WINDOW_NE : Shape.WINDOW_SE;
        else if (Math.abs(ox - oz) == 1) shape = Shape.WINDOW;
        boolean top = !this.sameTank(world, pos.up(), sq), bottom = !this.sameTank(world, pos.down(), sq);
        return state.withProperty(SHAPE, shape).withProperty(TOP, top).withProperty(BOTTOM, bottom);
    }

    private boolean sameTank(IBlockAccess world, BlockPos p, int[] sq) {
        if (world.getBlockState(p).getBlock() != this) return false;
        int[] o = nl.melonstudios.create.tileentity.TileEntityFluidTank.square(world, p);
        return o[0] == sq[0] && o[1] == sq[1] && o[2] == sq[2];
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
