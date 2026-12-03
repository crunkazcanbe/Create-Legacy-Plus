package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockCuckooClock;
import nl.melonstudios.create.extensions.IExtensionBlock;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.tileentity.TileEntityCuckooClock;
import nl.melonstudios.create.util.BlockProperties;
import nl.melonstudios.create.util.interfaces.ISail;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.Random;

/** Small Create blocks without much logic of their own. */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class LPBlocks {
    private LPBlocks() { }

    public static <T extends Block> T named(T block, String name) {
        block.setRegistryName("create", name);
        block.setUnlocalizedName("create." + name);
        block.setCreativeTab(ItemInit.TAB_CREATE);
        return block;
    }

    /** Create's CardboardBlock / bound cardboard: a horizontal-axis storage block (burns like wood) */
    public static class Cardboard extends Block {
        public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class, EnumFacing.Axis.X, EnumFacing.Axis.Z);

        public Cardboard() {
            super(Material.WOOD, MapColor.BROWN);
            this.setSoundType(SoundType.CLOTH);
            this.setHardness(0.5F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.X));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AXIS) == EnumFacing.Axis.Z ? 1 : 0; }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(AXIS, meta == 1 ? EnumFacing.Axis.Z : EnumFacing.Axis.X); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(AXIS, placer.getHorizontalFacing().getAxis());
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation rot) {
            return rot == Rotation.CLOCKWISE_90 || rot == Rotation.COUNTERCLOCKWISE_90
                    ? s.withProperty(AXIS, s.getValue(AXIS) == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X) : s;
        }

        @Override
        public int getFlammability(IBlockAccess world, BlockPos pos, EnumFacing face) { return 20; }

        @Override
        public int getFireSpreadSpeed(IBlockAccess world, BlockPos pos, EnumFacing face) { return 5; }
    }

    /** Create's SailBlock.frame: a windmill sail without the cloth (still counts as a sail) */
    public static class SailFrame extends Block implements ISail, IWrenchable, IExtensionBlock {
        public static final SailFrame[] BY_FACING = new SailFrame[6];
        public static Item ITEM;
        private final EnumFacing facing;

        public SailFrame(EnumFacing facing) {
            super(Material.WOOD);
            this.facing = facing;
            this.setSoundType(SoundType.WOOD);
            this.setRegistryName("create", "sail_frame_" + facing.getName());
            this.setUnlocalizedName("create.sail_frame");
            this.setHardness(BlockProperties.WOOD_HARDNESS);
            this.setResistance(BlockProperties.WOOD_RESISTANCE);
            this.setHarvestLevel("axe", -1);
            BY_FACING[facing.getIndex()] = this;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
            return BlockProperties.SAIL_MAPPED[this.facing.getIndex()];
        }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) { return ITEM; }

        @Override
        public ItemStack getItem(World w, BlockPos p, IBlockState s) { return new ItemStack(ITEM); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            if (placer.isSneaking()) return BY_FACING[facing.getIndex()].getDefaultState();
            IBlockState on = world.getBlockState(pos.offset(facing.getOpposite()));
            if (on.getBlock() instanceof ISail) return BY_FACING[((ISail) on.getBlock()).getFacing(on).getIndex()].getDefaultState();
            return BY_FACING[EnumFacing.getDirectionFromEntityLiving(pos, placer).getIndex()].getDefaultState();
        }

        @Override public boolean isFullCube(IBlockState state) { return false; }
        @Override public boolean isOpaqueCube(IBlockState state) { return false; }
        @Override public int getLightOpacity(IBlockState state, IBlockAccess world, BlockPos pos) { return 0; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        /** frames stick to the neighbouring sails of the same plane, like Create's SailBlock */
        @Override
        public void create$addStickyLocations(World world, BlockPos pos, IBlockState state, List<BlockPos> positions) {
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f.getAxis() == this.facing.getAxis()) continue;
                BlockPos off = pos.offset(f);
                IBlockState hi = world.getBlockState(off);
                if (hi.getBlock() instanceof ISail && ((ISail) hi.getBlock()).getFacing(hi) == this.facing) positions.add(off);
            }
        }

        @Override public EnumFacing getFacing(IBlockState state) { return this.facing; }
        @Override public IBlockState withFacing(IBlockState state, EnumFacing facing) { return BY_FACING[facing.getIndex()].getDefaultState(); }
        @Override public IBlockState withRotation(IBlockState state, Rotation rot) { return BY_FACING[rot.rotate(this.facing).getIndex()].getDefaultState(); }
        @Override public IBlockState withMirror(IBlockState state, Mirror m) { return BY_FACING[m.mirror(this.facing).getIndex()].getDefaultState(); }

        @Override
        public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hx, float hy, float hz) {
            if (side.getAxis() == this.facing.getAxis()) return false;
            world.setBlockState(pos, BY_FACING[this.facing.rotateAround(side.getAxis()).getIndex()].getDefaultState());
            return true;
        }
    }

    /** Create's mysterious cuckoo clock: a cuckoo clock that blows up when its creeper is due */
    public static class MysteriousCuckooClock extends BlockCuckooClock {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new MysteriousClockTE(); }
    }

    /**
     * Create's CuckooClockBlockEntity "SURPRISE" animation: at noon and at 18:32-18:35 the doors open, smoke pours
     * out, the fuse hisses, and 50 ticks in it destroys itself in a strength-3 explosion.
     */
    public static class MysteriousClockTE extends TileEntityCuckooClock {
        private int surprise = -1;

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.getSpeed() == 0) { return; }
            long t = this.world.getWorldTime();
            int h = hours(t), m = minutes(t);
            boolean due = (h == 12 && m < 5) || (h == 18 && m > 31 && m < 36);
            if (this.surprise < 0) {
                if (due && !this.world.isRemote) { this.surprise = 0; this.show = 0; this.sync(); }
                return;
            }
            this.surprise++;
            if (this.world.isRemote) {
                if (this.surprise > 30) this.world.spawnParticle(net.minecraft.util.EnumParticleTypes.SMOKE_LARGE,
                        this.pos.getX() + 0.5 + (this.world.rand.nextDouble() - 0.5), this.pos.getY() + 0.5 + (this.world.rand.nextDouble() - 0.5),
                        this.pos.getZ() + 0.5 + (this.world.rand.nextDouble() - 0.5), 0, 0, 0);
                return;
            }
            if (this.surprise == 40) this.world.playSound(null, this.pos, net.minecraft.init.SoundEvents.ENTITY_TNT_PRIMED, net.minecraft.util.SoundCategory.BLOCKS, 1F, 1F);
            if (this.surprise == 50) {
                this.world.destroyBlock(this.pos, false);
                this.world.createExplosion(null, this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, 3F, true);
            }
        }
    }

    /** the sail frame item: places the right facing block (like our ItemBlockSail) */
    public static class ItemSailFrame extends ItemBlock {
        public ItemSailFrame(Block block) { super(block); this.setRegistryName("create", "sail_frame"); this.setUnlocalizedName("create.sail_frame"); this.setCreativeTab(ItemInit.TAB_CREATE); }
    }
}
