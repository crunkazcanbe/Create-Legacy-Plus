package nl.melonstudios.create.aerodyne;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import nl.melonstudios.create.legacyplus.LPTileBase;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * One tile entity for every fuel/energy engine: Brass Turbojet, the two turbofan tail blocks (they are the "master" of
 * their intake + core line), the Bell Rocket Engine and the Arc Beam Thruster. Server tick: inputs -> throttle ->
 * spool -> fuel -> thrust + gimbal -> {@link #force} (ship space, read by the VS physics thread). Client tick:
 * particles + looping sound; the TESR draws rotors, gimbals and the glowing plume from the synced fields.
 */
@net.minecraftforge.fml.common.Optional.Interface(iface = "li.cil.oc.api.network.SimpleComponent", modid = "opencomputers")
public class EngineTE extends LPTileBase implements ITickable, AdTiles.Status, li.cil.oc.api.network.SimpleComponent {
    public enum Kind {
        TURBOJET(true, false, true), VECTOR(true, true, true), AFTERBURNER(true, false, true), ROCKET(false, true, false), BEAM(false, false, false),
        /** 3x3x5 airliner turbofan (AirlinerTE) */
        AIRLINER(true, false, true),
        /** Create Propulsion ports (Prop*.java): they override update() but keep spool / thrustN / heat / ocThrottle so the
         *  Gadgets & Gizmos bridge (AerodyneBridge, instanceof EngineTE) reads + throttles them like every other engine */
        THRUSTER(false, false, false), CREATIVE_THRUSTER(false, false, false), ION_THRUSTER(false, false, false),
        VECTOR_THRUSTER(false, true, false), SOLID_THRUSTER(false, false, false), RCS_THRUSTER(false, false, false);
        final boolean turbine, gimbal, reverser;

        Kind(boolean turbine, boolean gimbal, boolean reverser) {
            this.turbine = turbine;
            this.gimbal = gimbal;
            this.reverser = reverser;
        }

        boolean fan() { return this == VECTOR || this == AFTERBURNER; }
    }

    Kind kind;
    final FluidTank fuel = new FluidTank(4000) {
        @Override
        public boolean canFillFluidType(FluidStack fs) { return AdContent.quality(fs) > 0 && !(EngineTE.this.kind == Kind.ROCKET && AdContent.isOxidizer(fs)); }
    };
    final FluidTank oxidizer = new FluidTank(6000) {
        @Override
        public boolean canFillFluidType(FluidStack fs) { return AdContent.isOxidizer(fs); }
    };
    final Battery energy = new Battery();

    /** FE buffer of the Arc Beam Thruster (receive only from outside) */
    static final class Battery extends EnergyStorage {
        Battery() { super(200000, 20000, 0); }

        int use(int n) {
            int u = Math.min(this.energy, n);
            this.energy -= u;
            return u;
        }

        void set(int e) { this.energy = Math.max(0, Math.min(this.capacity, e)); }
    }

    /** synced to clients */
    public float spool, gimA, gimB, heat;
    public boolean abLit, overheated, formed;
    public int ignition, cores;
    /** last fluid name burnt (status + tint) */
    String fuelName = "";

    /** server */
    double throttle;
    private double fuelDebt, oxDebt;
    private int energyDebt;
    public volatile Vector3d force;
    double thrustN;
    private long lastSync;
    private int syncSig;
    private final int[] rs = new int[6];
    private final List<BlockPos> corePos = new ArrayList<>();
    @Nullable
    private BlockPos intakePos;

    /** computer overrides (OpenComputers), NaN = not set */
    double ocThrottle = Double.NaN, ocGimA = Double.NaN, ocGimB = Double.NaN;
    @Nullable Boolean ocAfterburner;
    private int bellWarned;

    /** client */
    public float rotor, prevRotor, cGimA, cGimB, prevGimA, prevGimB, cSpool, prevSpool;
    @Nullable
    public Object loopSound;

    public EngineTE() { this(Kind.TURBOJET); }

    public EngineTE(Kind kind) { this.kind = kind; }

    public EnumFacing facing() {
        IBlockState s = this.world.getBlockState(this.pos);
        return s.getPropertyKeys().contains(AdBlocks.FACING) ? s.getValue(AdBlocks.FACING) : EnumFacing.NORTH;
    }

    double maxAngle() { return this.kind == Kind.ROCKET ? AdContent.Cfg.rocketMaxAngle : AdContent.Cfg.vectorNozzleMaxAngle; }

    // ================================================================== tick
    @Override
    public void update() {
        if (this.world == null) return;
        if (this.world.isRemote) {
            this.clientTick();
            return;
        }
        long t = this.world.getTotalWorldTime();
        EnumFacing f = this.facing();
        if (this.kind.fan() && (t % 20 == 0 || !this.formed && t % 5 == 0)) this.scanFan(f);
        for (EnumFacing s : EnumFacing.VALUES) this.rs[s.getIndex()] = this.world.getRedstonePower(this.pos.offset(s), s);
        PhysicsObject ship = ShipLink.ship(this.world, this.pos);
        ShipLink.Command cmd = ShipLink.command(ship, t);

        // ---------------- throttle
        double red = this.redstoneThrottle(f);
        double target = red, trim = 0;
        boolean wantAb = false;
        if (cmd != null) {
            // engines that push mostly up (in ship space) follow the lift channel, the rest the forward throttle
            double want = -f.getFrontOffsetY() > 0.7 ? cmd.lift : cmd.throttle;
            target = Math.max(red, want);
            if (want < 0 && red == 0) target = want;
            wantAb = cmd.afterburner && target > 0.9;
            // differential throttle (like a quadcopter / twin-engine yaw): an engine whose push turns the ship the way
            // the controller wants runs a bit harder, the opposite one a bit softer. Stabilises VTOL lift jets.
            // The trim acts on the thrust straight away (like bleed / nozzle trim), not through the slow spool: a
            // 2 s spool lag in the levelling loop let ships pitch ~15 degrees on lift-off and slide backwards.
            if (ship != null && target > 0.02) {
                Vector3dc com = ShipLink.com(ship);
                if (com != null) {
                    Vector3d r = new Vector3d(this.pos.getX() + 0.5 - com.x(), this.pos.getY() + 0.5 - com.y(), this.pos.getZ() + 0.5 - com.z());
                    Vector3d dir = new Vector3d(-f.getFrontOffsetX(), -f.getFrontOffsetY(), -f.getFrontOffsetZ());
                    double k = cmd.demand.dot(r.cross(dir, new Vector3d())) / Math.max(1.5, r.length());
                    trim = MathHelper.clamp(0.6 * k, -target, 1.0 - target);
                }
            }
        }
        if (!Double.isNaN(this.ocThrottle)) { target = this.ocThrottle; trim = 0; }
        if (this.ocAfterburner != null) wantAb = this.ocAfterburner && target > 0.5;
        if (!this.kind.reverser) target = Math.max(0, target);
        if (this.kind.fan() && !this.formed) target = 0;
        if (this.kind == Kind.AFTERBURNER) {
            for (EnumFacing s : EnumFacing.VALUES) if (s.getAxis() != f.getAxis() && this.rs[s.getIndex()] > 0) wantAb = target > 0.5;
        } else wantAb = false;
        if (this.kind == Kind.AFTERBURNER && this.ocAfterburner != null) wantAb = this.ocAfterburner && target > 0.5;
        this.throttle = target;

        // ---------------- fuel / power available?
        if (t % 10 == 0) this.refuel(f);
        double quality = this.fuelQuality();
        boolean fed = quality > 0;
        if (this.kind == Kind.BEAM) fed = this.energy.getEnergyStored() > 0;
        if (!fed) { target = 0; trim = 0; }

        // ---------------- heat + afterburner
        this.abLit = wantAb && fed && !this.overheated;
        double heatIn = this.abLit ? 0.0011 : this.kind == Kind.ROCKET ? 0.0004 * Math.abs(this.spool) : 0;
        this.heat = (float) MathHelper.clamp(this.heat + heatIn - 0.0006, 0, 1.2);
        if (this.heat >= 1.0) this.overheated = true;
        if (this.overheated && this.heat < 0.5) this.overheated = false;
        if (this.overheated && this.kind == Kind.ROCKET) target = Math.min(target, 0.6);

        // ---------------- spool / ignition
        if (this.kind == Kind.ROCKET) {
            if (target > 0.05) {
                if (this.ignition < 40) {
                    if (this.ignition == 0) this.world.playSound(null, this.pos, AdContent.sIgnite, net.minecraft.util.SoundCategory.BLOCKS, 2.0F, 0.8F);
                    this.ignition++;
                    target = 0;
                }
            } else this.ignition = 0;
            this.spool += MathHelper.clamp(target - this.spool, -0.12, 0.08);
        } else if (this.kind == Kind.BEAM) {
            this.spool += MathHelper.clamp(target - this.spool, -0.2, 0.1);
        } else {
            double up = this.abLit ? 0.05 : 0.025;
            this.spool += MathHelper.clamp(target - this.spool, -0.02, up);
        }
        if (Math.abs(this.spool) < 0.002 && target == 0) this.spool = 0;

        // ---------------- burn fuel
        double s = Math.abs(this.spool);
        if (s > 0 && fed) {
            if (this.kind == Kind.BEAM) {
                int use = (int) Math.ceil(AdContent.Cfg.beamEnergyPerTick * s);
                int got = this.energy.use(use);
                if (got < use) this.spool *= (float) got / Math.max(1, use);
            } else {
                double per;
                switch (this.kind) {
                    case TURBOJET: per = AdContent.Cfg.turbojetFuelPerTick; break;
                    case ROCKET: per = AdContent.Cfg.rocketFuelPerTick; break;
                    default: per = AdContent.Cfg.turbofanFuelPerTickPerCore * this.cores
                            + (this.abLit ? AdContent.Cfg.afterburnerFuelPerTickPerCore * this.cores : 0);
                }
                this.fuelDebt += per * Math.max(0.15, s) / Math.max(0.2, quality);
                if (this.fuelDebt >= 1) {
                    int n = (int) this.fuelDebt;
                    this.fuelDebt -= n;
                    if (this.drainFuel(n) < n) { this.spool *= 0.9F; }
                }
                if (this.kind == Kind.ROCKET && !AdContent.isPremixed(this.fuel.getFluid())) {
                    this.oxDebt += AdContent.Cfg.rocketOxidizerPerTick * Math.max(0.15, s);
                    if (this.oxDebt >= 1) {
                        int n = (int) this.oxDebt;
                        this.oxDebt -= n;
                        FluidStack got = this.oxidizer.drainInternal(n, true);
                        if (got == null || got.amount < n) this.spool *= 0.8F;
                    }
                }
            }
        }

        // ---------------- thrust + gimbal
        double max;
        switch (this.kind) {
            case TURBOJET: max = AdContent.Cfg.turbojetThrust; break;
            case ROCKET: max = AdContent.Cfg.rocketThrust; break;
            case BEAM: max = AdContent.Cfg.beamThrust; break;
            default: max = AdContent.Cfg.turbofanThrustPerCore * this.cores;
        }
        double q = this.kind == Kind.BEAM ? 1 : Math.min(1.3, Math.max(0.3, quality));
        double eff = this.spool > 0.02 ? MathHelper.clamp(this.spool + trim, 0, 1) : this.spool;
        double thrust = max * eff * q * (this.abLit ? AdContent.Cfg.afterburnerMultiplier : 1);
        this.thrustN = thrust;
        if (this.kind.gimbal) this.steer(f, ship, cmd);
        this.force = thrust == 0 || ship == null ? null : this.thrustVector(f, thrust);

        if (AdContent.Cfg.plumeDamage && t % 5 == 0 && this.spool > 0.3) this.burnEntities(f, ship);
        if (AdContent.Cfg.exhaustProcessing && t % 5 == 0 && this.spool > 0.3 && this.kind != Kind.BEAM) this.processItems(f, ship);
        if (this.kind == Kind.ROCKET && t % 100 == 0 && target > 0.05 && this.bellBlocked() && this.bellWarned++ < 3) {
            Vector3d w = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
            if (ship != null) ShipLink.posToWorld(ship, w, false);
            for (net.minecraft.entity.player.EntityPlayer pl : this.world.playerEntities)
                if (pl.getDistanceSq(w.x, w.y, w.z) < 48 * 48) AdBlocks.say(pl, "createaerodyne.rocket.bell_blocked");
        }
        this.maybeSync(t);
    }

    double redstoneThrottle(EnumFacing f) {
        int r = 0;
        if (this.kind.fan()) {
            if (this.intakePos != null) r = this.world.isBlockIndirectlyGettingPowered(this.intakePos);
            for (BlockPos c : this.corePos) r = Math.max(r, this.world.isBlockIndirectlyGettingPowered(c));
            r = Math.max(r, this.rs[f.getOpposite().getIndex()]);
        } else if (this.kind.gimbal) {
            r = this.rs[f.getOpposite().getIndex()];
        } else {
            for (EnumFacing s : EnumFacing.VALUES) if (s != f) r = Math.max(r, this.rs[s.getIndex()]);
        }
        return r / 15.0;
    }

    // ================================================================== gimbal
    /** the two gimbal axes for an exhaust direction (world/ship block axes) */
    static EnumFacing[] gimbalAxes(EnumFacing f) {
        switch (f.getAxis()) {
            case Y: return new EnumFacing[]{EnumFacing.EAST, EnumFacing.SOUTH};
            case X: return new EnumFacing[]{EnumFacing.UP, EnumFacing.SOUTH};
            default: return new EnumFacing[]{EnumFacing.UP, EnumFacing.EAST};
        }
    }

    private static Vector3d vec(EnumFacing f) { return new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ()); }

    private void steer(EnumFacing f, @Nullable PhysicsObject ship, @Nullable ShipLink.Command cmd) {
        double maxA = this.maxAngle();
        double[] want = gimbalTargets(f, this.pos, this.rs, ship, Math.abs(this.spool) > 0.05 ? cmd : null, maxA, Math.signum(this.spool));
        if (!Double.isNaN(this.ocGimA)) want[0] = MathHelper.clamp(this.ocGimA, -maxA, maxA);
        if (!Double.isNaN(this.ocGimB)) want[1] = MathHelper.clamp(this.ocGimB, -maxA, maxA);
        this.gimA += MathHelper.clamp((float) want[0] - this.gimA, -2.5F, 2.5F);
        this.gimB += MathHelper.clamp((float) want[1] - this.gimB, -2.5F, 2.5F);
    }

    /**
     * Gimbal angles (degrees, about {@link #gimbalAxes}) for an exhaust direction: redstone on a side face swings the
     * nozzle toward that side; the flight command tilts it so the change in torque about the centre of mass follows
     * the demand. `sign` = -1 while the reversers are out (the force flips, so the steering flips). Shared with the
     * solid boosters' thrust-vector control.
     */
    static double[] gimbalTargets(EnumFacing f, BlockPos pos, @Nullable int[] rs, @Nullable PhysicsObject ship, @Nullable ShipLink.Command cmd, double maxA, double sign) {
        EnumFacing[] ax = gimbalAxes(f);
        Vector3d e = vec(f);
        double[] want = new double[2];
        Vector3dc com = cmd != null && ship != null ? ShipLink.com(ship) : null;
        for (int i = 0; i < 2; i++) {
            Vector3d u = vec(ax[i]).cross(e, new Vector3d());          // d(exhaust)/d(angle)
            if (rs != null) for (EnumFacing s : EnumFacing.VALUES) {
                if (s.getAxis() == f.getAxis()) continue;
                want[i] += vec(s).dot(u) * rs[s.getIndex()] / 15.0 * maxA;
            }
            if (com != null) {
                Vector3d r = new Vector3d(pos.getX() + 0.5 - com.x(), pos.getY() + 0.5 - com.y(), pos.getZ() + 0.5 - com.z());
                double len = Math.max(1, r.length());
                Vector3d dTau = r.cross(new Vector3d(u).negate(), new Vector3d());   // force = -exhaust * T
                want[i] += MathHelper.clamp(cmd.demand.dot(dTau) / len * 1.5, -1, 1) * maxA * sign;
            }
            want[i] = MathHelper.clamp(want[i], -maxA, maxA);
        }
        return want;
    }

    static Vector3d gimballed(EnumFacing f, double a, double b, double thrust) {
        Vector3d e = vec(f);
        EnumFacing[] ax = gimbalAxes(f);
        e.rotateAxis(Math.toRadians(a), ax[0].getFrontOffsetX(), ax[0].getFrontOffsetY(), ax[0].getFrontOffsetZ());
        e.rotateAxis(Math.toRadians(b), ax[1].getFrontOffsetX(), ax[1].getFrontOffsetY(), ax[1].getFrontOffsetZ());
        return e.mul(-thrust);
    }

    /** exhaust direction after the gimbal, then force = -exhaust * thrust */
    Vector3d thrustVector(EnumFacing f, double thrust) {
        Vector3d e = vec(f);
        if (this.kind.gimbal) {
            EnumFacing[] ax = gimbalAxes(f);
            e.rotateAxis(Math.toRadians(this.gimA), ax[0].getFrontOffsetX(), ax[0].getFrontOffsetY(), ax[0].getFrontOffsetZ());
            e.rotateAxis(Math.toRadians(this.gimB), ax[1].getFrontOffsetX(), ax[1].getFrontOffsetY(), ax[1].getFrontOffsetZ());
        }
        return e.mul(-thrust);
    }

    // ================================================================== turbofan line
    private void scanFan(EnumFacing f) {
        this.corePos.clear();
        this.intakePos = null;
        BlockPos p = this.pos.offset(f.getOpposite());
        for (int i = 0; i < 4; i++) {
            IBlockState s = this.world.getBlockState(p);
            if (s.getBlock() == AdContent.FAN_CORE && s.getValue(AdBlocks.FACING) == f && this.corePos.size() < 3) {
                this.corePos.add(p);
            } else if (s.getBlock() == AdContent.FAN_INTAKE && s.getValue(AdBlocks.FACING) == f && !this.corePos.isEmpty()) {
                this.intakePos = p;
                break;
            } else break;
            p = p.offset(f.getOpposite());
        }
        boolean was = this.formed;
        this.formed = this.intakePos != null;
        this.cores = this.formed ? this.corePos.size() : 0;
        if (!this.formed) { this.corePos.clear(); }
        for (BlockPos c : this.corePos) link(c);
        if (this.intakePos != null) link(this.intakePos);
        if (was != this.formed) this.sync();
    }

    private void link(BlockPos part) {
        TileEntity te = this.world.getTileEntity(part);
        if (te instanceof AdTiles.FanPartTE) ((AdTiles.FanPartTE) te).master = this.pos;
    }

    /** fan cores' tanks feed the master */
    private List<FluidTank> fanTanks() {
        List<FluidTank> out = new ArrayList<>();
        for (BlockPos c : this.corePos) {
            TileEntity te = this.world.getTileEntity(c);
            if (te instanceof AdTiles.FanPartTE) out.add(((AdTiles.FanPartTE) te).tank);
        }
        return out;
    }

    // ================================================================== fuel
    double fuelQuality() {
        if (this.kind == Kind.BEAM) return 1;
        FluidStack fs = null;
        if (this.kind.fan()) {
            for (FluidTank tk : this.fanTanks()) if (tk.getFluidAmount() > 0) { fs = tk.getFluid(); break; }
        } else fs = this.fuel.getFluid();
        if (fs == null || fs.amount <= 0) return 0;
        this.fuelName = fs.getLocalizedName();
        if (this.kind == Kind.ROCKET && !AdContent.isPremixed(fs) && this.oxidizer.getFluidAmount() <= 0) return 0;
        return AdContent.quality(fs);
    }

    private int drainFuel(int n) {
        if (!this.kind.fan()) {
            FluidStack got = this.fuel.drainInternal(n, true);
            return got == null ? 0 : got.amount;
        }
        int left = n;
        for (FluidTank tk : this.fanTanks()) {
            FluidStack got = tk.drainInternal(left, true);
            if (got != null) left -= got.amount;
            if (left <= 0) break;
        }
        return n - left;
    }

    /** top up from touching Pressurized Fuel Tanks (whole connected group) and other fluid handlers */
    private void refuel(EnumFacing f) {
        if (this.kind == Kind.BEAM || this.kind.fan()) return;
        AdTiles.pullInto(this.world, this.pos, f, this.fuel);
        if (this.kind == Kind.ROCKET) AdTiles.pullInto(this.world, this.pos, f, this.oxidizer);
    }

    // ================================================================== plume
    double plumeLength() {
        switch (this.kind) {
            case ROCKET: return 9;
            case BEAM: return 5;
            case TURBOJET: return 3.5;
            default: return this.abLit ? 7 : 5;
        }
    }

    private void burnEntities(EnumFacing f, @Nullable PhysicsObject ship) {
        double len = this.plumeLength() * Math.min(1, this.spool);
        Vector3d a = new Vector3d(this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.6, this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.6, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.6);
        Vector3d d = vec(f).mul(len);
        if (ship != null) {
            ShipLink.posToWorld(ship, a, false);
            ShipLink.dirToWorld(ship, d, false);
        }
        double w = this.kind == Kind.ROCKET || this.kind.fan() ? 1.0 : 0.6;
        AxisAlignedBB box = new AxisAlignedBB(a.x, a.y, a.z, a.x + d.x, a.y + d.y, a.z + d.z).grow(w);
        for (EntityLivingBase e : this.world.getEntitiesWithinAABB(EntityLivingBase.class, box)) {
            if (this.kind == Kind.BEAM) {
                e.attackEntityFrom(DamageSource.LIGHTNING_BOLT, 2.0F);
            } else {
                e.setFire(3);
                e.attackEntityFrom(DamageSource.IN_FIRE, this.kind == Kind.ROCKET ? 4.0F : 2.0F);
            }
        }
    }

    /**
     * Exhaust processing (Create fan-processing style, our own take on "process items in the exhaust"): items floating
     * in the plume are smelted after a few seconds; afterburners and rockets cook twice as fast. Ships carry the plume
     * with them, so a jet parked over a chute smelts whatever falls through it.
     */
    private void processItems(EnumFacing f, @Nullable PhysicsObject ship) {
        double len = this.plumeLength() * Math.min(1, this.spool);
        Vector3d a = new Vector3d(this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.6, this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.6, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.6);
        Vector3d d = vec(f).mul(len);
        if (ship != null) {
            ShipLink.posToWorld(ship, a, false);
            ShipLink.dirToWorld(ship, d, false);
        }
        AxisAlignedBB box = new AxisAlignedBB(a.x, a.y, a.z, a.x + d.x, a.y + d.y, a.z + d.z).grow(0.6);
        int step = 5 * (this.abLit || this.kind == Kind.ROCKET ? 2 : 1);
        for (net.minecraft.entity.item.EntityItem item : this.world.getEntitiesWithinAABB(net.minecraft.entity.item.EntityItem.class, box)) {
            if (item.isDead || item.getItem().isEmpty()) continue;
            net.minecraft.item.ItemStack in = item.getItem();
            net.minecraft.item.ItemStack res = net.minecraft.item.crafting.FurnaceRecipes.instance().getSmeltingResult(in);
            if (res.isEmpty()) continue;
            NBTTagCompound data = item.getEntityData();
            int done = data.getInteger("AdExhaust") + step;
            item.setEntityInvulnerable(true);   // the plume cooks it, it does not burn it away
            if (done < AdContent.Cfg.exhaustProcessTicks) { data.setInteger("AdExhaust", done); continue; }
            net.minecraft.item.ItemStack out = res.copy();
            out.setCount(Math.min(out.getMaxStackSize() * 4, res.getCount() * in.getCount()));
            item.setDead();
            while (!out.isEmpty()) {
                net.minecraft.entity.item.EntityItem n = new net.minecraft.entity.item.EntityItem(this.world, item.posX, item.posY, item.posZ, out.splitStack(out.getMaxStackSize()));
                n.motionX = item.motionX; n.motionY = item.motionY; n.motionZ = item.motionZ;
                n.setEntityInvulnerable(true);
                this.world.spawnEntity(n);
            }
            this.world.playSound(null, item.posX, item.posY, item.posZ, net.minecraft.init.SoundEvents.BLOCK_FIRE_EXTINGUISH, net.minecraft.util.SoundCategory.BLOCKS, 0.4F, 1.6F);
        }
    }

    /** the Bell Rocket Engine's bell hangs one block out of the exhaust face: that block must stay free */
    boolean bellBlocked() {
        if (this.kind != Kind.ROCKET || this.world == null) return false;
        BlockPos b = this.pos.offset(this.facing());
        return !this.world.getBlockState(b).getBlock().isReplaceable(this.world, b);
    }

    // ================================================================== OpenComputers component "aerodyne_engine"
    @Override
    public String getComponentName() { return "aerodyne_engine"; }

    java.util.Map<String, Object> statusMap() {
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("kind", this.kind.name().toLowerCase(java.util.Locale.ROOT));
        m.put("x", this.pos.getX()); m.put("y", this.pos.getY()); m.put("z", this.pos.getZ());
        m.put("thrustKN", this.thrustN / 1000); m.put("spool", this.spool); m.put("throttle", this.throttle);
        m.put("fuel", this.fuel.getFluidAmount()); m.put("fuelCapacity", this.fuel.getCapacity()); m.put("fuelName", this.fuelName);
        if (this.kind == Kind.ROCKET) { m.put("oxidizer", this.oxidizer.getFluidAmount()); m.put("bellBlocked", this.bellBlocked()); m.put("ignition", this.ignition); }
        if (this.kind == Kind.BEAM) m.put("energy", this.energy.getEnergyStored());
        m.put("heat", this.heat); m.put("overheated", this.overheated); m.put("afterburner", this.abLit);
        m.put("gimbalA", this.gimA); m.put("gimbalB", this.gimB); m.put("formed", !this.kind.fan() || this.formed);
        m.put("computer", !Double.isNaN(this.ocThrottle));
        return m;
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():table -- kind, thrustKN, spool, throttle, fuel, heat, gimbalA/B, afterburner, ...")
    public Object[] getStatus(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return new Object[]{this.statusMap()}; }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function([throttle:number]) -- own throttle -0.4..1 (reversers below 0); no argument = follow the ship / redstone again")
    public Object[] setThrottle(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        this.ocThrottle = a.count() == 0 || !a.isDouble(0) ? Double.NaN : MathHelper.clamp(a.checkDouble(0), this.kind.reverser ? -AdContent.Cfg.reverseFraction : 0, 1);
        return new Object[]{true};
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function([a:number, b:number]) -- gimbal angles in degrees (vectoring nozzle / rocket); no argument = automatic again")
    public Object[] setGimbal(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        boolean set = a.count() > 0 && a.isDouble(0);
        this.ocGimA = set ? a.checkDouble(0) : Double.NaN;
        this.ocGimB = set ? a.optDouble(1, 0) : Double.NaN;
        return new Object[]{this.kind.gimbal};
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function([on:boolean]) -- afterburner on / off; no argument = follow the ship again")
    public Object[] setAfterburner(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        this.ocAfterburner = a.count() == 0 ? null : a.checkBoolean(0);
        return new Object[]{this.kind == Kind.AFTERBURNER};
    }

    // ================================================================== sync
    private void maybeSync(long t) {
        int sig = Math.round(this.spool * 40) * 31 + Math.round(this.gimA * 2) * 7 + Math.round(this.gimB * 2) * 1013
                + (this.abLit ? 1 << 20 : 0) + (this.overheated ? 1 << 21 : 0) + (this.formed ? 1 << 22 : 0)
                + Math.min(this.ignition, 40) * 100003 + this.cores * 7919 + Math.round(this.heat * 10) * 557;
        if (sig != this.syncSig && t - this.lastSync >= 2) {
            this.syncSig = sig;
            this.lastSync = t;
            this.sync();
        } else if (t % 100 == 0) this.markDirty();
    }

    // ================================================================== client
    private void clientTick() {
        this.prevRotor = this.rotor;
        this.prevGimA = this.cGimA;
        this.prevGimB = this.cGimB;
        this.prevSpool = this.cSpool;
        this.cSpool += (this.spool - this.cSpool) * 0.25F;
        this.cGimA += (this.gimA - this.cGimA) * 0.3F;
        this.cGimB += (this.gimB - this.cGimB) * 0.3F;
        float rpm = this.kind == Kind.TURBOJET ? 55 : 38;
        this.rotor = (this.rotor + Math.abs(this.cSpool) * rpm + (this.formed || !this.kind.fan() ? 0.6F : 0)) % 360;
        AdFx.engineTick(this);
    }

    // ================================================================== save / load / caps
    @Override
    protected void save(NBTTagCompound tag) {
        tag.setString("Kind", this.kind.name());
        tag.setTag("Fuel", this.fuel.writeToNBT(new NBTTagCompound()));
        tag.setTag("Ox", this.oxidizer.writeToNBT(new NBTTagCompound()));
        tag.setInteger("Energy", this.energy.getEnergyStored());
        tag.setFloat("Spool", this.spool);
        tag.setFloat("GimA", this.gimA);
        tag.setFloat("GimB", this.gimB);
        tag.setFloat("Heat", this.heat);
        tag.setBoolean("Ab", this.abLit);
        tag.setBoolean("Hot", this.overheated);
        tag.setBoolean("Formed", this.formed);
        tag.setInteger("Ign", this.ignition);
        tag.setInteger("Cores", this.cores);
        tag.setString("FuelName", this.fuelName);
    }

    @Override
    protected void load(NBTTagCompound tag) {
        try { this.kind = Kind.valueOf(tag.getString("Kind")); } catch (IllegalArgumentException ignored) { }
        this.fuel.readFromNBT(tag.getCompoundTag("Fuel"));
        this.oxidizer.readFromNBT(tag.getCompoundTag("Ox"));
        this.energy.set(tag.getInteger("Energy"));
        this.spool = tag.getFloat("Spool");
        this.gimA = tag.getFloat("GimA");
        this.gimB = tag.getFloat("GimB");
        this.heat = tag.getFloat("Heat");
        this.abLit = tag.getBoolean("Ab");
        this.overheated = tag.getBoolean("Hot");
        this.formed = tag.getBoolean("Formed");
        this.ignition = tag.getInteger("Ign");
        this.cores = tag.getInteger("Cores");
        this.fuelName = tag.getString("FuelName");
    }

    /** rocket: fuel + oxidizer through one handler (each fluid goes to the tank that takes it) */
    private final IFluidHandler handler = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            if (EngineTE.this.kind != Kind.ROCKET) return EngineTE.this.fuel.getTankProperties();
            IFluidTankProperties[] a = EngineTE.this.fuel.getTankProperties(), b = EngineTE.this.oxidizer.getTankProperties();
            return new IFluidTankProperties[]{a[0], b[0]};
        }

        @Override
        public int fill(FluidStack resource, boolean doFill) {
            if (EngineTE.this.kind == Kind.ROCKET && AdContent.isOxidizer(resource)) return EngineTE.this.oxidizer.fill(resource, doFill);
            return EngineTE.this.fuel.fill(resource, doFill);
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack resource, boolean doDrain) {
            FluidStack d = EngineTE.this.fuel.drain(resource, doDrain);
            return d != null || EngineTE.this.kind != Kind.ROCKET ? d : EngineTE.this.oxidizer.drain(resource, doDrain);
        }

        @Nullable
        @Override
        public FluidStack drain(int maxDrain, boolean doDrain) { return EngineTE.this.fuel.drain(maxDrain, doDrain); }
    };

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return this.kind == Kind.TURBOJET || this.kind == Kind.ROCKET;
        if (cap == CapabilityEnergy.ENERGY) return this.kind == Kind.BEAM;
        return super.hasCapability(cap, side);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && (this.kind == Kind.TURBOJET || this.kind == Kind.ROCKET))
            return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.handler);
        if (cap == CapabilityEnergy.ENERGY && this.kind == Kind.BEAM) return CapabilityEnergy.ENERGY.cast(this.energy);
        return super.getCapability(cap, side);
    }

    @Override
    public ITextComponent status() {
        String key = "createaerodyne.status." + this.kind.name().toLowerCase(java.util.Locale.ROOT);
        int fuelAmt = this.kind.fan() ? this.fanTanks().stream().mapToInt(FluidTank::getFluidAmount).sum() : this.fuel.getFluidAmount();
        if (this.kind == Kind.BEAM) fuelAmt = this.energy.getEnergyStored();
        return new TextComponentTranslation(key, Math.round(this.throttle * 100), Math.round(this.thrustN / 100) / 10.0,
                fuelAmt, this.fuelName.isEmpty() ? "-" : this.fuelName, this.oxidizer.getFluidAmount(),
                Math.round(this.heat * 100), this.cores, this.formed ? "OK" : "-", Math.round(this.gimA), Math.round(this.gimB));
    }

    // used by the creative /aerodyne fuel command
    void creativeFill() {
        if (this.kind == Kind.BEAM) { this.energy.set(Integer.MAX_VALUE); this.sync(); return; }
        if (this.kind.fan()) return;
        FluidStack k = AdTiles.defaultFuel(this.fuel.getCapacity());
        if (k != null && (this.fuel.getFluid() == null || this.fuel.getFluid().isFluidEqual(k))) { this.fuel.setFluid(k); }
        if (this.kind == Kind.ROCKET) {
            FluidStack o = AdTiles.defaultOxidizer(this.oxidizer.getCapacity());
            if (o != null) this.oxidizer.setFluid(o);
        }
        this.sync();
    }
}
