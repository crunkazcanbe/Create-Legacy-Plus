package nl.melonstudios.create.block.actor;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.tileentity.actor.TileEntityMechanicalArm;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Mechanical Arm (Pride addition, art + reach math from Create). Before placing it, right-click chests/depots with
 * the arm in hand: 1st click = input (blue), 2nd = output (yellow), 3rd = remove. Takes rotation from below.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockMechanicalArm extends BlockKineticBase implements ITileEntityProvider, nl.melonstudios.create.util.interfaces.ICogwheel {
    private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 6 / 16.0, 1);

    public BlockMechanicalArm(Material material, MapColor color) {
        super(material, color);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) {
        return new TileEntityMechanicalArm();
    }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
        return false;   // Create ArmBlock: driven through its base cogwheel only
    }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) {
        return EnumFacing.Axis.Y;
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        super.onBlockPlacedBy(world, pos, state, placer, stack);
        NBTTagCompound tag = stack.getTagCompound();
        TileEntity te = world.getTileEntity(pos);
        if (tag != null && tag.hasKey("ArmPoints") && te instanceof TileEntityMechanicalArm)
            ((TileEntityMechanicalArm) te).loadPoints(tag.getTagList("ArmPoints", 10), pos);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return BOX; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public boolean isToolEffective(String type, IBlockState state) { return "pickaxe".equals(type) || "axe".equals(type); }
}
