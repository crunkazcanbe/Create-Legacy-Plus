package nl.melonstudios.create.nuclear;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagString;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import nl.melonstudios.create.cfg.CommonConfig;

import javax.annotation.Nullable;
import java.util.*;

/**
 * The reactor core, hosted by the Reactor Controller. Our own model of a boiling water reactor ("simple" physics like the
 * original's default: power follows the rods), with the effects the original names: moderation by graphite and water,
 * rod reach by layout, xenon poisoning, decay heat, Doppler + void feedback, boiling at the saturation temperature of the
 * vessel pressure, feedwater pump, hot-leg steam takeoff, relief valve, a Safety Operator that tries gentle steps before
 * it scrams, and meltdown / steam explosion with corium.
 */
public class ReactorTE extends TileEntity implements ITickable {
    static final Set<ReactorTE> LOADED = Collections.newSetFromMap(new WeakHashMap<>());
    public static final int HIST = 120;           // samples, one every 10 ticks: one minute
    static final double MW_PER_ROD = 20, K = 50;  // MW per fuel rod at full moderation; mB of steam per MJ (1 MW makes 2.5 mB/t)
    static final double RELIEF_AUTO = 85, BURST = 160, MELT = 2200, EXPANSION = 10;   // 1 mB of water boils to 10 mB of steam

    // ---- structure
    boolean formed; String problem = "Not checked yet";
    BlockPos min = BlockPos.ORIGIN, max = BlockPos.ORIGIN;
    final List<BlockPos> channels = new ArrayList<>();
    float[] factor = new float[0]; boolean[] reach = new boolean[0];
    final List<BlockPos> nozzles = new ArrayList<>();
    int rodDrives, free, waterCap = 4000, steamCap = 4000;
    // ---- fuel: channel pos -> burn-up 0..1 (absent = empty)
    final Map<Long, Float> fuel = new HashMap<>();
    int spent;
    // ---- operation
    boolean started, scrammed, pump, relief, auto = true, alarm, melted;
    float rod = 1, rodSet = 1;
    double fission, decay, power, pmax, temp = 20, steam, water, xenon, flux, rate, steamFlow;
    String state = "Shutdown";
    final float[][] hist = new float[3][HIST];
    int histN;
    final LinkedList<String> log = new LinkedList<>();
    long watchedUntil;
    private int tick, lastLevel = -1, lastComparator;
    private boolean lit, warnedFuel, heating, powerOp;

    // ------------------------------------------------------------------ lookup
    @Nullable
    public static ReactorTE at(World w, BlockPos p) {
        for (ReactorTE r : LOADED)
            if (r.world == w && !r.isInvalid() && r.formed && p.getX() >= r.min.getX() && p.getX() <= r.max.getX() && p.getY() >= r.min.getY()
                    && p.getY() <= r.max.getY() && p.getZ() >= r.min.getZ() && p.getZ() <= r.max.getZ()) return r;
        return null;
    }
    @Nullable
    static ReactorTE nearest(World w, BlockPos p, int range) {
        ReactorTE best = null; double bd = range * range;
        for (ReactorTE r : LOADED) if (r.world == w && !r.isInvalid()) { double d = r.pos.distanceSq(p); if (d <= bd) { bd = d; best = r; } }
        return best;
    }

    @Override public void onLoad() { LOADED.add(this); }
    @Override public void invalidate() { super.invalidate(); LOADED.remove(this); }
    @Override public void onChunkUnload() { LOADED.remove(this); }

    // ------------------------------------------------------------------ controls
    void event(String s) {
        long t = this.world.getTotalWorldTime() / 20;
        this.log.addFirst(String.format("%02d:%02d", (t / 60) % 100, t % 60) + " " + s);
        while (this.log.size() > 8) this.log.removeLast();
    }
    public void start() {
        if (!this.formed || this.melted) return;
        if (this.scrammed || !this.started) this.event("START");
        this.scrammed = false; this.started = true; this.markDirty();
    }
    public void scram(String why) {
        if (this.scrammed) return;
        this.scrammed = true; this.started = false; this.event(why);
        this.world.playSound(null, this.pos, net.minecraft.init.SoundEvents.BLOCK_NOTE_BASS, SoundCategory.BLOCKS, 1F, 0.5F);
        this.markDirty();
    }
    public void setPump(boolean on) { if (on != this.pump) { this.pump = on; this.event(on ? "Pump on" : "Pump off"); this.markDirty(); } }
    void setRelief(boolean on) { if (on != this.relief) { this.relief = on; this.event(on ? "Relief valve open" : "Relief valve shut"); this.markDirty(); } }
    void setAuto(boolean on) { if (on != this.auto) { this.auto = on; this.event(on ? "Safety Operator on" : "Safety Operator OFF"); this.markDirty(); } }
    void setRods(float v) { this.rodSet = Math.max(0, Math.min(1, v)); this.markDirty(); }

    int loadFuel(int n) {
        int done = 0;
        for (BlockPos c : this.channels) if (done < n && !this.fuel.containsKey(c.toLong())) { this.fuel.put(c.toLong(), 0f); done++; }
        if (done > 0) { this.event("Fuel loaded (" + done + ")"); this.markDirty(); }
        return done;
    }
    int loaded() { return this.fuel.size(); }
    String dims() { return (this.max.getX() - this.min.getX() + 1) + "x" + (this.max.getY() - this.min.getY() + 1) + "x" + (this.max.getZ() - this.min.getZ() + 1); }
    int comparator() { return this.pmax <= 0 ? 0 : (int) Math.round(Math.min(1, this.power / this.pmax) * 15); }
    double tsat() { return 100 * Math.pow(Math.max(1, this.pressure()), 0.255); }
    double pressure() { return 1 + 70 * this.steam / this.steamCap; }

    // ------------------------------------------------------------------ structure scan
    void rescan() {
        boolean was = this.formed;
        String why = this.scan();
        if (why == LOADING) return;   // part of the reactor is in a chunk that is not loaded yet: keep the last result
        this.problem = why;
        this.formed = this.problem == null;
        if (this.formed && !was) this.event("Reactor formed " + this.dims());
        if (!this.formed && was) { this.event("Structure broken"); this.scram("SCRAM (structure)"); }
        if (this.problem == null) this.problem = "";
    }

    private static final String LOADING = "Waiting for chunks";

    @Nullable
    private String scan() {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(this.pos); seen.add(this.pos);
        int x0 = this.pos.getX(), y0 = this.pos.getY(), z0 = this.pos.getZ(), x1 = x0, y1 = y0, z1 = z0;
        while (!q.isEmpty()) {
            BlockPos p = q.poll();
            x0 = Math.min(x0, p.getX()); y0 = Math.min(y0, p.getY()); z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX()); y1 = Math.max(y1, p.getY()); z1 = Math.max(z1, p.getZ());
            if (seen.size() > 2500 || x1 - x0 > 14 || y1 - y0 > 14 || z1 - z0 > 14) return "Reactor too big (15 blocks a side at most)";
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos n = p.offset(f);
                if (seen.contains(n)) continue;
                if (!this.world.isBlockLoaded(n)) return LOADING;
                if (this.world.getBlockState(n).getBlock() instanceof NucBlocks.Shell) { seen.add(n); q.add(n); }
            }
        }
        if (x1 - x0 < 2 || y1 - y0 < 2 || z1 - z0 < 2) return "Reactor too small: a box of Reactor Casing, 3 blocks a side at least";
        this.min = new BlockPos(x0, y0, z0); this.max = new BlockPos(x1, y1, z1);
        List<BlockPos> ch = new ArrayList<>(), drives = new ArrayList<>(), noz = new ArrayList<>();
        int freeN = 0;
        for (BlockPos.MutableBlockPos p : BlockPos.getAllInBoxMutable(this.min, this.max)) {
            boolean shell = p.getX() == x0 || p.getX() == x1 || p.getY() == y0 || p.getY() == y1 || p.getZ() == z0 || p.getZ() == z1;
            Block b = this.world.getBlockState(p).getBlock();
            if (shell) {
                if (!(b instanceof NucBlocks.Shell)) return "Hole in the shell at " + p.getX() + " " + p.getY() + " " + p.getZ();
                if (b == Nuclear.CONTROLLER && !p.equals(this.pos)) return "Two controllers in one reactor";
                if (b == Nuclear.ROD_DRIVE && p.getY() == y1) drives.add(p.toImmutable());
                if (b == Nuclear.NOZZLE) noz.add(p.toImmutable());
            } else if (b == Nuclear.FUEL_CHANNEL) ch.add(p.toImmutable());
            else if (b == Blocks.AIR || b == Blocks.WATER || b == Blocks.FLOWING_WATER) freeN++;
            else if (b != Nuclear.GRAPHITE) return "Only fuel channels, graphite, air or water inside (" + b.getLocalizedName() + " at " + p.getX() + " " + p.getY() + " " + p.getZ() + ")";
        }
        if (ch.isEmpty()) return "No Fuel Channels inside";
        if (drives.isEmpty()) return "No Control Rod Drive on the roof";
        this.channels.clear(); this.channels.addAll(ch);
        this.nozzles.clear(); this.nozzles.addAll(noz);
        this.rodDrives = drives.size(); this.free = freeN;
        this.factor = new float[ch.size()]; this.reach = new boolean[ch.size()];
        Set<BlockPos> chs = new HashSet<>(ch);
        for (int i = 0; i < ch.size(); i++) {
            BlockPos c = ch.get(i);
            int g = 0, n = 0;
            for (EnumFacing f : EnumFacing.VALUES) { BlockPos o = c.offset(f); if (this.world.getBlockState(o).getBlock() == Nuclear.GRAPHITE) g++; else if (chs.contains(o)) n++; }
            this.factor[i] = (float) Math.max(0.4, Math.min(1.8, 0.55 + 0.18 * g + 0.08 * n));
            for (BlockPos d : drives) if (Math.abs(d.getX() - c.getX()) <= 2 && Math.abs(d.getZ() - c.getZ()) <= 2) { this.reach[i] = true; break; }
        }
        this.fuel.keySet().removeIf(k -> !chs.contains(BlockPos.fromLong(k)));
        this.waterCap = Math.max(4000, (freeN + ch.size()) * 1000);
        this.steamCap = Math.max(4000, (freeN + ch.size()) * 800);
        return null;
    }

    // ------------------------------------------------------------------ tick
    @Override
    public void update() {
        if (this.world.isRemote) return;
        this.tick++;
        if (this.tick % 40 == 1) this.rescan();
        if (!this.formed || this.melted) { this.fission = 0; this.power = this.decay *= 0.99; return; }
        this.physics(0.05);
        if (this.tick % 10 == 0) {
            int i = this.histN++ % HIST;
            this.hist[0][i] = (float) this.temp; this.hist[1][i] = (float) this.power; this.hist[2][i] = (float) this.pressure();
        }
        if (this.tick % 20 == 0) { this.safety(); this.visuals(); this.markDirty(); }
        int c = this.comparator();
        if (c != this.lastComparator) { this.lastComparator = c; this.world.updateComparatorOutputLevel(this.pos, this.getBlockType()); }
        if (this.tick % (this.world.getTotalWorldTime() < this.watchedUntil ? 5 : 20) == 0) {
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 2);
        }
    }

    private void physics(double dt) {
        // rods: SCRAM drives them in in about a second, the setpoint moves them at 8 %/s
        float target = this.started && !this.scrammed ? this.rodSet : 1;
        float sp = this.scrammed ? 0.04f : 0.004f;
        this.rod += Math.max(-sp, Math.min(sp, target - this.rod));
        double wf = this.water / this.waterCap, voidF = this.steam / (this.steam + this.water + 1);
        double pm = 0, pt = 0;
        double[] share = new double[this.channels.size()];
        for (int i = 0; i < this.channels.size(); i++) {
            Float b = this.fuel.get(this.channels.get(i).toLong());
            if (b == null) continue;
            double m = this.factor[i] + 0.35 * wf * (1 - voidF);
            double p = MW_PER_ROD * (1 - 0.45 * b) * m;
            double w = this.reach[i] ? 1 - this.rod : 1;
            pm += p; share[i] = p * Math.pow(w, 1.5); pt += share[i];
        }
        this.pmax = pm;
        double raw = pt;
        pt *= (1 - 0.5 * this.xenon) * (1 - 0.25 * voidF) / (1 + Math.max(0, this.temp - 300) / 3000);
        if (pt > 0.001 && this.fission < 0.01) this.fission = 0.01;   // source neutrons
        this.fission += (pt - this.fission) * dt / (pt > this.fission ? 4.0 : 0.8);
        if (this.fission < 1e-4) this.fission = 0;
        this.decay += (0.065 * this.fission - this.decay) * dt / 90;
        double before = this.power;
        this.power = this.fission + this.decay;
        double lr = (Math.log10(Math.max(this.power, 1e-3)) - Math.log10(Math.max(before, 1e-3))) / dt * 60;
        this.rate += (lr - this.rate) * 0.05;
        this.flux = pm > 0 ? this.fission / pm : 0;
        double pf = this.flux;
        this.xenon = Math.max(0, Math.min(1, this.xenon + dt * (0.004 * pf - 0.003 * this.xenon - 0.006 * this.xenon * pf)));
        // burn-up: a rod lasts two hours at full power
        if (raw > 0) for (int i = 0; i < this.channels.size(); i++) {
            if (share[i] <= 0) continue;
            long k = this.channels.get(i).toLong();
            float b = this.fuel.get(k) + (float) (this.fission * share[i] / raw * dt / (MW_PER_ROD * 7200));
            if (b >= 1) { this.fuel.remove(k); this.spent++; this.event("Fuel rod spent"); } else this.fuel.put(k, b);
        }
        // heat: boils at the saturation temperature of the vessel pressure
        double cap = 0.5 * Math.max(4, this.channels.size()), e = this.power * dt, tsat = this.tsat();
        if (this.water > 0 && this.temp >= tsat) {
            double cov = Math.min(1, this.water / (Math.max(1, this.channels.size()) * 40.0));
            double made = Math.min(this.water * EXPANSION, e * cov * K);
            this.water -= made / EXPANSION; this.steam += made;
            this.temp += (e - made / K) / cap;
            if (this.temp > tsat) {   // the water quenches an overheated core
                double q = Math.min((this.temp - tsat) * cap * 0.2, this.water * EXPANSION / K);
                this.temp -= q / cap; this.water -= q * K / EXPANSION; this.steam += q * K;
            }
        } else this.temp += e / cap;
        this.temp -= (this.temp - 20) * (this.water > 0 ? 0.0001 : 0.00002);   // a dry vessel holds its heat: the core melts
        if (this.temp < tsat - 1 && this.steam > 0) { double c = this.steam * 0.02; this.steam -= c; this.water = Math.min(this.waterCap, this.water + c / EXPANSION); }
        // nozzles: feedwater in, steam out to the hot legs, relief vents
        double out = 0;
        for (BlockPos np : this.nozzles) {
            TileEntity te = this.world.getTileEntity(np);
            if (!(te instanceof NucTiles.NozzleTE)) continue;
            NucTiles.NozzleTE n = (NucTiles.NozzleTE) te;
            EnumFacing f = this.world.getBlockState(np).getValue(NucBlocks.FACING);
            if (n.mode == 0 && this.pump) {
                int amt = (int) Math.min(2000, this.waterCap - this.water);
                FluidStack got = amt > 0 ? n.water.drain(amt, true) : null;
                if (got != null) this.water += got.amount;
            } else if (n.mode == 1 && this.pressure() > 5 && this.steam >= 1) {
                // the vessel's own pressure drives the steam down the pipes (no pump on a main steam line)
                List<IFluidHandler> to = this.steamTargets(np, f);
                int give = (int) Math.min(this.steam, (this.pressure() - 5) * 60);
                for (IFluidHandler h : to) {
                    if (give <= 0) break;
                    int took = h.fill(new FluidStack(Nuclear.STEAM, Math.max(1, give / to.size())), true);
                    if (took < give / to.size()) took += h.fill(new FluidStack(Nuclear.STEAM, give - took), true);
                    give -= took; this.steam -= took; out += took;
                }
            } else if (n.mode == 3 && (this.relief || this.pressure() > RELIEF_AUTO)) {
                double v = Math.min(this.steam, (this.pressure() - 1) * 80);
                this.steam -= v;
                if (v > 1 && this.tick % 4 == 0 && this.world instanceof WorldServer) {
                    BlockPos m = np.offset(f);
                    ((WorldServer) this.world).spawnParticle(EnumParticleTypes.CLOUD, m.getX() + 0.5, m.getY() + 0.5, m.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.08);
                }
            }
        }
        this.steamFlow += (out - this.steamFlow) * 0.05;
        // limits
        if (this.temp > 1200 && !this.warnedFuel) { this.warnedFuel = true; this.event("FUEL DAMAGE"); }
        if (this.temp < 900) this.warnedFuel = false;
        if (this.pressure() >= BURST || this.temp >= MELT) { this.meltdown(); return; }
        // state + events
        String st = this.scrammed ? "SCRAM" : !this.started ? "Shutdown" : this.fission > 1 ? "Critical" : "Subcritical";
        if (!st.equals(this.state)) { this.state = st; this.event("State: " + st); }
        boolean crit = st.equals("Critical");
        boolean ht = crit && (this.heating ? this.temp < tsat - 1 : this.temp < tsat - 15), po = crit && (this.powerOp ? this.steamFlow > 2 : this.steamFlow > 20);
        if (ht && !this.heating) this.event("Heating up");
        if (po && !this.powerOp) this.event("Power operation");
        this.heating = ht; this.powerOp = po;
        this.alarm = this.temp > 330 || this.pressure() > 80 || (wf < 0.2 && this.power > 5);
    }

    /** the Safety Operator: pump, relief, a little rod, and only then SCRAM */
    private void safety() {
        if (!this.auto || this.scrammed) return;
        double p = this.pressure(), wf = this.water / this.waterCap;
        if (this.temp > 600 || p > 120 || (this.water < 1 && this.power > 5)) { this.scram("SCRAM (Safety Operator)"); return; }
        if (wf < 0.3 && !this.pump && this.started) { this.setPump(true); this.event("Safety: pump started"); }
        if (p > 80 && !this.relief) { this.setRelief(true); this.event("Safety: relief opened"); }
        else if (p < 60 && this.relief) this.setRelief(false);
        if ((this.temp > 330 || p > 90) && this.rodSet < 1) { this.rodSet = Math.min(1, this.rodSet + 0.1f); this.event("Safety: rods in 10%"); }
    }

    /** glowing channels, water level behind the glass */
    private void visuals() {
        boolean l = this.fission > 1;
        if (l != this.lit) {
            this.lit = l;
            for (BlockPos c : this.channels) if (this.world.getBlockState(c).getBlock() == Nuclear.FUEL_CHANNEL) this.world.setBlockState(c, Nuclear.FUEL_CHANNEL.getDefaultState().withProperty(NucBlocks.LIT, l), 2);
        }
        int h = this.max.getY() - this.min.getY() - 1;
        int level = (int) Math.round(Math.min(1, this.water / this.waterCap) * h);
        if (level == this.lastLevel) return;
        this.lastLevel = level;
        for (BlockPos.MutableBlockPos p : BlockPos.getAllInBoxMutable(this.min.add(1, 1, 1), this.max.add(-1, -1, -1))) {
            Block b = this.world.getBlockState(p).getBlock();
            boolean wet = p.getY() - this.min.getY() <= level;
            if (wet && b == Blocks.AIR) this.world.setBlockState(p, Blocks.WATER.getDefaultState(), 2);
            else if (!wet && (b == Blocks.WATER || b == Blocks.FLOWING_WATER)) this.world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
        }
    }

    private void meltdown() {
        boolean burst = this.pressure() >= BURST;
        this.event(burst ? "STEAM EXPLOSION" : "CORE MELTDOWN");
        if (!CommonConfig.nuclearMeltdowns) {   // config off: the plant trips and blows its steam instead
            this.scram("SCRAM (meltdown averted)");
            this.temp = Math.min(this.temp, 1800); this.steam *= 0.3;
            return;
        }
        this.melted = true; this.started = false; this.fission = 0;
        double cx = (this.min.getX() + this.max.getX() + 1) / 2.0, cy = (this.min.getY() + this.max.getY() + 1) / 2.0, cz = (this.min.getZ() + this.max.getZ() + 1) / 2.0;
        int size = Math.max(this.max.getX() - this.min.getX(), Math.max(this.max.getY() - this.min.getY(), this.max.getZ() - this.min.getZ())) + 1;
        BlockPos lo = this.min, hi = this.max;
        World w = this.world;
        Random r = w.rand;
        // the core slumps into corium, the roof is blown off and the walls give way (the casing alone would hold any blast)
        for (BlockPos p : BlockPos.getAllInBox(lo, hi)) {
            boolean shell = p.getX() == lo.getX() || p.getX() == hi.getX() || p.getY() == lo.getY() || p.getY() == hi.getY() || p.getZ() == lo.getZ() || p.getZ() == hi.getZ();
            if (!shell) w.setBlockState(p, p.getY() - lo.getY() <= Math.max(1, (hi.getY() - lo.getY()) / 2) ? Nuclear.CORIUM.getDefaultState() : Blocks.AIR.getDefaultState());
            else if (p.getY() == hi.getY() || (p.getY() > lo.getY() && r.nextInt(100) < 35)) w.setBlockToAir(p);
        }
        w.newExplosion(null, cx, cy, cz, Math.min(4 + size * 0.9f, 14f), true, true);
    }

    // ------------------------------------------------------------------ main steam line: Create pipes from a hot leg to the machines at their ends
    private final Map<BlockPos, List<IFluidHandler>> lines = new HashMap<>();
    private List<IFluidHandler> steamTargets(BlockPos np, EnumFacing f) {
        if (this.tick % 40 != 2 && this.lines.containsKey(np)) return this.lines.get(np);
        List<IFluidHandler> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        seen.add(np);
        BlockPos start = np.offset(f);
        if (this.world.getBlockState(start).getBlock() instanceof nl.melonstudios.create.block.fluid.IPipe) { seen.add(start); todo.add(start); }
        else this.endpoint(start, f, out);
        while (!todo.isEmpty() && seen.size() < 256) {
            BlockPos p = todo.poll();
            IBlockState here = this.world.getBlockState(p);
            nl.melonstudios.create.block.fluid.IPipe pipe = (nl.melonstudios.create.block.fluid.IPipe) here.getBlock();
            for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos n = p.offset(d);
                if (seen.contains(n) || !pipe.canFlowTowards(this.world, p, here, d)) continue;
                IBlockState s = this.world.getBlockState(n);
                seen.add(n);
                if (s.getBlock() instanceof nl.melonstudios.create.block.fluid.IPipe) {
                    if (((nl.melonstudios.create.block.fluid.IPipe) s.getBlock()).canFlowTowards(this.world, n, s, d.getOpposite())) todo.add(n);
                } else this.endpoint(n, d, out);
            }
        }
        this.lines.put(np, out);
        return out;
    }
    private void endpoint(BlockPos p, EnumFacing d, List<IFluidHandler> out) {
        TileEntity te = this.world.getTileEntity(p);
        if (te == null || te instanceof NucTiles.NozzleTE || te.getBlockType() instanceof nl.melonstudios.create.block.actor.BlockMechanicalPump) return;
        IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, d.getOpposite());
        if (h != null && !out.contains(h)) out.add(h);
    }

    // ------------------------------------------------------------------ goggles
    static List<String> goggles(World w, BlockPos pos) {
        ReactorTE r = at(w, pos);
        if (r == null) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof ReactorTE) return Collections.singletonList(TextFormatting.RED + ((ReactorTE) te).problem);
            return Collections.singletonList(TextFormatting.GRAY + "Not part of a formed reactor");
        }
        List<String> l = new ArrayList<>();
        l.add(TextFormatting.GOLD + "Boiling Water Reactor " + r.dims() + ": " + (r.alarm ? TextFormatting.RED : TextFormatting.GREEN) + r.state);
        l.add(TextFormatting.GRAY + " Power " + TextFormatting.WHITE + String.format("%.1f MW", r.power) + TextFormatting.GRAY + "  Rods in " + TextFormatting.WHITE + Math.round(r.rod * 100) + "%");
        l.add(TextFormatting.GRAY + " Core " + TextFormatting.WHITE + Math.round(r.temp) + " C" + TextFormatting.GRAY + "  Pressure " + TextFormatting.WHITE + String.format("%.0f bar", r.pressure()));
        l.add(TextFormatting.GRAY + " Coolant " + TextFormatting.AQUA + Math.round(r.water) + " mB" + TextFormatting.GRAY + "  Steam " + TextFormatting.WHITE + Math.round(r.steam) + " mB");
        l.add(TextFormatting.GRAY + " Fuel " + TextFormatting.WHITE + r.loaded() + "/" + r.channels.size() + TextFormatting.GRAY + "  Steam out " + TextFormatting.WHITE + Math.round(r.steamFlow) + " mB/t");
        return l;
    }

    // ------------------------------------------------------------------ save + sync
    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound t) {
        super.writeToNBT(t);
        t.setBoolean("Formed", this.formed); t.setString("Problem", this.problem == null ? "" : this.problem);
        t.setLong("Min", this.min.toLong()); t.setLong("Max", this.max.toLong());
        NBTTagCompound f = new NBTTagCompound();
        for (Map.Entry<Long, Float> e : this.fuel.entrySet()) f.setFloat(Long.toString(e.getKey()), e.getValue());
        t.setTag("Fuel", f);
        t.setInteger("Channels", this.channels.size());
        t.setInteger("Spent", this.spent);
        t.setBoolean("Started", this.started); t.setBoolean("Scram", this.scrammed); t.setBoolean("Pump", this.pump); t.setBoolean("Relief", this.relief);
        t.setBoolean("Auto", this.auto); t.setBoolean("Alarm", this.alarm); t.setBoolean("Melted", this.melted);
        t.setFloat("Rod", this.rod); t.setFloat("RodSet", this.rodSet);
        t.setDouble("Fission", this.fission); t.setDouble("Decay", this.decay); t.setDouble("Power", this.power); t.setDouble("Pmax", this.pmax);
        t.setDouble("Temp", this.temp); t.setDouble("Steam", this.steam); t.setDouble("Water", this.water); t.setDouble("Xenon", this.xenon);
        t.setDouble("Flux", this.flux); t.setDouble("Rate", this.rate); t.setDouble("Flow", this.steamFlow);
        t.setInteger("WaterCap", this.waterCap); t.setInteger("SteamCap", this.steamCap); t.setInteger("Drives", this.rodDrives);
        t.setString("State", this.state);
        for (int k = 0; k < 3; k++) {
            int[] a = new int[HIST];
            for (int i = 0; i < HIST; i++) a[i] = Float.floatToIntBits(this.hist[k][i]);
            t.setIntArray("H" + k, a);
        }
        t.setInteger("HistN", this.histN);
        NBTTagList l = new NBTTagList();
        for (String s : this.log) l.appendTag(new NBTTagString(s));
        t.setTag("Log", l);
        // the core map for the desk: channel positions, factor, reach
        int[] cm = new int[this.channels.size() * 3];
        for (int i = 0; i < this.channels.size(); i++) {
            BlockPos c = this.channels.get(i);
            cm[i * 3] = c.getX() - this.min.getX() | (c.getY() - this.min.getY()) << 8 | (c.getZ() - this.min.getZ()) << 16;
            cm[i * 3 + 1] = Float.floatToIntBits(this.factor[i]);
            cm[i * 3 + 2] = this.reach[i] ? 1 : 0;
        }
        t.setIntArray("Map", cm);
        return t;
    }

    @Override
    public void readFromNBT(NBTTagCompound t) {
        super.readFromNBT(t);
        this.formed = t.getBoolean("Formed"); this.problem = t.getString("Problem");
        this.min = BlockPos.fromLong(t.getLong("Min")); this.max = BlockPos.fromLong(t.getLong("Max"));
        this.fuel.clear();
        NBTTagCompound f = t.getCompoundTag("Fuel");
        for (String k : f.getKeySet()) this.fuel.put(Long.parseLong(k), f.getFloat(k));
        this.spent = t.getInteger("Spent");
        this.started = t.getBoolean("Started"); this.scrammed = t.getBoolean("Scram"); this.pump = t.getBoolean("Pump"); this.relief = t.getBoolean("Relief");
        this.auto = !t.hasKey("Auto") || t.getBoolean("Auto"); this.alarm = t.getBoolean("Alarm"); this.melted = t.getBoolean("Melted");
        this.rod = t.hasKey("Rod") ? t.getFloat("Rod") : 1; this.rodSet = t.hasKey("RodSet") ? t.getFloat("RodSet") : 1;
        this.fission = t.getDouble("Fission"); this.decay = t.getDouble("Decay"); this.power = t.getDouble("Power"); this.pmax = t.getDouble("Pmax");
        this.temp = t.hasKey("Temp") ? t.getDouble("Temp") : 20; this.steam = t.getDouble("Steam"); this.water = t.getDouble("Water"); this.xenon = t.getDouble("Xenon");
        this.flux = t.getDouble("Flux"); this.rate = t.getDouble("Rate"); this.steamFlow = t.getDouble("Flow");
        this.waterCap = Math.max(1, t.getInteger("WaterCap")); this.steamCap = Math.max(1, t.getInteger("SteamCap")); this.rodDrives = t.getInteger("Drives");
        this.state = t.getString("State");
        for (int k = 0; k < 3; k++) {
            int[] a = t.getIntArray("H" + k);
            for (int i = 0; i < Math.min(HIST, a.length); i++) this.hist[k][i] = Float.intBitsToFloat(a[i]);
        }
        this.histN = t.getInteger("HistN");
        this.log.clear();
        NBTTagList l = t.getTagList("Log", Constants.NBT.TAG_STRING);
        for (int i = 0; i < l.tagCount(); i++) this.log.add(l.getStringTagAt(i));
        int[] cm = t.getIntArray("Map");
        if (this.world == null || this.world.isRemote) {   // client: the core map (the server rescans its own)
            this.channels.clear();
            this.factor = new float[cm.length / 3]; this.reach = new boolean[cm.length / 3];
            for (int i = 0; i < cm.length / 3; i++) {
                int v = cm[i * 3];
                this.channels.add(this.min.add(v & 255, (v >> 8) & 255, (v >> 16) & 255));
                this.factor[i] = Float.intBitsToFloat(cm[i * 3 + 1]); this.reach[i] = cm[i * 3 + 2] == 1;
            }
        }
    }

    @Override public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }
    @Nullable @Override public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }
    @Override public void onDataPacket(NetworkManager n, SPacketUpdateTileEntity p) { this.readFromNBT(p.getNbtCompound()); }
    @Override public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
}
