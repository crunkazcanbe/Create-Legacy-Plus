package nl.melonstudios.create.bitsnbobs;

import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityGlue;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionAssembly;
import nl.melonstudios.create.kinetics.contraption.ContraptionResult;
import nl.melonstudios.create.kinetics.contraption.GluedSurface;
import nl.melonstudios.create.kinetics.contraption.TrackedPouf;
import nl.melonstudios.create.util.BlockRotationHelper;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

/**
 * Cogwheel Chain Carriage: hang it under a chain drive, right-click it with an empty hand and it picks up whatever is
 * stuck under it and rides the chain, turning with the chain's runs. Right-click the moving carriage with an empty
 * hand to set it down. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): CogwheelChainCarriageBlock,
 * CogwheelChainCarriageBlockEntity, CogwheelChainCarriageContraption(Entity) and CogwheelChainAttachmentHelper.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Carriage {
    private Carriage() { }

    private static final AxisAlignedBB SHAPE = new AxisAlignedBB(0, 0, 0, 1, 10 / 16.0, 1);

    public static class CarriageBlock extends BlockHorizontal implements nl.melonstudios.create.extensions.IExtensionBlock {
        /** CogwheelChainCarriageContraption#addToInitialFrontier: the block under the carriage always comes along */
        @Override
        public void create$addStickyLocations(World world, BlockPos pos, IBlockState state, java.util.List<BlockPos> positions) {
            positions.add(pos.down());
        }

        public CarriageBlock() {
            super(Material.IRON);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta)); }

        @Override
        public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float x, float y, float z, int meta, EntityLivingBase placer) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing());
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess source, BlockPos pos) { return SHAPE; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float hx, float hy, float hz) {
            if (player.isSneaking() || !player.getHeldItem(hand).isEmpty()) return false;
            if (!world.isRemote) assemble(world, pos, player);
            return true;
        }
    }

    /** CogwheelChainAttachmentHelper#findNearestAttachment: the nearest point of a chain within 1 block of target */
    @Nullable
    static Object[] nearestAttachment(World world, Vec3d target, double range) {
        Object[] best = null;
        double bestD = range * range;
        for (net.minecraft.tileentity.TileEntity t : world.loadedTileEntityList) {
            if (!(t instanceof nl.melonstudios.create.tileentity.TileEntityCogwheel)) continue;
            ChainLink l = ((nl.melonstudios.create.tileentity.TileEntityCogwheel) t).chain;
            if (!l.isController() || t.getPos().distanceSq(target.x, target.y, target.z) > (ChainGeometry.maxBounds() + 4) * (ChainGeometry.maxBounds() + 4)) continue;
            Vec3d rel = target.subtract(new Vec3d(t.getPos()));
            double d = l.chain().closestDistance(rel);
            double dist = l.chain().positionAt(d).squareDistanceTo(rel);
            if (dist <= bestD) { bestD = dist; best = new Object[]{t.getPos(), d}; }
        }
        return best;
    }

    static void assemble(World world, BlockPos pos, EntityPlayer player) {
        Object[] at = nearestAttachment(world, new Vec3d(pos).addVector(0.5, 1.5, 0.5), 1);
        if (at == null) { fail(player, "no_chain_to_attach_to"); return; }
        BlockPos controller = (BlockPos) at[0];
        double dist = (Double) at[1];
        ChainLink link = ChainLink.at(world, controller);
        if (link == null || link.chain() == null) { fail(player, "no_chain_to_attach_to"); return; }
        Vec3d dir = link.chain().directionAt(dist);
        if (Math.abs(dir.y) > Math.sqrt(dir.x * dir.x + dir.z * dir.z)) { fail(player, "no_chain_to_attach_to"); return; }   // vertical run
        EnumFacing face = EnumFacing.getFacingFromVector((float) dir.x, 0, (float) dir.z);
        world.setBlockState(pos, world.getBlockState(pos).withProperty(BlockHorizontal.FACING, face), 3);

        EntityCarriage e = new EntityCarriage(world);
        ContraptionResult r = Contraption.assemble(e, pos, (BlockPos) null, ContraptionAssembly.NO_CHECKER);
        if (r.hasFailed()) {
            player.sendStatusMessage(new TextComponentTranslation(r.getError().error), true);
            return;
        }
        e.init(r.getContraption(), pos, controller, dist, yawOf(dir));
        world.spawnEntity(e);
        world.playSound(null, pos, SoundInit.contraption_assemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
    }

    private static void fail(EntityPlayer p, String key) {
        TextComponentTranslation t = new TextComponentTranslation("create.bitsnbobs.carriage." + key);
        t.getStyle().setColor(TextFormatting.RED);
        p.sendStatusMessage(t, true);
    }

    static float yawOf(Vec3d dir) { return (float) Math.toDegrees(Math.atan2(dir.z, dir.x)); }

    /** the moving carriage: follows its point on the chain every tick on both sides */
    public static class EntityCarriage extends EntityContraptionBase {
        public Contraption contraption;
        BlockPos controller = BlockPos.ORIGIN, start = BlockPos.ORIGIN;
        double dist;
        float yaw0, yaw, prevYaw;

        public EntityCarriage(World world) {
            super(world);
            this.setSize(1, 1);
        }

        void init(Contraption c, BlockPos start, BlockPos controller, double dist, float yaw) {
            this.contraption = c;
            this.start = start.toImmutable();
            this.controller = controller.toImmutable();
            this.dist = dist;
            this.yaw0 = this.yaw = this.prevYaw = yaw;
            this.follow();
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        }

        @Override
        protected RotationPossibility getRotationPossibility() { return RotationPossibility.Y; }

        @Nullable
        @Override
        public Contraption attachedContraption() { return this.contraption; }

        @Nullable
        private CogChain chain() {
            ChainLink l = ChainLink.at(this.world, this.controller);
            return l == null ? null : l.chain();
        }

        private void follow() {
            CogChain c = this.chain();
            if (c == null) return;
            Vec3d p = c.positionAt(this.dist).add(new Vec3d(this.controller));
            this.setPositionInternal(p.x, p.y - 1.0, p.z);
            Vec3d d = c.directionAt(this.dist);
            if (d.x * d.x + d.z * d.z > 1e-8) this.yaw = yawOf(d);
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            this.prevYaw = this.yaw;
            this.setFire(0);
            if (this.contraption == null) { if (!this.world.isRemote) this.setDead(); return; }
            ChainLink l = ChainLink.at(this.world, this.controller);
            if (l == null || !l.isController()) {
                if (!this.world.isRemote && this.world.isBlockLoaded(this.controller)) this.placeBlocks();   // chain gone: set it down
                return;
            }
            CogChain c = l.chain();
            double step = ChainRide.distPerTick(l);
            int now = c.runAt(this.dist), next = c.runAt(this.dist + step);
            // CogwheelChainCarriageContraptionEntity#isVerticalSegmentBlocked: a carriage cannot climb a vertical run
            boolean blocked = vertical(c, now) && vertical(c, next);
            if (!blocked) this.dist = c.wrap(this.dist + step);
            this.follow();
        }

        private static boolean vertical(CogChain c, int run) {
            Vec3d a = c.path.get(run).position(), b = c.path.get((run + 1) % c.path.size()).position();
            return Math.abs(a.y - b.y) > 1e-4;
        }

        @Override
        public boolean canBeCollidedWith() { return !this.isDead; }

        @Override
        public boolean processInitialInteract(EntityPlayer player, EnumHand hand) {
            if (!player.getHeldItem(hand).isEmpty() || player.isSneaking()) return false;
            if (!this.world.isRemote) this.placeBlocks();
            return true;
        }

        private float renderAngle(float pt) {
            float y = this.prevYaw + MathHelper.wrapDegrees(this.yaw - this.prevYaw) * pt;
            return -(y - this.yaw0);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void applyRenderTransforms(float pt) {
            GlStateManager.translate(
                    MathHelper.clampedLerp(this.prevPosX, this.posX, pt),
                    MathHelper.clampedLerp(this.prevPosY, this.posY, pt),
                    MathHelper.clampedLerp(this.prevPosZ, this.posZ, pt));
            GlStateManager.rotate(this.renderAngle(pt), 0, 1, 0);
            GlStateManager.translate(-0.5F, -0.5F, -0.5F);
        }

        /** set the load down where it is, turned to the nearest quarter (OrientedContraptionEntity#disassemble) */
        @Override
        public void placeBlocks() {
            if (this.contraption == null) return;
            Rotation rot = BlockRotationHelper.getRotationForAngle(this.renderAngle(1F));
            BlockPos self = new BlockPos(Math.floor(this.posX), Math.floor(this.posY), Math.floor(this.posZ));
            for (Map.Entry<BlockPos, IBlockState> en : this.contraption.blocks.entrySet()) {
                BlockPos pos = BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, en.getKey());
                this.world.setBlockState(pos, BlockRotationHelper.rotate(en.getValue(), EnumFacing.Axis.Y, rot));
                this.world.removeTileEntity(pos);
                TileEntity te = this.contraption.tileEntities.get(en.getKey());
                if (te != null) {
                    te.setPos(pos);
                    TileEntity copy = TileEntity.create(this.world, te.writeToNBT(new NBTTagCompound()));
                    if (copy != null) { copy.validate(); this.world.setTileEntity(pos, copy); copy.markDirty(); }
                }
            }
            nl.melonstudios.create.entity.EntityGlueBox.respawn(this.world, this.contraption.glueBoxes, q -> BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, q));
            for (GluedSurface s : this.contraption.gluedSurfaces) {
                EntityGlue glue = new EntityGlue(this.world, new GluedSurface(BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, s.pos),
                        BlockRotationHelper.rotate(s.side, EnumFacing.Axis.Y, rot)));
                glue.wasCovered = true;
                this.world.spawnEntity(glue);
            }
            for (TrackedPouf p : this.contraption.poufs) if (p.entity != null) this.world.removeEntity(p.entity);
            this.world.playSound(null, self, SoundInit.contraption_disassemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
            this.contraption = null;
            this.setDead();
        }

        private NBTTagCompound state() {
            NBTTagCompound t = new NBTTagCompound();
            t.setLong("Controller", this.controller.toLong());
            t.setLong("Start", this.start.toLong());
            t.setDouble("ChainAttachmentDist", this.dist);
            t.setFloat("Yaw0", this.yaw0);
            t.setFloat("Yaw", this.yaw);
            return t;
        }

        private void loadState(NBTTagCompound t) {
            this.controller = BlockPos.fromLong(t.getLong("Controller"));
            this.start = BlockPos.fromLong(t.getLong("Start"));
            this.dist = t.getDouble("ChainAttachmentDist");
            this.yaw0 = t.getFloat("Yaw0");
            this.yaw = this.prevYaw = t.getFloat("Yaw");
        }

        @Override
        protected void readEntityFromNBT(NBTTagCompound c) {
            if (!c.hasKey("Contraption")) { this.contraption = null; return; }
            this.contraption = new Contraption(this);
            this.contraption.loadNBT(c.getCompoundTag("Contraption"));
            this.loadState(c.getCompoundTag("Carriage"));
            super.readEntityFromNBT(c);
        }

        @Override
        protected void writeEntityToNBT(NBTTagCompound c) {
            if (this.contraption != null) c.setTag("Contraption", this.contraption.saveNBT(new NBTTagCompound()));
            c.setTag("Carriage", this.state());
        }

        @Override
        public void writeSpawnData(ByteBuf buf) {
            PacketBuffer pb = new PacketBuffer(buf);
            pb.writeCompoundTag(this.contraption == null ? new NBTTagCompound() : this.contraption.saveNBT(new NBTTagCompound()));
            pb.writeCompoundTag(this.state());
        }

        @Override
        public void readSpawnData(ByteBuf buf) {
            try {
                PacketBuffer pb = new PacketBuffer(buf);
                NBTTagCompound ct = Objects.requireNonNull(pb.readCompoundTag());
                this.loadState(Objects.requireNonNull(pb.readCompoundTag()));
                if (ct.hasNoTags()) { this.contraption = null; return; }
                this.contraption = new Contraption(this);
                this.contraption.loadNBT(ct);
            } catch (IOException e) {
                throw new RuntimeException("Failed to read carriage spawn data", e);
            }
            super.readSpawnData(buf);
            this.follow();
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        }

        @Override
        public World getWorld() { return this.world; }

        @Override
        public int getCombinedLight(BlockPos contraptionPos, int min) { return this.world.getCombinedLight(this.getPosition(), min); }
    }
}
