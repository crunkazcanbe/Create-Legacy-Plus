package nl.melonstudios.create.bitsnbobs;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumFacing.Axis;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.tesr.TESRKineticBase;
import nl.melonstudios.create.tileentity.TileEntityCogwheel;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.interfaces.ICogwheel;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.LinkedList;
import java.util.Random;

/**
 * Gargantuan Cogwheel: a 3x3 cogwheel (centre block + 8 satellites) that meshes with small cogwheels three blocks from
 * its centre at 5:1. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): GiganticCogwheelBlock,
 * GiganticCogwheelSatelliteBlock and GiganticCogwheelBlockEntity.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Gigantic {
    private Gigantic() { }

    public static BlockPos offsetInPlane(Axis axis, int a, int b) {
        switch (axis) {
            case X: return new BlockPos(0, a, b);
            case Y: return new BlockPos(a, 0, b);
            default: return new BlockPos(a, b, 0);
        }
    }

    static AxisAlignedBB slab(Axis axis) {
        double lo = 4 / 16.0, hi = 12 / 16.0;
        switch (axis) {
            case X: return new AxisAlignedBB(lo, 0, 0, hi, 1, 1);
            case Y: return new AxisAlignedBB(0, lo, 0, 1, hi, 1);
            default: return new AxisAlignedBB(0, 0, lo, 1, 1, hi);
        }
    }

    public static class CogBlock extends BlockKineticRotatedPillarBase implements net.minecraft.block.ITileEntityProvider {
        public CogBlock() {
            super(Material.WOOD, MapColor.WOOD);
            this.setSoundType(SoundType.WOOD);
            this.setHardness(2.0F);
        }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(AXIS, Axis.values()[Math.floorMod(meta, 3)]); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(AXIS).ordinal(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float x, float y, float z, int meta, EntityLivingBase placer) {
            Axis preferred = getPreferredAxis(w, p);
            return this.getDefaultState().withProperty(AXIS, placer.isSneaking() || preferred == null ? f.getAxis() : preferred);
        }

        @Override
        public boolean canPlaceBlockAt(World w, BlockPos pos) {
            if (!super.canPlaceBlockAt(w, pos)) return false;
            return true;   // the satellites are checked in onBlockPlacedBy (the axis is only known then)
        }

        @Override
        public void onBlockPlacedBy(World w, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
            if (w.isRemote) return;
            Axis axis = state.getValue(AXIS);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                BlockPos o = offsetInPlane(axis, a, b);
                if (o.equals(BlockPos.ORIGIN)) continue;
                if (!w.getBlockState(pos.add(o)).getBlock().isReplaceable(w, pos.add(o))) { w.destroyBlock(pos, true); return; }
            }
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                BlockPos o = offsetInPlane(axis, a, b);
                if (o.equals(BlockPos.ORIGIN)) continue;
                w.setBlockState(pos.add(o), Satellite.pointingTo(pos.add(o), pos, axis), 3);
            }
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState state) {
            super.breakBlock(w, pos, state);
            Axis axis = state.getValue(AXIS);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                BlockPos s = pos.add(offsetInPlane(axis, a, b));
                if (w.getBlockState(s).getBlock() == BnbInit.GIGANTIC_SATELLITE) w.setBlockToAir(s);
            }
        }

        @Override
        public Axis getRotationAxis(IBlockState state) { return state.getValue(AXIS); }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(AXIS); }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return slab(state.getValue(AXIS)); }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }
    }

    /** the 8 blocks round the centre; each points one step towards it (corners -> edge -> centre) */
    public static class Satellite extends BlockDirectional {
        public Satellite() {
            super(Material.WOOD);
            this.setSoundType(SoundType.WOOD);
            this.setHardness(2.0F);
        }

        static IBlockState pointingTo(BlockPos self, BlockPos centre, Axis axis) {
            BlockPos d = centre.subtract(self);
            EnumFacing f;
            if (d.getX() != 0 && axis != Axis.X) f = EnumFacing.getFacingFromAxis(d.getX() > 0 ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, Axis.X);
            else if (d.getY() != 0 && axis != Axis.Y) f = EnumFacing.getFacingFromAxis(d.getY() > 0 ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, Axis.Y);
            else f = EnumFacing.getFacingFromAxis(d.getZ() > 0 ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, Axis.Z);
            return BnbInit.GIGANTIC_SATELLITE.getDefaultState().withProperty(FACING, f);
        }

        @Nullable
        static BlockPos centre(IBlockAccess w, BlockPos pos) {
            for (int i = 0; i < 3; i++) {
                IBlockState s = w.getBlockState(pos);
                if (s.getBlock() instanceof CogBlock) return pos;
                if (!(s.getBlock() instanceof Satellite)) return null;
                pos = pos.offset(s.getValue(FACING));
            }
            return w.getBlockState(pos).getBlock() instanceof CogBlock ? pos : null;
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta)); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getIndex(); }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState state) {
            BlockPos c = centre(w, pos.offset(state.getValue(FACING)));
            if (c != null) w.destroyBlock(c, true);
        }

        @Override
        public Item getItemDropped(IBlockState state, Random rand, int fortune) { return net.minecraft.init.Items.AIR; }

        @Override
        public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
            return new ItemStack(BnbInit.GIGANTIC_COGWHEEL);
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            BlockPos c = centre(w, pos);
            return c != null && w.getBlockState(c).getBlock().onBlockActivated(w, c, w.getBlockState(c), p, hand, f, x, y, z);
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) {
            BlockPos c = centre(source, pos);
            return c == null ? FULL_BLOCK_AABB : slab(source.getBlockState(c).getValue(CogBlock.AXIS));
        }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.INVISIBLE; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
    }

    /** meshes with small cogwheels on the same axis exactly 3 blocks from the centre, 5:1 */
    public static class TE extends TileEntityKinetic {
        private int lazy;

        static boolean isValidDiff(Axis axis, BlockPos d) {
            switch (axis) {
                case X: return d.getX() == 0 && (Math.abs(d.getY()) == 3 && d.getZ() == 0 || Math.abs(d.getZ()) == 3 && d.getY() == 0);
                case Y: return d.getY() == 0 && (Math.abs(d.getX()) == 3 && d.getZ() == 0 || Math.abs(d.getZ()) == 3 && d.getX() == 0);
                default: return d.getZ() == 0 && (Math.abs(d.getX()) == 3 && d.getY() == 0 || Math.abs(d.getY()) == 3 && d.getX() == 0);
            }
        }

        private Axis axis() { return this.getState().getValue(CogBlock.AXIS); }

        @Override
        public LinkedList<BlockPos> addPropagationLocations(IRotate block, IBlockState state, LinkedList<BlockPos> neighbours) {
            super.addPropagationLocations(block, state, neighbours);
            Axis axis = state.getValue(CogBlock.AXIS);
            for (EnumFacing d : EnumFacing.VALUES) {
                if (d.getAxis() == axis) continue;
                BlockPos t = this.pos.offset(d, 3);
                IBlockState s = this.world.getBlockState(t);
                if (ICogwheel.isSmallCog(s) && ((ICogwheel) s.getBlock()).getRotationAxis(s) == axis && !neighbours.contains(t)) neighbours.add(t);
            }
            return neighbours;
        }

        @Override
        public float propagateRotationTo(TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff, boolean viaAxes, boolean viaCogs) {
            if (!ICogwheel.isSmallCog(stateTo) || !(stateFrom.getBlock() instanceof CogBlock)) return 0;
            Axis axis = stateFrom.getValue(CogBlock.AXIS);
            if (((ICogwheel) stateTo.getBlock()).getRotationAxis(stateTo) != axis || !isValidDiff(axis, diff)) return 0;
            return -5.0F;
        }

        @Override
        protected boolean canPropagateDiagonally(IRotate block, IBlockState state) { return false; }

        /** GiganticCogwheelBlockEntity#lazyTick: a small cog that started turning cannot reach us, so look for it */
        @Override
        public void tick() {
            super.tick();
            if (this.world.isRemote || ++this.lazy < 20) return;
            this.lazy = 0;
            if (this.hasSource() || this.isSource()) return;
            Axis axis = this.axis();
            for (EnumFacing d : EnumFacing.VALUES) {
                if (d.getAxis() == axis) continue;
                TileEntity t = this.world.getTileEntity(this.pos.offset(d, 3));
                if (t instanceof TileEntityCogwheel && ((TileEntityKinetic) t).getSpeed() != 0 && ICogwheel.isSmallCog(((TileEntityKinetic) t).getState())) {
                    this.updateSpeed = true;
                    return;
                }
            }
        }

        @Override
        protected AxisAlignedBB createRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(2.5); }
    }

    @SideOnly(Side.CLIENT)
    public static class Renderer extends TESRKineticBase<TE> {
        @Override
        protected void render(TE te, float pt, float alpha) {
            Axis axis = te.getState().getValue(CogBlock.AXIS);
            IBlockState s = BnbRender.of(BnbRender.Part.GIGANTIC_COGWHEEL, axis);
            this.spinModel(te, pt, axis, this.mc.getBlockRendererDispatcher().getModelForState(s), s, 1.0F);
        }
    }
}
