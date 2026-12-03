package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.tileentity.TileEntityPlacard;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Placard (Create, art from Create): shows one item. Right-click with the same item to send a short redstone
 * pulse (Create's confirm ding), a different item gets the deny boop. Hit it to take the item back.
 * Attaches like the analog lever (floor / wall / ceiling).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockPlacard extends BlockAnalogLever {
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (player.isSneaking()) return false;
        TileEntity te = world.getTileEntity(pos);
        if (world.isRemote || !(te instanceof TileEntityPlacard)) return true;
        TileEntityPlacard p = (TileEntityPlacard) te;
        ItemStack inHand = player.getHeldItem(hand);
        if (inHand.isEmpty() || !p.held.isEmpty()) {
            if (p.held.isEmpty() || inHand.isEmpty() || p.poweredTicks > 0) return true;
            if (!ItemStack.areItemsEqual(inHand, p.held) || !ItemStack.areItemStackTagsEqual(inHand, p.held)) {
                world.playSound(null, pos, SoundEvents.BLOCK_NOTE_BASS, SoundCategory.PLAYERS, 1F, 0.5F);
                return true;
            }
            world.playSound(null, pos, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.PLAYERS, 0.5F, 0.8F);
            p.pulse();
            return true;
        }
        world.playSound(null, pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 1F, 1F);
        ItemStack one = inHand.copy(); one.setCount(1);
        p.held = one;
        p.sync();
        if (!player.capabilities.isCreativeMode) inHand.shrink(1);
        return true;
    }

    /** hitting it takes the item back */
    @Override
    public void onBlockClicked(World world, BlockPos pos, EntityPlayer player) {
        TileEntity te = world.getTileEntity(pos);
        if (world.isRemote || !(te instanceof TileEntityPlacard) || ((TileEntityPlacard) te).held.isEmpty()) return;
        TileEntityPlacard p = (TileEntityPlacard) te;
        if (!player.inventory.addItemStackToInventory(p.held)) player.dropItem(p.held, false);
        world.playSound(null, pos, SoundEvents.ENTITY_ITEMFRAME_REMOVE_ITEM, SoundCategory.BLOCKS, 1F, 1F);
        p.held = ItemStack.EMPTY;
        p.sync();
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityPlacard && !((TileEntityPlacard) te).held.isEmpty())
            InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), ((TileEntityPlacard) te).held);
        super.breakBlock(world, pos, state);
    }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TileEntityPlacard(); }
}
