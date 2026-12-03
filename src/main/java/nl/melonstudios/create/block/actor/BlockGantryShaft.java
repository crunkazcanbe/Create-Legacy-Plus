package nl.melonstudios.create.block.actor;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tileentity.actor.TileEntityGantryShaft;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Gantry Shaft (Create, art from Create): a line of these turns like a shaft; a Gantry Carriage on its side rides
 * along it while it turns. Redstone power holds carriages still. Part (start/middle/end/single) comes from the line.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockGantryShaft extends BlockKineticDirectionalBase implements ITileEntityProvider {
    public enum Part implements IStringSerializable {
        START, MIDDLE, END, SINGLE;
        @Override public String getName() { return this.name().toLowerCase(); }
    }
    public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    public BlockGantryShaft() {
        super(Material.IRON, MapColor.STONE);
        this.setHardness(2.0F);
        this.setDefaultState(this.getDefaultState().withProperty(PART, Part.SINGLE).withProperty(POWERED, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, PART, POWERED); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(POWERED) ? 8 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]).withProperty(POWERED, (meta & 8) != 0);
    }

    /** like Create: points the way you look, and lines up with a gantry shaft you click on */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        IBlockState on = world.getBlockState(pos.offset(facing.getOpposite()));
        if (on.getBlock() == this && on.getValue(FACING).getAxis() == facing.getAxis()) return this.getDefaultState().withProperty(FACING, on.getValue(FACING));
        return this.getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(pos, placer).getOpposite());
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        EnumFacing f = state.getValue(FACING);
        IBlockState a = world.getBlockState(pos.offset(f)), b = world.getBlockState(pos.offset(f.getOpposite()));
        boolean ahead = a.getBlock() == this && a.getValue(FACING) == f, behind = b.getBlock() == this && b.getValue(FACING) == f;
        return state.withProperty(PART, ahead && behind ? Part.MIDDLE : ahead ? Part.START : behind ? Part.END : Part.SINGLE);
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        super.neighborChanged(state, world, pos, block, from);
        boolean p = world.isBlockPowered(pos);
        if (p != state.getValue(POWERED)) world.setBlockState(pos, state.withProperty(POWERED, p), 2);
    }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(FACING).getAxis(); }

    /** drawn turning by its renderer */
    @Override
    public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        switch (state.getValue(FACING).getAxis()) {
            case X: return new AxisAlignedBB(0, 4 / 16D, 4 / 16D, 1, 12 / 16D, 12 / 16D);
            case Y: return new AxisAlignedBB(4 / 16D, 0, 4 / 16D, 12 / 16D, 1, 12 / 16D);
            default: return new AxisAlignedBB(4 / 16D, 4 / 16D, 0, 12 / 16D, 12 / 16D, 1);
        }
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityGantryShaft(); }
}
