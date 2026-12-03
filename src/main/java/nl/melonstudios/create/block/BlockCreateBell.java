package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityCreateBell;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Peculiar Bell / Haunted Bell (Create, art + sound from Create). Hangs from floor, ceiling or wall(s); click it or
 * give it a redstone pulse to ring. The Haunted Bell's ring sends out a pulse that marks every dark spot where
 * monsters could spawn with a soul flame.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockCreateBell extends Block implements ITileEntityProvider {
    public enum Attachment implements IStringSerializable {
        FLOOR, CEILING, SINGLE_WALL, DOUBLE_WALL;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Attachment> ATTACHMENT = PropertyEnum.create("attachment", Attachment.class);
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public final boolean haunted;

    public BlockCreateBell(boolean haunted) {
        super(Material.IRON);
        this.haunted = haunted;
        this.setHardness(1.0F);
        this.setSoundType(SoundType.ANVIL);
        if (haunted) this.setLightLevel(0.3F);
        this.setDefaultState(this.blockState.getBaseState().withProperty(ATTACHMENT, Attachment.FLOOR).withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, ATTACHMENT, FACING); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(ATTACHMENT).ordinal() * 4 + s.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(ATTACHMENT, Attachment.values()[(meta >> 2) & 3]).withProperty(FACING, EnumFacing.getHorizontal(meta & 3));
    }

    /** like the 1.14 bell: floor/ceiling face you, on a wall it hangs out from it (double if there is a wall behind too) */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer) {
        if (side == EnumFacing.UP) return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        if (side == EnumFacing.DOWN) return this.getDefaultState().withProperty(ATTACHMENT, Attachment.CEILING).withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        BlockPos other = pos.offset(side);
        boolean both = world.getBlockState(other).getBlockFaceShape(world, other, side.getOpposite()) == BlockFaceShape.SOLID;
        return this.getDefaultState().withProperty(ATTACHMENT, both ? Attachment.DOUBLE_WALL : Attachment.SINGLE_WALL).withProperty(FACING, side);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (hand != EnumHand.MAIN_HAND) return true;
        TileEntity te = world.getTileEntity(pos);
        if (!world.isRemote && te instanceof TileEntityCreateBell) ((TileEntityCreateBell) te).ring(side);
        return true;
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (world.isRemote) return;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityCreateBell) ((TileEntityCreateBell) te).redstone(world.isBlockPowered(pos));
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityCreateBell(); }
}
