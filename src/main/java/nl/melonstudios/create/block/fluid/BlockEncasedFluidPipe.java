package nl.melonstudios.create.block.fluid;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockCasing;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.fluid.TileEntityEncasedFluidPipe;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Encased Fluid Pipe (Create's EncasedPipeBlock, MIT, simibubi): a fluid pipe inside copper casing. It keeps the
 * connections the pipe had when it was encased; wrench a face to open / close it. Sneak-wrench takes the casing off.
 * The open faces live in the tile entity (six bits do not fit the meta).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public class BlockEncasedFluidPipe extends Block implements IPipe, ITileEntityProvider, IWrenchable {
    public static final PropertyBool[] OPEN = new PropertyBool[6];
    static {
        for (EnumFacing f : EnumFacing.VALUES) OPEN[f.getIndex()] = PropertyBool.create(f.getName());
    }

    public BlockEncasedFluidPipe() {
        super(Material.IRON, MapColor.ADOBE);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.METAL);
        this.setHarvestLevel("pickaxe", 0);
        IBlockState s = this.blockState.getBaseState();
        for (PropertyBool p : OPEN) s = s.withProperty(p, false);
        this.setDefaultState(s);
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, (IProperty<?>[]) OPEN); }

    @Override
    public int getMetaFromState(IBlockState state) { return 0; }

    public static int getMask(IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityEncasedFluidPipe ? ((TileEntityEncasedFluidPipe) te).mask : 0;
    }

    public static void setMask(World world, BlockPos pos, int mask) {
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityEncasedFluidPipe)) return;
        ((TileEntityEncasedFluidPipe) te).mask = mask;
        ((TileEntityEncasedFluidPipe) te).syncToClient();
        world.notifyNeighborsOfStateChange(pos, world.getBlockState(pos).getBlock(), false);
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        int mask = getMask(world, pos);
        for (EnumFacing f : EnumFacing.VALUES) state = state.withProperty(OPEN[f.getIndex()], (mask >> f.getIndex() & 1) != 0);
        return state;
    }

    @Override
    public boolean connectsTowards(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) {
        return (getMask(world, pos) >> side.getIndex() & 1) != 0;
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityEncasedFluidPipe(); }

    /** Create's FluidPipeBlock toggle: wrench a face to open / close it */
    @Override
    public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) {
        if (!world.isRemote) setMask(world, pos, getMask(world, pos) ^ (1 << side.getIndex()));
        return true;
    }

    @Override
    public boolean onSneakWrenched(World world, BlockPos pos, IBlockState state, EntityPlayer player) {
        if (!world.isRemote) {
            world.playEvent(2001, pos, Block.getStateId(state));
            world.setBlockState(pos, BlockInit.FLUID_PIPE.getDefaultState(), 3);
        }
        return true;
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Item.getItemFromBlock(BlockInit.FLUID_PIPE); }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        if (target != null && target.sideHit != null && connectsTowards(world, pos, state, target.sideHit))
            return new ItemStack(BlockInit.FLUID_PIPE);
        return new ItemStack(BlockInit.CASING, 1, BlockCasing.Variant.COPPER.getID());
    }
}
