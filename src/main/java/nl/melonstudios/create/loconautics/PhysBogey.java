package nl.melonstudios.create.loconautics;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import nl.melonstudios.create.block.train.BlockBogey;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.tileentity.train.TileEntityBogey;
import org.apache.logging.log4j.LogManager;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.UUID;

/**
 * Physics Bogey / Motor Bogey: a Create bogey (same look, same TESR: wheels turn, the frame swivels into curves) that
 * holds a physics car on the rails. Sneak + right-click with an empty hand assembles the car standing on it (or puts a
 * stopped one back down). It has no collision box of its own, so the wheel / rail contact is entirely ours (PhysTrain).
 * One bogey per car - the "hub" - runs the rail solver from VS's force callback and syncs the gauges.
 */
public final class PhysBogey {
    private PhysBogey() { }

    @ParametersAreNonnullByDefault
    @MethodsReturnNonnullByDefault
    public static class Block extends BlockBogey implements IBlockForceProvider {
        public final boolean motor;

        public Block(boolean motor) {
            super(false);
            this.motor = motor;
            this.setHardness(2.5F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

        /** no PhysX shape: the wheels touch the rails through our contact forces only */
        @Nullable
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !p.isSneaking() || !p.getHeldItemMainhand().isEmpty()) return false;
            if (w.isRemote) return true;
            PhysicsObject ship = LocoPhys.ship(w, pos);
            if (ship == null) LocoPhys.assemble(w, pos, p);
            else LocoPhys.disassemble(w, pos, p, ship);
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            if (!w.isRemote) {
                PhysicsObject ship = LocoPhys.ship(w, pos);
                PhysTrain t = ship == null ? null : LocoPhys.TRAINS.get(ship.getUuid());
                if (t != null) t.forget(pos);
            }
            super.breakBlock(w, pos, s);
        }

        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag flag) {
            tip.add(TextFormatting.GRAY + "Loconautics physics train bogey" + (this.motor ? " - " + TextFormatting.GOLD + "driven" : " - trailing"));
            tip.add(TextFormatting.DARK_GRAY + "Two per car, on straight track. Sneak + right-click (empty hand) to assemble");
            if (this.motor) tip.add(TextFormatting.DARK_GRAY + "Pulls with the notch of the driver's Analog Controller (any car of the train)");
        }

        // ---- Valkyrien Skies force callback (physics thread): the hub bogey solves the whole car
        @Nullable
        @Override
        public Vector3dc getBlockForceInWorldSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            PhysTrain t = LocoPhys.TRAINS.get(ship.getUuid());
            if (t != null && pos.equals(t.hub)) {
                try {
                    t.solve(ship.getPhysicsCalculations(), ship);
                } catch (Throwable e) {
                    if (!warned) { warned = true; LogManager.getLogger("create").error("Loconautics physics: rail solver failed", e); }
                }
            }
            return null;
        }

        private static boolean warned;

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) { return null; }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }
    }

    /**
     * The bogey's tile: keeps its rail anchor and derail state through saves, spins / swivels the wheels on the client,
     * and on the hub also carries the car's gauge values to the client (PhysView) plus smoke and sparks.
     */
    public static class TE extends TileEntityBogey implements ITickable, LocoPhysInit.PhysView {
        boolean wantPhysics;
        @Nullable BlockPos anchor;
        @Nullable EnumFacing heading;
        int derail = -1;
        // synced visuals
        float swivelTarget, spin;
        boolean sparks, hubFlag;
        // hub: synced gauge values
        double vSpeed, vBrake, vPipe = 1, vOdo, vTraction, vFlange, vThrottle;
        int vNotch, vDerailed;
        long[] smoke = new long[0];
        /** hub: brake hoses to draw, one per coupling (my coupler, the other car, its coupler) */
        long[] hoseMine = new long[0], hoseTheirs = new long[0];
        UUID[] hoseOther = new UUID[0];
        private int lastSent;
        /** hub, server: the car this tile reports for (its couplings go into the save) */
        @Nullable transient PhysTrain train;
        @Nullable net.minecraft.nbt.NBTTagList savedLinks;

        private boolean motor() { return this.getBlockType() instanceof Block && ((Block) this.getBlockType()).motor; }

        private EnumFacing.Axis axis() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof BlockBogey ? s.getValue(BlockTrack.AXIS) : EnumFacing.Axis.Z;
        }

        @Override
        public void update() {
            if (this.world.isRemote) { this.clientTick(); return; }
            PhysicsObject ship = LocoPhys.ship(this.world, this.pos);
            if (ship == null) return;
            PhysTrain t = LocoPhys.train(this.world, ship);
            boolean fresh = !t.byPos.containsKey(this.pos);
            PhysTrain.Bogey b = t.bogey(this.pos, this.motor(), this.axis());
            if (fresh) {
                if (b.anchor == null && this.anchor != null) { b.anchor = this.anchor; b.heading = this.heading == null ? EnumFacing.NORTH : this.heading; }
                if (this.derail >= 0 && this.derail < PhysTrain.Derail.values().length) b.derailed = PhysTrain.Derail.values()[this.derail];
                if (b.derailed != null) t.announced.add(b.pos);   // no second announcement after a reload
                if (this.savedLinks != null && this.savedLinks.tagCount() > 0 && t.links.length == 0) t.pendingLinks = this.savedLinks;
                this.savedLinks = null;
            }
            if (this.wantPhysics) { t.wantPhysics = true; this.wantPhysics = false; this.markDirty(); }
            if (this.pos.equals(t.hub)) t.serverTick(ship, this);
            else if (this.hubFlag) { this.hubFlag = false; this.sync(); }
            // own visuals: swivel, wheel speed, sparks
            float spinNow = (float) (b.along / 20.0 / 0.5 * 180 / Math.PI) * (b.axis == EnumFacing.Axis.X ? -1 : 1);
            boolean sparkNow = b.derailed != null ? Math.abs(t.speed) > 1 : b.slip || t.brake > 0.6 && Math.abs(b.along) > 3 || b.ratio > LocoPhys.Cfg.flangeLimit * 0.7;
            int key = Math.round(b.swivel) * 31 + Math.round(spinNow * 4) + (sparkNow ? 7777 : 0);
            if (key != this.lastSent && this.world.getTotalWorldTime() % 4 == (this.pos.hashCode() & 3)) {
                this.swivelTarget = b.swivel;
                this.spin = spinNow;
                this.sparks = sparkNow;
                this.lastSent = key;
                this.sync();
            }
            if (this.world.getTotalWorldTime() % 20 == 0) {
                int d = b.derailed == null ? -1 : b.derailed.ordinal();
                if (b.anchor != null && (!b.anchor.equals(this.anchor) || b.heading != this.heading) || d != this.derail) {
                    this.anchor = b.anchor; this.heading = b.heading; this.derail = d;
                    this.markDirty();
                }
            }
        }

        /** hub only: the car's numbers for gauges / dashboards / goggles on the client */
        void publish(PhysTrain t) {
            this.hubFlag = true;
            this.train = t;
            if (this.world.getTotalWorldTime() % 40 == 0) this.markDirty();
            this.vSpeed = t.speed; this.vBrake = t.brake; this.vPipe = t.pipe; this.vOdo = t.odometer;
            this.vTraction = t.tractionKn; this.vFlange = t.worstFlange; this.vNotch = t.notchShown; this.vDerailed = t.derailed();
            this.vThrottle = t.throttle;
            long[] sm = new long[t.smokestacks.size()];
            for (int i = 0; i < sm.length; i++) sm[i] = t.smokestacks.get(i).toLong();
            this.smoke = sm;
            if (this.world.getTotalWorldTime() % 3 == 0) this.sync();
        }

        // ---- PhysView (client: synced values)
        @Override public double speed() { return this.vSpeed; }
        @Override public int notch() { return this.vNotch; }
        @Override public double brake() { return this.vBrake; }
        @Override public double pipe() { return this.vPipe; }
        @Override public double odometer() { return this.vOdo; }
        @Override public double traction() { return this.vTraction; }
        @Override public double flange() { return this.vFlange; }
        @Override public int derailed() { return this.vDerailed; }

        private void clientTick() {
            this.prevWheelAngle = this.wheelAngle;
            this.wheelAngle += this.spin;
            this.prevYaw = this.yaw;
            this.yaw += (this.swivelTarget - this.yaw) * 0.3F;
            PhysicsObject ship = null;
            if (this.hubFlag) {
                ship = LocoPhys.ship(this.world, this.pos);
                if (ship != null) LocoPhys.CLIENT_HUBS.put(ship.getUuid(), new WeakReference<>(this));
            }
            boolean smoke = this.hubFlag && this.smoke.length > 0;
            if (!smoke && !this.sparks) return;
            if (ship == null) ship = LocoPhys.ship(this.world, this.pos);
            if (ship == null) return;
            ShipTransform t = ship.getShipTransformationManager().getRenderTransform();
            if (t == null) return;
            if (this.sparks) {
                Vector3d p = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() - 0.05, this.pos.getZ() + 0.5);
                t.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
                for (int i = 0; i < 3; i++)
                    this.world.spawnParticle(i == 0 ? EnumParticleTypes.LAVA : EnumParticleTypes.CRIT, p.x + (this.world.rand.nextDouble() - 0.5),
                            p.y, p.z + (this.world.rand.nextDouble() - 0.5), (this.world.rand.nextDouble() - 0.5) * 0.4, 0.15, (this.world.rand.nextDouble() - 0.5) * 0.4);
            }
            if (smoke) {
                double work = Math.max(Math.abs(this.vThrottle), Math.min(1, Math.abs(this.vSpeed) / 20));
                for (long l : this.smoke) {
                    if (this.world.rand.nextFloat() > 0.15 + work * 0.85) continue;
                    BlockPos s = BlockPos.fromLong(l);
                    Vector3d p = new Vector3d(s.getX() + 0.5, s.getY() + 1.1, s.getZ() + 0.5);
                    t.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
                    this.world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, p.x, p.y, p.z, 0, 0.05 + work * 0.12, 0);
                    if (work > 0.5) this.world.spawnParticle(EnumParticleTypes.CLOUD, p.x, p.y + 0.2, p.z, 0, 0.08, 0);
                }
            }
        }

        // ---- save + sync
        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setBoolean("WantPhysics", this.wantPhysics);
            if (this.anchor != null) { tag.setLong("Anchor", this.anchor.toLong()); tag.setByte("Heading", (byte) (this.heading == null ? 2 : this.heading.getIndex())); }
            tag.setByte("Derail", (byte) this.derail);
            tag.setFloat("Swivel", this.swivelTarget);
            tag.setFloat("Spin", this.spin);
            tag.setBoolean("Sparks", this.sparks);
            if (this.train != null && this.world != null && !this.world.isRemote) tag.setTag("Links", this.train.saveLinks());
            if (this.hubFlag) {
                NBTTagCompound v = new NBTTagCompound();
                v.setDouble("Speed", this.vSpeed); v.setDouble("Brake", this.vBrake); v.setDouble("Pipe", this.vPipe);
                v.setDouble("Odo", this.vOdo); v.setDouble("Traction", this.vTraction); v.setDouble("Flange", this.vFlange);
                v.setDouble("Throttle", this.vThrottle);
                v.setInteger("Notch", this.vNotch); v.setInteger("Derailed", this.vDerailed);
                int[] sm = new int[this.smoke.length * 3];
                for (int i = 0; i < this.smoke.length; i++) {
                    BlockPos b = BlockPos.fromLong(this.smoke[i]);
                    sm[i * 3] = b.getX(); sm[i * 3 + 1] = b.getY(); sm[i * 3 + 2] = b.getZ();
                }
                v.setIntArray("Smoke", sm);
                if (this.train != null) {
                    net.minecraft.nbt.NBTTagList hl = new net.minecraft.nbt.NBTTagList();
                    for (PhysTrain.Link l : this.train.links) {
                        NBTTagCompound h = new NBTTagCompound();
                        h.setLong("M", l.mine.toLong()); h.setLong("T", l.theirs.toLong()); h.setUniqueId("O", l.other.id);
                        hl.appendTag(h);
                    }
                    v.setTag("Hoses", hl);
                }
                tag.setTag("Hub", v);
            }
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.wantPhysics = tag.getBoolean("WantPhysics");
            this.anchor = tag.hasKey("Anchor") ? BlockPos.fromLong(tag.getLong("Anchor")) : null;
            this.heading = tag.hasKey("Heading") ? EnumFacing.getFront(tag.getByte("Heading")) : null;
            this.derail = tag.hasKey("Derail") ? tag.getByte("Derail") : -1;
            this.swivelTarget = tag.getFloat("Swivel");
            this.spin = tag.getFloat("Spin");
            this.sparks = tag.getBoolean("Sparks");
            this.hubFlag = tag.hasKey("Hub");
            if (tag.hasKey("Links")) this.savedLinks = tag.getTagList("Links", 10);
            if (this.hubFlag) {
                NBTTagCompound v = tag.getCompoundTag("Hub");
                this.vSpeed = v.getDouble("Speed"); this.vBrake = v.getDouble("Brake"); this.vPipe = v.getDouble("Pipe");
                this.vOdo = v.getDouble("Odo"); this.vTraction = v.getDouble("Traction"); this.vFlange = v.getDouble("Flange");
                this.vThrottle = v.getDouble("Throttle");
                this.vNotch = v.getInteger("Notch"); this.vDerailed = v.getInteger("Derailed");
                int[] sm = v.getIntArray("Smoke");
                this.smoke = new long[sm.length / 3];
                for (int i = 0; i < this.smoke.length; i++) this.smoke[i] = new BlockPos(sm[i * 3], sm[i * 3 + 1], sm[i * 3 + 2]).toLong();
                net.minecraft.nbt.NBTTagList hl = v.getTagList("Hoses", 10);
                this.hoseMine = new long[hl.tagCount()]; this.hoseTheirs = new long[hl.tagCount()]; this.hoseOther = new UUID[hl.tagCount()];
                for (int i = 0; i < hl.tagCount(); i++) {
                    NBTTagCompound h = hl.getCompoundTagAt(i);
                    this.hoseMine[i] = h.getLong("M"); this.hoseTheirs[i] = h.getLong("T"); this.hoseOther[i] = h.getUniqueId("O");
                }
            }
        }

        @Override
        public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

        @Nullable
        @Override
        public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

        @Override
        public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

        @Override
        public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) { return oldState.getBlock() != newState.getBlock(); }

        void sync() {
            this.markDirty();
            if (this.world != null && !this.world.isRemote) {
                IBlockState s = this.world.getBlockState(this.pos);
                this.world.notifyBlockUpdate(this.pos, s, s, 3);
            }
        }
    }
}
