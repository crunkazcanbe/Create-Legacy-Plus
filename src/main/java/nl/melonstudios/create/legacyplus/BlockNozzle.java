package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDirectional;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockEncasedFan;
import nl.melonstudios.create.tileentity.actor.TileEntityEncasedFan;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Create's NozzleBlock / NozzleBlockEntity (MIT): sits on the front of an Encased Fan and spreads its air current
 * out in a sphere instead of a line - pushes everything away (or pulls it in) within the fan's range.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class BlockNozzle extends Block implements ITileEntityProvider {
    public BlockNozzle() {
        super(Material.IRON, MapColor.STONE);
        this.setSoundType(SoundType.METAL);
        this.setHardness(1.5F);
        this.setDefaultState(this.blockState.getBaseState().withProperty(BlockDirectional.FACING, EnumFacing.UP));
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockDirectional.FACING); }

    @Override public int getMetaFromState(IBlockState s) { return s.getValue(BlockDirectional.FACING).getIndex(); }
    @Override public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockDirectional.FACING, EnumFacing.getFront(meta)); }

    /** Create: points away from the face it was put on */
    @Override
    public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return this.getDefaultState().withProperty(BlockDirectional.FACING, facing);
    }

    @Override
    public boolean canPlaceBlockOnSide(World world, BlockPos pos, EnumFacing side) {
        return world.getBlockState(pos.offset(side.getOpposite())).getBlock() instanceof BlockEncasedFan;
    }

    @Override
    public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
        if (!world.isRemote && !(world.getBlockState(pos.offset(state.getValue(BlockDirectional.FACING).getOpposite())).getBlock() instanceof BlockEncasedFan))
            world.destroyBlock(pos, true);
    }

    private static final AxisAlignedBB[] SHAPES = new AxisAlignedBB[6];
    static {
        for (EnumFacing f : EnumFacing.VALUES) {
            double a = 2 / 16.0, b = 14 / 16.0;
            double x0 = a, y0 = a, z0 = a, x1 = b, y1 = b, z1 = b;
            switch (f) {
                case UP: y0 = 0; y1 = 14 / 16.0; break;
                case DOWN: y0 = 2 / 16.0; y1 = 1; break;
                case NORTH: z0 = 2 / 16.0; z1 = 1; break;
                case SOUTH: z0 = 0; z1 = 14 / 16.0; break;
                case WEST: x0 = 2 / 16.0; x1 = 1; break;
                default: x0 = 0; x1 = 14 / 16.0; break;
            }
            SHAPES[f.getIndex()] = new AxisAlignedBB(x0, y0, z0, x1, y1, z1);
        }
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return SHAPES[s.getValue(BlockDirectional.FACING).getIndex()]; }

    @Override public boolean isFullCube(IBlockState state) { return false; }
    @Override public boolean isOpaqueCube(IBlockState state) { return false; }
    @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

    public static class TE extends TileEntity implements ITickable {
        private final List<Entity> pushing = new ArrayList<>();
        private float range;
        private boolean push;

        private void calcRange() {
            IBlockState me = this.world.getBlockState(this.pos);
            if (!(me.getBlock() instanceof BlockNozzle)) { this.range = 0; return; }
            EnumFacing facing = me.getValue(BlockDirectional.FACING);
            TileEntity te = this.world.getTileEntity(this.pos.offset(facing.getOpposite()));
            if (!(te instanceof TileEntityEncasedFan)) { this.range = 0; return; }
            IBlockState fan = this.world.getBlockState(te.getPos());
            float speed = ((TileEntityEncasedFan) te).getSpeed();
            if (speed == 0 || !(fan.getBlock() instanceof BlockEncasedFan) || fan.getValue(BlockEncasedFan.FACING) != facing) { this.range = 0; return; }
            this.push = speed > 0;    // our fan blows out of its grille for positive speed
            this.range = Math.max(2, Math.min(TileEntityEncasedFan.MAX_RANGE, Math.round(Math.abs(speed) / 256F * TileEntityEncasedFan.MAX_RANGE)));
        }

        @Override
        public void update() {
            this.calcRange();
            if (this.range == 0) { this.pushing.clear(); return; }
            Vec3d center = new Vec3d(this.pos).addVector(0.5, 0.5, 0.5);
            if (this.world.isRemote && this.world.rand.nextInt(MathHelper.clamp(TileEntityEncasedFan.MAX_RANGE - (int) this.range, 1, 10)) == 0) {
                double r = this.push ? 1 : this.range / 2;
                Vec3d start = center.addVector((this.world.rand.nextDouble() - 0.5) * 2 * r, (this.world.rand.nextDouble() - 0.5) * 2 * r, (this.world.rand.nextDouble() - 0.5) * 2 * r);
                Vec3d motion = center.subtract(start).normalize().scale(MathHelper.clamp(this.range * (this.push ? .025F : 1F), 0, .5F) * (this.push ? -1 : 1));
                this.world.spawnParticle(EnumParticleTypes.CLOUD, start.x, start.y, start.z, motion.x, motion.y, motion.z);
            }
            if (this.world.getTotalWorldTime() % 5 == 0) this.lazyTick(center);
            for (Iterator<Entity> it = this.pushing.iterator(); it.hasNext(); ) {
                Entity e = it.next();
                if (!(e instanceof EntityPlayer) && this.world.isRemote) continue;
                if (e instanceof EntityPlayer && !this.world.isRemote) continue;   // players move themselves
                Vec3d diff = e.getPositionVector().subtract(center);
                double distance = diff.lengthVector();
                if (distance > this.range || e.isSneaking() || (e instanceof EntityPlayer && ((EntityPlayer) e).capabilities.isFlying)) { it.remove(); continue; }
                if (!this.push && distance < 1.5F) continue;
                float factor = e instanceof EntityItem ? 1 / 128F : 1 / 32F;
                Vec3d v = diff.normalize().scale((this.range - distance) * (this.push ? 1 : -1) * factor);
                e.motionX += v.x; e.motionY += v.y; e.motionZ += v.z;
                e.fallDistance = 0;
                e.velocityChanged = true;
            }
        }

        private void lazyTick(Vec3d center) {
            AxisAlignedBB bb = new AxisAlignedBB(center, center).grow(this.range / 2F);
            for (Entity e : this.world.getEntitiesWithinAABB(Entity.class, bb)) {
                if (e.getPositionVector().distanceTo(center) > this.range || e.isSneaking()) continue;
                RayTraceResult hit = this.world.rayTraceBlocks(e.getPositionVector().addVector(0, e.height / 2, 0), center, false, true, false);
                boolean sees = hit == null || this.pos.equals(hit.getBlockPos());
                if (!sees) { this.pushing.remove(e); continue; }
                if (!this.pushing.contains(e)) this.pushing.add(e);
            }
            this.pushing.removeIf(e -> e.isDead);
            // Create: a pulling nozzle choked by more than 256 entities pops
            if (!this.push && this.pushing.size() > 256 && !this.world.isRemote) {
                this.world.createExplosion(null, center.x, center.y, center.z, 2, false);
                for (Entity e : this.pushing) e.setDead();
                this.pushing.clear();
            }
        }
    }
}
