package nl.melonstudios.create.clockwork;

import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Gas simulation: a port of the core of Kelvin (github ValkyrienSkies/Kelvin, Apache-2.0, by the Valkyrien Skies
 * team) - the ideal-gas duct network Clockwork's gas blocks live on. Every gas block is a node holding a mixture
 * (kg per gas type) and its heat energy (J); neighbouring nodes that both open towards each other share an edge.
 * Per tick: pipe flow by pressure difference (Kelvin's Darcy-Weisbach flow with laminar / turbulent friction, capped
 * at the choked-flow limit and at half the pressure imbalance), heat carried with the gas, passive heat exchange
 * along edges and to the air around (Kelvin's exact two-capacity step), and gas reactions (Clockwork's reaction
 * table: bog / stellane / phlogiston burn when hot enough). Pressure = (m / V) * R_mix * T, R_i = (gamma - 1) cv.
 * Simplified from Kelvin: reactions run to their temperature cap in one step, a flat 293 K world temperature.
 * Phase 3: leaks (broken-open duct sides), filters (smart ducts, partial pressures), one-way sides, hoses between
 * ports, nozzles (gas thrusters), melting past the top temperature. Gas pockets (balloons) live in CwGas3.
 */
public final class CwGas {
    private CwGas() { }

    public static final double DT = 0.05;                         // one tick, s
    /** Kelvin / Clockwork: 10 sub-steps a tick (the half-imbalance limit per step would otherwise throttle long ducts) */
    public static final int SUBSTEPS = 10;
    static final double SUB_DT = DT / SUBSTEPS;
    public static final double AMBIENT_T = 293.15, AMBIENT_P = 101325;
    /** Clockwork: duct-like volume 0.4 m^3, wall heat capacity 44.9 J/K, burst at 16.4 MPa / 1478 K */
    public static final double DUCT_VOLUME = 0.4, WALL_CAPACITY = 44.9, MAX_PRESSURE = 16375049.0, MAX_TEMPERATURE = 1478.0;
    public static final double EDGE_RADIUS = 0.25, EDGE_LENGTH = 1.0;
    /** a hose between two Hose Ports: narrower and longer than a duct joint */
    public static final double HOSE_RADIUS = 0.12, HOSE_LENGTH = 6.0;

    // ================================================================== gas types (Kelvin air + Clockwork's gases)
    public static final class GasType {
        public final int id;
        public final String key, name;
        /** kg/m^3 at standard conditions, Pa*s, kJ/(kg*K), W/(m*K) */
        public final double density, viscosity, cp, conductivity, gamma, cv, r;
        public final int color;

        GasType(int id, String key, String name, double density, double viscosity, double cp, double conductivity, double gamma, int color) {
            this.id = id; this.key = key; this.name = name; this.density = density; this.viscosity = viscosity;
            this.cp = cp; this.conductivity = conductivity; this.gamma = gamma; this.color = color;
            this.cv = cp / gamma * 1000.0;                        // J/(kg*K)
            this.r = (gamma - 1.0) * this.cv;                     // specific gas constant, J/(kg*K)
        }
    }

    public static final List<GasType> GASES = new ArrayList<>();
    public static final GasType AIR = gas("air", "Air", 1.29, 1.81e-5, 1.005, 0.026, 1.4, 0xD8E4EC);
    public static final GasType STEAM = gas("steam", "Steam", 0.762, 1.223e-5, 2.2, 0.031, 1.4, 0xF2F2F2);
    public static final GasType EXHAUST = gas("exhaust", "Exhaust", 1.98, 1.10e-5, 2.846, 0.031, 1.4, 0x4A4744);
    public static final GasType AETHER = gas("aether", "Aether", 0.166, 1.96e-5, 5.1832, 0.151, 1.66, 0xA8E8FF);
    public static final GasType STELLANE = gas("stellane", "Stellane", 0.08988, 0.88e-5, 14.30, 0.18, 1.4, 0xFFF2A8);
    public static final GasType BOG = gas("bog", "Bog", 0.657, 1.10e-5, 2.2, 0.031, 16.0, 0x7C9A3C);
    public static final GasType PHLOGISTON = gas("phlogiston", "Phlogiston", 3.0, 2.0e-5, 14.30, 0.240, 1.008, 0xFF7A1E);
    public static final GasType VITRIOL = gas("vitriol", "Vitriol", 2.2, 2.0e-5, 8.0, 0.16, 1.008, 0x9CFF3A);
    public static final GasType OZONITE = gas("ozonite", "Ozonite", 1.15, 0.78e-5, 0.92, 0.024, 1.4, 0x5AB4FF);
    public static final int N = GASES.size();

    private static GasType gas(String key, String name, double density, double viscosity, double cp, double k, double gamma, int color) {
        GasType g = new GasType(GASES.size(), key, name, density, viscosity, cp, k, gamma, color);
        GASES.add(g);
        return g;
    }

    @Nullable
    public static GasType byKey(String key) {
        for (GasType g : GASES) if (g.key.equals(key)) return g;
        return null;
    }

    // ================================================================== reactions (Clockwork's kelvin_reactions/*.json)
    static final class Reaction {
        final double[] in = new double[N], out = new double[N];
        final double minT, maxT, energy;

        Reaction(double minT, double maxT, double energy, Object... io) {
            this.minT = minT; this.maxT = maxT; this.energy = energy;
            for (int i = 0; i < io.length; i += 3) ((Boolean) io[i] ? this.in : this.out)[((GasType) io[i + 1]).id] = (Double) io[i + 2];
        }
    }

    static final Reaction[] REACTIONS = {
            new Reaction(800, 1200, 35000, true, BOG, 0.001, true, AIR, 0.002, false, EXHAUST, 0.012, false, STEAM, 0.012),
            new Reaction(600, 1300, 70000, true, BOG, 0.001, true, OZONITE, 0.001, false, EXHAUST, 0.016, false, STEAM, 0.016),
            new Reaction(775, 1500, 75000, true, STELLANE, 0.002, true, AIR, 0.001, false, STEAM, 0.02),
            new Reaction(500, 1750, 150000, true, STELLANE, 0.002, true, OZONITE, 0.001, false, STEAM, 0.04),
            new Reaction(500, Double.MAX_VALUE, 200000, true, PHLOGISTON, 0.002, true, AIR, 0.001, false, EXHAUST, 0.04),
            new Reaction(375, Double.MAX_VALUE, 400000, true, PHLOGISTON, 0.002, true, OZONITE, 0.001, false, EXHAUST, 0.08),
            new Reaction(1000, Double.MAX_VALUE, 100000, true, PHLOGISTON, 0.002, false, EXHAUST, 0.008),
    };

    // ================================================================== blocks that hold gas
    /** a block with a gas node. Default: a plain duct of DUCT_VOLUME open on every side the neighbour also opens. */
    public interface GasBlock {
        default double gasVolume(IBlockState state) { return DUCT_VOLUME; }

        /** does this block open towards `side`? (both sides must, for an edge) */
        boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side);

        /** 0..1 how open the way out through `side` is (valves) */
        default double gasOpening(World world, BlockPos pos, IBlockState state, EnumFacing side) { return 1; }

        /** pressure (Pa) this block adds to gas leaving it through `side` (pumps: + at the front, - at the back) */
        default double gasPump(World world, BlockPos pos, IBlockState state, EnumFacing side) { return 0; }

        /** wall heat capacity, J/K */
        default double gasWallCapacity(IBlockState state) { return WALL_CAPACITY; }

        /** W/K to the air around (0 = insulated) */
        default double gasAmbientConductance(IBlockState state) { return 0.6; }

        /** 0..1: an open end to the air (exhausts): this share of the pressure difference to the world evens out per tick */
        default double gasVent(World world, BlockPos pos, IBlockState state) { return 0; }

        /** Kelvin ILeakNode: share of the gas lost to the air per tick (Clockwork ducts: 1/6 per broken-open side) */
        default double gasLeak(World world, BlockPos pos, IBlockState state) { return 0; }

        /** a gas filter on `side`: only this gas (GasType id) passes there, -1 = any (Clockwork smart duct) */
        default int gasFilter(World world, BlockPos pos, IBlockState state, EnumFacing side) { return -1; }

        /** may gas leave (out = true) / enter (out = false) through `side`? (one-way ducts) */
        default boolean gasPasses(World world, BlockPos pos, IBlockState state, EnumFacing side, boolean out) { return true; }

        /** the other end of a hose from this block (hose ports), or null */
        @Nullable
        default BlockPos gasHose(World world, BlockPos pos, IBlockState state) { return null; }

        /** kelvin past which the block melts (Clockwork: ducts 1478, combustor / thruster 1900) */
        default double gasMaxTemperature(IBlockState state) { return MAX_TEMPERATURE; }

        /** m^2 of nozzle open to the air (gas thrusters): gas leaves through it by the nozzle equations and pushes */
        default double gasNozzle(World world, BlockPos pos, IBlockState state) { return 0; }
    }

    /** an edge between two nodes, worked out once a tick */
    static final class Edge {
        final Node a, b;
        final double open, offset, radius, length;
        final int filter;
        final boolean ab, ba;

        Edge(Node a, Node b, double open, double offset, int filter, boolean ab, boolean ba, double radius, double length) {
            this.a = a; this.b = b; this.open = open; this.offset = offset; this.filter = filter; this.ab = ab; this.ba = ba;
            this.radius = radius; this.length = length;
        }
    }

    // ================================================================== a node
    public static final class Node {
        public final double[] mass = new double[N];
        public double energy;
        public double volume = DUCT_VOLUME, wall = WALL_CAPACITY;
        /** last tick, kg/s flowing in / out (gas engines read the throughput) */
        public double flowIn, flowOut;
        double accIn, accOut;
        /** nozzles: newtons of thrust (last tick), exhaust speed m/s; impulse summed over the sub-steps */
        public double thrust, exhaustSpeed;
        double impulse, nozzleKg, nozzleV;
        long seen;

        public double totalMass() {
            double m = 0;
            for (double v : this.mass) m += v;
            return m;
        }

        /** gas-only heat capacity, J/K */
        public double gasCapacity() {
            double c = 0;
            for (int i = 0; i < N; i++) c += this.mass[i] * GASES.get(i).cv;
            return c;
        }

        public double temperature() {
            double c = this.gasCapacity() + this.wall;
            return c > 1e-9 ? this.energy / c : AMBIENT_T;
        }

        double rMix(double total) {
            if (total <= 1e-12) return 0;
            double r = 0;
            for (int i = 0; i < N; i++) r += this.mass[i] / total * GASES.get(i).r;
            return r;
        }

        double gammaMix(double total) {
            if (total <= 1e-12) return 1.4;
            double cp = 0, cv = 0;
            for (int i = 0; i < N; i++) {
                double y = this.mass[i] / total;
                cp += y * GASES.get(i).cp * 1000;
                cv += y * GASES.get(i).cv;
            }
            return cv > 1e-12 ? cp / cv : 1.4;
        }

        public double pressure() {
            double m = this.totalMass();
            if (m <= 1e-12 || this.volume <= 0) return 0;
            return m / this.volume * this.rMix(m) * Math.max(this.temperature(), 1e-4);
        }

        double viscosity() {
            double m = this.totalMass(), v = 0;
            if (m <= 0) return 1.81e-5;
            for (int i = 0; i < N; i++) v += this.mass[i] / m * GASES.get(i).viscosity;
            return v;
        }

        double conductivity() {
            double m = this.totalMass(), k = 0;
            if (m <= 0) return 0;
            for (int i = 0; i < N; i++) k += this.mass[i] / m * GASES.get(i).conductivity;
            return k * this.temperature() / 300.0;
        }

        /** add kg of a gas at a temperature (its heat comes along) */
        public void add(GasType g, double kg, double kelvin) {
            if (kg <= 0) return;
            this.mass[g.id] += kg;
            this.energy += kg * g.cv * kelvin;
        }

        /** take kg (of the whole mixture, in proportion) out: returns the gas taken as {mass[], energy} */
        public double[] take(double kg) {
            double m = this.totalMass();
            double[] out = new double[N + 1];
            if (m <= 0 || kg <= 0) return out;
            double f = Math.min(1, kg / m), gasE = this.gasCapacity() * this.temperature() * f;
            for (int i = 0; i < N; i++) { out[i] = this.mass[i] * f; this.mass[i] -= out[i]; }
            out[N] = gasE;
            this.energy = Math.max(0, this.energy - gasE);
            return out;
        }

        /** partial pressure of one gas, Pa */
        public double partial(int gas) {
            return this.volume <= 0 ? 0 : this.mass[gas] / this.volume * GASES.get(gas).r * Math.max(this.temperature(), 1e-4);
        }

        /** take kg of ONE gas (filters): its share of the heat comes along */
        public double[] takeGas(int gas, double kg) {
            double[] out = new double[N + 1];
            kg = Math.min(kg, this.mass[gas]);
            if (kg <= 0) return out;
            double e = kg * GASES.get(gas).cv * this.temperature();
            out[gas] = kg;
            this.mass[gas] -= kg;
            out[N] = Math.min(e, this.energy);
            this.energy -= out[N];
            return out;
        }

        public void put(double[] gas) {
            for (int i = 0; i < N; i++) this.mass[i] += gas[i];
            this.energy += gas[N];
        }

        /** change heat by joules (heaters + , engines -) */
        public void heat(double joules) { this.energy = Math.max(0, this.energy + joules); }

        /** fresh node: air at world pressure and temperature */
        void fillAmbient() {
            java.util.Arrays.fill(this.mass, 0);
            double kg = AMBIENT_P * this.volume / (AIR.r * AMBIENT_T);
            this.mass[AIR.id] = kg;
            this.energy = (kg * AIR.cv + this.wall) * AMBIENT_T;
        }

        NBTTagCompound save() {
            NBTTagCompound t = new NBTTagCompound();
            for (int i = 0; i < N; i++) if (this.mass[i] > 0) t.setDouble(GASES.get(i).key, this.mass[i]);
            t.setDouble("E", this.energy);
            return t;
        }

        void load(NBTTagCompound t) {
            for (int i = 0; i < N; i++) this.mass[i] = t.getDouble(GASES.get(i).key);
            this.energy = t.getDouble("E");
        }

        /** "2.31 bar, 612 K, 0.92 kg (air 70%, exhaust 30%)" */
        public String describe() {
            StringBuilder s = new StringBuilder(String.format("%.2f bar, %.0f K, %.2f kg", this.pressure() / 1e5, this.temperature(), this.totalMass()));
            double m = this.totalMass();
            if (m > 0) {
                s.append(" (");
                boolean first = true;
                for (int i = 0; i < N; i++) {
                    if (this.mass[i] / m < 0.005) continue;
                    s.append(first ? "" : ", ").append(GASES.get(i).name.toLowerCase()).append(' ').append(Math.round(this.mass[i] / m * 100)).append('%');
                    first = false;
                }
                s.append(')');
            }
            if (this.flowIn > 1e-4 || this.flowOut > 1e-4) s.append(String.format(", flow %.2f kg/s", Math.min(this.flowIn, this.flowOut) > 1e-4 ? Math.min(this.flowIn, this.flowOut) : Math.max(this.flowIn, this.flowOut)));
            return s.toString();
        }
    }

    // ================================================================== per-world network (saved with the world)
    public static final class Net extends WorldSavedData {
        static final String NAME = "create_clockwork_gas";
        final Map<Long, Node> nodes = new HashMap<>();

        public Net(String name) { super(name); }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            this.nodes.clear();
            NBTTagList l = tag.getTagList("Nodes", 10);
            for (int i = 0; i < l.tagCount(); i++) {
                NBTTagCompound t = l.getCompoundTagAt(i);
                Node n = new Node();
                n.load(t);
                this.nodes.put(t.getLong("P"), n);
            }
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            NBTTagList l = new NBTTagList();
            for (Map.Entry<Long, Node> e : this.nodes.entrySet()) {
                NBTTagCompound t = e.getValue().save();
                t.setLong("P", e.getKey());
                l.appendTag(t);
            }
            tag.setTag("Nodes", l);
            return tag;
        }

        @Override
        public boolean isDirty() { return true; }               // gas moves all the time
    }

    @Nullable
    public static Net net(World world) {
        if (world == null || world.isRemote) return null;
        String name = Net.NAME + "_" + world.provider.getDimension();
        Net n = (Net) world.getPerWorldStorage().getOrLoadData(Net.class, name);
        if (n == null) {
            n = new Net(name);
            world.getPerWorldStorage().setData(name, n);
        }
        return n;
    }

    /** the node at a gas block (made on first use: world air), or null (client / not a gas block) */
    @Nullable
    public static Node node(World world, BlockPos pos) {
        Net net = net(world);
        if (net == null) return null;
        IBlockState s = world.getBlockState(pos);
        if (!(s.getBlock() instanceof GasBlock)) return null;
        Node n = net.nodes.get(pos.toLong());
        if (n == null) {
            n = new Node();
            n.volume = ((GasBlock) s.getBlock()).gasVolume(s);
            n.wall = ((GasBlock) s.getBlock()).gasWallCapacity(s);
            n.fillAmbient();
            net.nodes.put(pos.toLong(), n);
        }
        return n;
    }

    /** the node saved at pos, even while its block is being broken (no new node is made) */
    @Nullable
    public static Node existing(World world, BlockPos pos) {
        Net net = net(world);
        return net == null ? null : net.nodes.get(pos.toLong());
    }

    /** a gas block went away: its gas goes with it */
    public static void remove(World world, BlockPos pos) {
        Net net = net(world);
        if (net != null) net.nodes.remove(pos.toLong());
    }

    // ================================================================== the step
    private static final EnumFacing[] POSITIVE = {EnumFacing.EAST, EnumFacing.UP, EnumFacing.SOUTH};

    @SubscribeEvent
    public static void tick(TickEvent.WorldTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.world.isRemote) return;
        Net net = net(e.world);
        if (net == null || net.nodes.isEmpty()) return;
        step(e.world, net);
    }

    static void step(World world, Net net) {
        long t = world.getTotalWorldTime();
        // which nodes are live this tick (chunk loaded, block still a gas block)
        Map<Long, IBlockState> live = new HashMap<>();
        for (Iterator<Map.Entry<Long, Node>> it = net.nodes.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Node> en = it.next();
            BlockPos p = BlockPos.fromLong(en.getKey());
            if (!world.isBlockLoaded(p)) continue;
            IBlockState s = world.getBlockState(p);
            if (!(s.getBlock() instanceof GasBlock)) { it.remove(); continue; }
            Node n = en.getValue();
            double v = ((GasBlock) s.getBlock()).gasVolume(s);
            if (v != n.volume) n.volume = v;
            n.wall = ((GasBlock) s.getBlock()).gasWallCapacity(s);
            n.accIn = n.accOut = 0;
            n.seen = t;
            live.put(en.getKey(), s);
        }
        // the edges (each once: the positive directions), worked out once a tick
        List<Edge> edges = new ArrayList<>();
        for (Map.Entry<Long, IBlockState> en : live.entrySet()) {
            BlockPos pa = BlockPos.fromLong(en.getKey());
            IBlockState sa = en.getValue();
            GasBlock ga = (GasBlock) sa.getBlock();
            Node a = net.nodes.get(en.getKey());
            for (EnumFacing f : POSITIVE) {
                if (!ga.gasConnects(world, pa, sa, f)) continue;
                BlockPos pb = pa.offset(f);
                IBlockState sb = live.get(pb.toLong());
                if (sb == null || !((GasBlock) sb.getBlock()).gasConnects(world, pb, sb, f.getOpposite())) continue;
                GasBlock gb = (GasBlock) sb.getBlock();
                Node b = net.nodes.get(pb.toLong());
                double open = Math.min(ga.gasOpening(world, pa, sa, f), gb.gasOpening(world, pb, sb, f.getOpposite()));
                double offset = ga.gasPump(world, pa, sa, f) - gb.gasPump(world, pb, sb, f.getOpposite());
                int fa = ga.gasFilter(world, pa, sa, f), fb = gb.gasFilter(world, pb, sb, f.getOpposite());
                if (fa >= 0 && fb >= 0 && fa != fb) continue;                 // two different filters: nothing passes
                boolean ab = ga.gasPasses(world, pa, sa, f, true) && gb.gasPasses(world, pb, sb, f.getOpposite(), false);
                boolean ba = gb.gasPasses(world, pb, sb, f.getOpposite(), true) && ga.gasPasses(world, pa, sa, f, false);
                edges.add(new Edge(a, b, open, offset, Math.max(fa, fb), ab, ba, EDGE_RADIUS, EDGE_LENGTH));
            }
            // hoses: an edge to a port anywhere (both ends must point at each other; added once, from the lower key)
            BlockPos hose = ga.gasHose(world, pa, sa);
            if (hose != null && hose.toLong() > en.getKey()) {
                IBlockState sb = live.get(hose.toLong());
                if (sb != null && pa.equals(((GasBlock) sb.getBlock()).gasHose(world, hose, sb)))
                    edges.add(new Edge(a, net.nodes.get(hose.toLong()), 1, 0, -1, true, true, HOSE_RADIUS, HOSE_LENGTH));
            }
        }
        List<Object[]> vents = new ArrayList<>();
        List<Object[]> nozzles = new ArrayList<>();
        for (Map.Entry<Long, IBlockState> en : live.entrySet()) {
            BlockPos p = BlockPos.fromLong(en.getKey());
            GasBlock g = (GasBlock) en.getValue().getBlock();
            Node n = net.nodes.get(en.getKey());
            double vent = g.gasVent(world, p, en.getValue());
            if (vent > 0) vents.add(new Object[]{n, vent});
            double noz = g.gasNozzle(world, p, en.getValue());
            n.impulse = n.nozzleKg = n.nozzleV = 0;
            if (noz > 0) nozzles.add(new Object[]{n, noz});
        }
        for (int sub = 0; sub < SUBSTEPS; sub++) {
            for (Edge ed : edges) {
                if (ed.open > 0) flow(ed);
                conduct(ed.a, ed.b, ed.open);
            }
            for (Object[] v : vents) vent((Node) v[0], 1 - Math.pow(1 - (Double) v[1], 1.0 / SUBSTEPS));
            for (Object[] v : nozzles) nozzle((Node) v[0], (Double) v[1]);
        }
        // reactions, losses to the air, leaks, burst / melt
        List<BlockPos> burst = null, melt = null;
        for (Map.Entry<Long, IBlockState> en : live.entrySet()) {
            Node n = net.nodes.get(en.getKey());
            BlockPos p = BlockPos.fromLong(en.getKey());
            react(n);
            GasBlock g = (GasBlock) en.getValue().getBlock();
            double k = g.gasAmbientConductance(en.getValue());
            if (k > 0) {
                double c = n.gasCapacity() + n.wall, tt = n.temperature();
                double tNew = AMBIENT_T + (tt - AMBIENT_T) * Math.exp(-k * DT / Math.max(c, 1e-9));
                n.energy = Math.max(0, c * tNew);
            }
            double leak = g.gasLeak(world, p, en.getValue());
            if (leak > 0) {
                double kg = n.totalMass() * Math.min(1, leak);
                n.take(kg);
                n.accOut += kg;
            }
            n.flowIn = n.accIn / DT;
            n.flowOut = n.accOut / DT;
            n.thrust = n.impulse / DT;
            n.exhaustSpeed = n.nozzleKg > 0 ? n.nozzleV / n.nozzleKg : 0;
            if (n.pressure() > MAX_PRESSURE) {
                if (burst == null) burst = new ArrayList<>();
                burst.add(p);
            } else if (n.temperature() > g.gasMaxTemperature(en.getValue())) {             // Kelvin: past its melting point the block gives way
                if (melt == null) melt = new ArrayList<>();
                melt.add(p);
            }
        }
        if (burst != null) for (BlockPos p : burst) {
            net.nodes.remove(p.toLong());
            world.destroyBlock(p, false);
            world.createExplosion(null, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 2.0F, false);
            CwGasBlocks.breachAround(world, p);
        }
        if (melt != null) for (BlockPos p : melt) {
            net.nodes.remove(p.toLong());
            world.destroyBlock(p, true);
            CwGasBlocks.breachAround(world, p);
        }
    }

    /** Kelvin PipeFlowModel + FlowBehavior, one explicit step (a filter moves only its gas, by partial pressures) */
    static void flow(Edge e) {
        Node a = e.a, b = e.b;
        double pa, pb;
        if (e.filter >= 0) { pa = a.partial(e.filter); pb = b.partial(e.filter); }
        else { pa = a.pressure(); pb = b.pressure(); }
        double dp = pa - pb + e.offset;
        if (Math.abs(dp) <= Math.max(1.0, Math.max(pa, pb) * 1e-6)) return;
        if (dp > 0 ? !e.ab : !e.ba) return;                                 // one-way
        Node src = dp > 0 ? a : b, dst = dp > 0 ? b : a;
        double srcM = e.filter >= 0 ? src.mass[e.filter] : src.totalMass();
        if (srcM <= 1e-9) return;
        double radius = e.radius * Math.sqrt(e.open), d = radius * 2, area = Math.PI * radius * radius;
        double rho = srcM / src.volume, mu = (a.viscosity() + b.viscosity()) * 0.5, adp = Math.abs(dp);
        // Darcy-Weisbach: laminar start-up velocity -> Reynolds -> friction factor (laminar / Swamee-Jain, blended)
        double vLam = adp * radius * radius / (8 * mu * e.length);
        double re = Math.max(rho * vLam * d / mu, 1e-4);
        double turb = 0.25 / Math.pow(Math.log10(0.00012 / d / 3.7 + 5.74 / Math.pow(re, 0.9)), 2);
        double fr = re < 2000 ? 64 / re : re > 4000 ? turb : 64 / re + (turb - 64 / re) * (re - 2000) / 2000;
        double v = Math.sqrt(2 * adp / (fr * (e.length / d) * rho));
        double kg = v * area * rho * SUB_DT;
        // choked-flow limit (Cd 0.8) and at most half the pressure imbalance per step
        double r = src.rMix(src.totalMass()), g = src.gammaMix(src.totalMass()), ps = src.pressure(), ts = Math.max(src.temperature(), 1e-4);
        if (r > 1e-12 && g > 1) {
            double crit = Math.pow(2 / (g + 1), (g + 1) / (2 * (g - 1)));
            kg = Math.min(kg, 0.8 * area * ps * Math.sqrt(g / (r * ts)) * crit * SUB_DT);
        }
        double slope;
        if (e.filter >= 0) {
            double ri = GASES.get(e.filter).r;
            slope = ri * a.temperature() / a.volume + ri * b.temperature() / b.volume;
        } else slope = (a.totalMass() > 0 ? pa / a.totalMass() : 0) + (b.totalMass() > 0 ? pb / b.totalMass() : 0);
        if (slope > 0) kg = Math.min(kg, 0.5 * adp / slope);
        kg = Math.min(kg, srcM * 0.5);
        if (!(kg > 0) || Double.isInfinite(kg)) return;
        dst.put(e.filter >= 0 ? src.takeGas(e.filter, kg) : src.take(kg));
        src.accOut += kg;
        dst.accIn += kg;
    }

    /**
     * Clockwork GasThrusterDuctNode: a nozzle of `area` m^2 open to the air. Above world pressure gas leaves choked
     * (exit pressure = critical ratio) or subsonic; exhaust speed from the isentropic expansion; thrust = mdot x ve +
     * (exit - world pressure) x area. Below world pressure air comes back in slowly through the mouth.
     */
    static void nozzle(Node n, double area) {
        double m = n.totalMass(), pc = n.pressure(), tc = Math.max(n.temperature(), 1e-4);
        if (pc <= AMBIENT_P) {                                           // refill (Clockwork: 35x mouth area, slow)
            double kg = Math.min(0.8 * area * 35 * Math.sqrt(2 * (AMBIENT_P / (AIR.r * AMBIENT_T)) * (AMBIENT_P - pc)) * SUB_DT,
                    (AMBIENT_P - pc) * n.volume / (AIR.r * AMBIENT_T) * 0.5);
            if (kg > 0) { n.add(AIR, kg, AMBIENT_T); n.accIn += kg; }
            return;
        }
        if (m <= 1e-9) return;
        double g = n.gammaMix(m), r = n.rMix(m);
        if (!(g > 1) || !(r > 0)) return;
        double crit = Math.pow(2 / (g + 1), g / (g - 1)), amb = AMBIENT_P / pc;
        boolean choked = amb <= crit;
        double pe = choked ? pc * crit : AMBIENT_P, ratio = pe / pc;
        double mdot = choked
                ? 0.8 * area * pc * Math.sqrt(g / (r * tc)) * Math.pow(2 / (g + 1), (g + 1) / (2 * (g - 1)))
                : 0.8 * area * pc * Math.sqrt(Math.max(0, 2 * g / (r * tc * (g - 1)) * (Math.pow(amb, 2 / g) - Math.pow(amb, (g + 1) / g))));
        double ve = Math.sqrt(Math.max(0, 2 * g / (g - 1) * r * tc * (1 - Math.pow(ratio, (g - 1) / g))));
        double kg = Math.min(mdot * SUB_DT, m * (1 - AMBIENT_P / pc));    // never below world pressure in one step
        if (!(kg > 0)) return;
        n.take(kg);
        n.accOut += kg;
        double flowShare = mdot > 0 ? Math.min(1, kg / (mdot * SUB_DT)) : 0;
        n.impulse += (kg * ve + (pe - AMBIENT_P) * area * flowShare * SUB_DT);
        n.nozzleKg += kg;
        n.nozzleV += kg * ve;
    }

    /** an open end: gas above world pressure puffs out, below it air is drawn in */
    static void vent(Node n, double share) {
        double p = n.pressure();
        if (p > AMBIENT_P) {
            double kg = n.totalMass() * (1 - AMBIENT_P / p) * share;
            n.take(kg);
            n.accOut += kg;
        } else if (p < AMBIENT_P) {
            double kg = (AMBIENT_P - p) * n.volume / (AIR.r * AMBIENT_T) * share;
            n.add(AIR, kg, AMBIENT_T);
            n.accIn += kg;
        }
    }

    /** Kelvin PassiveHeatTransfer: gas along the pipe (Clockwork: x1000 for metal ducts) + a 10 W/K wall path, exact two-capacity step */
    static void conduct(Node a, Node b, double open) {
        double k = 10.0;                                                  // wall, W/K (Clockwork ductWallThermalConductance)
        double ka = a.conductivity(), kb = b.conductivity();
        if (open > 0 && ka > 0 && kb > 0) {
            double sm = Math.min(ka, kb);
            k += sm / (0.5 + 0.5 * (sm / Math.max(ka, kb))) * Math.PI * EDGE_RADIUS * EDGE_RADIUS * open / EDGE_LENGTH * 1000.0;
        }
        double ca = a.gasCapacity() + a.wall, cb = b.gasCapacity() + b.wall;
        if (ca <= 1e-12 || cb <= 1e-12) return;
        double sm = Math.min(ca, cb), eff = sm / (1 + sm / Math.max(ca, cb));
        double eq = (a.energy / ca - b.energy / cb) * eff;
        double q = eq * -Math.expm1(-(k / eff) * SUB_DT);
        q = Math.max(-b.energy, Math.min(a.energy, q));
        a.energy -= q;
        b.energy += q;
    }

    static void react(Node n) {
        double temp = n.temperature();
        for (Reaction r : REACTIONS) {
            if (temp < r.minT || temp > r.maxT) continue;
            double amount = Double.MAX_VALUE;
            boolean any = false;
            for (int i = 0; i < N; i++) {
                if (r.in[i] <= 0) continue;
                any = true;
                if (n.mass[i] < 1e-7) { amount = 0; break; }
                amount = Math.min(amount, n.mass[i] / r.in[i]);
            }
            if (!any || amount <= 0) continue;
            // stop at the reaction's top temperature (Kelvin bisects; the heat per run is constant enough here)
            if (r.maxT < Double.MAX_VALUE) {
                double c = n.gasCapacity() + n.wall;
                amount = Math.min(amount, Math.max(0, (r.maxT - temp) * c / r.energy));
            }
            if (amount <= 0) continue;
            for (int i = 0; i < N; i++) {
                if (r.in[i] > 0) n.mass[i] = Math.max(0, n.mass[i] - r.in[i] * amount);
                if (r.out[i] > 0) n.mass[i] += r.out[i] * amount;
            }
            n.energy += r.energy * amount;
            temp = n.temperature();
        }
    }
}
