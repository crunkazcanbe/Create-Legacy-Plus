package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.TileEntitySteamWhistle;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/** A pipe piece on top of a Steam Whistle; size and shape come from the whistle below. Drops a whistle. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockWhistleExtension extends Block {
    public enum Shape implements IStringSerializable {
        DOUBLE, DOUBLE_CONNECTED;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Shape> SHAPE = PropertyEnum.create("shape", Shape.class);

    public BlockWhistleExtension() {
        super(Material.IRON, MapColor.GOLD);
        this.setHardness(1.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(SHAPE, Shape.DOUBLE).withProperty(BlockSteamWhistle.SIZE, BlockSteamWhistle.Size.MEDIUM));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SHAPE, BlockSteamWhistle.SIZE); }

    @Override
    public int getMetaFromState(IBlockState s) { return 0; }

    public static BlockPos whistleBelow(IBlockAccess w, BlockPos pos) {
        BlockPos p = pos.down();
        while (w.getBlockState(p).getBlock() == BlockInit.STEAM_WHISTLE_EXTENSION) p = p.down();
        return p;
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        BlockSteamWhistle.Size size = BlockSteamWhistle.Size.MEDIUM;
        net.minecraft.tileentity.TileEntity te = world.getTileEntity(whistleBelow(world, pos));
        if (te instanceof TileEntitySteamWhistle) size = ((TileEntitySteamWhistle) te).size;
        boolean top = world.getBlockState(pos.up()).getBlock() != this;
        return state.withProperty(BlockSteamWhistle.SIZE, size).withProperty(SHAPE, top ? Shape.DOUBLE : Shape.DOUBLE_CONNECTED);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        BlockPos w = whistleBelow(world, pos);
        return world.getBlockState(w).getBlock() == BlockInit.STEAM_WHISTLE && BlockSteamWhistle.extendOrCycle(world, w, player, hand);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (world.getBlockState(pos.down()).getBlock() != this && world.getBlockState(pos.down()).getBlock() != BlockInit.STEAM_WHISTLE) {
            world.destroyBlock(pos, true);
        }
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Item.getItemFromBlock(BlockInit.STEAM_WHISTLE); }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) { return new ItemStack(BlockInit.STEAM_WHISTLE); }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return new AxisAlignedBB(0.25, 0, 0.25, 0.75, 1, 0.75); }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
