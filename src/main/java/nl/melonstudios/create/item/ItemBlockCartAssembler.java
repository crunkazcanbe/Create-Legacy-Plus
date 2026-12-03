package nl.melonstudios.create.item;

import net.minecraft.block.BlockRailBase;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockCartAssembler;
import nl.melonstudios.create.block.redstone.BlockControllerRail;
import nl.melonstudios.create.tileentity.actor.TileEntityCartAssembler;

/**
 * Create's CartAssemblerBlockItem (MIT): the assembler is placed onto a straight, flat rail, which it swallows (and
 * remembers, so it behaves like that rail and gives it back when broken).
 */
public class ItemBlockCartAssembler extends ItemBlock {
    public ItemBlockCartAssembler(BlockCartAssembler block) { super(block); }

    @Override
    public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hitX, float hitY, float hitZ) {
        IBlockState state = world.getBlockState(pos);
        BlockCartAssembler.RailType type = BlockCartAssembler.RailType.of(state.getBlock());
        if (type == null || !(state.getBlock() instanceof BlockRailBase)) {
            if (world.isRemote) player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Place your Cart Assembler on a rail block"), true);
            return EnumActionResult.FAIL;
        }
        BlockRailBase.EnumRailDirection shape = ((BlockRailBase) state.getBlock()).getRailDirection(world, pos, state, null);
        if (shape != BlockRailBase.EnumRailDirection.NORTH_SOUTH && shape != BlockRailBase.EnumRailDirection.EAST_WEST) {
            if (world.isRemote) player.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Place your Cart Assembler on a rail block"), true);
            return EnumActionResult.FAIL;
        }
        ItemStack stack = player.getHeldItem(hand);
        if (!player.canPlayerEdit(pos, facing, stack)) return EnumActionResult.FAIL;
        if (world.isRemote) return EnumActionResult.SUCCESS;
        boolean backwards = state.getBlock() instanceof BlockControllerRail ? state.getValue(BlockControllerRail.BACKWARDS)
                : player.getHorizontalFacing().getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
        IBlockState placed = this.block.getDefaultState().withProperty(BlockCartAssembler.SHAPE, shape)
                .withProperty(BlockCartAssembler.BACKWARDS, backwards).withProperty(BlockCartAssembler.POWERED, world.isBlockPowered(pos));
        world.setBlockState(pos, placed, 3);
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TileEntityCartAssembler) ((TileEntityCartAssembler) te).setRailType(type);
        world.playSound(null, pos, this.block.getSoundType(placed, world, pos, player).getPlaceSound(), SoundCategory.BLOCKS, 1F, 0.8F);
        if (!player.capabilities.isCreativeMode) stack.shrink(1);
        return EnumActionResult.SUCCESS;
    }
}
