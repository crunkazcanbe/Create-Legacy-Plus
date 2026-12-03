package nl.melonstudios.create.block.train;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.train.TileEntityTrainStation;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/** Train Station (Create, art from Create): beside the track. Right-click = assemble / disassemble; redstone holds trains. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockTrainStation extends Block implements ITileEntityProvider {
    public BlockTrainStation() {
        super(Material.IRON, MapColor.GRAY);
        this.setHardness(2.0F);
        this.setSoundType(SoundType.METAL);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityTrainStation(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        net.minecraft.item.ItemStack held = player.getHeldItem(hand);
        if (held.getItem() instanceof nl.melonstudios.create.item.ItemSchedule) {             // Create's Train Schedule
            if (!world.isRemote) {
                java.util.List<String> stops = nl.melonstudios.create.item.ItemSchedule.stops(held);
                if (stops.isEmpty()) { player.sendStatusMessage(new net.minecraft.util.text.TextComponentString("This schedule is empty: right-click it to write the stops"), true); return true; }
                boolean done = false;
                for (nl.melonstudios.create.entity.EntityContraptionTrain t : world.getEntitiesWithinAABB(nl.melonstudios.create.entity.EntityContraptionTrain.class, new net.minecraft.util.math.AxisAlignedBB(pos).grow(24)))
                    if (t.isStoppedAt(pos)) { t.setSchedule(stops); done = true; break; }
                player.sendStatusMessage(new net.minecraft.util.text.TextComponentString(done ? "Schedule set: " + String.join(" > ", stops) : "No train standing at this station"), true);
            }
            return true;
        }
        if (!held.isEmpty()) return false;
        TileEntity te = world.getTileEntity(pos);
        if (!world.isRemote && te instanceof TileEntityTrainStation) ((TileEntityTrainStation) te).use(player);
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
