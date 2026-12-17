package nl.melonstudios.create.loconautics;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionAssembly;
import nl.melonstudios.create.kinetics.contraption.ContraptionResult;
import org.joml.Matrix4d;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Gondola Swivel (our idea, 12-09; no mod has it): a gimbal hanger. Right-click it (empty hand) and everything
 * hanging under it becomes a gondola cabin that stays level whatever the slope: pitch and roll are always 0, the yaw
 * follows the host (track direction), and with sway on (sneak + right-click) it swings as a damped pendulum from the
 * host's acceleration. The swivel can sit in the world, on a Create train (also hanging trains on suspended track, up
 * 45 deg slopes) or on an Aeronautics / Loconautics physics ship; the cabin finds it again when the host assembles.
 * Right-click the swivel again (or lose the host) and the cabin is put down level under it.
 */
public final class GondolaSwivel {
    private GondolaSwivel() { }

    public static class SwivelBlock extends Block implements ITileEntityProvider {
        private static final AxisAlignedBB BOX = new AxisAlignedBB(4 / 16D, 0, 4 / 16D, 12 / 16D, 1, 12 / 16D);

        public SwivelBlock() { super(Material.IRON, MapColor.IRON); this.setSoundType(SoundType.METAL); this.setHardness(2.5F); }

        @Override public TileEntity createNewTileEntity(World w, int meta) { return new SwivelTE(); }
        @Override @SuppressWarnings("deprecation") public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER : BlockFaceShape.UNDEFINED; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            if (w.isRemote) return true;
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof SwivelTE)) return true;
            SwivelTE sw = (SwivelTE) te;
            if (p.isSneaking()) {
                sw.sway = !sw.sway; sw.markDirty();
                Gondola g = sw.gondola(w);
                if (g != null) g.setSway(sw.sway);
                p.sendStatusMessage(new TextComponentString("Pendulum sway " + (sw.sway ? "on" : "off")), true);
                return true;
            }
            Gondola g = sw.gondola(w);
            if (g != null) { g.putDown(); return true; }
            Gondola e = new Gondola(w);
            BlockPos below = pos.down();
            if (w.isAirBlock(below)) { p.sendStatusMessage(new TextComponentString(TextFormatting.GRAY + "Hang a cabin under the swivel first"), true); return true; }
            int top = pos.getY();
            TileEntity above = w.getTileEntity(pos.up());
            boolean chain = above instanceof nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor && !((nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor) above).links.isEmpty();
            // on a chain conveyor the swivel itself rides along (glue it to the cabin); elsewhere it stays on its host
            ContraptionResult r = chain ? Contraption.assemble(e, pos, (BlockPos q) -> q.getY() > top, ContraptionAssembly.NO_CHECKER)
                    : Contraption.assemble(e, below, (BlockPos q) -> q.getY() >= top, ContraptionAssembly.NO_CHECKER);
            if (chain && !r.hasFailed()) {
                e.contraption = r.getContraption();
                e.initChain(pos.up(), ((nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor) above).links.get(0), sw.sway);
                w.spawnEntity(e);
                w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 1, 0.8f);
                p.sendStatusMessage(new TextComponentString("The gondola rides the chain"), true);
                return true;
            }
            if (r.hasFailed()) { p.sendStatusMessage(new TextComponentString(TextFormatting.RED + "Cannot hang that: " + r.getError().error), true); return true; }
            e.init(r.getContraption(), pos, sw.sway);
            w.spawnEntity(e);
            sw.gondolaId = e.getUniqueID(); sw.markDirty();
            w.playSound(null, pos, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 1, 0.8f);
            return true;
        }

        @Override
        public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Hang a cabin under it, right-click: the cabin stays level on any slope");
            tip.add(TextFormatting.DARK_GRAY + "Yaw follows the track. Sneak + right-click: damped pendulum sway on/off");
            tip.add(TextFormatting.DARK_GRAY + "Works in the world, on trains (also hanging trains), on physics ships");
        }
    }

    public static class SwivelTE extends TileEntity {
        boolean sway = true;
        @Nullable java.util.UUID gondolaId;

        @Nullable
        Gondola gondola(World w) {
            if (this.gondolaId == null) return null;
            for (Gondola g : w.getEntitiesWithinAABB(Gondola.class, new AxisAlignedBB(this.pos).grow(8)))
                if (g.getUniqueID().equals(this.gondolaId)) return g;
            return null;
        }

        @Override public NBTTagCompound writeToNBT(NBTTagCompound t) { super.writeToNBT(t); t.setBoolean("Sway", this.sway); if (this.gondolaId != null) t.setUniqueId("Gondola", this.gondolaId); return t; }
        @Override public void readFromNBT(NBTTagCompound t) { super.readFromNBT(t); this.sway = !t.hasKey("Sway") || t.getBoolean("Sway"); this.gondolaId = t.hasUniqueId("Gondola") ? t.getUniqueId("Gondola") : null; }
    }

    /** where a swivel is right now, and which way its host faces */
    static final class Pivot { Vec3d pos; float yaw; Pivot(Vec3d p, float y) { this.pos = p; this.yaw = y; } }

    // ------------------------------------------------------------------ the hanging cabin
    public static class Gondola extends EntityContraptionBase {
        static final DataParameter<Integer> HOST = EntityDataManager.createKey(Gondola.class, DataSerializers.VARINT);
        static final DataParameter<BlockPos> AT = EntityDataManager.createKey(Gondola.class, DataSerializers.BLOCK_POS);
        static final DataParameter<Float> YAW0 = EntityDataManager.createKey(Gondola.class, DataSerializers.FLOAT);
        static final DataParameter<Boolean> SWAY = EntityDataManager.createKey(Gondola.class, DataSerializers.BOOLEAN);
        /** chain conveyor host: the wheel, the chain (relative to the wheel) and the distance along it */
        static final DataParameter<BlockPos> WHEEL = EntityDataManager.createKey(Gondola.class, DataSerializers.BLOCK_POS);
        static final DataParameter<BlockPos> REL = EntityDataManager.createKey(Gondola.class, DataSerializers.BLOCK_POS);
        static final DataParameter<Float> CHAIN_T = EntityDataManager.createKey(Gondola.class, DataSerializers.FLOAT);
        static final DataParameter<Boolean> ON_CHAIN = EntityDataManager.createKey(Gondola.class, DataSerializers.BOOLEAN);

        public Contraption contraption;
        /** pendulum: swing angles (deg) about the cabin's x / z and their rates; host pivot history for its acceleration */
        public float swingX, swingZ, prevSwingX, prevSwingZ, yaw, prevYaw;
        private double vx, vz, velX, velZ;
        @Nullable private Vec3d p1;
        private int lost;
        /** the train we hang from (saved: entity numbers change on reload) */
        @Nullable private java.util.UUID hostId;

        public Gondola(World w) { super(w); this.setSize(1, 1); }

        @Override
        protected void entityInit() {
            super.entityInit();
            this.dataManager.register(HOST, -1);
            this.dataManager.register(AT, BlockPos.ORIGIN);
            this.dataManager.register(YAW0, 0F);
            this.dataManager.register(SWAY, true);
            this.dataManager.register(WHEEL, BlockPos.ORIGIN);
            this.dataManager.register(REL, BlockPos.ORIGIN);
            this.dataManager.register(CHAIN_T, 0F);
            this.dataManager.register(ON_CHAIN, false);
        }

        void initChain(BlockPos wheel, BlockPos rel, boolean sway) {
            this.dataManager.set(ON_CHAIN, true);
            this.dataManager.set(WHEEL, wheel); this.dataManager.set(REL, rel); this.dataManager.set(CHAIN_T, 0F);
            this.dataManager.set(SWAY, sway);
            Pivot p = this.chainPivot(false);
            this.dataManager.set(YAW0, p == null ? 0 : p.yaw);
            if (p != null) this.place(p, 0);
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        }

        /** Create 6 chain conveyor: glide along the chain at its speed, at each wheel carry on along the straightest chain */
        @Nullable
        Pivot chainPivot(boolean advance) {
            BlockPos wheel = this.dataManager.get(WHEEL), rel = this.dataManager.get(REL);
            TileEntity te = this.world.getTileEntity(wheel);
            if (!(te instanceof nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor)) return null;
            nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor c = (nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor) te;
            if (!c.links.contains(rel)) return null;
            double t = this.dataManager.get(CHAIN_T), len = c.chainLength(rel);
            if (advance && !this.world.isRemote) {
                t += Math.abs(c.getSpeed()) / 360F;
                if (t >= len) {
                    BlockPos next = wheel.add(rel);
                    TileEntity nt = this.world.getTileEntity(next);
                    if (!(nt instanceof nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor)) return null;
                    nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor n = (nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor) nt;
                    BlockPos back = BlockPos.ORIGIN.subtract(rel), best = null;
                    double bd = -2;
                    Vec3d dir = new Vec3d(rel.getX(), 0, rel.getZ()).normalize();
                    for (BlockPos l : n.links) {
                        if (l.equals(back) && n.links.size() > 1) continue;
                        double dot = new Vec3d(l.getX(), 0, l.getZ()).normalize().dotProduct(dir);
                        if (dot > bd) { bd = dot; best = l; }
                    }
                    if (best == null) return null;
                    t -= len; wheel = next; rel = best; c = n; len = c.chainLength(rel);
                    this.dataManager.set(WHEEL, wheel); this.dataManager.set(REL, rel);
                }
                this.dataManager.set(CHAIN_T, (float) t);
            }
            Vec3d a = c.chainStart(rel), b = c.chainEnd(rel);
            Vec3d at = a.add(b.subtract(a).scale(MathHelper.clamp(t / Math.max(0.01, len), 0, 1)));
            return new Pivot(at.addVector(0, 0.35, 0), (float) Math.toDegrees(Math.atan2(-(b.z - a.z), b.x - a.x)));
        }

        void init(Contraption c, BlockPos swivel, boolean sway) {
            this.contraption = c;
            this.dataManager.set(AT, swivel);
            this.dataManager.set(SWAY, sway);
            Pivot p = this.pivot();
            this.dataManager.set(YAW0, p == null ? 0 : p.yaw);
            if (p != null) this.place(p, 0);
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        }

        @Nullable @Override public Contraption attachedContraption() { return this.contraption; }

        void setSway(boolean on) { this.dataManager.set(SWAY, on); }

        /** find the swivel: on the train we are bound to, in the world / on a ship, or on a train that just picked it up */
        @Nullable
        Pivot pivot() {
            if (this.dataManager.get(ON_CHAIN)) return this.chainPivot(true);
            int host = this.dataManager.get(HOST);
            BlockPos at = this.dataManager.get(AT);
            if (host >= 0) {
                Entity e = this.world.getEntityByID(host);
                if (e instanceof EntityContraptionTrain && ((EntityContraptionTrain) e).attachedContraption() != null) {
                    EntityContraptionTrain t = (EntityContraptionTrain) e;
                    if (t.attachedContraption().blocks.get(at) != null && t.attachedContraption().blocks.get(at).getBlock() instanceof SwivelBlock) return onTrain(t, at);
                }
                if (this.world.isRemote) return null;
                this.hostId = null;
                this.dataManager.set(HOST, -1);   // the train is gone (disassembled): the swivel is a world block again where we last were
                Vec3d lp = this.getPositionVector().addVector(0, 1, 0);
                at = new BlockPos(MathHelper.floor(lp.x), MathHelper.floor(lp.y), MathHelper.floor(lp.z));
                this.dataManager.set(AT, at);
            }
            if (this.world.getBlockState(at).getBlock() instanceof SwivelBlock) {
                Vec3d c = LocoPhysInit.worldPos(this.world, at, this.world.isRemote);
                return new Pivot(c, LocoPhysInit.inShipyard(at) ? LocoPhysInit.worldYaw(this.world, at, this.world.isRemote) : 0);
            }
            if (this.world.isRemote) return null;
            // after a reload: our train by its id (entity numbers change; it may already be driving off, so not by distance)
            // (by UUID from the world's entity table: contraption entities ignore setPosition, so right after loading
            // both bounding boxes still sit at 0,0,0 and an area search finds nothing - that put the cabin down)
            if (this.hostId != null && this.world instanceof net.minecraft.world.WorldServer) {
                Entity e = ((net.minecraft.world.WorldServer) this.world).getEntityFromUuid(this.hostId);
                if (e instanceof EntityContraptionTrain && !e.isDead && ((EntityContraptionTrain) e).attachedContraption() != null) {
                    EntityContraptionTrain t = (EntityContraptionTrain) e;
                    IBlockState st = t.attachedContraption().blocks.get(at);
                    if (st != null && st.getBlock() instanceof SwivelBlock) {
                        this.dataManager.set(HOST, t.getEntityId());
                        return onTrain(t, at);
                    }
                }
            }
            // the host became a physics car (Valkyrien Skies ship): the swivel now sits in ship space
            BlockPos onShip = LocoPhysInit.shipBlockNear(this.world, this.getPositionVector().addVector(0, 1, 0), LocoExtras.GONDOLA_SWIVEL);
            if (onShip != null) {
                this.dataManager.set(AT, onShip);
                return new Pivot(LocoPhysInit.worldPos(this.world, onShip, false), LocoPhysInit.worldYaw(this.world, onShip, false));
            }
            // the host assembled into a train: find the swivel in a nearby train, close to where we last were
            Vec3d last = this.getPositionVector().addVector(0, 1, 0);
            for (EntityContraptionTrain t : this.world.getEntitiesWithinAABB(EntityContraptionTrain.class, new AxisAlignedBB(this.posX - 24, this.posY - 24, this.posZ - 24, this.posX + 24, this.posY + 24, this.posZ + 24))) {
                Contraption c = t.attachedContraption();
                if (c == null) continue;
                for (Map.Entry<BlockPos, IBlockState> en : c.blocks.entrySet()) {
                    if (!(en.getValue().getBlock() instanceof SwivelBlock)) continue;
                    Pivot p = onTrain(t, en.getKey());
                    if (p.pos.squareDistanceTo(last) < 9) {
                        this.dataManager.set(HOST, t.getEntityId());
                        this.hostId = t.getUniqueID();
                        this.dataManager.set(AT, en.getKey());
                        this.dataManager.set(YAW0, p.yaw - this.yaw);   // keep the cabin's heading
                        return p;
                    }
                }
            }
            return null;
        }

        static Pivot onTrain(EntityContraptionTrain t, BlockPos local) { return onTrain(t, local, 1); }

        /** the swivel's centre on a train, at partial tick pt (render: the same interpolation the train body draws with) */
        static Pivot onTrain(EntityContraptionTrain t, BlockPos local, float pt) {
            Vec3d f0 = t.assemblyForward();
            float theta = t.prevTheta + MathHelper.wrapDegrees(t.theta - t.prevTheta) * pt, pitch = t.prevPitch + (t.pitch - t.prevPitch) * pt;
            Matrix4d m = new Matrix4d().rotateY(Math.toRadians(theta)).rotate(Math.toRadians(pitch), -f0.z, 0, f0.x);
            Vector3d v = m.transformPosition(new Vector3d(local.getX(), local.getY(), local.getZ()));
            double x = t.prevPosX + (t.posX - t.prevPosX) * pt, y = t.prevPosY + (t.posY - t.prevPosY) * pt, z = t.prevPosZ + (t.posZ - t.prevPosZ) * pt;
            return new Pivot(new Vec3d(x + v.x, y + v.y, z + v.z), theta);
        }

        /** cabin origin (the block under the swivel) hangs 1 below the pivot, pendulum around the pivot */
        private void place(Pivot p, float dummy) {
            this.yaw = MathHelper.wrapDegrees(p.yaw - this.dataManager.get(YAW0));
            this.setPositionInternal(p.pos.x, p.pos.y - 1, p.pos.z);   // render swings it about the pivot (1 above)
        }

        @Override
        public void onUpdate() {
            super.onUpdate();
            this.setFire(0);
            if (this.contraption == null) { if (!this.world.isRemote) this.setDead(); return; }
            this.prevYaw = this.yaw; this.prevSwingX = this.swingX; this.prevSwingZ = this.swingZ;
            Pivot p = this.pivot();
            if (p == null) {
                if (!this.world.isRemote && ++this.lost > 200) this.putDown();   // 10 s: hosts load a little after us
                return;
            }
            this.lost = 0;
            this.swing(p.pos);
            this.place(p, 0);
            if (!this.contraption.poufs.isEmpty())
                this.contraption.updatePoufs(this.world, this.posX, this.posY, this.posZ, this.matrix(1));
        }

        /**
         * damped pendulum (length ~1.6 blocks to the cabin's centre) driven by the pivot's acceleration, in the cabin's frame.
         * 12-10: the acceleration is the change of a smoothed velocity (raw second differences of the client's train
         * position, which gets nudged by server syncs and kinks at slope ends, kicked the cabin 20-35 deg into pylons),
         * the input is capped at 3 m/s2 and the swing at 12 deg, like a real cable car cabin.
         */
        private void swing(Vec3d now) {
            if (!this.dataManager.get(SWAY)) { this.swingX = this.swingZ = 0; this.vx = this.vz = 0; this.p1 = now; this.velX = this.velZ = 0; return; }
            if (this.p1 != null) {
                double dt = 0.05, L = 1.6, g = 9.81, damp = 2.5;
                double nvx = (now.x - this.p1.x) / dt, nvz = (now.z - this.p1.z) / dt;
                if (Math.abs(nvx) > 40 || Math.abs(nvz) > 40) { nvx = this.velX; nvz = this.velZ; }   // teleport / re-sync: no kick
                double svx = this.velX + (nvx - this.velX) * 0.25, svz = this.velZ + (nvz - this.velZ) * 0.25;
                double ax = MathHelper.clamp((svx - this.velX) / dt, -3, 3), az = MathHelper.clamp((svz - this.velZ) / dt, -3, 3);
                this.velX = svx; this.velZ = svz;
                double sx = Math.toRadians(this.swingX), sz = Math.toRadians(this.swingZ);
                // swingX tips toward -z when the pivot accelerates toward +z (the cabin lags), swingZ likewise on x
                double accX = -(g / L) * Math.sin(sx) + (az / L) * Math.cos(sx) - damp * this.vx;
                double accZ = -(g / L) * Math.sin(sz) - (ax / L) * Math.cos(sz) - damp * this.vz;
                this.vx += accX * dt; this.vz += accZ * dt;
                this.swingX = (float) MathHelper.clamp(Math.toDegrees(sx + this.vx * dt), -12, 12);
                this.swingZ = (float) MathHelper.clamp(Math.toDegrees(sz + this.vz * dt), -12, 12);
            }
            this.p1 = now;
        }

        Matrix4d matrix(float pt) {
            float yaw = this.prevYaw + MathHelper.wrapDegrees(this.yaw - this.prevYaw) * pt;
            float sx = this.prevSwingX + (this.swingX - this.prevSwingX) * pt, sz = this.prevSwingZ + (this.swingZ - this.prevSwingZ) * pt;
            return new Matrix4d().rotateX(Math.toRadians(sx)).rotateZ(Math.toRadians(sz)).rotateY(Math.toRadians(yaw));
        }

        /** back to blocks, level, under the swivel (or where the cabin is now if the swivel is gone) */
        void putDown() {
            if (this.contraption == null) { this.setDead(); return; }
            int rot = Math.floorMod(Math.round(this.yaw / 90F), 4);
            BlockPos origin = new BlockPos(MathHelper.floor(this.posX), MathHelper.floor(this.posY), MathHelper.floor(this.posZ));
            for (Map.Entry<BlockPos, IBlockState> e : this.contraption.blocks.entrySet()) {
                BlockPos l = e.getKey();
                BlockPos r = rot == 0 ? l : rot == 1 ? new BlockPos(-l.getZ(), l.getY(), l.getX()) : rot == 2 ? new BlockPos(-l.getX(), l.getY(), -l.getZ()) : new BlockPos(l.getZ(), l.getY(), -l.getX());
                BlockPos at = origin.add(r);
                IBlockState st = nl.melonstudios.create.util.BlockRotationHelper.rotate(e.getValue(), EnumFacing.Axis.Y, Rotation.values()[rot]);
                if (!this.world.getBlockState(at).getBlock().isReplaceable(this.world, at)) continue;
                this.world.setBlockState(at, st);
                TileEntity te = this.contraption.tileEntities.get(l);
                if (te != null) {
                    te.setPos(at);
                    TileEntity copy = TileEntity.create(this.world, te.writeToNBT(new NBTTagCompound()));
                    if (copy != null) { copy.validate(); this.world.setTileEntity(at, copy); }
                }
            }
            if (rot == 0) nl.melonstudios.create.entity.EntityGlueBox.respawn(this.world, this.contraption.glueBoxes, origin::add);   // keep it glued
            this.contraption = null;
            this.world.playSound(null, origin, SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.BLOCKS, 0.5f, 1.2f);
            this.setDead();
        }

        @Override public void placeBlocks() { this.putDown(); }

        @SideOnly(Side.CLIENT)
        @Nullable
        private Pivot renderPivot(float pt) {
            if (this.dataManager.get(ON_CHAIN)) return null;
            Entity e = this.world.getEntityByID(this.dataManager.get(HOST));
            if (!(e instanceof EntityContraptionTrain) || ((EntityContraptionTrain) e).attachedContraption() == null) return null;
            BlockPos at = this.dataManager.get(AT);
            IBlockState st = ((EntityContraptionTrain) e).attachedContraption().blocks.get(at);
            return st != null && st.getBlock() instanceof SwivelBlock ? onTrain((EntityContraptionTrain) e, at, pt) : null;
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void applyRenderTransforms(float pt) {
            Pivot host = this.renderPivot(pt);   // on a train: hang from where the train body is drawn this frame (no tick lag)
            if (host != null) GlStateManager.translate(host.pos.x, host.pos.y, host.pos.z);
            else GlStateManager.translate(MathHelper.clampedLerp(this.prevPosX, this.posX, pt), MathHelper.clampedLerp(this.prevPosY, this.posY, pt) + 1, MathHelper.clampedLerp(this.prevPosZ, this.posZ, pt));
            float sx = this.prevSwingX + (this.swingX - this.prevSwingX) * pt, sz = this.prevSwingZ + (this.swingZ - this.prevSwingZ) * pt;
            GlStateManager.rotate(sx, 1, 0, 0);   // pendulum about the swivel's pivot
            GlStateManager.rotate(sz, 0, 0, 1);
            GlStateManager.translate(0, -1, 0);
            GlStateManager.rotate(this.prevYaw + MathHelper.wrapDegrees(this.yaw - this.prevYaw) * pt, 0, 1, 0);
            GlStateManager.translate(-0.5F, -0.5F, -0.5F);
        }

        private NBTTagCompound state() {
            NBTTagCompound t = new NBTTagCompound();
            t.setLong("At", this.dataManager.get(AT).toLong());
            t.setFloat("Yaw0", this.dataManager.get(YAW0));
            t.setBoolean("Sway", this.dataManager.get(SWAY));
            t.setFloat("Yaw", this.yaw);
            if (this.hostId != null) t.setUniqueId("Host", this.hostId);
            if (this.dataManager.get(ON_CHAIN)) { t.setLong("Wheel", this.dataManager.get(WHEEL).toLong()); t.setLong("Rel", this.dataManager.get(REL).toLong()); t.setFloat("ChainT", this.dataManager.get(CHAIN_T)); }
            return t;
        }

        private void loadState(NBTTagCompound t) {
            this.dataManager.set(AT, BlockPos.fromLong(t.getLong("At")));
            this.dataManager.set(YAW0, t.getFloat("Yaw0"));
            this.dataManager.set(SWAY, !t.hasKey("Sway") || t.getBoolean("Sway"));
            this.yaw = this.prevYaw = t.getFloat("Yaw");
            this.hostId = t.hasUniqueId("Host") ? t.getUniqueId("Host") : null;
            if (t.hasKey("Wheel")) { this.dataManager.set(ON_CHAIN, true); this.dataManager.set(WHEEL, BlockPos.fromLong(t.getLong("Wheel"))); this.dataManager.set(REL, BlockPos.fromLong(t.getLong("Rel"))); this.dataManager.set(CHAIN_T, t.getFloat("ChainT")); }
        }

        @Override
        protected void readEntityFromNBT(NBTTagCompound c) {
            this.loadState(c.getCompoundTag("Gondola"));
            if (!c.hasKey("Contraption")) { this.contraption = null; return; }
            this.contraption = new Contraption(this);
            this.contraption.loadNBT(c.getCompoundTag("Contraption"));
            super.readEntityFromNBT(c);
        }

        @Override
        protected void writeEntityToNBT(NBTTagCompound c) {
            if (this.contraption != null) c.setTag("Contraption", this.contraption.saveNBT(new NBTTagCompound()));
            c.setTag("Gondola", this.state());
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
                throw new RuntimeException("Failed to read gondola spawn data", e);
            }
            super.readSpawnData(buf);
        }

        @Override public World getWorld() { return this.world; }
        @Override public int getCombinedLight(BlockPos contraptionPos, int min) { return this.world.getCombinedLight(this.getPosition(), min); }
    }
}
