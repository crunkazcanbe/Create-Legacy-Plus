package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.tileentity.TileEntityItemVault;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Item Vault (Create): 20 slots per block; a 2x2 / 3x3 box or a 1-wide row of same-axis vaults shares one inventory. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockItemVault extends BlockRotatedPillar implements ITileEntityProvider {
    public BlockItemVault() {
        super(Material.IRON, MapColor.BLUE);
        this.setHardness(3.0F);
        this.setResistance(6.0F);
        this.setSoundType(SoundType.METAL);
    }

    /** long axis follows where you look (sneak = the face you clicked), like Create */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        EnumFacing.Axis a = placer.isSneaking() ? facing.getAxis() : placer.getHorizontalFacing().getAxis();
        if (!placer.isSneaking()) {
            EnumFacing.Axis side = null;
            for (EnumFacing f : EnumFacing.VALUES) {      // keep extending a vault you build against (end first,
                IBlockState n = world.getBlockState(pos.offset(f));   // then beside it: 2x2 / 3x3 box vaults)
                if (n.getBlock() != this) continue;
                if (n.getValue(AXIS) == f.getAxis()) { side = null; a = f.getAxis(); break; }
                if (side == null) side = n.getValue(AXIS);
            }
            if (side != null) a = side;
        }
        return this.getDefaultState().withProperty(AXIS, a);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityItemVault(); }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityItemVault) {
            TileEntityItemVault v = (TileEntityItemVault) te;
            for (int i = 0; i < v.items.getSlots(); i++) InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), v.items.getStackInSlot(i));
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) { return true; }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntityItemVault ? ItemHandlerHelper.calcRedstoneFromInventory(((TileEntityItemVault) te).whole()) : 0;
    }
}
