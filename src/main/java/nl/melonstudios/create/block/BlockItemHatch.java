package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Item Hatch (Create, art from Create): sits on a vault/chest. Right-click puts the stack in your hand into it,
 * sneak + right-click puts your whole backpack (not the hotbar) in. Pops open for a moment when it takes items.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockItemHatch extends Block {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyBool OPEN = PropertyBool.create("open");

    public BlockItemHatch() {
        super(Material.IRON);
        this.setHardness(2.0F);
        this.setSoundType(SoundType.METAL);
        this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(OPEN, false));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, OPEN); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex() | (s.getValue(OPEN) ? 4 : 0); }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)).withProperty(OPEN, (meta & 4) != 0);
    }

    /** faces into the block it was put on */
    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, net.minecraft.entity.EntityLivingBase placer) {
        EnumFacing f = side.getAxis().isHorizontal() ? side.getOpposite() : placer.getHorizontalFacing();
        return this.getDefaultState().withProperty(FACING, f);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (world.isRemote || player instanceof FakePlayer) return true;
        TileEntity te = world.getTileEntity(pos.offset(state.getValue(FACING)));
        if (te == null || !te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, state.getValue(FACING).getOpposite())) return false;
        IItemHandler inv = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, state.getValue(FACING).getOpposite());
        if (inv == null) return false;
        boolean inHand = !player.isSneaking();
        boolean any = false;
        for (int i = 0; i < player.inventory.mainInventory.size(); i++) {
            boolean hotbar = i < 9;
            if (hotbar != inHand) continue;
            if (inHand && i != player.inventory.currentItem) continue;
            ItemStack item = player.inventory.mainInventory.get(i);
            if (item.isEmpty()) continue;
            ItemStack rest = ItemHandlerHelper.insertItemStacked(inv, item.copy(), false);
            if (rest.getCount() == item.getCount()) continue;
            player.inventory.mainInventory.set(i, rest);
            any = true;
        }
        if (!any) return true;
        player.inventory.markDirty();
        world.playSound(null, pos, SoundEvents.BLOCK_CHEST_OPEN, SoundCategory.BLOCKS, 0.25F, 1.4F);
        world.playSound(null, pos, SoundEvents.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 0.75F, 1.15F);
        world.setBlockState(pos, state.withProperty(OPEN, true), 3);
        world.scheduleUpdate(pos, this, 10);
        return true;
    }

    @Override
    public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
        if (state.getValue(OPEN)) world.setBlockState(pos, state.withProperty(OPEN, false), 3);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        switch (state.getValue(FACING)) {
            case NORTH: return new AxisAlignedBB(2 / 16D, 2 / 16D, 0, 14 / 16D, 14 / 16D, 4 / 16D);
            case SOUTH: return new AxisAlignedBB(2 / 16D, 2 / 16D, 12 / 16D, 14 / 16D, 14 / 16D, 1);
            case WEST: return new AxisAlignedBB(0, 2 / 16D, 2 / 16D, 4 / 16D, 14 / 16D, 14 / 16D);
            default: return new AxisAlignedBB(12 / 16D, 2 / 16D, 2 / 16D, 1, 14 / 16D, 14 / 16D);
        }
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
}
