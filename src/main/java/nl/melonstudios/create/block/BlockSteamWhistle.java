package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.TileEntitySteamWhistle;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Steam Whistle (Create, art + sounds from Create). Put it on the side or top of a heated, water-filled Fluid Tank and
 * power it with redstone. Right-click it with another whistle to stack an extension (lower note, 2 semitones each);
 * sneak + empty hand cycles small / medium / large.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSteamWhistle extends Block implements ITileEntityProvider {
    public enum Size implements IStringSerializable {
        SMALL, MEDIUM, LARGE;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Size> SIZE = PropertyEnum.create("size", Size.class);
    public static final PropertyBool WALL = PropertyBool.create("wall"), POWERED = PropertyBool.create("powered");
    public static final int MAX_EXTENSIONS = 12;

    public BlockSteamWhistle() {
        super(Material.IRON, MapColor.GOLD);
        this.setHardness(1.5F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockHorizontal.FACING, EnumFacing.SOUTH)
                .withProperty(SIZE, Size.MEDIUM).withProperty(WALL, false).withProperty(POWERED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockHorizontal.FACING, SIZE, WALL, POWERED); }

    /** meta: facing (2 bits) | wall (1) | powered (1); size lives in the tile entity */
    @Override
    public int getMetaFromState(IBlockState s) {
        return s.getValue(BlockHorizontal.FACING).getHorizontalIndex() | (s.getValue(WALL) ? 4 : 0) | (s.getValue(POWERED) ? 8 : 0);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.getHorizontal(meta & 3))
                .withProperty(WALL, (meta & 4) != 0).withProperty(POWERED, (meta & 8) != 0);
    }

    @Override
    public IBlockState getActualState(IBlockState state, net.minecraft.world.IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntitySteamWhistle ? state.withProperty(SIZE, ((TileEntitySteamWhistle) te).size) : state;
    }

    /** FACING points at the tank (Create's convention) */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        boolean wall = face.getAxis().isHorizontal();
        EnumFacing f = wall ? face.getOpposite() : placer.getHorizontalFacing();
        return this.getDefaultState().withProperty(BlockHorizontal.FACING, f).withProperty(WALL, wall);
    }

    public static EnumFacing attached(IBlockState s) { return s.getValue(WALL) ? s.getValue(BlockHorizontal.FACING) : EnumFacing.DOWN; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntitySteamWhistle(); }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (world.isRemote) return;
        boolean p = world.isBlockPowered(pos);
        if (p != state.getValue(POWERED)) world.setBlockState(pos, state.withProperty(POWERED, p), 2);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        return extendOrCycle(world, pos, player, hand);
    }

    /** shared with the extension block: whistle in hand = grow the pipe, sneak + empty hand = next size */
    public static boolean extendOrCycle(World world, BlockPos whistle, EntityPlayer player, EnumHand hand) {
        ItemStack held = player.getHeldItem(hand);
        TileEntity te = world.getTileEntity(whistle);
        if (!(te instanceof TileEntitySteamWhistle)) return false;
        TileEntitySteamWhistle w = (TileEntitySteamWhistle) te;
        if (held.isEmpty() && player.isSneaking()) {
            if (!world.isRemote) {
                w.size = Size.values()[(w.size.ordinal() + 1) % 3];
                w.markDirty();
                IBlockState s = world.getBlockState(whistle);
                world.notifyBlockUpdate(whistle, s, s, 3);
                for (BlockPos p = whistle.up(); world.getBlockState(p).getBlock() == BlockInit.STEAM_WHISTLE_EXTENSION; p = p.up())
                    world.markBlockRangeForRenderUpdate(p, p);
                player.sendStatusMessage(new TextComponentString("Whistle: " + w.size.getName()), true);
            }
            return true;
        }
        if (held.getItem() != net.minecraft.item.Item.getItemFromBlock(BlockInit.STEAM_WHISTLE)) return false;
        BlockPos top = whistle.up();
        int n = 0;
        while (world.getBlockState(top).getBlock() == BlockInit.STEAM_WHISTLE_EXTENSION && n < MAX_EXTENSIONS) { top = top.up(); n++; }
        if (n >= MAX_EXTENSIONS || !world.isAirBlock(top)) return true;
        if (!world.isRemote) {
            world.setBlockState(top, BlockInit.STEAM_WHISTLE_EXTENSION.getDefaultState());
            if (!player.capabilities.isCreativeMode) held.shrink(1);
            world.playSound(null, top, SoundType.METAL.getPlaceSound(), net.minecraft.util.SoundCategory.BLOCKS, 1, 1);
        }
        return true;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
