package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityNixieTube;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Nixie Tube (Create, art from Create): two glowing digits. Shows the redstone signal it gets; right-click with a
 * named name tag to write text across a row of tubes (2 letters each); sneak + empty hand clears it.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockNixieTube extends Block implements ITileEntityProvider {
    public BlockNixieTube() {
        super(Material.GLASS, MapColor.ADOBE);
        this.setHardness(0.5F);
        this.setSoundType(SoundType.GLASS);
        this.setLightLevel(0.35F);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockHorizontal.FACING, EnumFacing.SOUTH));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockHorizontal.FACING); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(BlockHorizontal.FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.getHorizontal(meta)); }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        for (EnumFacing f : EnumFacing.HORIZONTALS) {       // join a row you build next to
            IBlockState n = world.getBlockState(pos.offset(f));
            if (n.getBlock() == this && n.getValue(BlockHorizontal.FACING).getAxis() == f.getAxis()) return n;
        }
        return this.getDefaultState().withProperty(BlockHorizontal.FACING, placer.getHorizontalFacing().rotateY());
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityNixieTube(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        ItemStack held = player.getHeldItem(hand);
        boolean tag = held.getItem() == Items.NAME_TAG && held.hasDisplayName();
        boolean clear = held.isEmpty() && player.isSneaking();
        net.minecraft.item.EnumDyeColor dye = nl.melonstudios.create.bitsnbobs.Lights.dyeOf(held);
        if (dye != null) {
            if (!world.isRemote) TileEntityNixieTube.dyeRow(world, pos, dye.getMetadata() + 1);
            return true;
        }
        if (!tag && !clear) return false;
        if (!world.isRemote) TileEntityNixieTube.writeRow(world, pos, clear ? null : held.getDisplayName());
        return true;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        return state.getValue(BlockHorizontal.FACING).getAxis() == EnumFacing.Axis.X
                ? new AxisAlignedBB(1 / 16.0, 0, 5 / 16.0, 15 / 16.0, 12 / 16.0, 11 / 16.0)
                : new AxisAlignedBB(5 / 16.0, 0, 1 / 16.0, 11 / 16.0, 12 / 16.0, 15 / 16.0);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.TRANSLUCENT; }
}
