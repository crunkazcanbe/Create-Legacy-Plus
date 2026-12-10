/*
 * Create Propulsion port for Create: Aerodyne Propulsion (1.12.2, Valkyrien Skies 1).
 * Ported from Create Propulsion (MIT, (c) 2025 Sergey Feduk / Propulsion Team): thruster / creative / ion thruster
 * logic, redstone magnet dipole force, optical sensors, tilt adapter, burners, Stirling engine, lodestone tracker.
 * Vector / RCS / solid fuel thruster behaviour follows Create Propulsion: Simulated (Propulsion Team,
 * GPL-3.0-or-later) - those parts of this file are GPL-3.0-or-later. Licences + credits: META-INF/propulsion/.
 */
package nl.melonstudios.create.aerodyne;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.kinetics.KineticPropagator;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.TileEntitySplitShaftBase;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class PropTiles {
    private PropTiles() { }

    static Vector3d vec(EnumFacing f) { return new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ()); }

    static Vector3d centre(BlockPos p) { return new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    // ================================================================== thrusters
    /**
     * Every Propulsion thruster. An EngineTE (kinds THRUSTER, CREATIVE_THRUSTER, ION_THRUSTER, VECTOR_THRUSTER,
     * SOLID_THRUSTER, RCS_THRUSTER) so Gadgets & Gizmos / OpenComputers / the Flight Controller HUD see it like every
     * Aerodyne engine: spool, thrustN, heat and the computer throttle (ocThrottle) keep their meaning. FACING = exhaust.
     */
    public static class ThrusterTE extends EngineTE {
        int creativeIdx = 3;
        float obstruction = 1;
        /** solid fuel thruster */
        final ItemStackHandler solid = new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) { return TileEntityFurnace.getItemBurnTime(stack) > 0; }

            @Override
            protected void onContentsChanged(int slot) { ThrusterTE.this.markDirty(); }
        };
        int burnLeft;
        boolean solidLit, wasPowered;
        /** RCS: which nozzles fire (bit per EnumFacing index) - synced for the flames */
        public int rcsMask;
        private int syncSig2;
        private long lastSync2;
        private double fuelDebt2;

        public ThrusterTE() { this(Kind.THRUSTER); }

        public ThrusterTE(Kind kind) { super(kind); }

        boolean acceptsSolid(ItemStack s) { return TileEntityFurnace.getItemBurnTime(s) > 0; }

        void cycleCreative(int d, EntityPlayer p) {
            int n = PropContent.Cfg.creativeSteps.length;
            this.creativeIdx = Math.floorMod(this.creativeIdx + d, n);
            AdBlocks.say(p, "createaerodyne.prop.creative_power", PropContent.Cfg.creativeSteps[this.creativeIdx]);
            this.sync();
        }

        double maxThrust() {
            switch (this.kind) {
                case CREATIVE_THRUSTER: return PropContent.Cfg.creativeSteps[MathHelper.clamp(this.creativeIdx, 0, PropContent.Cfg.creativeSteps.length - 1)] * 1000.0;
                case ION_THRUSTER: return PropContent.Cfg.ionThrust;
                case VECTOR_THRUSTER: return PropContent.Cfg.vectorThrust;
                case SOLID_THRUSTER: return PropContent.Cfg.solidThrust;
                case RCS_THRUSTER: return PropContent.Cfg.rcsThrust;
                default: return PropContent.Cfg.thrusterThrust;
            }
        }

        boolean fullRcs() { return this.world != null && this.world.getBlockState(this.pos).getBlock() == PropContent.RCS; }

        @Override
        public void update() {
            if (this.world == null) return;
            if (this.world.isRemote) { this.clientTick2(); return; }
            long t = this.world.getTotalWorldTime();
            EnumFacing f = this.facing();
            int[] rs = new int[6];
            for (EnumFacing s : EnumFacing.VALUES) rs[s.getIndex()] = this.world.getRedstonePower(this.pos.offset(s), s);
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            ShipLink.Command cmd = ShipLink.command(ship, t);

            if (this.kind == Kind.RCS_THRUSTER) { this.rcs(f, rs, ship, cmd, t); return; }

            // ---------------- throttle: redstone (vector thruster: back face only, its sides steer), ship, computer
            int red = 0;
            for (EnumFacing s : EnumFacing.VALUES) {
                if (this.kind == Kind.VECTOR_THRUSTER ? s == f.getOpposite() : s != f) red = Math.max(red, rs[s.getIndex()]);
            }
            double target = red / 15.0;
            if (cmd != null) target = Math.max(target, -f.getFrontOffsetY() > 0.7 ? cmd.lift : Math.max(0, cmd.throttle));
            if (!Double.isNaN(this.ocThrottle)) target = this.ocThrottle;
            target = MathHelper.clamp(target, 0, 1);

            if (t % 10 == 0) {
                this.obstruction = this.obstruction(f);
                if (this.kind == Kind.THRUSTER || this.kind == Kind.VECTOR_THRUSTER) AdTiles.pullInto(this.world, this.pos, f, this.fuel);
            }

            // ---------------- feed
            double q = 1;
            switch (this.kind) {
                case THRUSTER:
                case VECTOR_THRUSTER: {
                    FluidStack fs = this.fuel.getFluid();
                    q = fs == null || fs.amount <= 0 ? 0 : AdContent.quality(fs);
                    if (fs != null) this.fuelName = fs.getLocalizedName();
                    break;
                }
                case ION_THRUSTER: q = this.energy.getEnergyStored() > 0 ? 1 : 0; break;
                case SOLID_THRUSTER: {
                    boolean powered = red > 0 || cmd != null && (cmd.launch || cmd.throttle > 0.95) || !Double.isNaN(this.ocThrottle) && this.ocThrottle > 0.5;
                    if (powered && !this.wasPowered && !this.solidLit) {
                        this.solidLit = true;
                        this.world.playSound(null, this.pos, AdContent.sIgnite, net.minecraft.util.SoundCategory.BLOCKS, 1.5F, 1.1F);
                    }
                    this.wasPowered = powered;
                    if (this.solidLit && this.burnLeft <= 0) this.nextGrain(f);
                    if (this.solidLit && this.burnLeft > 0) this.burnLeft--;
                    target = this.solidLit && this.burnLeft > 0 ? 1 : 0;
                    q = target;
                    if (target == 0) this.solidLit = false;
                    break;
                }
                default:
            }
            this.throttle = target;
            if (q <= 0) target = 0;

            // ---------------- spool (Propulsion thrusters answer fast)
            this.spool += MathHelper.clamp(target - this.spool, -0.15, this.kind == Kind.SOLID_THRUSTER ? 0.25 : 0.1);
            if (this.spool < 0.002 && target == 0) this.spool = 0;
            double s = this.spool;

            // ---------------- burn
            if (s > 0) {
                if (this.kind == Kind.THRUSTER || this.kind == Kind.VECTOR_THRUSTER) {
                    this.fuelDebt2 += PropContent.Cfg.thrusterFuelPerTick * s / Math.max(0.2, q);
                    if (this.fuelDebt2 >= 1) {
                        int n = (int) this.fuelDebt2;
                        this.fuelDebt2 -= n;
                        FluidStack got = this.fuel.drainInternal(n, true);
                        if (got == null || got.amount < n) this.spool *= 0.9F;
                    }
                } else if (this.kind == Kind.ION_THRUSTER) {
                    int use = (int) Math.ceil(PropContent.Cfg.ionFePerTick * s);
                    int got = this.energy.use(use);
                    if (got < use) this.spool *= (float) got / Math.max(1, use);
                }
            }
            this.heat = (float) MathHelper.clamp(this.heat + (s > 0.5 ? 0.0004 : -0.0006), 0, 1);

            // ---------------- thrust (+ vector gimbal)
            double qq = this.kind == Kind.THRUSTER || this.kind == Kind.VECTOR_THRUSTER ? Math.min(1.3, Math.max(0.3, q)) : 1;
            double thrust = this.maxThrust() * this.spool * qq * this.obstruction;
            this.thrustN = thrust;
            if (this.kind == Kind.VECTOR_THRUSTER) {
                double maxA = PropContent.Cfg.vectorMaxAngle;
                double[] want = EngineTE.gimbalTargets(f, this.pos, rs, ship, this.spool > 0.05 ? cmd : null, maxA, 1);
                this.gimA += MathHelper.clamp((float) want[0] - this.gimA, -3F, 3F);
                this.gimB += MathHelper.clamp((float) want[1] - this.gimB, -3F, 3F);
            }
            this.force = thrust == 0 || ship == null ? null : this.thrustVector(f, thrust);
            if (PropContent.Cfg.thrusterDamage && t % 5 == 0 && this.spool > 0.3 && this.kind != Kind.ION_THRUSTER) this.burn(f, ship);
            this.maybeSync2(t);
        }

        /** Propulsion's obstruction check: every solid block in the first n blocks of the exhaust costs 1/n of the thrust */
        float obstruction(EnumFacing f) {
            int n = Math.max(1, PropContent.Cfg.obstructionLength), hit = 0;
            BlockPos p = this.pos;
            for (int i = 0; i < n; i++) {
                p = p.offset(f);
                IBlockState s = this.world.getBlockState(p);
                if (s.getMaterial().blocksMovement()) hit++;
            }
            return 1 - (float) hit / n;
        }

        /** next solid fuel item: from the slot, else pulled through the open hatch (any inventory behind) */
        private void nextGrain(EnumFacing f) {
            ItemStack in = this.solid.getStackInSlot(0);
            if (in.isEmpty()) {
                TileEntity behind = this.world.getTileEntity(this.pos.offset(f.getOpposite()));
                if (behind != null && behind.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f)) {
                    IItemHandler h = behind.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, f);
                    if (h != null) for (int i = 0; i < h.getSlots(); i++) {
                        ItemStack sim = h.extractItem(i, 1, true);
                        if (!sim.isEmpty() && this.acceptsSolid(sim)) { this.solid.insertItem(0, h.extractItem(i, 1, false), false); break; }
                    }
                }
                in = this.solid.getStackInSlot(0);
            }
            if (in.isEmpty()) return;
            int burn = TileEntityFurnace.getItemBurnTime(in);
            ItemStack container = in.getItem().getContainerItem(in);
            this.solid.extractItem(0, 1, false);
            if (!container.isEmpty() && this.solid.getStackInSlot(0).isEmpty()) this.solid.setStackInSlot(0, container);
            this.burnLeft = Math.max(20, (int) (burn * PropContent.Cfg.solidBurnFactor));
        }

        /**
         * RCS: single = one nozzle along FACING; full = four nozzles around FACING. A nozzle fires on redstone into the
         * side it points to (single: any side) or when its push turns the ship the way the helm / controller asks.
         */
        private void rcs(EnumFacing f, int[] rs, @Nullable PhysicsObject ship, @Nullable ShipLink.Command cmd, long t) {
            EnumFacing[] nozzles;
            if (this.fullRcs()) {
                nozzles = new EnumFacing[4];
                int i = 0;
                for (EnumFacing s : EnumFacing.VALUES) if (s.getAxis() != f.getAxis()) nozzles[i++] = s;
            } else nozzles = new EnumFacing[]{f};
            Vector3dc com = ship != null && cmd != null ? ShipLink.com(ship) : null;
            Vector3d total = new Vector3d();
            int mask = 0;
            double power = 0;
            for (EnumFacing n : nozzles) {
                double p = 0;
                if (nozzles.length == 1) {
                    for (EnumFacing s : EnumFacing.VALUES) if (s != f.getOpposite()) p = Math.max(p, rs[s.getIndex()] / 15.0);
                } else p = rs[n.getIndex()] / 15.0;
                if (com != null) {
                    Vector3d r = centre(this.pos).sub(com.x(), com.y(), com.z());
                    Vector3d push = vec(n).negate();
                    double k = cmd.demand.dot(r.cross(push, new Vector3d())) / Math.max(1.5, r.length());
                    if (k > 0.05) p = Math.max(p, Math.min(1, k * 2));
                }
                if (!Double.isNaN(this.ocThrottle)) p = this.ocThrottle;
                if (p > 0.02) {
                    mask |= 1 << n.getIndex();
                    total.add(vec(n).mul(-p * PropContent.Cfg.rcsThrust * this.obstruction));
                    power = Math.max(power, p);
                }
            }
            if (t % 10 == 0) this.obstruction = this.obstruction(f);
            this.throttle = power;
            this.spool = (float) power;
            this.thrustN = total.length();
            this.rcsMask = mask;
            this.force = mask == 0 || ship == null ? null : total;
            this.maybeSync2(t);
        }

        private void burn(EnumFacing f, @Nullable PhysicsObject ship) {
            Vector3d a = centre(this.pos).add(vec(f).mul(0.6));
            Vector3d d = vec(f).mul(3.0 * Math.min(1, this.spool));
            if (ship != null) {
                ShipLink.posToWorld(ship, a, false);
                ShipLink.dirToWorld(ship, d, false);
            }
            AxisAlignedBB box = new AxisAlignedBB(a.x, a.y, a.z, a.x + d.x, a.y + d.y, a.z + d.z).grow(0.6);
            for (EntityLivingBase e : this.world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
                e.setFire(3);
                e.attackEntityFrom(DamageSource.IN_FIRE, 2.0F);
            }
        }

        private void maybeSync2(long t) {
            int sig = Math.round(this.spool * 40) * 31 + Math.round(this.gimA * 2) * 7 + Math.round(this.gimB * 2) * 1013
                    + this.rcsMask * 104729 + this.creativeIdx * 7919 + (this.solidLit ? 1 << 22 : 0);
            if (sig != this.syncSig2 && t - this.lastSync2 >= 2) {
                this.syncSig2 = sig;
                this.lastSync2 = t;
                this.sync();
            } else if (t % 100 == 0) this.markDirty();
        }

        private void clientTick2() {
            this.prevSpool = this.cSpool;
            this.prevGimA = this.cGimA;
            this.prevGimB = this.cGimB;
            this.cSpool += (this.spool - this.cSpool) * 0.3F;
            this.cGimA += (this.gimA - this.cGimA) * 0.3F;
            this.cGimB += (this.gimB - this.cGimB) * 0.3F;
            PropFx.thrusterTick(this);
        }

        @Override
        public ITextComponent status() {
            String feed;
            switch (this.kind) {
                case ION_THRUSTER: feed = this.energy.getEnergyStored() + " FE"; break;
                case CREATIVE_THRUSTER: feed = PropContent.Cfg.creativeSteps[MathHelper.clamp(this.creativeIdx, 0, PropContent.Cfg.creativeSteps.length - 1)] + " kN max"; break;
                case SOLID_THRUSTER: feed = this.solid.getStackInSlot(0).getCount() + "x " + this.solid.getStackInSlot(0).getDisplayName() + (this.solidLit ? ", BURNING " + this.burnLeft / 20 + " s" : ""); break;
                case RCS_THRUSTER: feed = "no fuel"; break;
                default: feed = this.fuel.getFluidAmount() + " mB";
            }
            return new TextComponentTranslation("createaerodyne.prop.status", this.getBlockType().getLocalizedName(), Math.round(this.throttle * 100),
                    Math.round(this.thrustN / 100) / 10.0, feed, this.fuelName.isEmpty() ? "-" : this.fuelName, Math.round(this.obstruction * 100));
        }

        @Override
        protected void save(NBTTagCompound tag) {
            super.save(tag);
            tag.setInteger("Creative", this.creativeIdx);
            tag.setFloat("Obstruction", this.obstruction);
            tag.setTag("Solid", this.solid.serializeNBT());
            tag.setInteger("BurnLeft", this.burnLeft);
            tag.setBoolean("SolidLit", this.solidLit);
            tag.setInteger("Rcs", this.rcsMask);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            super.load(tag);
            this.creativeIdx = tag.hasKey("Creative") ? tag.getInteger("Creative") : 3;
            this.obstruction = tag.hasKey("Obstruction") ? tag.getFloat("Obstruction") : 1;
            this.solid.deserializeNBT(tag.getCompoundTag("Solid"));
            this.burnLeft = tag.getInteger("BurnLeft");
            this.solidLit = tag.getBoolean("SolidLit");
            this.rcsMask = tag.getInteger("Rcs");
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return this.kind == Kind.THRUSTER || this.kind == Kind.VECTOR_THRUSTER;
            if (cap == CapabilityEnergy.ENERGY) return this.kind == Kind.ION_THRUSTER;
            if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return this.kind == Kind.SOLID_THRUSTER;
            return super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && (this.kind == Kind.THRUSTER || this.kind == Kind.VECTOR_THRUSTER))
                return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.fuel);
            if (cap == CapabilityEnergy.ENERGY && this.kind == Kind.ION_THRUSTER) return CapabilityEnergy.ENERGY.cast(this.energy);
            if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && this.kind == Kind.SOLID_THRUSTER)
                return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.solid);
            return super.getCapability(cap, side);
        }

        @Override
        void creativeFill() {
            if (this.kind == Kind.ION_THRUSTER) { this.energy.set(Integer.MAX_VALUE); this.sync(); return; }
            if (this.kind == Kind.SOLID_THRUSTER) { this.solid.setStackInSlot(0, new ItemStack(net.minecraft.init.Items.BLAZE_ROD, 64)); this.sync(); return; }
            if (this.kind != Kind.THRUSTER && this.kind != Kind.VECTOR_THRUSTER) return;
            FluidStack k = AdTiles.defaultFuel(this.fuel.getCapacity());
            if (k != null && (this.fuel.getFluid() == null || this.fuel.getFluid().isFluidEqual(k))) this.fuel.setFluid(k);
            this.sync();
        }
    }

    // ================================================================== Redstone Magnet
    /**
     * Propulsion's magnet: a dipole along FACING (flipped for an S pole) with strength = redstone / 15. Every powered
     * magnet on a ship feels every other powered magnet (ground or other ship) within range: the dipole-dipole force
     * of Propulsion's MagnetForceAttachment (falls off with r^4), applied at the magnet in world space. The dipole
     * torque term is not applied (VS1 block forces act at a point; the force's own lever torque is).
     */
    public static class MagnetTE extends LPTileBase implements ITickable {
        static final Set<MagnetTE> LIVE = ConcurrentHashMap.newKeySet();
        boolean south;
        int redstone;
        public volatile Vector3d force;
        /** world-space position / moment, updated each server tick */
        final Vector3d wp = new Vector3d(), wm = new Vector3d();
        @Nullable
        private PhysicsObject ship;

        @Override
        public void update() {
            if (this.world == null || this.world.isRemote) return;
            this.redstone = this.world.isBlockIndirectlyGettingPowered(this.pos);
            IBlockState st = this.world.getBlockState(this.pos);
            if (!(st.getBlock() instanceof PropBlocks.Magnet)) return;
            boolean on = this.redstone > 0;
            if (st.getValue(PropBlocks.POWERED) != on) this.world.setBlockState(this.pos, st.withProperty(PropBlocks.POWERED, on), 3);
            this.ship = ShipLink.ship(this.world, this.pos);
            this.wp.set(centre(this.pos));
            this.wm.set(vec(st.getValue(AdBlocks.FACING))).mul(this.south ? -1 : 1);
            if (this.ship != null) {
                ShipLink.posToWorld(this.ship, this.wp, false);
                ShipLink.dirToWorld(this.ship, this.wm, false);
            }
            if (!on) { LIVE.remove(this); this.force = null; return; }
            LIVE.add(this);
            if (this.ship == null) { this.force = null; return; }
            Vector3d sum = new Vector3d();
            double range2 = PropContent.Cfg.magnetRange * PropContent.Cfg.magnetRange;
            for (MagnetTE o : LIVE) {
                if (o == this || o.isInvalid() || o.world != this.world || o.redstone <= 0 || o.ship == this.ship) continue;
                Vector3d r = new Vector3d(this.wp).sub(o.wp);   // from B to A
                double d2 = r.lengthSquared();
                if (d2 > range2) continue;
                double d = Math.sqrt(Math.max(d2, 0.5));
                r.normalize();
                double c = PropContent.Cfg.magnetStrength / 3.0 * (this.redstone / 15.0) * (o.redstone / 15.0);
                double k = 3.0 * c / (d * d * d * d);
                double mAr = this.wm.dot(r), mBr = o.wm.dot(r), mAB = this.wm.dot(o.wm);
                Vector3d f = new Vector3d(o.wm).mul(mAr).add(new Vector3d(this.wm).mul(mBr)).add(new Vector3d(r).mul(mAB - 5 * mAr * mBr)).mul(k);
                if (f.isFinite()) sum.add(f);
            }
            this.force = sum.lengthSquared() < 1e-6 ? null : sum;
        }

        @Override
        public void invalidate() {
            super.invalidate();
            LIVE.remove(this);
        }

        @Override
        public void onChunkUnload() {
            super.onChunkUnload();
            LIVE.remove(this);
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setBoolean("South", this.south); }

        @Override
        protected void load(NBTTagCompound tag) { this.south = tag.getBoolean("South"); }
    }

    // ================================================================== Optical sensors
    public static class OpticalTE extends LPTileBase implements ITickable {
        int range = 16;
        @Nullable
        String filter;
        public int signal;
        /** distance to the hit (beam length), synced */
        public float dist;

        boolean inline() { return this.world != null && this.world.getBlockState(this.pos).getBlock() == PropContent.INLINE_OPTICAL; }

        int effectiveRange() { return this.inline() ? PropContent.Cfg.inlineRange : MathHelper.clamp(this.range, 1, PropContent.Cfg.opticalMaxRange); }

        void configure(EntityPlayer p, ItemStack held) {
            if (!held.isEmpty()) {
                Block b = ((ItemBlock) held.getItem()).getBlock();
                this.filter = b.getRegistryName() == null ? null : b.getRegistryName().toString();
            } else if (p.isSneaking()) {
                if (this.filter != null) this.filter = null;
                else this.range = Math.max(2, this.range - 2);
            } else {
                this.range = this.range + 2 > PropContent.Cfg.opticalMaxRange ? 2 : this.range + 2;
            }
            AdBlocks.say(p, "createaerodyne.prop.optical", this.effectiveRange(), this.filter == null ? "-" : this.filter, this.signal);
            this.sync();
        }

        @Override
        public void update() {
            if (this.world == null || this.world.isRemote || this.world.getTotalWorldTime() % 2 != 0) return;
            IBlockState st = this.world.getBlockState(this.pos);
            if (!(st.getBlock() instanceof PropBlocks.Optical)) return;
            EnumFacing f = st.getValue(AdBlocks.FACING);
            int r = this.effectiveRange();
            Vector3d a = centre(this.pos).add(vec(f).mul(0.52)), b = centre(this.pos).add(vec(f).mul(0.5 + r));
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            if (ship != null) {
                ShipLink.posToWorld(ship, a, false);
                ShipLink.posToWorld(ship, b, false);
            }
            RayTraceResult hit = this.world.rayTraceBlocks(new Vec3d(a.x, a.y, a.z), new Vec3d(b.x, b.y, b.z), false, true, false);
            int sig = 0;
            float d = r;
            if (hit != null && hit.typeOfHit == RayTraceResult.Type.BLOCK) {
                d = (float) hit.hitVec.distanceTo(new Vec3d(a.x, a.y, a.z));
                ResourceLocation id = this.world.getBlockState(hit.getBlockPos()).getBlock().getRegistryName();
                boolean match = this.filter == null || id != null && this.filter.equals(id.toString());
                if (match) sig = this.inline() ? 15 : MathHelper.clamp(15 - (int) (14 * d / r), 1, 15);
            }
            float dq = Math.round(d * 4) / 4F;
            if (sig != this.signal) {
                this.signal = sig;
                boolean on = sig > 0;
                if (st.getValue(PropBlocks.POWERED) != on) this.world.setBlockState(this.pos, st.withProperty(PropBlocks.POWERED, on), 3);
                this.world.notifyNeighborsOfStateChange(this.pos, st.getBlock(), false);
                this.world.notifyNeighborsOfStateChange(this.pos.offset(f.getOpposite()), st.getBlock(), false);
                this.dist = dq;
                this.sync();
            } else if (Math.abs(dq - this.dist) > 0.2) {
                this.dist = dq;
                this.sync();
            }
        }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setInteger("Range", this.range);
            if (this.filter != null) tag.setString("Filter", this.filter);
            tag.setInteger("Signal", this.signal);
            tag.setFloat("Dist", this.dist);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.range = tag.hasKey("Range") ? tag.getInteger("Range") : 16;
            this.filter = tag.hasKey("Filter") ? tag.getString("Filter") : null;
            this.signal = tag.getInteger("Signal");
            this.dist = tag.getFloat("Dist");
        }
    }

    // ================================================================== Tilt Adapter
    /**
     * Propulsion's Tilt Adapter on Create Legacy+ kinetics: the output half turns (at the input speed, like a sequenced
     * gearshift) until it reaches the angle set by redstone, then stops and holds. Plus side minus minus side, 15 =
     * Cfg.tiltMaxAngle. Axis X: north +/south -, axis Z and Y: east +/west -.
     */
    public static class TiltTE extends TileEntitySplitShaftBase {
        public float angle;
        int dir;
        private boolean reattach;

        @Override
        public float getRotationSpeedModifier(EnumFacing side) {
            if (this.hasSource() && side == this.getSourceFacing()) return 1F;
            return this.dir;
        }

        double target() {
            if (this.world == null) return 0;
            EnumFacing.Axis a = this.getState().getValue(com.melonstudios.melonlib.misc.BlockStateProperties.AXIS);
            EnumFacing plus = a == EnumFacing.Axis.X ? EnumFacing.NORTH : EnumFacing.EAST;
            int p = this.world.getRedstonePower(this.pos.offset(plus), plus);
            int m = this.world.getRedstonePower(this.pos.offset(plus.getOpposite()), plus.getOpposite());
            return (p - m) / 15.0 * PropContent.Cfg.tiltMaxAngle;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote) return;
            if (this.reattach) { this.reattach = false; KineticPropagator.handleAdded(this.world, this.pos, this); return; }
            double tgt = this.target();
            float step = Math.abs(this.getSpeed()) * 3 / 10F;
            double diff = tgt - this.angle;
            // the shaft below us keeps turning ~1 tick after we stop (re-link lag): stop that much early, so a bearing ends on the target
            int want = step <= 0 || Math.abs(diff) <= Math.max(0.5, this.dir != 0 ? step * 1.25 : step / 2) ? 0 : (int) Math.signum(diff);
            if (want != this.dir) {
                if (want == 0 && this.dir != 0) this.angle = (float) tgt;
                this.dir = want;
                KineticPropagator.handleRemoved(this.world, this.pos, this);
                this.reattach = true;
                this.markDirty();
                return;
            }
            if (this.dir != 0) {
                this.angle += this.dir * step;
                if (Math.signum(tgt - this.angle) != this.dir) this.angle = (float) tgt;
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setFloat("TiltAngle", this.angle);
            nbt.setInteger("TiltDir", this.dir);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.angle = nbt.getFloat("TiltAngle");
            this.dir = nbt.getInteger("TiltDir");
        }
    }

    // ================================================================== Liquid / Solid Burner
    public static class BurnerTE extends LPTileBase implements ITickable, AdTiles.Status {
        final FluidTank tank = new FluidTank(4000) {
            @Override
            public boolean canFillFluidType(FluidStack fs) { return AdContent.quality(fs) > 0; }
        };
        final ItemStackHandler items = new ItemStackHandler(1) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) { return TileEntityFurnace.getItemBurnTime(stack) > 0; }
        };
        int burn;
        double debt;

        boolean liquid() { return this.world.getBlockState(this.pos).getBlock() == PropContent.LIQUID_BURNER; }

        @Override
        public void update() {
            if (this.world == null || this.world.isRemote) return;
            IBlockState st = this.world.getBlockState(this.pos);
            if (!(st.getBlock() instanceof PropBlocks.Burner)) return;
            boolean stop = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
            boolean lit = false;
            if (!stop) {
                if (this.liquid()) {
                    if (this.world.getTotalWorldTime() % 20 == 0) AdTiles.pullInto(this.world, this.pos, EnumFacing.UP, this.tank);
                    FluidStack fs = this.tank.getFluid();
                    if (fs != null && fs.amount > 0) {
                        this.debt += PropContent.Cfg.liquidBurnerFuelPerTick / Math.max(0.2, AdContent.quality(fs));
                        if (this.debt >= 1) { int n = (int) this.debt; this.debt -= n; this.tank.drainInternal(n, true); }
                        lit = true;
                    }
                } else {
                    if (this.burn <= 0) {
                        ItemStack in = this.items.getStackInSlot(0);
                        if (!in.isEmpty()) {
                            this.burn = TileEntityFurnace.getItemBurnTime(in);
                            ItemStack c = in.getItem().getContainerItem(in);
                            this.items.extractItem(0, 1, false);
                            if (!c.isEmpty() && this.items.getStackInSlot(0).isEmpty()) this.items.setStackInSlot(0, c);
                        }
                    }
                    if (this.burn > 0) { this.burn--; lit = true; }
                }
            }
            if (st.getValue(AeroBlocks.LIT) != lit) this.world.setBlockState(this.pos, st.withProperty(AeroBlocks.LIT, lit), 3);
            if (this.world.getTotalWorldTime() % 100 == 0) this.markDirty();
        }

        @Override
        public ITextComponent status() {
            boolean lit = this.world.getBlockState(this.pos).getValue(AeroBlocks.LIT);
            String fuel = this.liquid() ? this.tank.getFluidAmount() + " mB" : this.items.getStackInSlot(0).getCount() + " items, " + this.burn / 20 + " s";
            return new TextComponentTranslation("createaerodyne.prop.burner", this.getBlockType().getLocalizedName(), lit ? "lit" : "out", fuel);
        }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound()));
            tag.setTag("Items", this.items.serializeNBT());
            tag.setInteger("Burn", this.burn);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.tank.readFromNBT(tag.getCompoundTag("Tank"));
            this.items.deserializeNBT(tag.getCompoundTag("Items"));
            this.burn = tag.getInteger("Burn");
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && this.world != null) return this.liquid();
            if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && this.world != null) return !this.liquid();
            return super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && this.world != null && this.liquid()) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank);
            if (cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY && this.world != null && !this.liquid()) return CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.items);
            return super.getCapability(cap, side);
        }
    }

    // ================================================================== Stirling Engine
    public static class StirlingTE extends TileEntityKineticGeneratorBase {
        boolean running;

        @Override
        public float getGeneratedSpeed() { return this.running ? PropContent.Cfg.stirlingRpm : 0; }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.world.getTotalWorldTime() % 10 != 0) return;
            boolean run = PropBlocks.Burner.heatBelow(this.world, this.pos) && this.world.isBlockIndirectlyGettingPowered(this.pos) == 0;
            if (run != this.running) {
                this.running = run;
                this.updateGeneratedRotation();
                this.markDirty();
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setBoolean("Running", this.running);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.running = nbt.getBoolean("Running");
        }
    }

    /** the reaction wheel is a shaft that spins; its torque comes from the block (PropBlocks.ReactionWheel) */
    public static class WheelTE extends nl.melonstudios.create.tileentity.TileEntityShaft { }

    // ================================================================== Lodestone Tracker
    /**
     * 1.12 has no lodestones: the tracker follows the compass it holds - a compass renamed "x y z" points to that
     * block, any other compass to the world spawn - and powers the side(s) facing the target (0-15 by how well
     * they line up, also on a ship).
     */
    public static class LodestoneTE extends LPTileBase implements ITickable {
        ItemStack compass = ItemStack.EMPTY;
        final int[] out = new int[6];

        void use(EntityPlayer p, EnumHand hand) {
            ItemStack held = p.getHeldItem(hand);
            if (this.compass.isEmpty() && held.getItem() == net.minecraft.init.Items.COMPASS) {
                this.compass = held.splitStack(1);
            } else if (!this.compass.isEmpty() && held.isEmpty() && p.isSneaking()) {
                p.setHeldItem(hand, this.compass);
                this.compass = ItemStack.EMPTY;
            }
            BlockPos t = this.target();
            AdBlocks.say(p, "createaerodyne.prop.lodestone", t == null ? "-" : t.getX() + " " + t.getY() + " " + t.getZ());
            this.sync();
        }

        @Nullable
        BlockPos target() {
            if (this.compass.isEmpty()) return null;
            if (this.compass.hasDisplayName()) {
                String[] s = this.compass.getDisplayName().trim().split("[ ,]+");
                if (s.length == 3) try {
                    return new BlockPos(Integer.parseInt(s[0]), Integer.parseInt(s[1]), Integer.parseInt(s[2]));
                } catch (NumberFormatException ignored) { }
            }
            return this.world.getSpawnPoint();
        }

        int power(EnumFacing side) { return this.out[side.getIndex()]; }

        @Override
        public void update() {
            if (this.world == null || this.world.isRemote || this.world.getTotalWorldTime() % 10 != 0) return;
            BlockPos t = this.target();
            int[] nw = new int[6];
            if (t != null) {
                Vector3d here = centre(this.pos);
                PhysicsObject ship = ShipLink.ship(this.world, this.pos);
                if (ship != null) ShipLink.posToWorld(ship, here, false);
                Vector3d to = centre(t).sub(here);
                to.y = 0;
                if (to.lengthSquared() > 1) {
                    to.normalize();
                    for (EnumFacing s : EnumFacing.HORIZONTALS) {
                        Vector3d d = vec(s);
                        if (ship != null) ShipLink.dirToWorld(ship, d, false);
                        nw[s.getIndex()] = (int) Math.round(15 * Math.max(0, d.dot(to)));
                    }
                }
            }
            if (!java.util.Arrays.equals(nw, this.out)) {
                System.arraycopy(nw, 0, this.out, 0, 6);
                this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
            }
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setTag("Compass", this.compass.writeToNBT(new NBTTagCompound())); }

        @Override
        protected void load(NBTTagCompound tag) { this.compass = new ItemStack(tag.getCompoundTag("Compass")); }
    }
}
