package nl.melonstudios.create.block.generator;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tileentity.generator.TileEntitySteamEngine;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Steam Engine (Pride addition, art + rules from Create). Sits on a Fluid Tank (the boiler); FACING points away
 * from the tank. Powers a shaft placed 2 blocks in front of it, across the facing axis.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSteamEngine extends BlockKineticDirectionalBase implements ITileEntityProvider {
    public BlockSteamEngine() {
        super(Material.IRON, MapColor.ADOBE);
        this.setHardness(2.0F);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntitySteamEngine(); }

    /** always faces away from the clicked surface (stick it onto the tank) */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(FACING, facing);
    }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) {
        EnumFacing f = state.getValue(FACING);
        return f.getAxis() == EnumFacing.Axis.Y ? EnumFacing.Axis.X : f.rotateY().getAxis();
    }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return false; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public boolean isToolEffective(String type, IBlockState state) { return "pickaxe".equals(type); }
}
