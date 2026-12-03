package nl.melonstudios.create.block.fluid;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.tileentity.fluid.TileEntitySmartFluidPipe;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Smart Fluid Pipe (Create's SmartFluidPipeBlock, MIT, simibubi): a straight pipe with a filter slot. Right-click with a
 * bucket / tank of a fluid to set the filter; only that fluid gets pumped through. Empty hand (or sneak) clears it.
 * Difference: Create attaches it to a face; here it is placed along the axis of the face you click.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSmartFluidPipe extends BlockAxisPipe implements ITileEntityProvider {
    public BlockSmartFluidPipe() {
        this.setCreativeTab(ItemInit.TAB_CREATE);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntitySmartFluidPipe(); }

    @Nullable
    @Override
    public FluidStack getFilter(World world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileEntitySmartFluidPipe ? ((TileEntitySmartFluidPipe) te).getFilterFluid() : null;
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand,
                                    EnumFacing facing, float hitX, float hitY, float hitZ) {
        if (hand != EnumHand.MAIN_HAND) return false;
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntitySmartFluidPipe)) return false;
        ItemStack held = player.getHeldItem(hand);
        if (held.getItem() == nl.melonstudios.create.init.ItemInit.WRENCH) return false;
        if (!world.isRemote) {
            TileEntitySmartFluidPipe pipe = (TileEntitySmartFluidPipe) te;
            pipe.filter = held.isEmpty() || player.isSneaking() ? ItemStack.EMPTY : held.copy();
            if (!pipe.filter.isEmpty()) pipe.filter.setCount(1);
            pipe.syncToClient();
            FluidStack f = pipe.getFilterFluid();
            player.sendStatusMessage(pipe.filter.isEmpty() ? new TextComponentTranslation("create.smart_fluid_pipe.cleared")
                    : f == null ? new TextComponentTranslation("create.smart_fluid_pipe.no_fluid")
                    : new TextComponentTranslation("create.smart_fluid_pipe.set", f.getLocalizedName()), true);
        }
        return true;
    }
}
