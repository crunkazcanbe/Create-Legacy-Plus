package nl.melonstudios.create.block.deco;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.tileentity.TileEntityShaft;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * Metal Girder Encased Shaft (Create's GirderEncasedShaftBlock, MIT, simibubi): a shaft running through a girder beam.
 * AXIS is the shaft axis (X or Z); the beam runs across it. The shaft is the normal spinning shaft renderer.
 * Breaking it drops the girder and the shaft.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public class BlockGirderEncasedShaft extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
    public static final PropertyBool TOP = BlockGirder.TOP;
    public static final PropertyBool BOTTOM = BlockGirder.BOTTOM;

    public BlockGirderEncasedShaft() {
        this("metal_girder_encased_shaft");
    }

    /** Bits 'n' Bobs weathered metal girder encased shaft */
    protected BlockGirderEncasedShaft(String name) {
        super(Material.IRON, MapColor.GRAY);
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(SoundType.METAL);
        this.setHardness(2.0F);
        this.setCreativeTab(null);
        this.disabledWrenchRotation = true;
        this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.X)
                .withProperty(TOP, false).withProperty(BOTTOM, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, TOP, BOTTOM); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(AXIS, (meta & 3) == 2 ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
    }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state.withProperty(TOP, BlockGirder.canAttachVertically(world, pos, EnumFacing.UP))
                .withProperty(BOTTOM, BlockGirder.canAttachVertically(world, pos, EnumFacing.DOWN));
    }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
        return side.getAxis() == state.getValue(AXIS);
    }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(AXIS); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityShaft(); }

    private AxisAlignedBB beam(IBlockState s) {
        return s.getValue(AXIS) == EnumFacing.Axis.X ? BlockGirder.BEAM_Z : BlockGirder.BEAM_X;
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return this.beam(state); }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox,
                                      List<AxisAlignedBB> list, @Nullable Entity entity, boolean isActualState) {
        addCollisionBoxToList(pos, entityBox, list, this.beam(state));
    }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        drops.add(new ItemStack(this.girder()));
        drops.add(new ItemStack(BlockInit.SHAFT));
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return new ItemStack(this.girder());
    }

    protected net.minecraft.block.Block girder() { return BlockInit.METAL_GIRDER; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public boolean isToolEffective(String type, IBlockState state) { return "pickaxe".equals(type); }
}
