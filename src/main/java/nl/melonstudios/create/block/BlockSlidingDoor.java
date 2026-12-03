package nl.melonstudios.create.block;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Sliding Door (Create, art from Create): a door that slides sideways into its frame instead of swinging.
 * Vanilla door logic (two halves, click, redstone); the open models are the panel slid along its width.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockSlidingDoor extends BlockDoor {
    private Item item;

    public BlockSlidingDoor() {
        super(Material.IRON);
        this.setHardness(3.0F);
        this.setSoundType(SoundType.METAL);
    }

    public void setItem(Item item) { this.item = item; }

    public Item getDoorItem() { return this.item; }

    /** click to open like a wooden door (Create's sliding doors are hand-operated too) */
    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, net.minecraft.util.EnumHand hand, net.minecraft.util.EnumFacing facing, float hx, float hy, float hz) {
        BlockPos lower = state.getValue(HALF) == EnumDoorHalf.LOWER ? pos : pos.down();
        IBlockState l = pos.equals(lower) ? state : world.getBlockState(lower);
        if (l.getBlock() != this) return false;
        IBlockState next = l.cycleProperty(OPEN);
        world.setBlockState(lower, next, 10);
        world.markBlockRangeForRenderUpdate(lower, pos);
        world.playSound(null, pos, next.getValue(OPEN) ? net.minecraft.init.SoundEvents.BLOCK_IRON_DOOR_OPEN : net.minecraft.init.SoundEvents.BLOCK_IRON_DOOR_CLOSE,
                net.minecraft.util.SoundCategory.BLOCKS, 0.7F, 1.4F);
        return true;
    }

    /** an open sliding door is out of the way entirely */
    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
        IBlockState actual = state.getActualState(source, pos);
        return actual.getValue(OPEN) ? new AxisAlignedBB(0, 0, 0, 0, 0, 0) : super.getBoundingBox(state.withProperty(OPEN, false), source, pos);
    }

    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        IBlockState actual = state.getActualState(world, pos);
        return actual.getValue(OPEN) ? NULL_AABB : super.getBoundingBox(state.withProperty(OPEN, false), world, pos);
    }

    @Override
    public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, net.minecraft.util.math.Vec3d start, net.minecraft.util.math.Vec3d end) {
        IBlockState actual = state.getActualState(world, pos);
        return this.rayTrace(pos, start, end, super.getBoundingBox(actual.withProperty(OPEN, false), world, pos));
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) {
        return state.getValue(HALF) == EnumDoorHalf.UPPER ? net.minecraft.init.Items.AIR : this.item;
    }

    @Override
    public ItemStack getItem(World world, BlockPos pos, IBlockState state) { return new ItemStack(this.item); }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
}
