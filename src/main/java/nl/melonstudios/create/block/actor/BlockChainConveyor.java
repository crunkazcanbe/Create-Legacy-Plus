package nl.melonstudios.create.block.actor;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.item.ItemPackage;
import nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Chain Conveyor (Create 6, art from Create). Shafts in from above/below. Right-click two conveyors with iron nuggets
 * to string a chain (1 nugget per 2 blocks, max 32 blocks); chained conveyors share rotation and carry packages.
 * Right-click with a package to hang it on the wheel.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockChainConveyor extends BlockKineticBase implements ITileEntityProvider {
    private static final Map<UUID, BlockPos> PENDING = new HashMap<>();
    /** client copy of this player's pending first conveyor (drives the connection preview) */
    @Nullable public static BlockPos clientFirst;

    public BlockChainConveyor() { super(Material.IRON, MapColor.STONE); this.setHardness(2.0F); }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityChainConveyor(); }

    @Override
    public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == EnumFacing.Axis.Y; }

    @Override
    public EnumFacing.Axis getRotationAxis(IBlockState state) { return EnumFacing.Axis.Y; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        ItemStack held = player.getHeldItem(hand);
        TileEntity te = world.getTileEntity(pos);
        if (!(te instanceof TileEntityChainConveyor)) return false;
        TileEntityChainConveyor here = (TileEntityChainConveyor) te;
        if (held.getItem() instanceof ItemPackage) {
            if (!world.isRemote && here.hangPackage(held.copy())) { if (!player.capabilities.isCreativeMode) held.shrink(1); }
            return true;
        }
        if (held.getItem() == nl.melonstudios.create.init.ItemInit.WRENCH && !player.isSneaking()) {   // Create 6: ride the chain
            nl.melonstudios.create.event.ChainRiding.start(player, pos);
            return true;
        }
        if (held.getItem() == net.minecraft.item.Item.getItemFromBlock(nl.melonstudios.create.init.BlockInit.FROGPORT)) {
            // Create 6: click the chain with the frogport to choose where it will catch, then place it nearby
            if (!held.hasTagCompound()) held.setTagCompound(new net.minecraft.nbt.NBTTagCompound());
            held.getTagCompound().setLong("FrogTarget", pos.toLong());
            if (!world.isRemote) player.sendStatusMessage(new TextComponentString("\u00a7aChain selected - now place the Frogport within "
                    + nl.melonstudios.create.tileentity.TileEntityFrogport.REACH + " blocks"), true);
            return true;
        }
        if (held.getItem() != Items.IRON_NUGGET) return false;
        if (world.isRemote) {
            clientFirst = clientFirst == null || clientFirst.equals(pos) ? pos : null;
            return true;
        }
        BlockPos first = PENDING.remove(player.getUniqueID());
        if (first == null || first.equals(pos)) {
            PENDING.put(player.getUniqueID(), pos);
            player.sendStatusMessage(new TextComponentString("Chain started - right-click another chain conveyor"), true);
            return true;
        }
        TileEntity other = world.getTileEntity(first);
        String err = !(other instanceof TileEntityChainConveyor) ? "The first conveyor is gone"
                : first.distanceSq(pos) > TileEntityChainConveyor.MAX_LENGTH * TileEntityChainConveyor.MAX_LENGTH ? "Too far (max " + TileEntityChainConveyor.MAX_LENGTH + " blocks)"
                : Math.abs(first.getY() - pos.getY()) * 2 > Math.sqrt(first.distanceSq(pos)) ? "Too steep"
                : here.links.size() >= 4 || ((TileEntityChainConveyor) other).links.size() >= 4 ? "A conveyor can only take 4 chains" : null;
        int cost = Math.max(1, (int) Math.ceil(Math.sqrt(first.distanceSq(pos)) / 2));
        if (err == null && !player.capabilities.isCreativeMode && held.getCount() < cost) err = "Needs " + cost + " iron nuggets";
        if (err != null) { player.sendStatusMessage(new TextComponentString(err), true); return true; }
        if (here.link(first) && ((TileEntityChainConveyor) other).link(pos)) {
            if (!player.capabilities.isCreativeMode) held.shrink(cost);
            player.sendStatusMessage(new TextComponentString("Chained!"), true);
        }
        return true;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityChainConveyor) ((TileEntityChainConveyor) te).unlinkAll();
        super.breakBlock(world, pos, state);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
