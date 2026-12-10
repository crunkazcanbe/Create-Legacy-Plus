package nl.melonstudios.create.aerodyne;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.network.MessageStartPiloting;
import org.valkyrienskies.mod.common.network.MessageStopPiloting;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.piloting.ITileEntityPilotable;
import org.valkyrienskies.mod.common.piloting.PilotControlsMessage;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** the non-engine tile entities + shared fuel plumbing */
public final class AdTiles {
    private AdTiles() { }

    public interface Status {
        ITextComponent status();
    }

    /** the Flight Controller's pilot HUD numbers (synced with the tile) */
    public static final class Hud {
        @Nullable public UUID pilot;
        public float throttle, lift, thrustKn, fuel, fuelCap, ox, oxCap, heat, gimA, gimB, alt, speed, vs, heading, pitch, roll;
        public int abLit, abTotal, boosters, engines, blocked;
        public boolean hot, sas, computer;

        NBTTagCompound write() {
            NBTTagCompound t = new NBTTagCompound();
            if (this.pilot != null) t.setUniqueId("P", this.pilot);
            float[] f = {this.throttle, this.lift, this.thrustKn, this.fuel, this.fuelCap, this.ox, this.oxCap, this.heat, this.gimA, this.gimB, this.alt, this.speed, this.vs, this.heading, this.pitch, this.roll};
            for (int i = 0; i < f.length; i++) t.setFloat("f" + i, f[i]);
            t.setIntArray("i", new int[]{this.abLit, this.abTotal, this.boosters, this.engines, this.blocked, (this.hot ? 1 : 0) | (this.sas ? 2 : 0) | (this.computer ? 4 : 0)});
            return t;
        }

        void read(NBTTagCompound t) {
            this.pilot = t.hasUniqueId("P") ? t.getUniqueId("P") : null;
            float[] f = new float[16];
            for (int i = 0; i < f.length; i++) f[i] = t.getFloat("f" + i);
            this.throttle = f[0]; this.lift = f[1]; this.thrustKn = f[2]; this.fuel = f[3]; this.fuelCap = f[4]; this.ox = f[5]; this.oxCap = f[6];
            this.heat = f[7]; this.gimA = f[8]; this.gimB = f[9]; this.alt = f[10]; this.speed = f[11]; this.vs = f[12]; this.heading = f[13]; this.pitch = f[14]; this.roll = f[15];
            int[] in = t.getIntArray("i");
            if (in.length >= 6) {
                this.abLit = in[0]; this.abTotal = in[1]; this.boosters = in[2]; this.engines = in[3]; this.blocked = in[4];
                this.hot = (in[5] & 1) != 0; this.sas = (in[5] & 2) != 0; this.computer = (in[5] & 4) != 0;
            }
        }
    }

    // ================================================================== fuel plumbing
    @Nullable
    static FluidStack defaultFuel(int amount) {
        for (String n : new String[]{"kerosene", "jet_fuel", "diesel", "fuel"}) {
            Fluid f = FluidRegistry.getFluid(n);
            if (f != null) return new FluidStack(f, amount);
        }
        return null;
    }

    @Nullable
    static FluidStack defaultOxidizer(int amount) {
        for (String n : AdContent.Cfg.oxidizers) {
            Fluid f = FluidRegistry.getFluid(n);
            if (f != null) return new FluidStack(f, amount);
        }
        return null;
    }

    /** every Pressurized Fuel Tank joined to `start` (6-way), at most 128 */
    static List<FuelTankTE> group(World world, BlockPos start) {
        List<FuelTankTE> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start);
        seen.add(start);
        while (!todo.isEmpty() && out.size() < 128) {
            BlockPos p = todo.poll();
            TileEntity te = world.getTileEntity(p);
            if (!(te instanceof FuelTankTE)) continue;
            out.add((FuelTankTE) te);
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos o = p.offset(f);
                if (seen.add(o) && world.getBlockState(o).getBlock() == AdContent.FUEL_TANK) todo.add(o);
            }
        }
        return out;
    }

    /** top up `target` (below 3/4) from touching tank groups / fluid handlers; never through the exhaust side */
    static void pullInto(World world, BlockPos pos, @Nullable EnumFacing exhaust, FluidTank target) {
        int need = target.getCapacity() - target.getFluidAmount();
        if (need < target.getCapacity() / 4) return;
        Set<FuelTankTE> done = new HashSet<>();
        for (EnumFacing s : EnumFacing.VALUES) {
            if (s == exhaust || need <= 0) continue;
            BlockPos o = pos.offset(s);
            TileEntity te = world.getTileEntity(o);
            if (te == null || te instanceof EngineTE || te instanceof FanPartTE || te instanceof Airliner.Shell.TE) continue;
            if (te instanceof FuelTankTE) {
                for (FuelTankTE t : group(world, o)) {
                    if (!done.add(t)) continue;
                    need -= move(t.tank, target, need);
                    if (need <= 0) break;
                }
            } else if (te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, s.getOpposite())) {
                IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, s.getOpposite());
                if (h != null) need -= move(h, target, need);
            }
        }
    }

    static int move(IFluidHandler from, FluidTank to, int max) {
        FluidStack sim = from.drain(max, false);
        if (sim == null || sim.amount <= 0 || !to.canFillFluidType(sim)) return 0;
        if (to.getFluid() != null && !to.getFluid().isFluidEqual(sim)) return 0;
        int n = to.fill(sim, false);
        if (n <= 0) return 0;
        FluidStack got = from.drain(new FluidStack(sim, n), true);
        if (got == null) return 0;
        return to.fill(got, true);
    }

    // ================================================================== turbofan intake + core
    public static class FanPartTE extends LPTileBase implements ITickable, Status {
        final FluidTank tank = new FluidTank(4000) {
            @Override
            public boolean canFillFluidType(FluidStack fs) { return AdContent.quality(fs) > 0; }
        };
        /** set by the nozzle (server) */
        @Nullable
        BlockPos master;
        /** client: the nozzle found by looking along the line */
        @Nullable
        public EngineTE clientMaster;
        public float rotor, prevRotor;

        boolean core() { return this.world.getBlockState(this.pos).getBlock() == AdContent.FAN_CORE; }

        @Override
        public void update() {
            if (this.world.isRemote) {
                if (this.world.getTotalWorldTime() % 20 == 0 || this.clientMaster != null && this.clientMaster.isInvalid()) this.findMaster();
                this.prevRotor = this.rotor;
                float s = this.clientMaster == null ? 0 : Math.abs(this.clientMaster.cSpool);
                this.rotor = (this.rotor + s * 44 + (this.clientMaster != null ? 0.5F : 0)) % 360;
                return;
            }
            if (this.world.getTotalWorldTime() % 10 == 0 && this.core()) {
                pullInto(this.world, this.pos, null, this.tank);   // line neighbours are engine parts: pullInto skips them
            }
        }

        private void findMaster() {
            this.clientMaster = null;
            IBlockState s = this.world.getBlockState(this.pos);
            if (!s.getPropertyKeys().contains(AdBlocks.FACING)) return;
            EnumFacing f = s.getValue(AdBlocks.FACING);
            BlockPos p = this.pos;
            for (int i = 0; i < 4; i++) {
                p = p.offset(f);
                TileEntity te = this.world.getTileEntity(p);
                if (te instanceof EngineTE && ((EngineTE) te).kind.fan()) { this.clientMaster = (EngineTE) te; return; }
                if (!(te instanceof FanPartTE)) return;
            }
        }

        @Override
        public ITextComponent status() {
            if (this.master != null) {
                TileEntity te = this.world.getTileEntity(this.master);
                if (te instanceof EngineTE) return ((EngineTE) te).status();
            }
            return new TextComponentTranslation("createaerodyne.status.fan_part", this.tank.getFluidAmount(),
                    this.tank.getFluid() == null ? "-" : this.tank.getFluid().getLocalizedName());
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound())); }

        @Override
        protected void load(NBTTagCompound tag) { this.tank.readFromNBT(tag.getCompoundTag("Tank")); }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank);
            return super.getCapability(cap, side);
        }
    }

    // ================================================================== solid booster casing + nozzle
    public static class BoosterTE extends LPTileBase implements ITickable, Status {
        static final int CAPACITY = 16, GRAIN_TICKS = 40;
        int grains, burnTicks;
        /** nozzle: lit (stays lit until every casing is empty), how many casings burn right now (synced) */
        public boolean lit;
        public int burning, casings;
        public float gimA, gimB;
        public volatile Vector3d force;
        @Nullable
        public Object loopSound;
        public float cBurn;

        boolean nozzle() { return this.world.getBlockState(this.pos).getBlock() == AdContent.BOOSTER_NOZZLE; }

        @Override
        public void update() {
            if (this.world.isRemote) {
                this.cBurn += (this.burning - this.cBurn) * 0.3F;
                if (this.nozzle()) AdFx.boosterTick(this);
                return;
            }
            if (!this.nozzle()) return;
            EnumFacing f = this.world.getBlockState(this.pos).getValue(AdBlocks.FACING);
            List<BoosterTE> stack = new ArrayList<>();
            BlockPos p = this.pos.offset(f.getOpposite());
            boolean powered = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
            for (int i = 0; i < 12; i++) {
                IBlockState s = this.world.getBlockState(p);
                if (s.getBlock() != AdContent.BOOSTER_CASING || s.getValue(AdBlocks.FACING) != f) break;
                TileEntity te = this.world.getTileEntity(p);
                if (!(te instanceof BoosterTE)) break;
                stack.add((BoosterTE) te);
                if (!powered && this.world.isBlockIndirectlyGettingPowered(p) > 0) powered = true;
                p = p.offset(f.getOpposite());
            }
            long t = this.world.getTotalWorldTime();
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            ShipLink.Command cmd = ShipLink.command(ship, t);
            boolean fuelLeft = false;
            for (BoosterTE c : stack) if (c.grains > 0 || c.burnTicks > 0) fuelLeft = true;
            if (!this.lit && fuelLeft && (powered || cmd != null && cmd.launch)) {
                this.lit = true;
                this.world.playSound(null, this.pos, AdContent.sIgnite, SoundCategory.BLOCKS, 3.0F, 0.6F);
            }
            int n = 0;
            if (this.lit) {
                for (BoosterTE c : stack) {
                    if (c.burnTicks <= 0 && c.grains > 0) { c.grains--; c.burnTicks = GRAIN_TICKS; c.sync(); }
                    if (c.burnTicks > 0) { c.burnTicks--; n++; }
                }
                if (n == 0) this.lit = false;
            }
            double thrust = n * AdContent.Cfg.boosterThrustPerCasing;
            // thrust-vector control like real boosters: the nozzle follows the flight computer's demand
            double[] g = n > 0 ? EngineTE.gimbalTargets(f, this.pos, null, ship, cmd, AdContent.Cfg.boosterMaxAngle, 1) : new double[2];
            this.gimA += MathHelper.clamp((float) g[0] - this.gimA, -2.0F, 2.0F);
            this.gimB += MathHelper.clamp((float) g[1] - this.gimB, -2.0F, 2.0F);
            this.force = thrust == 0 || ship == null ? null : EngineTE.gimballed(f, this.gimA, this.gimB, thrust);
            if (n != this.burning || stack.size() != this.casings) {
                this.burning = n;
                this.casings = stack.size();
                this.sync();
            }
        }

        @Override
        public ITextComponent status() {
            return new TextComponentTranslation(this.nozzle() ? "createaerodyne.status.booster_nozzle" : "createaerodyne.status.booster_casing",
                    this.grains, CAPACITY, this.casings, this.burning, this.lit ? "LIT" : "-");
        }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setInteger("Grains", this.grains);
            tag.setInteger("Burn", this.burnTicks);
            tag.setBoolean("Lit", this.lit);
            tag.setInteger("Burning", this.burning);
            tag.setInteger("Casings", this.casings);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.grains = tag.getInteger("Grains");
            this.burnTicks = tag.getInteger("Burn");
            this.lit = tag.getBoolean("Lit");
            this.burning = tag.getInteger("Burning");
            this.casings = tag.getInteger("Casings");
        }
    }

    // ================================================================== Pressurized Fuel Tank
    public static class FuelTankTE extends LPTileBase implements Status {
        final FluidTank tank = new FluidTank(16000) {
            @Override
            public boolean canFillFluidType(FluidStack fs) { return AdContent.quality(fs) > 0 || AdContent.isOxidizer(fs); }

            @Override
            protected void onContentsChanged() { FuelTankTE.this.markDirty(); }
        };

        @Override
        public ITextComponent status() {
            int sum = 0, cap = 0;
            for (FuelTankTE t : group(this.world, this.pos)) { sum += t.tank.getFluidAmount(); cap += t.tank.getCapacity(); }
            return new TextComponentTranslation("createaerodyne.status.tank", this.tank.getFluidAmount(),
                    this.tank.getFluid() == null ? "-" : this.tank.getFluid().getLocalizedName(), sum, cap);
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound())); }

        @Override
        protected void load(NBTTagCompound tag) { this.tank.readFromNBT(tag.getCompoundTag("Tank")); }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank);
            return super.getCapability(cap, side);
        }
    }

    // ================================================================== Flight Controller
    /**
     * VS pilot seat (same seat logic as the Aeronautics helm, re-done so no class there is touched). Piloted: W/S ramp
     * the throttle (it stays where you leave it; below 0 = reversers), Ctrl = afterburner, A/D yaw, Space/X pitch.
     * Unpiloted: sneak-right-click steps a lever 0/5/10/15; redstone into the desk also sets the throttle. Stability
     * assist damps spin and levels the deck (rockets stay upright). Full throttle lights solid boosters.
     */
    @net.minecraftforge.fml.common.Optional.Interface(iface = "li.cil.oc.api.network.SimpleComponent", modid = "opencomputers")
    public static class ControllerTE extends LPTileBase implements ITickable, ITileEntityPilotable, Status, li.cil.oc.api.network.SimpleComponent,
            nl.melonstudios.create.aeronautics.AeroForces.Source {
        @Nullable
        volatile UUID pilot;
        /** SAS gyro (physics thread reads these): wanted yaw rate in rad/s, strength, server tick it was set */
        private volatile double gyroYaw, gyroGain;
        private volatile long gyroTick = Long.MIN_VALUE;
        /**
         * winged plane (Clockwork flap bearings on this ship, found by the part scan): stability assist only damps the
         * spin then - a plane banks to turn, so pulling the deck level would fight every turn
         */
        volatile boolean plane;
        /** computer control (OpenComputers): overrides lever + redstone while no one sits in the seat */
        boolean ocMode;
        double ocThrottle, ocLift, ocClimb = Double.NaN;
        boolean ocAfterburner, ocLaunch;
        final Vector3d ocDemand = new Vector3d();
        /** parts of this ship (engines, boosters, tanks, RCS), rescanned every 2 s */
        private final List<BlockPos> parts = new ArrayList<>();
        private long partsAt = -1000;
        /** pilot HUD numbers (server fills, synced to everyone near; the pilot's client draws them) */
        public final Hud hud = new Hud();
        volatile int keys;
        int lever;
        double throttle, lift, liftOut;
        private final Vector3d tiltSum = new Vector3d();
        private int launchTicks;
        boolean sas = true;
        @Nullable
        private ShipLink.Command last;

        EnumFacing forward() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getPropertyKeys().contains(AdBlocks.HFACING) ? s.getValue(AdBlocks.HFACING) : EnumFacing.NORTH;
        }

        void use(EntityPlayer player, IBlockState state) {
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            if (player.isSneaking()) {
                if (player.getHeldItemMainhand().getItem() == net.minecraft.init.Items.COMPASS) {
                    this.sas = !this.sas;
                    AdBlocks.say(player, this.sas ? "createaerodyne.controller.sas_on" : "createaerodyne.controller.sas_off");
                } else {
                    this.lever = (this.lever + 5) % 20;
                    AdBlocks.say(player, "createaerodyne.controller.lever", this.lever);
                }
                this.sync();
                return;
            }
            if (ship == null) { player.sendStatusMessage(this.status(), true); return; }
            if (player.isRiding()) return;
            Vector3d p = new Vector3d(player.posX, player.posY, player.posZ);
            ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
            player.posX = p.x; player.posY = p.y; player.posZ = p.z;
            EnumFacing f = this.forward();
            Vector3d seat = new Vector3d(this.pos.getX() + 0.5 - f.getFrontOffsetX() * 0.9, this.pos.getY(), this.pos.getZ() + 0.5 - f.getFrontOffsetZ() * 0.9);
            ValkyrienUtils.fixEntityToShip(player, seat, ship);
            this.setPilotEntity(player);
            ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(p, TransformType.GLOBAL_TO_SUBSPACE);
            player.posX = p.x; player.posY = p.y; player.posZ = p.z;
            AdBlocks.say(player, "createaerodyne.controller.taken");
            this.scanParts(ship, this.world.getTotalWorldTime());
            ITextComponent warn = this.liftBalanceWarning(ship);
            if (warn != null) player.sendMessage(warn);
        }

        /**
         * Lift engines can only hold the deck level if the centre of mass lies between them (then differential
         * throttle trims it). Two lift jets side by side with the weight a little behind them have no way to stop the
         * nose rising: the ship tips back, slides backwards and flips. Tell the builder before that happens.
         */
        @Nullable
        ITextComponent liftBalanceWarning(PhysicsObject ship) {
            Vector3dc com = ShipLink.com(ship);
            if (com == null) return null;
            EnumFacing fw = this.forward();
            double[] min = {1e9, 1e9}, max = {-1e9, -1e9};
            int n = 0;
            for (BlockPos p : this.parts) {
                TileEntity te = this.world.getTileEntity(p);
                if (!(te instanceof EngineTE) || -((EngineTE) te).facing().getFrontOffsetY() <= 0.7) continue;
                double[] v = axes(fw, p.getX() + 0.5 - com.x(), p.getZ() + 0.5 - com.z());
                for (int i = 0; i < 2; i++) { min[i] = Math.min(min[i], v[i]); max[i] = Math.max(max[i], v[i]); }
                n++;
            }
            if (n == 0) return null;
            String[][] words = {{"ahead of", "behind"}, {"right of", "left of"}};
            for (int i = 0; i < 2; i++) {
                // ponytail: 1D check per axis (bounding box, not convex hull) - enough for block-grid layouts
                double off = min[i] > 0.25 ? min[i] : max[i] < -0.25 ? max[i] : 0;
                if (off != 0) return new TextComponentTranslation("createaerodyne.controller.lift_off_centre",
                        String.format("%.1f", Math.abs(off)), words[i][off > 0 ? 0 : 1]);
            }
            return null;
        }

        /** (ahead, right) offset in ship space for a controller facing fw */
        static double[] axes(EnumFacing fw, double dx, double dz) {
            double ahead = dx * fw.getFrontOffsetX() + dz * fw.getFrontOffsetZ();
            double right = -dx * fw.getFrontOffsetZ() + dz * fw.getFrontOffsetX();
            return new double[]{ahead, right};
        }

        /** client: the stick (degrees: + pitch = pulled back, + roll = to the pilot's left), the two handles, the stick button */
        public float stickPitch, prevStickPitch, stickRoll, prevStickRoll, thrShown, prevThrShown, liftShown, prevLiftShown, button, prevButton;
        /** server: what the clients were last told (keys / handles), so the moving parts are seen by everyone near */
        private int sentKeys = -1;
        private double sentThr = Double.NaN, sentLift = Double.NaN;
        private long sentAt;

        private void animate() {
            int k = this.keys;
            this.prevStickPitch = this.stickPitch; this.prevStickRoll = this.stickRoll;
            this.prevThrShown = this.thrShown; this.prevLiftShown = this.liftShown; this.prevButton = this.button;
            float pitch = ((k & ShipLink.UP) != 0 ? 1 : 0) - ((k & ShipLink.DOWN) != 0 ? 1 : 0);
            float roll = ((k & ShipLink.LEFT) != 0 ? 1 : 0) - ((k & ShipLink.RIGHT) != 0 ? 1 : 0);
            this.stickPitch += (pitch * 18F - this.stickPitch) * 0.4F;
            this.stickRoll += (roll * 18F - this.stickRoll) * 0.4F;
            this.thrShown += ((float) this.throttle - this.thrShown) * 0.3F;
            this.liftShown += ((float) this.liftOut - this.liftShown) * 0.3F;
            this.button += (((k & ShipLink.SPRINT) != 0 ? 1F : 0F) - this.button) * 0.6F;
        }

        /** keys / handle positions changed: tell the watching clients (at most every 2 ticks) */
        private void syncControls(long t) {
            int k = this.pilot != null ? this.keys : 0;
            if (t - this.sentAt < 2) return;
            if (k == this.sentKeys && Math.abs(this.throttle - this.sentThr) < 0.02 && Math.abs(this.liftOut - this.sentLift) < 0.02) return;
            this.sentKeys = k; this.sentThr = this.throttle; this.sentLift = this.liftOut; this.sentAt = t;
            this.sync();
        }

        @Override
        public void update() {
            if (this.world.isRemote) { this.animate(); return; }
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            EntityPlayer p = this.getPilotEntity();
            if (this.pilot != null && (p == null || !p.isRiding() || ship == null)) {
                if (p != null && ship == null) p.dismountRidingEntity();
                this.setPilotEntity(null);
            }
            if (ship == null) return;
            long t = this.world.getTotalWorldTime();
            int k = this.pilot != null ? this.keys : 0;
            if (this.pilot != null) {
                if ((k & ShipLink.FORWARD) != 0) this.throttle = Math.min(1, this.throttle + 0.02);
                if ((k & ShipLink.BACK) != 0) this.throttle = Math.max(-AdContent.Cfg.reverseFraction, this.throttle - 0.02);
                this.hover(ship, (k & ShipLink.UP) != 0 ? ((k & ShipLink.SPRINT) != 0 ? 25 : 5) : (k & ShipLink.DOWN) != 0 ? -4 : 0);
            } else if (this.ocMode) {
                this.throttle = this.ocThrottle;
                if (Double.isNaN(this.ocClimb)) this.lift = this.liftOut = this.ocLift;
                else this.hover(ship, this.ocClimb);
            } else {
                this.throttle = Math.max(this.lever, this.world.isBlockIndirectlyGettingPowered(this.pos)) / 15.0;
                this.lift = this.liftOut = this.throttle;
            }
            if (t - this.partsAt >= 40) this.scanParts(ship, t);
            ShipLink.Command c = new ShipLink.Command();
            c.tick = t;
            c.source = "controller";
            c.keys = this.pilot != null ? k : -1;
            c.throttle = this.throttle;
            // hover hold: piloted, throttle at idle and the lift engines carrying the ship -> the forward engines (and
            // reversers) cancel sliding along the nose axis, so a ship that leans a little on lift-off does not drift off
            if (this.pilot != null && Math.abs(this.throttle) < 0.01 && this.liftOut > 0.05) {
                try {
                    Vector3d v = ship.getPhysicsCalculations().getLinearVelocity();
                    EnumFacing nose = this.forward();
                    Vector3d fwd = new Vector3d(nose.getFrontOffsetX(), 0, nose.getFrontOffsetZ());
                    ShipLink.dirToWorld(ship, fwd, false);
                    if (v != null) c.throttle = MathHelper.clamp(-(v.x * fwd.x + v.z * fwd.z) * 0.3, -AdContent.Cfg.reverseFraction, 0.6);
                } catch (Throwable ignored) { }
            }
            c.lift = this.liftOut;
            c.afterburner = (k & ShipLink.SPRINT) != 0 || this.pilot == null && this.ocMode && this.ocAfterburner;
            // boosters wait ~2.5 s so the main engines are lit (and steering) before the big push
            boolean full = this.throttle >= 0.99 || this.liftOut >= 0.99 || this.pilot == null && this.ocMode && this.ocLaunch;
            this.launchTicks = full ? this.launchTicks + 1 : 0;
            c.launch = full && this.launchTicks > 50;
            EnumFacing fw = this.forward();
            Vector3d right = new Vector3d(-fw.getFrontOffsetZ(), 0, fw.getFrontOffsetX());
            double yaw = ((k & ShipLink.LEFT) != 0 ? 1 : 0) - ((k & ShipLink.RIGHT) != 0 ? 1 : 0);
            c.demand.set(0, yaw, 0);
            boolean pitch = false;
            double gain = AdContent.Cfg.stabilityAssist;
            if (this.sas && gain > 0 && this.plane) {
                // plane SAS: damp the rates the pilot is not asking for, never level the wings or hold a yaw rate
                try {
                    Vector3d w = ship.getPhysicsCalculations().getAngularVelocity();
                    if (w != null) { Vector3d ws = new Vector3d(w); ShipLink.toShip(ship, ws); c.demand.sub(ws.mul(0.8 * gain)); }
                } catch (Throwable ignored) { }
                if (this.pilot != null || this.ocMode) {
                    this.gyroYaw = 0;
                    this.gyroGain = gain * AdContent.Cfg.gyroStrength;
                    this.gyroTick = t;
                }
            } else if (this.sas && gain > 0) {
                // A/D ask for a turn RATE (0.5 rad/s), not a torque: the ship stops turning when you let go
                double wy = 0;
                try {
                    Vector3d w = ship.getPhysicsCalculations().getAngularVelocity();
                    if (w != null) { Vector3d ws = new Vector3d(w); ShipLink.toShip(ship, ws); wy = ws.y; }
                } catch (Throwable ignored) { }
                c.demand.y = MathHelper.clamp((yaw * 0.5 - wy) * 2.5 * gain, -1.2, 1.2);
                this.assist(ship, c.demand, right, true, pitch, gain);
                // + the gyro (control moment gyro in the controller, run by the ship's Physics Assembler): engines alone
                // have little yaw / roll authority at idle (no spool, no differential thrust), so the ship kept turning
                // after A/D and leaned 10-15 deg on lift-off until the slow trim caught up
                // only while someone (pilot / computer) flies it: a parked ship pushed by a gyro against the ground
                // creeps across the map (12-02: the showcase jet wandered 70 blocks while nobody sat in it)
                if (this.pilot != null || this.ocMode) {
                    this.gyroYaw = yaw * 0.5;
                    this.gyroGain = gain * AdContent.Cfg.gyroStrength;
                    this.gyroTick = t;
                }
            }
            if (this.pilot == null && this.ocMode) c.demand.add(this.ocDemand);
            // automatic torque balance: whatever the layout (controller / assembler off the thrust line, one engine
            // weaker, a heavy side), the engines' own torque about the centre of mass is fed straight back as a
            // counter-demand, so gimbals, boosters' TVC, RCS and differential throttle trim it out before the ship tilts
            Stats st = this.stats(ship);
            if (AdContent.Cfg.autoTrim > 0 && st.thrust > 1) {
                double lever = Math.max(2, st.lever);
                c.demand.sub(new Vector3d(st.torque).mul(AdContent.Cfg.autoTrim / (st.thrust * lever)));
            }
            double len = c.demand.length();
            if (len > 1.5) c.demand.mul(1.5 / len);
            ShipLink.put(ship, c);
            this.last = c;
            this.syncControls(t);
            if (this.pilot != null && t % 5 == 0) { this.fillHud(ship, st); this.sync(); }
            else if (this.hud.pilot != null && this.pilot == null) { this.hud.pilot = null; this.sync(); }
            if (t % 20 == 0) this.markDirty();
        }

        // ---------------- ship survey (HUD, computers, trim)
        private void scanParts(PhysicsObject ship, long t) {
            this.partsAt = t;
            this.parts.clear();
            boolean flaps = false;
            for (TileEntity te : new ArrayList<>(this.world.loadedTileEntityList)) {
                if (!flaps && te instanceof nl.melonstudios.create.clockwork.CwFlaps.FlapTE) {
                    PhysicsObject s2 = ShipLink.ship(this.world, te.getPos());
                    flaps = s2 != null && s2.getUuid().equals(ship.getUuid());
                }
                if (!(te instanceof EngineTE || te instanceof BoosterTE || te instanceof FuelTankTE || te instanceof RcsTE)) continue;
                PhysicsObject s2 = ShipLink.ship(this.world, te.getPos());
                if (s2 != null && s2.getUuid().equals(ship.getUuid())) this.parts.add(te.getPos());
            }
            this.plane = flaps;
        }

        /** everything the HUD / a computer wants to know about the ship's propulsion */
        static final class Stats {
            double thrust, fuel, fuelCap, ox, oxCap, heat, gimA, gimB, lever;
            int engines, abLit, abTotal, boosters, blocked;
            boolean hot;
            final Vector3d torque = new Vector3d();
        }

        Stats stats(PhysicsObject ship) {
            Stats st = new Stats();
            Vector3dc com = ShipLink.com(ship);
            double leverSum = 0;
            for (BlockPos p : this.parts) {
                TileEntity te = this.world.getTileEntity(p);
                Vector3d f = null;
                if (te instanceof EngineTE) {
                    EngineTE e = (EngineTE) te;
                    st.engines++;
                    st.thrust += Math.abs(e.thrustN);
                    f = e.force;
                    st.fuel += e.fuel.getFluidAmount(); st.fuelCap += e.fuel.getCapacity();
                    if (e.kind == EngineTE.Kind.ROCKET) { st.ox += e.oxidizer.getFluidAmount(); st.oxCap += e.oxidizer.getCapacity(); }
                    if (e.kind == EngineTE.Kind.AFTERBURNER) { st.abTotal++; if (e.abLit) st.abLit++; }
                    st.heat = Math.max(st.heat, e.heat);
                    st.hot |= e.overheated;
                    if (e.kind.gimbal && Math.abs(e.gimA) + Math.abs(e.gimB) > Math.abs(st.gimA) + Math.abs(st.gimB)) { st.gimA = e.gimA; st.gimB = e.gimB; }
                    if (e.bellBlocked()) st.blocked++;
                } else if (te instanceof BoosterTE) {
                    BoosterTE b = (BoosterTE) te;
                    f = b.force;
                    if (b.lit && b.burning > 0) st.boosters++;
                    if (f != null) st.thrust += f.length();
                } else if (te instanceof FuelTankTE) {
                    FluidStack fs = ((FuelTankTE) te).tank.getFluid();
                    int cap = ((FuelTankTE) te).tank.getCapacity();
                    if (fs != null && AdContent.isOxidizer(fs)) { st.ox += fs.amount; st.oxCap += cap; }
                    else { st.fuel += fs == null ? 0 : fs.amount; st.fuelCap += cap; }
                } else if (te instanceof RcsTE) {
                    f = ((RcsTE) te).force;
                }
                if (f != null && com != null) {
                    Vector3d r = new Vector3d(p.getX() + 0.5 - com.x(), p.getY() + 0.5 - com.y(), p.getZ() + 0.5 - com.z());
                    st.torque.add(r.cross(f, new Vector3d()));
                    leverSum += r.length() * f.length();
                }
            }
            st.lever = st.thrust > 1 ? leverSum / st.thrust : 0;
            return st;
        }

        private void fillHud(PhysicsObject ship, Stats st) {
            Hud h = this.hud;
            h.pilot = this.pilot;
            h.throttle = (float) this.throttle; h.lift = (float) this.lift;
            h.thrustKn = (float) (st.thrust / 1000); h.fuel = (float) st.fuel; h.fuelCap = (float) st.fuelCap;
            h.ox = (float) st.ox; h.oxCap = (float) st.oxCap; h.heat = (float) st.heat; h.hot = st.hot;
            h.gimA = (float) st.gimA; h.gimB = (float) st.gimB; h.abLit = st.abLit; h.abTotal = st.abTotal;
            h.boosters = st.boosters; h.engines = st.engines; h.blocked = st.blocked; h.sas = this.sas;
            h.computer = this.ocMode;
            double[] a = this.attitude(ship);
            h.alt = (float) a[0]; h.speed = (float) a[1]; h.vs = (float) a[2]; h.heading = (float) a[3]; h.pitch = (float) a[4]; h.roll = (float) a[5];
        }

        /** {altitude, speed m/s, vertical speed, heading deg (N=0 E=90), pitch deg, roll deg} */
        double[] attitude(PhysicsObject ship) {
            Vector3d p = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
            ShipLink.posToWorld(ship, p, false);
            double spd = 0, vs = 0;
            try {
                Vector3d v = ship.getPhysicsCalculations().getLinearVelocity();
                if (v != null) { spd = v.length(); vs = v.y; }
            } catch (Throwable ignored) { }
            EnumFacing f = this.forward();
            Vector3d fw = new Vector3d(f.getFrontOffsetX(), 0, f.getFrontOffsetZ()), right = new Vector3d(-f.getFrontOffsetZ(), 0, f.getFrontOffsetX());
            ShipLink.dirToWorld(ship, fw, false);
            ShipLink.dirToWorld(ship, right, false);
            double hdg = (Math.toDegrees(Math.atan2(fw.x, -fw.z)) + 360) % 360;
            double pitch = Math.toDegrees(Math.asin(MathHelper.clamp(fw.y, -1, 1)));
            double roll = Math.toDegrees(Math.asin(MathHelper.clamp(right.y, -1, 1)));
            return new double[]{p.y, spd, vs, hdg, pitch, roll};
        }

        // ---------------- OpenComputers component "aerodyne_controller"
        @Override
        public String getComponentName() { return "aerodyne_controller"; }

        private java.util.Map<String, Object> statusMap() {
            java.util.Map<String, Object> m = new java.util.HashMap<>();
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            m.put("onShip", ship != null);
            m.put("throttle", this.throttle); m.put("lift", this.lift); m.put("sas", this.sas); m.put("computer", this.ocMode); m.put("planeMode", this.plane);
            m.put("piloted", this.pilot != null);
            if (ship != null) {
                Stats st = this.stats(ship);
                double[] a = this.attitude(ship);
                m.put("thrustKN", st.thrust / 1000); m.put("fuel", st.fuel); m.put("fuelCapacity", st.fuelCap);
                m.put("oxidizer", st.ox); m.put("oxidizerCapacity", st.oxCap); m.put("heat", st.heat); m.put("overheated", st.hot);
                m.put("afterburnersLit", st.abLit); m.put("engines", st.engines); m.put("boostersBurning", st.boosters);
                m.put("altitude", a[0]); m.put("speed", a[1]); m.put("verticalSpeed", a[2]); m.put("heading", a[3]); m.put("pitch", a[4]); m.put("roll", a[5]);
            }
            return m;
        }

        private Object[] take() { this.ocMode = true; this.markDirty(); return new Object[]{true}; }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function():table -- throttle, lift, thrustKN, fuel, oxidizer, heat, altitude, speed, verticalSpeed, heading, pitch, roll, ...")
        public Object[] getStatus(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return new Object[]{this.statusMap()}; }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function(throttle:number) -- forward engines -0.4..1 (below 0 = reversers); takes computer control")
        public Object[] setThrottle(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            this.ocThrottle = MathHelper.clamp(a.checkDouble(0), -AdContent.Cfg.reverseFraction, 1);
            return this.take();
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function(lift:number) -- lift engines 0..1 directly (cancels setClimbRate); takes computer control")
        public Object[] setLift(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            this.ocLift = MathHelper.clamp(a.checkDouble(0), 0, 1);
            this.ocClimb = Double.NaN;
            return this.take();
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function(metresPerSecond:number) -- hold this climb rate with the lift engines (0 = hover); takes computer control")
        public Object[] setClimbRate(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            this.ocClimb = MathHelper.clamp(a.checkDouble(0), -10, 30);
            return this.take();
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function(yaw:number[, pitch:number[, roll:number]]) -- extra turn demand, -1..1 each (ship axes); takes computer control")
        public Object[] setDemand(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            EnumFacing fw = this.forward();
            Vector3d right = new Vector3d(-fw.getFrontOffsetZ(), 0, fw.getFrontOffsetX()), ahead = new Vector3d(fw.getFrontOffsetX(), 0, fw.getFrontOffsetZ());
            double yaw = MathHelper.clamp(a.checkDouble(0), -1, 1), pitch = MathHelper.clamp(a.optDouble(1, 0), -1, 1), roll = MathHelper.clamp(a.optDouble(2, 0), -1, 1);
            this.ocDemand.set(0, yaw, 0).add(right.mul(pitch)).add(ahead.mul(roll));
            return this.take();
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function(on:boolean) -- afterburners")
        public Object[] setAfterburner(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            this.ocAfterburner = a.checkBoolean(0);
            return this.take();
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function(on:boolean) -- stability assist (spin damping + levelling)")
        public Object[] setSAS(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            this.sas = a.checkBoolean(0);
            this.markDirty();
            return new Object[]{this.sas};
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function() -- light the solid boosters (they burn out, they cannot be stopped)")
        public Object[] launch(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            this.ocLaunch = true;
            return this.take();
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function() -- give control back to the lever / redstone (computer values reset)")
        public Object[] release(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            this.ocMode = false; this.ocThrottle = this.ocLift = 0; this.ocClimb = Double.NaN; this.ocAfterburner = this.ocLaunch = false; this.ocDemand.zero();
            this.markDirty();
            return new Object[]{true};
        }

        @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
        @li.cil.oc.api.machine.Callback(doc = "function():table -- every engine/booster/RCS of the ship: {kind,x,y,z,thrustKN,spool,fuel,heat,gimbalA,gimbalB,afterburner}")
        public Object[] getEngines(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
            java.util.Map<Integer, Object> out = new java.util.HashMap<>();
            int i = 1;
            for (BlockPos p : this.parts) {
                TileEntity te = this.world.getTileEntity(p);
                if (te instanceof EngineTE) out.put(i++, ((EngineTE) te).statusMap());
            }
            return new Object[]{out};
        }

        /**
         * Space / X = climb / sink, let go = hold altitude: the lift throttle (every engine that pushes mostly up)
         * integrates toward the wanted vertical speed, so any ship hovers whatever it weighs (if its lift engines can
         * carry it). Ctrl + Space climbs fast (rockets).
         */
        private void hover(PhysicsObject ship, double want) {
            double vy = 0;
            try {
                Vector3d v = ship.getPhysicsCalculations().getLinearVelocity();
                if (v != null) vy = v.y;
            } catch (Throwable ignored) { }
            this.lift = MathHelper.clamp(this.lift + (want - vy) * 0.004, 0, 1);
            this.liftOut = MathHelper.clamp(this.lift + (want - vy) * 0.04, 0, 1);   // + a proportional kick: no bobbing
            // tip-over guard: lift pushing a deck that leans past ~35 degrees only drives it sideways and over onto
            // its back, so lift fades out between 35 and 60 degrees of tilt (the ship sinks back level instead)
            try {
                Vector3d up = new Vector3d(0, 1, 0);
                ShipLink.dirToWorld(ship, up, false);
                double guard = MathHelper.clamp((up.y - 0.5) / (0.82 - 0.5), 0, 1);
                this.liftOut *= guard;
                if (guard < 1) this.lift = Math.min(this.lift, this.liftOut);
            } catch (Throwable ignored) { }
        }

        /** physics thread (VS), via the ship's Physics Assembler hub: level the deck and hold the A/D yaw rate */
        @Override
        public void physics(nl.melonstudios.create.aeronautics.AeroForces.Phys p) {
            if (this.world == null || this.world.getTotalWorldTime() - this.gyroTick > 10 || this.gyroGain <= 0) return;
            if (this.plane) {
                // rate damper only: the spin slows down, the attitude is left to the pilot and the wings
                org.joml.Matrix3d inertia = p.calc.getPhysMOITensor();
                Vector3d w = p.calc.getAngularVelocity();
                if (inertia != null && w != null) p.calc.addTorque(inertia.transform(new Vector3d(w).mul(-1.2 * this.gyroGain), new Vector3d()));
                return;
            }
            p.level(this.gyroGain);
            p.yawRate(this.gyroYaw, this.gyroGain);
        }

        /** damp the spin and pull the deck level (ship space) */
        private void assist(PhysicsObject ship, Vector3d demand, Vector3dc right, boolean yawing, boolean pitching, double gain) {
            try {
                PhysicsCalculations calc = ship.getPhysicsCalculations();
                Vector3d w = calc == null ? null : calc.getAngularVelocity();
                if (w != null) {
                    Vector3d ws = new Vector3d(w);
                    ShipLink.toShip(ship, ws);
                    if (yawing) ws.y = 0;
                    if (pitching) ws.sub(new Vector3d(right).mul(ws.dot(right)));
                    demand.sub(ws.mul(1.2 * gain));
                }
                Vector3d upWorld = new Vector3d(0, 1, 0);
                ShipLink.toShip(ship, upWorld);
                Vector3d tilt = new Vector3d(0, 1, 0).cross(upWorld);
                if (pitching) tilt.sub(new Vector3d(right).mul(tilt.dot(right)));
                // integral: a ship that is heavier at one end needs a steady correction, not a steady tilt
                this.tiltSum.add(new Vector3d(tilt).mul(0.03 * gain));
                if (this.tiltSum.length() > 1.0) this.tiltSum.normalize();
                demand.add(tilt.mul(2.5 * gain)).add(this.tiltSum);
            } catch (Throwable ignored) {
            }
        }

        @Override
        public ITextComponent status() {
            return new TextComponentTranslation("createaerodyne.status.controller", Math.round(this.throttle * 100) + "% / lift " + Math.round(this.lift * 100), this.lever,
                    this.sas ? "ON" : "OFF", this.pilot == null ? "-" : String.valueOf(this.getPilotEntity() == null ? "?" : this.getPilotEntity().getName()));
        }

        // ---------------- VS seat
        @Override
        public void onPilotControlsMessage(PilotControlsMessage message, EntityPlayerMP sender) {
            if (sender.getUniqueID().equals(this.pilot)) this.keys = message.getUsedControls();
        }

        @Nullable
        @Override
        public EntityPlayer getPilotEntity() { return this.pilot == null ? null : this.world.getPlayerEntityByUUID(this.pilot); }

        @Override
        public void setPilotEntity(@Nullable EntityPlayer player) {
            if (!this.world.isRemote) {
                EntityPlayer old = this.getPilotEntity();
                if (old instanceof EntityPlayerMP && old != player) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStopPiloting(this.pos), (EntityPlayerMP) old);
                if (player instanceof EntityPlayerMP) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStartPiloting(this.pos), (EntityPlayerMP) player);
            }
            this.pilot = player == null ? null : player.getUniqueID();
            this.keys = 0;
        }

        @Override
        public void playerWantsToStopPiloting(EntityPlayer player) {
            if (player == this.getPilotEntity()) {
                this.setPilotEntity(null);
                player.dismountRidingEntity();
            }
        }

        @Nullable
        @Override
        public PhysicsObject getParentPhysicsEntity() { return ShipLink.ship(this.world, this.pos); }

        @Override
        public void onBlockBroken() {
            EntityPlayer p = this.getPilotEntity();
            if (p != null) p.dismountRidingEntity();
            this.setPilotEntity(null);
        }

        @Override
        public void onStartTileUsage() { }

        @Override
        public void onStopTileUsage() { }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setInteger("Lever", this.lever);
            tag.setDouble("Throttle", this.throttle);
            tag.setDouble("Lift", this.lift);
            tag.setBoolean("Sas", this.sas);
            tag.setDouble("LiftOut", this.liftOut);
            tag.setInteger("Keys", this.pilot != null ? this.keys : 0);
            if (this.ocMode) {
                tag.setBoolean("Oc", true); tag.setDouble("OcThr", this.ocThrottle); tag.setDouble("OcLift", this.ocLift); tag.setDouble("OcClimb", this.ocClimb);
            }
            if (this.hud.pilot != null) tag.setTag("Hud", this.hud.write());
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.lever = tag.getInteger("Lever");
            this.throttle = tag.getDouble("Throttle");
            this.lift = tag.getDouble("Lift");
            this.sas = !tag.hasKey("Sas") || tag.getBoolean("Sas");
            this.liftOut = tag.getDouble("LiftOut");
            if (this.world != null && this.world.isRemote) this.keys = tag.getInteger("Keys");   // stick / button; never stale keys from disk
            this.ocMode = tag.getBoolean("Oc");
            if (this.ocMode) { this.ocThrottle = tag.getDouble("OcThr"); this.ocLift = tag.getDouble("OcLift"); this.ocClimb = tag.getDouble("OcClimb"); }
            if (tag.hasKey("Hud")) this.hud.read(tag.getCompoundTag("Hud"));
            else this.hud.pilot = null;
        }
    }

    // ================================================================== RCS pod (kinetic)
    public static class RcsTE extends TileEntityKinetic implements Status {
        /** 0..15 per nozzle (the 4 sides around FACING, in EnumFacing order), synced by block event */
        public final int[] level = new int[6];
        public volatile Vector3d force;
        private int sentSig = -1;
        private long lastSent;
        /** client puff timers */
        public final float[] cLevel = new float[6];

        EnumFacing facing() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getPropertyKeys().contains(AdBlocks.Rcs.FACING) ? s.getValue(AdBlocks.Rcs.FACING) : EnumFacing.UP;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.isVirtual() || this.world == null) return;
            if (this.world.isRemote) {
                for (int i = 0; i < 6; i++) this.cLevel[i] += (this.level[i] - this.cLevel[i]) * 0.5F;
                AdFx.rcsTick(this);
                return;
            }
            EnumFacing up = this.facing();
            float power = (float) Math.min(1, Math.abs(this.getSpeed()) / AdContent.Cfg.rcsFullRpm);
            long t = this.world.getTotalWorldTime();
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            ShipLink.Command cmd = ShipLink.command(ship, t);
            Vector3dc com = ship == null ? null : ShipLink.com(ship);
            Vector3d sum = new Vector3d();
            int sig = 0;
            for (EnumFacing n : EnumFacing.VALUES) {
                int i = n.getIndex();
                if (n.getAxis() == up.getAxis()) { this.level[i] = 0; continue; }
                double want = this.world.getRedstonePower(this.pos.offset(n), n) / 15.0;
                if (cmd != null && com != null) {
                    Vector3d r = new Vector3d(this.pos.getX() + 0.5 + n.getFrontOffsetX() * 0.5 - com.x(), this.pos.getY() + 0.5 - com.y() + n.getFrontOffsetY() * 0.5,
                            this.pos.getZ() + 0.5 + n.getFrontOffsetZ() * 0.5 - com.z());
                    Vector3d fdir = new Vector3d(-n.getFrontOffsetX(), -n.getFrontOffsetY(), -n.getFrontOffsetZ());
                    Vector3d tau = r.cross(fdir, new Vector3d());
                    double len = Math.max(1, tau.length());
                    want = Math.max(want, MathHelper.clamp(cmd.demand.dot(tau) / len * 2.0, 0, 1));
                }
                int lv = (int) Math.round(want * power * 15);
                this.level[i] = lv;
                sig = sig * 16 + lv;
                sum.add(-n.getFrontOffsetX() * lv, -n.getFrontOffsetY() * lv, -n.getFrontOffsetZ() * lv);
            }
            double scale = AdContent.Cfg.rcsThrust / 15.0;
            this.force = sum.lengthSquared() == 0 || ship == null ? null : sum.mul(scale);
            if (sig != this.sentSig && t - this.lastSent >= 2) {   // kinetic packets reach ships (block events don't)
                this.sentSig = sig;
                this.lastSent = t;
                this.sync();
            }
        }

        @Override
        public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            int packed = 0;
            for (int i = 0; i < 6; i++) packed |= (this.level[i] & 15) << (i * 4);
            buf.writeInt(packed);
        }

        @Override
        public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            if (buf.readableBytes() >= 4) {
                int data = buf.readInt();
                for (int i = 0; i < 6; i++) this.level[i] = (data >> (i * 4)) & 15;
            }
        }

        @Override
        public ITextComponent status() {
            int on = 0;
            for (int l : this.level) if (l > 0) on++;
            return new TextComponentTranslation("createaerodyne.status.rcs", Math.round(Math.abs(this.getSpeed())), on);
        }
    }

    // ================================================================== Air Liquefier (kinetic) -> Liquid Oxygen
    public static class LiquefierTE extends TileEntityKinetic implements Status {
        final FluidTank tank = new FluidTank(8000) {
            @Override
            public boolean canFill() { return false; }
        };
        private double made;

        @Override
        public void tick() {
            super.tick();
            if (this.isVirtual() || this.world == null || this.world.isRemote) {
                if (this.world != null && this.world.isRemote && Math.abs(this.getSpeed()) > 0) AdFx.liquefierTick(this);
                return;
            }
            Fluid lox = AdContent.liquidOxygen;
            if (lox == null) return;
            float rpm = Math.abs(this.getSpeed());
            if (rpm > 0 && this.tank.getFluidAmount() < this.tank.getCapacity()) {
                this.made += Math.min(16, rpm / 16.0);
                if (this.made >= 1) {
                    int n = (int) this.made;
                    this.made -= n;
                    this.tank.fillInternal(new FluidStack(lox, n), true);
                }
            }
            if (this.world.getTotalWorldTime() % 10 == 0 && this.tank.getFluidAmount() > 0) {
                for (EnumFacing s : EnumFacing.VALUES) {
                    TileEntity te = this.world.getTileEntity(this.pos.offset(s));
                    if (te == null || te instanceof LiquefierTE) continue;
                    if (te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, s.getOpposite())) {
                        IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, s.getOpposite());
                        if (h == null) continue;
                        int n = h.fill(this.tank.getFluid().copy(), true);
                        if (n > 0) this.tank.drainInternal(n, true);
                        if (this.tank.getFluidAmount() == 0) break;
                    }
                }
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setTag("Tank", this.tank.writeToNBT(new NBTTagCompound()));
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.tank.readFromNBT(tag.getCompoundTag("Tank"));
        }

        @Override
        public ITextComponent status() {
            return new TextComponentTranslation("createaerodyne.status.liquefier", Math.round(Math.abs(this.getSpeed())), this.tank.getFluidAmount());
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.tank);
            return super.getCapability(cap, side);
        }
    }
}
