package nl.melonstudios.create.block.deco;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.ItemInit;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/**
 * Andesite / brass / copper scaffolding (Create's MetalScaffoldingBlock + vanilla 1.14 scaffolding, MIT / ported by hand):
 * stand on top, walk into it from the side, climb it like a ladder (hold jump to go up), sneak to sink down through it.
 * Unlike wooden scaffolding it never needs support and never falls. Placing scaffolding against scaffolding extends the
 * column upwards (clicked a side) or the platform outwards up to 7 blocks (clicked the top), like vanilla's item.
 * The climbing input lives in event/ScaffoldingClimb(Client).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public class BlockMetalScaffolding extends Block {
    private static final AxisAlignedBB TOP = new AxisAlignedBB(0, 14 / 16.0, 0, 1, 1, 1);

    public BlockMetalScaffolding(String name, MapColor color) {
        super(Material.IRON, color);
        this.setRegistryName(name);
        this.setUnlocalizedName("create." + name);
        this.setSoundType(SoundType.METAL);
        this.setHardness(2.0F);
        this.setResistance(6.0F);
        this.setHarvestLevel("pickaxe", 0);
        this.setCreativeTab(ItemInit.TAB_CREATE_DECORATIONS);
    }

    /** solid only for things standing above it that are not sneaking (vanilla ScaffoldingBlock#getCollisionShape) */
    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB entityBox,
                                      List<AxisAlignedBB> list, @Nullable Entity entity, boolean isActualState) {
        if (entity == null || (!entity.isSneaking() && entity.getEntityBoundingBox().minY >= pos.getY() + 1 - 1.0E-4))
            addCollisionBoxToList(pos, entityBox, list, TOP);
    }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return TOP; }

    @Override
    public boolean isLadder(IBlockState state, IBlockAccess world, BlockPos pos, EntityLivingBase entity) {
        return !entity.isSneaking();
    }

    @Override
    public boolean isPassable(IBlockAccess world, BlockPos pos) { return true; }

    @Override
    public boolean causesSuffocation(IBlockState state) { return false; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public boolean isSideSolid(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return side == EnumFacing.UP; }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    @SideOnly(Side.CLIENT)
    public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) {
        return world.getBlockState(pos.offset(side)).getBlock() != this && super.shouldSideBeRendered(state, world, pos, side);
    }

    /** vanilla ScaffoldingBlockItem: clicking scaffolding extends it instead of placing next to the clicked face */
    public static class ItemScaffolding extends ItemBlock {
        public ItemScaffolding(Block block) { super(block); }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing,
                                          float hitX, float hitY, float hitZ) {
            if (player.isSneaking() || !(world.getBlockState(pos).getBlock() instanceof BlockMetalScaffolding))
                return super.onItemUse(player, world, pos, hand, facing, hitX, hitY, hitZ);
            EnumFacing dir = facing == EnumFacing.UP ? player.getHorizontalFacing() : EnumFacing.UP;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(pos);
            int horizontal = 0;
            while (true) {
                p.move(dir);
                if (dir.getAxis().isHorizontal() && ++horizontal > 7) return EnumActionResult.FAIL;
                if (p.getY() >= world.getHeight() || p.getY() < 0) return EnumActionResult.FAIL;
                IBlockState s = world.getBlockState(p);
                if (s.getBlock() instanceof BlockMetalScaffolding) continue;
                if (!s.getBlock().isReplaceable(world, p)) return EnumActionResult.FAIL;
                break;
            }
            ItemStack stack = player.getHeldItem(hand);
            BlockPos target = p.toImmutable();
            if (stack.isEmpty() || !player.canPlayerEdit(target, facing, stack)) return EnumActionResult.FAIL;
            IBlockState placed = this.block.getStateForPlacement(world, target, facing, hitX, hitY, hitZ, 0, player, hand);
            if (this.placeBlockAt(stack, player, world, target, facing, hitX, hitY, hitZ, placed)) {
                SoundType st = this.block.getSoundType(placed, world, target, player);
                world.playSound(player, target, st.getPlaceSound(), SoundCategory.BLOCKS, (st.getVolume() + 1.0F) / 2.0F, st.getPitch() * 0.8F);
                if (!player.capabilities.isCreativeMode) stack.shrink(1);
            }
            return EnumActionResult.SUCCESS;
        }
    }
}
