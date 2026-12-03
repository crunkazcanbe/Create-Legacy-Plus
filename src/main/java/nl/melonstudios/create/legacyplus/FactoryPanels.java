package nl.melonstudios.create.legacyplus;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.block.BlockDisplayLink;
import nl.melonstudios.create.block.BlockPackager;
import nl.melonstudios.create.block.BlockStockLink;
import nl.melonstudios.create.block.redstone.BlockRedstoneLinker;
import nl.melonstudios.create.init.ItemInit;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.logistics.StockNetworks;
import nl.melonstudios.create.tileentity.TileEntityDisplayLink;
import nl.melonstudios.create.tileentity.TileEntityPackager;
import nl.melonstudios.create.tileentity.TileEntityStockLink;
import nl.melonstudios.create.tileentity.redstone.TileEntityRedstoneLinker;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * Create 6's Factory Gauge / Factory Panel system (simibubi/Create, MIT: FactoryPanelBlock, FactoryPanelBlockEntity,
 * FactoryPanelBehaviour, FactoryPanelConnection, FactoryPanelConfigurationPacket, FactoryPanelSupportBehaviour).
 * Up to four gauges (2x2 slots) share one block on a face of any block. Each watches the stock of its item on its
 * logistics network (tuned from a Stock Link, else "main"), and requests the ingredients of connected gauges to its
 * recipe address while below its target amount, holding a promise for the output until it arrives. On a packager it is
 * a restocker instead. Redstone Links and Display Links connect to gauges the same way. Client half: FactoryPanelsClient.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class FactoryPanels {
    private FactoryPanels() { }

    /** Create's config factoryGaugeTimer: ticks between requests */
    public static final int REQUEST_INTERVAL = 100;
    /** set by the client half: open the configuration screen of a panel */
    public static BiConsumer<Panel, EntityPlayer> openScreen = (p, pl) -> { };
    /** client: where the crosshair hits (for the selection box and goggles), set every client tick */
    public static Vec3d clientHit = null;

    // ------------------------------------------------------------------ geometry
    /** the panel's "up" on the plane: walls look up, floor/ceiling panels keep the placer's facing */
    public static EnumFacing up(EnumFacing n, EnumFacing rot) { return n.getAxis() == EnumFacing.Axis.Y ? rot : EnumFacing.UP; }

    public static Vec3i right(EnumFacing n, EnumFacing up) { return up.getDirectionVec().crossProduct(n.getDirectionVec()); }

    /** a point on the panel plane: u right, v up, h out of the supporting face (all 0..1 inside the block) */
    public static Vec3d local(EnumFacing n, EnumFacing up, double u, double v, double h) {
        Vec3i r = right(n, up), w = up.getDirectionVec(), o = n.getDirectionVec();
        return new Vec3d(0.5 + (u - .5) * r.getX() + (v - .5) * w.getX() + (h - .5) * o.getX(),
                0.5 + (u - .5) * r.getY() + (v - .5) * w.getY() + (h - .5) * o.getY(),
                0.5 + (u - .5) * r.getZ() + (v - .5) * w.getZ() + (h - .5) * o.getZ());
    }

    private static double dot(Vec3d a, Vec3i b) { return a.x * b.getX() + a.y * b.getY() + a.z * b.getZ(); }

    /** slot under a block-local hit: bit 0 = right half, bit 1 = top half */
    public static int slotAt(EnumFacing n, EnumFacing up, Vec3d localHit) {
        Vec3d c = localHit.subtract(0.5, 0.5, 0.5);
        double u = dot(c, right(n, up)) + .5, v = dot(c, up.getDirectionVec()) + .5;
        return (u >= .5 ? 1 : 0) | (v >= .5 ? 2 : 0);
    }

    public static double slotU(int slot) { return .25 + .5 * (slot & 1); }

    public static double slotV(int slot) { return .25 + .5 * (slot >> 1); }

    /** Create's panel shape: a 8x8 px tile (inflated 3 px along the face) per slot, 2 px thick */
    public static AxisAlignedBB slotBox(EnumFacing n, EnumFacing up, int slot) {
        Vec3d a = local(n, up, slotU(slot) - 3.5 / 16, slotV(slot) - 3.5 / 16, 0), b = local(n, up, slotU(slot) + 3.5 / 16, slotV(slot) + 3.5 / 16, 2.5 / 16);
        return new AxisAlignedBB(a.x, a.y, a.z, b.x, b.y, b.z);
    }

    /** half-block grid coordinates of a slot centre on its plane (right, up) */
    public static int[] grid(BlockPos pos, EnumFacing n, EnumFacing up, int slot) {
        Vec3d c = local(n, up, slotU(slot), slotV(slot), 0).addVector(pos.getX(), pos.getY(), pos.getZ());
        return new int[]{(int) Math.floor(2 * dot(c, right(n, up))), (int) Math.floor(2 * dot(c, up.getDirectionVec()))};
    }

    // ------------------------------------------------------------------ positions + connections
    /** Create's FactoryPanelPosition */
    public static final class PPos {
        public final BlockPos pos;
        public final int slot;

        public PPos(BlockPos pos, int slot) { this.pos = pos.toImmutable(); this.slot = slot & 3; }

        @Override public boolean equals(Object o) { return o instanceof PPos && ((PPos) o).pos.equals(this.pos) && ((PPos) o).slot == this.slot; }
        @Override public int hashCode() { return this.pos.hashCode() * 4 + this.slot; }

        public NBTTagCompound write() { NBTTagCompound t = new NBTTagCompound(); t.setLong("Pos", this.pos.toLong()); t.setByte("Slot", (byte) this.slot); return t; }

        public static PPos read(NBTTagCompound t) { return new PPos(BlockPos.fromLong(t.getLong("Pos")), t.getByte("Slot")); }
    }

    /** Create's FactoryPanelConnection: an input (from another gauge) or a link, with its amount and arrow bending */
    public static final class Conn {
        public PPos from;
        public int amount = 1;
        public int bend = -1;          // -1 = find a path around other gauges, 0..3 = forced shape (wrench)
        public boolean success = true; // last request found enough of it
        // client path cache
        public List<int[]> path;
        public int pathBend = -2;
        public long pathTime;

        public Conn(PPos from, int amount) { this.from = from; this.amount = amount; }

        NBTTagCompound write() {
            NBTTagCompound t = this.from.write();
            t.setInteger("Amount", this.amount);
            t.setInteger("Bend", this.bend);
            t.setBoolean("Ok", this.success);
            return t;
        }

        static Conn read(NBTTagCompound t) {
            Conn c = new Conn(PPos.read(t), t.getInteger("Amount"));
            c.bend = t.hasKey("Bend") ? t.getInteger("Bend") : -1;
            c.success = !t.hasKey("Ok") || t.getBoolean("Ok");
            return c;
        }
    }

    /**
     * Create's FactoryPanelConnection.getPath on the half-block grid: unit steps (dx, dy) leading from the gauge that
     * draws the path (the target) to the source. Modes 0/1 are L-shapes (sideways or up first), 2/3 Z-shapes split
     * halfway; -1 picks the first shape whose corners miss other gauges ('blocked'), else the farther axis first.
     */
    public static List<int[]> path(int dx, int dy, int mode, java.util.function.BiPredicate<Integer, Integer> blocked) {
        for (int m = 0; m <= 4; m++) {
            if (mode != -1 && m != mode) continue;
            List<int[]> p = new ArrayList<>();
            if (m == 2) { walk(p, true, dx / 2); walk(p, false, dy); walk(p, true, dx - dx / 2); }
            else if (m == 3) { walk(p, false, dy / 2); walk(p, true, dx); walk(p, false, dy - dy / 2); }
            else {
                boolean xFirst = m == 4 ? Math.abs(dx) >= Math.abs(dy) : m == 0;
                walk(p, xFirst, xFirst ? dx : dy);
                walk(p, !xFirst, xFirst ? dy : dx);
            }
            if (mode != -1 || m == 4) return p;
            int x = 0, y = 0;
            boolean ok = true;
            for (int i = 0; i < p.size() - 1 && ok; i++) {
                x += p.get(i)[0]; y += p.get(i)[1];
                if (blocked.test(x, y)) ok = false;
            }
            if (ok) return p;
        }
        return new ArrayList<>();
    }

    private static void walk(List<int[]> p, boolean x, int d) {
        for (int i = 0; i < Math.abs(d); i++) p.add(x ? new int[]{Integer.signum(d), 0} : new int[]{0, Integer.signum(d)});
    }

    // ------------------------------------------------------------------ one gauge
    /** Create's FactoryPanelBehaviour (one of the four slots of a panel block) */
    public static final class Panel {
        public final PanelTE te;
        public int slot;
        public boolean active;
        public ItemStack filter = ItemStack.EMPTY;
        public int count;              // target amount (0 = only monitor)
        public boolean upTo = true;    // items (true) or stacks
        public String network = "main";
        public String address = "";
        public int recipeOutput = 1;
        public int promiseInterval = -1;   // -1 never, 0 = 30 s, n = n minutes
        public List<ItemStack> craft = new ArrayList<>();
        public final Map<PPos, Conn> targetedBy = new LinkedHashMap<>();
        public final Map<BlockPos, Conn> links = new LinkedHashMap<>();
        public final Set<PPos> targeting = new HashSet<>();
        public boolean satisfied, promisedSatisfied, waiting, redstonePowered;
        public int level, promised;
        public int timer;
        public int pulse;              // bumps on every request (client flashes the bulb)
        public final List<Object[]> restockPromises = new ArrayList<>();   // [stack, created time]
        // client
        public float bulb, prevBulb;
        public int seenPulse;

        Panel(PanelTE te, int slot) { this.te = te; this.slot = slot; }

        public PPos ppos() { return new PPos(this.te.getPos(), this.slot); }

        public World world() { return this.te.getWorld(); }

        public int demand() { return this.count * (this.upTo ? 1 : Math.max(1, this.filter.getMaxStackSize())); }

        public boolean isMissingAddress() { return (!this.targetedBy.isEmpty() || this.te.restocker) && this.count != 0 && this.address.trim().isEmpty(); }

        /** Create's getIngredientStatusColor: the colour of every path into this gauge */
        public int statusColor() {
            return this.count == 0 || this.isMissingAddress() || this.redstonePowered ? 0x888898
                    : this.waiting ? 0x5B3B3B : this.satisfied ? 0x9EFF7F : this.promisedSatisfied ? 0x22AFAF : 0x3D6EBD;
        }

        int expiry() { return this.promiseInterval == -1 ? -1 : this.promiseInterval == 0 ? 20 * 30 : this.promiseInterval * 20 * 60; }

        void reset() {
            this.filter = ItemStack.EMPTY; this.count = 0; this.upTo = true; this.address = ""; this.recipeOutput = 1;
            this.promiseInterval = -1; this.craft = new ArrayList<>(); this.satisfied = this.promisedSatisfied = this.waiting = this.redstonePowered = false;
            this.level = this.promised = this.timer = 0; this.restockPromises.clear();
        }

        // ---- server
        int levelInStorage() {
            if (this.filter.isEmpty()) return 0;
            if (this.te.restocker) {
                TileEntityPackager p = this.te.restockedPackager();
                IItemHandler inv = p == null ? null : p.back();
                if (inv == null) return 0;
                int n = 0;
                for (int i = 0; i < inv.getSlots(); i++) if (ItemHandlerHelper.canItemStacksStack(inv.getStackInSlot(i), this.filter)) n += inv.getStackInSlot(i).getCount();
                return n;
            }
            return StockNetworks.count(this.world(), this.network, this.filter);
        }

        int promisedNow() {
            if (this.filter.isEmpty()) return 0;
            if (!this.te.restocker) return StockNetworks.promised(this.world(), this.network, this.filter, this.expiry());
            long now = this.world().getTotalWorldTime();
            int n = 0, exp = this.expiry();
            for (java.util.Iterator<Object[]> it = this.restockPromises.iterator(); it.hasNext(); ) {
                Object[] p = it.next();
                if (exp != -1 && now - (Long) p[1] >= exp) { it.remove(); continue; }
                n += ((ItemStack) p[0]).getCount();
            }
            return n;
        }

        /** Create's tickStorageMonitor */
        void monitor() {
            int lvl = this.levelInStorage(), prom = this.promisedNow();
            if (this.te.restocker && lvl > this.level) {      // restocked items arrived: keep the oldest promises
                int in = lvl - this.level;
                for (java.util.Iterator<Object[]> it = this.restockPromises.iterator(); it.hasNext() && in > 0; ) {
                    ItemStack s = (ItemStack) it.next()[0];
                    int t = Math.min(in, s.getCount()); in -= t; s.shrink(t);
                    if (s.isEmpty()) it.remove();
                }
                prom = this.promisedNow();
            }
            int demand = this.demand();
            boolean sat = this.filter.isEmpty() || lvl >= demand, psat = this.filter.isEmpty() || lvl + prom >= demand;
            boolean wait = this.te.restocker && this.te.restockedPackager() == null;
            if (lvl == this.level && prom == this.promised && sat == this.satisfied && psat == this.promisedSatisfied && wait == this.waiting) return;
            if (!this.satisfied && sat && demand > 0) {
                this.world().playSound(null, this.te.getPos(), SoundEvents.BLOCK_NOTE_PLING, SoundCategory.BLOCKS, 0.1F, 1.6F);
            }
            boolean notify = this.satisfied != sat;
            this.level = lvl; this.promised = prom; this.satisfied = sat; this.promisedSatisfied = psat; this.waiting = wait;
            this.te.sync();
            if (notify) this.notifyLinks();
        }

        /** Create's checkForRedstoneInput: a receiving Redstone Link with a signal pauses the gauge */
        void checkRedstone() {
            boolean p = false;
            for (BlockPos l : this.links.keySet()) {
                if (!this.world().isBlockLoaded(l)) return;
                TileEntity t = this.world().getTileEntity(l);
                if (t instanceof TileEntityRedstoneLinker && isReceiver(this.world(), l) && ((TileEntityRedstoneLinker) t).signal > 0) p = true;
            }
            if (p == this.redstonePowered) return;
            this.redstonePowered = p;
            this.timer = 1;
            this.te.sync();
        }

        void notifyLinks() {
            for (BlockPos l : this.links.keySet()) if (this.world().isBlockLoaded(l)) notifyLink(this.world(), l);
        }

        /** Create's tickRequests */
        void requests() {
            if (this.targetedBy.isEmpty() && !this.te.restocker) return;
            if (this.satisfied || this.promisedSatisfied || this.waiting || this.redstonePowered) return;
            if (this.timer > 0) { this.timer = Math.min(this.timer, REQUEST_INTERVAL) - 1; return; }
            this.timer = REQUEST_INTERVAL;
            if (this.address.trim().isEmpty()) return;
            if (this.te.restocker) { this.restock(); return; }

            // consolidate inputs per network and item, like Create's ItemStackConnections
            Map<String, List<Object[]>> byNet = new LinkedHashMap<>();   // [item, total, List<Conn>]
            for (Conn c : this.targetedBy.values()) {
                Panel src = at(this.world(), c.from);
                if (src == null) return;
                List<Object[]> l = byNet.computeIfAbsent(src.network, k -> new ArrayList<>());
                Object[] hit = null;
                for (Object[] e : l) if (ItemHandlerHelper.canItemStacksStack((ItemStack) e[0], src.filter)) hit = e;
                if (hit == null) l.add(hit = new Object[]{src.filter.copy(), 0, new ArrayList<Conn>()});
                hit[1] = (Integer) hit[1] + c.amount;
                @SuppressWarnings("unchecked") List<Conn> cs = (List<Conn>) hit[2];
                cs.add(c);
            }
            boolean failed = false;
            for (Map.Entry<String, List<Object[]>> e : byNet.entrySet())
                for (Object[] g : e.getValue()) {
                    ItemStack item = (ItemStack) g[0];
                    boolean ok = (Integer) g[1] > 0 && !item.isEmpty() && StockNetworks.count(this.world(), e.getKey(), item) >= (Integer) g[1];
                    @SuppressWarnings("unchecked") List<Conn> cs = (List<Conn>) g[2];
                    for (Conn c : cs) c.success = ok;
                    failed |= !ok;
                }
            this.pulse++;
            if (failed) { this.te.sync(); return; }
            for (Map.Entry<String, List<Object[]>> e : byNet.entrySet()) {
                List<ItemStack> order = new ArrayList<>();
                for (Object[] g : e.getValue()) order.add(ItemHandlerHelper.copyStackWithSize((ItemStack) g[0], (Integer) g[1]));
                StockNetworks.request(this.world(), e.getKey(), this.address, order, this.craft, null);
            }
            StockNetworks.promise(this.world(), this.network, this.filter, this.recipeOutput);
            this.te.sync();
        }

        /** Create's tryRestock: order what the packaged inventory lacks (at most 9 stacks) to the address */
        void restock() {
            if (this.filter.isEmpty()) return;
            TileEntityPackager p = this.te.restockedPackager();
            IItemHandler inv = p == null ? null : p.back();
            if (inv == null) return;
            int avail = 0;
            for (TileEntityPackager q : StockNetworks.packagers(this.world(), this.network)) {
                IItemHandler qi = q.back();
                if (qi == inv) continue;
                for (int i = 0; i < qi.getSlots(); i++) if (ItemHandlerHelper.canItemStacksStack(qi.getStackInSlot(i), this.filter)) avail += qi.getStackInSlot(i).getCount();
            }
            this.pulse++;
            if (avail == 0) { this.te.sync(); return; }
            int max = this.filter.getMaxStackSize();
            int amount = Math.min(avail, Math.max(0, Math.min(this.demand() - this.promised - this.level, max * 9)));
            if (amount <= 0) return;
            List<ItemStack> order = new ArrayList<>();
            for (int left = amount; left > 0; left -= max) order.add(ItemHandlerHelper.copyStackWithSize(this.filter, Math.min(max, left)));
            if (StockNetworks.request(this.world(), this.network, this.address, order, null, inv))
                this.restockPromises.add(new Object[]{ItemHandlerHelper.copyStackWithSize(this.filter, amount), this.world().getTotalWorldTime()});
            this.te.sync();
        }

        /** Create's addConnection: from another gauge (an input) or from a Redstone/Display Link */
        public void addConnection(PPos from) {
            if (isLinkBlock(this.world(), from.pos)) {
                this.links.put(from.pos, new Conn(from, 1));
                Support s = support(this.world(), from.pos);
                if (s != null) { s.connect(this.ppos()); markLink(this.world(), from.pos); }
                notifyLink(this.world(), from.pos);
                this.te.sync();
                return;
            }
            if (this.te.restocker || this.targetedBy.size() >= 9) return;
            Panel src = at(this.world(), from);
            if (src == null) return;
            src.targeting.add(this.ppos());
            src.te.sync();
            this.targetedBy.put(from, new Conn(from, 1));
            this.timer = REQUEST_INTERVAL / 2;
            this.te.sync();
        }

        public void disconnectAllLinks() {
            for (BlockPos l : this.links.keySet()) {
                Support s = support(this.world(), l);
                if (s != null) { s.disconnect(this.ppos()); markLink(this.world(), l); notifyLink(this.world(), l); }
            }
            this.links.clear();
        }

        public void disconnectAll() {
            PPos me = this.ppos();
            this.disconnectAllLinks();
            for (Conn c : this.targetedBy.values()) {
                Panel src = at(this.world(), c.from);
                if (src != null) { src.targeting.remove(me); src.te.sync(); }
            }
            for (PPos t : this.targeting) {
                Panel tgt = at(this.world(), t);
                if (tgt != null) { tgt.targetedBy.remove(me); tgt.te.sync(); }
            }
            this.targetedBy.clear();
            this.targeting.clear();
        }

        NBTTagCompound write() {
            NBTTagCompound t = new NBTTagCompound();
            t.setTag("Filter", this.filter.writeToNBT(new NBTTagCompound()));
            t.setInteger("Count", this.count);
            t.setBoolean("UpTo", this.upTo);
            t.setString("Network", this.network);
            t.setString("Address", this.address);
            t.setInteger("RecipeOutput", this.recipeOutput);
            t.setInteger("PromiseInterval", this.promiseInterval);
            NBTTagList cr = new NBTTagList();
            for (ItemStack s : this.craft) cr.appendTag(s.writeToNBT(new NBTTagCompound()));
            t.setTag("Craft", cr);
            NBTTagList by = new NBTTagList(), li = new NBTTagList(), tg = new NBTTagList(), rp = new NBTTagList();
            for (Conn c : this.targetedBy.values()) by.appendTag(c.write());
            for (Conn c : this.links.values()) li.appendTag(c.write());
            for (PPos p : this.targeting) tg.appendTag(p.write());
            for (Object[] p : this.restockPromises) { NBTTagCompound x = ((ItemStack) p[0]).writeToNBT(new NBTTagCompound()); x.setLong("Time", (Long) p[1]); rp.appendTag(x); }
            t.setTag("TargetedBy", by); t.setTag("Links", li); t.setTag("Targeting", tg); t.setTag("Promises", rp);
            t.setBoolean("Satisfied", this.satisfied); t.setBoolean("PromisedSatisfied", this.promisedSatisfied);
            t.setBoolean("Waiting", this.waiting); t.setBoolean("RedstonePowered", this.redstonePowered);
            t.setInteger("Level", this.level); t.setInteger("Promised", this.promised); t.setInteger("Timer", this.timer);
            t.setInteger("Pulse", this.pulse);
            return t;
        }

        void read(NBTTagCompound t) {
            this.filter = new ItemStack(t.getCompoundTag("Filter"));
            this.count = t.getInteger("Count");
            this.upTo = t.getBoolean("UpTo");
            this.network = t.hasKey("Network") ? t.getString("Network") : "main";
            this.address = t.getString("Address");
            this.recipeOutput = Math.max(1, t.getInteger("RecipeOutput"));
            this.promiseInterval = t.getInteger("PromiseInterval");
            this.craft = new ArrayList<>();
            NBTTagList cr = t.getTagList("Craft", 10);
            for (int i = 0; i < cr.tagCount(); i++) this.craft.add(new ItemStack(cr.getCompoundTagAt(i)));
            Map<PPos, Conn> oldBy = new LinkedHashMap<>(this.targetedBy);
            this.targetedBy.clear(); this.links.clear(); this.targeting.clear(); this.restockPromises.clear();
            NBTTagList by = t.getTagList("TargetedBy", 10), li = t.getTagList("Links", 10), tg = t.getTagList("Targeting", 10), rp = t.getTagList("Promises", 10);
            for (int i = 0; i < by.tagCount(); i++) {
                Conn c = Conn.read(by.getCompoundTagAt(i));
                Conn o = oldBy.get(c.from);
                if (o != null && o.bend == c.bend) { c.path = o.path; c.pathBend = o.pathBend; c.pathTime = o.pathTime; }   // keep the client's path cache
                this.targetedBy.put(c.from, c);
            }
            for (int i = 0; i < li.tagCount(); i++) { Conn c = Conn.read(li.getCompoundTagAt(i)); this.links.put(c.from.pos, c); }
            for (int i = 0; i < tg.tagCount(); i++) this.targeting.add(PPos.read(tg.getCompoundTagAt(i)));
            for (int i = 0; i < rp.tagCount(); i++) this.restockPromises.add(new Object[]{new ItemStack(rp.getCompoundTagAt(i)), rp.getCompoundTagAt(i).getLong("Time")});
            this.satisfied = t.getBoolean("Satisfied"); this.promisedSatisfied = t.getBoolean("PromisedSatisfied");
            this.waiting = t.getBoolean("Waiting"); this.redstonePowered = t.getBoolean("RedstonePowered");
            this.level = t.getInteger("Level"); this.promised = t.getInteger("Promised"); this.timer = t.getInteger("Timer");
            this.pulse = t.getInteger("Pulse");
        }
    }

    /** an active gauge at a position, or null (Create's FactoryPanelBehaviour.at) */
    @Nullable
    public static Panel at(@Nullable IBlockAccess w, PPos p) {
        if (w == null) return null;
        if (w instanceof World && !((World) w).isBlockLoaded(p.pos)) return null;
        TileEntity t = w.getTileEntity(p.pos);
        if (!(t instanceof PanelTE)) return null;
        Panel pa = ((PanelTE) t).panels[p.slot];
        return pa.active ? pa : null;
    }

    // ------------------------------------------------------------------ links (Create's FactoryPanelSupportBehaviour)
    /** the gauges a Redstone Link / Display Link is connected to (saved by the link as "LinkedGauges") */
    public static final class Support {
        public final List<PPos> panels = new ArrayList<>();

        public void connect(PPos p) { if (!this.panels.contains(p)) this.panels.add(p); }

        public void disconnect(PPos p) { this.panels.remove(p); }

        public void write(NBTTagCompound nbt) {
            NBTTagList l = new NBTTagList();
            for (PPos p : this.panels) l.appendTag(p.write());
            nbt.setTag("LinkedGauges", l);
        }

        public void read(NBTTagCompound nbt) {
            this.panels.clear();
            NBTTagList l = nbt.getTagList("LinkedGauges", 10);
            for (int i = 0; i < l.tagCount(); i++) this.panels.add(PPos.read(l.getCompoundTagAt(i)));
        }

        /** Create's shouldBePoweredTristate: any connected gauge at its target */
        public boolean anySatisfied(World w) {
            for (PPos p : this.panels) {
                Panel pa = at(w, p);
                if (pa != null && pa.satisfied && pa.count != 0) return true;
            }
            return false;
        }
    }

    public static boolean isLinkBlock(IBlockAccess w, BlockPos p) {
        Block b = w.getBlockState(p).getBlock();
        return b instanceof BlockRedstoneLinker || b instanceof BlockDisplayLink;
    }

    public static boolean isReceiver(IBlockAccess w, BlockPos p) {
        Block b = w.getBlockState(p).getBlock();
        return b instanceof BlockRedstoneLinker && ((BlockRedstoneLinker) b).isReceiving;
    }

    @Nullable
    public static Support support(World w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileEntityRedstoneLinker) return ((TileEntityRedstoneLinker) t).panelSupport;
        if (t instanceof TileEntityDisplayLink) return ((TileEntityDisplayLink) t).panelSupport;
        return null;
    }

    private static void markLink(World w, BlockPos p) {
        TileEntity t = w.getTileEntity(p);
        if (t != null) t.markDirty();
    }

    /** a gauge changed: a transmitting Redstone Link re-reads its power, a Display Link redraws */
    public static void notifyLink(World w, BlockPos p) {
        IBlockState s = w.getBlockState(p);
        if (s.getBlock() instanceof BlockRedstoneLinker && !((BlockRedstoneLinker) s.getBlock()).isReceiving)
            ((BlockRedstoneLinker) s.getBlock()).updateState(w, p, s);
        TileEntity t = w.getTileEntity(p);
        if (t instanceof TileEntityDisplayLink) ((TileEntityDisplayLink) t).refresh();
    }

    /** a link block is gone: its gauges forget it */
    public static void linkRemoved(World w, BlockPos link, Support s) {
        for (PPos p : s.panels) {
            Panel pa = at(w, p);
            if (pa != null && pa.links.remove(link) != null) pa.te.sync();
        }
    }

    /** Create's FactoryGaugeDisplaySource: one row per connected gauge, value first */
    public static List<String> displayRows(World w, Support s) {
        List<String> out = new ArrayList<>();
        for (PPos p : s.panels) {
            Panel pa = at(w, p);
            if (pa == null) continue;
            String mark = pa.demand() == 0 ? " " : pa.satisfied ? "*" : pa.promised != 0 ? ">" : "-";
            out.add(pa.level + " " + mark + " " + pa.filter.getDisplayName());
        }
        return out;
    }

    // ------------------------------------------------------------------ block
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyBool POWERED = PropertyBool.create("powered");

    /** Create's FactoryPanelBlock: the gauges live in the tile entity, the block is only their face + shape */
    public static class PanelBlock extends Block implements ITileEntityProvider, IGoggleInfo, IWrenchable {
        public PanelBlock() {
            super(Material.IRON, MapColor.YELLOW);
            this.setSoundType(SoundType.METAL);
            this.setHardness(0.5F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(POWERED, false));
        }

        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POWERED); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(POWERED) ? 8 : 0); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m & 7)).withProperty(POWERED, (m & 8) != 0); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        @Override
        public boolean canPlaceBlockOnSide(World w, BlockPos pos, EnumFacing side) {
            return super.canPlaceBlockOnSide(w, pos, side) && canAttach(w, pos, side);
        }

        public static boolean canAttach(IBlockAccess w, BlockPos pos, EnumFacing side) {
            BlockPos s = pos.offset(side.getOpposite());
            IBlockState st = w.getBlockState(s);
            return !(st.getBlock() instanceof PanelBlock) && st.getCollisionBoundingBox(w, s) != NULL_AABB && st.getCollisionBoundingBox(w, s) != null;
        }

        @Override
        public void neighborChanged(IBlockState state, World w, BlockPos pos, Block b, BlockPos from) {
            if (!w.isRemote && !canAttach(w, pos, state.getValue(FACING))) w.destroyBlock(pos, true);
        }

        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
        @Nullable @Override public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            TileEntity t = w.getTileEntity(p);
            AxisAlignedBB box = null;
            if (t instanceof PanelTE) for (Panel pa : ((PanelTE) t).panels) if (pa.active) { AxisAlignedBB b = ((PanelTE) t).box(pa.slot); box = box == null ? b : box.union(b); }
            return box != null ? box : slotBox(s.getValue(FACING), up(s.getValue(FACING), EnumFacing.NORTH), 0).union(slotBox(s.getValue(FACING), up(s.getValue(FACING), EnumFacing.NORTH), 3));
        }

        /** ray trace per slot so the outline / clicks find the gauge you look at */
        @Nullable
        @Override
        public RayTraceResult collisionRayTrace(IBlockState s, World w, BlockPos p, Vec3d start, Vec3d end) {
            TileEntity t = w.getTileEntity(p);
            if (!(t instanceof PanelTE)) return super.collisionRayTrace(s, w, p, start, end);
            RayTraceResult best = null;
            for (Panel pa : ((PanelTE) t).panels) {
                if (!pa.active) continue;
                RayTraceResult r = this.rayTrace(p, start, end, ((PanelTE) t).box(pa.slot));
                if (r != null && (best == null || r.hitVec.squareDistanceTo(start) < best.hitVec.squareDistanceTo(start))) best = r;
            }
            return best;
        }

        @Override
        public AxisAlignedBB getSelectedBoundingBox(IBlockState s, World w, BlockPos p) {
            TileEntity t = w.getTileEntity(p);
            if (t instanceof PanelTE && clientHit != null) {
                int slot = ((PanelTE) t).slotAt(clientHit.subtract(p.getX(), p.getY(), p.getZ()));
                if (((PanelTE) t).panels[slot].active) return ((PanelTE) t).box(slot).offset(p);
            }
            return super.getSelectedBoundingBox(s, w, p);
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof PanelTE)) return false;
            PanelTE te = (PanelTE) t;
            Panel pa = te.panels[te.slotAt(new Vec3d(hx, hy, hz))];
            ItemStack held = player.getHeldItem(hand);
            if (!pa.active) {
                if (!(held.getItem() instanceof GaugeItem)) return false;
                if (!w.isRemote && te.addPanel(pa.slot, GaugeItem.network(held))) {
                    player.sendStatusMessage(new TextComponentString("Gauge connected to network '" + GaugeItem.network(held) + "'"), true);
                    w.playSound(null, pos, SoundEvents.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 1, 1);
                    if (!player.capabilities.isCreativeMode) held.shrink(1);
                }
                return true;
            }
            // wrench: cycle the arrow bending of every path out of this gauge
            if (held.getItem() == ItemInit.WRENCH && pa.targeting.size() + pa.links.size() > 0) {
                if (w.isRemote) return true;
                int mode = -2;
                for (PPos tp : pa.targeting) {
                    Panel tgt = at(w, tp);
                    Conn c = tgt == null ? null : tgt.targetedBy.get(pa.ppos());
                    if (c == null) continue;
                    if (mode == -2) mode = (c.bend + 1) % 4;
                    c.bend = mode;
                    tgt.te.sync();
                }
                for (Conn c : pa.links.values()) { if (mode == -2) mode = (c.bend + 1) % 4; c.bend = mode; }
                te.sync();
                if (mode == -2) return true;
                char[] boxes = "□□□□".toCharArray();
                boxes[mode] = '■';
                player.sendStatusMessage(new TextComponentString("Cycled arrow pathing mode " + new String(boxes)), true);
                return true;
            }
            if (pa.filter.isEmpty()) {
                if (held.isEmpty() || held.getItem() instanceof GaugeItem) {
                    if (w.isRemote) player.sendStatusMessage(new TextComponentString("Click with an item to monitor it"), true);
                    return true;
                }
                if (!w.isRemote) {
                    pa.filter = ItemHandlerHelper.copyStackWithSize(held, 1);
                    pa.timer = REQUEST_INTERVAL / 2;
                    te.sync();
                    w.playSound(null, pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 0.5F, 1.2F);
                }
                return true;
            }
            // Create: logistics items held against a gauge get tuned to its network
            if (held.getItem() instanceof GaugeItem) {
                if (!w.isRemote) {
                    GaugeItem.tune(held, pa.network);
                    player.sendStatusMessage(new TextComponentString("Tuned to network '" + pa.network + "'"), true);
                }
                return true;
            }
            if (w.isRemote) openScreen.accept(pa, player);
            return true;
        }

        @Override
        public boolean onWrenched(World world, BlockPos pos, IBlockState state, EnumFacing side, float hitX, float hitY, float hitZ) { return false; }

        /** Create's onSneakWrenched: take off the gauge you look at */
        @Override
        public boolean onSneakWrenched(World w, BlockPos pos, IBlockState state, EntityPlayer player) {
            if (w.isRemote) return true;
            int slot = lookedSlot(w, pos, player);
            TileEntity t = w.getTileEntity(pos);
            if (slot < 0 || !(t instanceof PanelTE) || !((PanelTE) t).removePanel(slot)) return false;
            if (!player.capabilities.isCreativeMode) ItemHandlerHelper.giveItemToPlayer(player, new ItemStack(LPInit.FACTORY_GAUGE));
            if (((PanelTE) t).activePanels() == 0) w.setBlockToAir(pos);
            return true;
        }

        static int lookedSlot(World w, BlockPos pos, EntityPlayer player) {
            Vec3d eye = player.getPositionEyes(1), end = eye.add(player.getLook(1).scale(6));
            RayTraceResult r = w.getBlockState(pos).collisionRayTrace(w, pos, eye, end);
            TileEntity t = w.getTileEntity(pos);
            return r == null || !(t instanceof PanelTE) ? -1 : ((PanelTE) t).slotAt(r.hitVec.subtract(pos.getX(), pos.getY(), pos.getZ()));
        }

        /** Create's tryDestroySubPanelFirst: with more than one gauge, breaking takes only the one you look at */
        @Override
        public boolean removedByPlayer(IBlockState state, World w, BlockPos pos, EntityPlayer player, boolean willHarvest) {
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof PanelTE && ((PanelTE) t).activePanels() > 1) {
                int slot = lookedSlot(w, pos, player);
                if (slot >= 0 && ((PanelTE) t).removePanel(slot)) {
                    if (!w.isRemote && !player.capabilities.isCreativeMode) spawnAsEntity(w, pos, new ItemStack(LPInit.FACTORY_GAUGE));
                    return false;
                }
            }
            return super.removedByPlayer(state, w, pos, player, willHarvest);
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState state) {
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof PanelTE) {
                PanelTE te = (PanelTE) t;
                if (!te.moving) {
                    for (Panel pa : te.panels) if (pa.active) pa.disconnectAll();
                    int n = te.activePanels();
                    if (n > 1) spawnAsEntity(w, pos, new ItemStack(LPInit.FACTORY_GAUGE, n - 1));
                }
            }
            super.breakBlock(w, pos, state);
        }

        @Override
        public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
            return new ItemStack(LPInit.FACTORY_GAUGE);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new PanelTE(); }

        /** goggles: the gauge under the crosshair (Create shows it on the value box) */
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState state) {
            List<String> l = new ArrayList<>();
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof PanelTE) || clientHit == null) return l;
            Panel pa = ((PanelTE) t).panels[((PanelTE) t).slotAt(clientHit.subtract(pos.getX(), pos.getY(), pos.getZ()))];
            if (!pa.active) return l;
            l.add(TextFormatting.GOLD + (((PanelTE) t).restocker ? "Factory Gauge (Restocker)" : "Factory Gauge"));
            l.add(TextFormatting.GRAY + "Network: " + TextFormatting.AQUA + pa.network);
            if (pa.filter.isEmpty()) { l.add(TextFormatting.GRAY + "New factory task"); return l; }
            l.add(TextFormatting.WHITE + pa.filter.getDisplayName());
            String unit = pa.upTo ? "" : " stacks";
            int per = pa.upTo ? 1 : Math.max(1, pa.filter.getMaxStackSize());
            l.add(TextFormatting.GRAY + "In storage: " + TextFormatting.WHITE + (pa.level / per) + unit
                    + (pa.count > 0 ? TextFormatting.GRAY + " / " + TextFormatting.WHITE + pa.count + unit : ""));
            if (pa.promised > 0) l.add(TextFormatting.GRAY + "Promised: " + TextFormatting.YELLOW + pa.promised);
            if (!pa.targetedBy.isEmpty() || ((PanelTE) t).restocker)
                l.add(TextFormatting.GRAY + "Sending to: " + (pa.address.isEmpty() ? TextFormatting.RED + "(no address)" : TextFormatting.WHITE + "'" + pa.address + "'"));
            for (Conn c : pa.targetedBy.values()) {
                Panel src = at(w, c.from);
                if (src != null) l.add(TextFormatting.DARK_GRAY + " • " + TextFormatting.GRAY + c.amount + "x " + src.filter.getDisplayName());
            }
            l.add(status(pa));
            return l;
        }
    }

    /** Create's getLabel */
    public static String status(Panel pa) {
        if (!pa.targetedBy.isEmpty() && pa.count == 0) return TextFormatting.RED + "Inactive: no target amount set";
        if (pa.isMissingAddress()) return TextFormatting.RED + "Inactive: missing a target address";
        if (pa.filter.isEmpty()) return TextFormatting.GRAY + "New factory task";
        if (pa.waiting) return TextFormatting.RED + "Some links are not loaded";
        if (pa.count == 0 || (pa.targetedBy.isEmpty() && !pa.te.restocker)) return TextFormatting.GRAY + "Monitoring";
        if (pa.redstonePowered) return TextFormatting.RED + "(Redstone Paused)";
        if (pa.satisfied) return TextFormatting.GREEN + "Target reached";
        return TextFormatting.AQUA + (pa.promisedSatisfied ? "(In Progress) waiting for promised items" : "(In Progress)");
    }

    // ------------------------------------------------------------------ tile entity
    /** Create's FactoryPanelBlockEntity */
    public static class PanelTE extends LPTileBase implements ITickable, LPConfig.Configurable {
        public final Panel[] panels = {new Panel(this, 0), new Panel(this, 1), new Panel(this, 2), new Panel(this, 3)};
        public EnumFacing rot = EnumFacing.NORTH;   // floor/ceiling panels: which way is "up" on the face
        public boolean restocker;
        boolean moving;                             // relocating the last gauge away: don't disconnect

        public EnumFacing facing() {
            IBlockState s = this.world == null ? null : this.world.getBlockState(this.pos);
            return s != null && s.getBlock() instanceof PanelBlock ? s.getValue(FACING) : EnumFacing.NORTH;
        }

        public EnumFacing upDir() { return up(this.facing(), this.rot); }

        public AxisAlignedBB box(int slot) { return slotBox(this.facing(), this.upDir(), slot); }

        public int slotAt(Vec3d localHit) { return FactoryPanels.slotAt(this.facing(), this.upDir(), localHit); }

        public int activePanels() { int n = 0; for (Panel p : this.panels) if (p.active) n++; return n; }

        public boolean addPanel(int slot, String network) {
            Panel p = this.panels[slot];
            if (p.active) return false;
            p.reset();
            p.active = true;
            p.network = network;
            this.sync();
            return true;
        }

        public boolean removePanel(int slot) {
            Panel p = this.panels[slot];
            if (!p.active) return false;
            if (!this.world.isRemote) {
                p.disconnectAll();
                StockNetworks.clearPromises(this.world, p.network, p.filter);
            }
            p.reset();
            p.active = false;
            this.sync();
            return true;
        }

        @Nullable
        public TileEntityPackager restockedPackager() {
            TileEntity t = this.world.getTileEntity(this.pos.offset(this.facing().getOpposite()));
            return t instanceof TileEntityPackager && !(t instanceof LPLogistics.RepackagerTE) ? (TileEntityPackager) t : null;
        }

        @Override
        public void update() {
            if (this.world.isRemote) {
                for (Panel p : this.panels) {
                    if (!p.active) continue;
                    p.prevBulb = p.bulb;
                    if (p.pulse != p.seenPulse) { p.seenPulse = p.pulse; p.bulb = 1; }
                    float target = p.redstonePowered || p.satisfied ? 1 : 0;
                    p.bulb += (target - p.bulb) * 0.175F;
                }
                return;
            }
            long t = this.world.getTotalWorldTime();
            if (t % 40 == 0) {
                if (this.activePanels() == 0) { this.world.setBlockToAir(this.pos); return; }
                boolean r = this.world.getBlockState(this.pos.offset(this.facing().getOpposite())).getBlock() instanceof BlockPackager
                        && !(this.world.getBlockState(this.pos.offset(this.facing().getOpposite())).getBlock() instanceof LPLogistics.Repackager);
                if (r != this.restocker) { this.restocker = r; this.sync(); }
            }
            for (Panel p : this.panels) {
                if (!p.active) continue;
                if ((t + p.slot) % 5 == 0) p.monitor();
                if ((t + p.slot) % 10 == 0) p.checkRedstone();
                p.requests();
            }
        }

        @Override
        public void onLoad() {
            if (this.world != null && !this.world.isRemote) for (Panel p : this.panels) if (p.active && p.timer == 0) p.timer = REQUEST_INTERVAL / 2;
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(17); }

        @Override
        public double getMaxRenderDistanceSquared() { return 96 * 96; }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setByte("Rot", (byte) this.rot.getIndex());
            tag.setBoolean("Restocker", this.restocker);
            for (Panel p : this.panels) if (p.active) tag.setTag("Panel" + p.slot, p.write());
        }

        @Override
        protected void load(NBTTagCompound tag) {
            EnumFacing r = EnumFacing.getFront(tag.getByte("Rot"));
            this.rot = r.getAxis() == EnumFacing.Axis.Y ? EnumFacing.NORTH : r;
            this.restocker = tag.getBoolean("Restocker");
            for (Panel p : this.panels) {
                p.active = tag.hasKey("Panel" + p.slot);
                if (p.active) p.read(tag.getCompoundTag("Panel" + p.slot));
                else { p.reset(); p.targetedBy.clear(); p.links.clear(); p.targeting.clear(); }
            }
        }

        /**
         * The screens' and the connection handler's packet (LPConfig kind 0). Ops: "config" (Create's
         * FactoryPanelConfigurationPacket), "connect" (FactoryPanelConnectionPacket), "relocate".
         */
        @Override
        public void applyConfig(EntityPlayer player, NBTTagCompound tag) {
            String op = tag.getString("Op");
            Panel pa = this.panels[tag.getByte("Slot") & 3];
            if (op.equals("relocate")) { unbound(player, this.pos, tag); return; }
            if (!pa.active) return;
            if (op.equals("connect")) {
                PPos from = new PPos(BlockPos.fromLong(tag.getLong("From")), tag.getByte("FromSlot"));
                if (from.pos.distanceSq(this.pos) > 16 * 16) return;
                Panel src = at(this.world, from);
                String issue = src == null ? "connection aborted" : issue(src, pa);   // the clicked gauge is the input of the first one
                if (issue != null || src == null) { player.sendStatusMessage(new TextComponentString(TextFormatting.RED + issue), true); return; }
                src.addConnection(pa.ppos());
                return;
            }
            if (!op.equals("config")) return;
            if (tag.getBoolean("Reset")) {
                StockNetworks.clearPromises(this.world, pa.network, pa.filter);
                pa.disconnectAll();
                String net = pa.network;
                pa.reset();
                pa.network = net;
                this.sync();
                return;
            }
            if (tag.getBoolean("RedstoneReset")) { pa.disconnectAllLinks(); this.sync(); return; }
            pa.address = LPConfig.clip(tag.getString("Address"), 32);
            pa.recipeOutput = Math.max(1, Math.min(tag.getInteger("Output"), 64));
            pa.promiseInterval = Math.max(-1, Math.min(tag.getInteger("Promise"), 31));
            pa.count = Math.max(0, Math.min(tag.getInteger("Count"), 100 * 64));
            pa.upTo = tag.getBoolean("UpTo");
            pa.craft = new ArrayList<>();
            NBTTagList cr = tag.getTagList("Craft", 10);
            for (int i = 0; i < Math.min(9, cr.tagCount()); i++) pa.craft.add(ItemHandlerHelper.copyStackWithSize(new ItemStack(cr.getCompoundTagAt(i)), 1));
            if (pa.craft.stream().allMatch(ItemStack::isEmpty)) pa.craft.clear();
            NBTTagList in = tag.getTagList("Inputs", 10);
            for (int i = 0; i < in.tagCount(); i++) {
                Conn c = pa.targetedBy.get(PPos.read(in.getCompoundTagAt(i)));
                if (c != null) c.amount = Math.max(1, Math.min(in.getCompoundTagAt(i).getInteger("Amount"), 64));
            }
            if (tag.hasKey("Remove")) {
                PPos r = PPos.read(tag.getCompoundTag("Remove"));
                pa.targetedBy.remove(r);
                Panel src = at(this.world, r);
                if (src != null) { src.targeting.remove(pa.ppos()); src.te.sync(); }
            }
            if (tag.getBoolean("ClearPromises")) {
                if (this.restocker) pa.restockPromises.clear();
                else StockNetworks.clearPromises(this.world, pa.network, pa.filter);
                pa.timer = REQUEST_INTERVAL / 2;
            }
            pa.notifyLinks();
            this.sync();
        }

    }

    /**
     * LPConfig packets aimed at a block without a gauge tile entity yet: "link" (the clicked Redstone/Display Link,
     * Create's FactoryPanelConnectionPacket to a link) and "relocate" (Create's moveTo, onto the clicked spot).
     */
    public static void unbound(EntityPlayer player, BlockPos pos, NBTTagCompound tag) {
        World w = player.world;
        PPos from = new PPos(BlockPos.fromLong(tag.getLong("From")), tag.getByte("FromSlot"));
        Panel old = at(w, from);
        if (old == null || from.pos.distanceSq(pos) > 24 * 24) return;
        String op = tag.getString("Op");
        if (op.equals("link")) {
            if (!isLinkBlock(w, pos)) return;
            String issue = linkIssue(w, old, pos);
            if (issue != null) { player.sendStatusMessage(new TextComponentString(TextFormatting.RED + issue), true); return; }
            old.addConnection(new PPos(pos, tag.getByte("Slot")));
            return;
        }
        if (!op.equals("relocate")) return;
        PPos to = new PPos(pos, tag.getByte("Slot"));
        IBlockState there = w.getBlockState(from.pos), here = w.getBlockState(pos);
        EnumFacing n = there.getValue(FACING);
        BlockPos d = pos.subtract(from.pos);
        if (d.getX() * n.getFrontOffsetX() + d.getY() * n.getFrontOffsetY() + d.getZ() * n.getFrontOffsetZ() != 0) return;
        if (here.getBlock() instanceof PanelBlock) {
            if (here.getValue(FACING) != n) return;
        } else {
            if (!w.isAirBlock(pos) || !PanelBlock.canAttach(w, pos, n)) return;
            if (w.getBlockState(pos.offset(n.getOpposite())).getBlock() instanceof BlockPackager) return;
            w.setBlockState(pos, there.withProperty(POWERED, false), 3);
        }
        TileEntity t = w.getTileEntity(pos);
        if (!(t instanceof PanelTE)) return;
        PanelTE dte = (PanelTE) t, src = old.te;
        if (here.getBlock() != there.getBlock()) dte.rot = src.rot;
        else if (dte.rot != src.rot && n.getAxis() == EnumFacing.Axis.Y) return;
        Panel dst = dte.panels[to.slot];
        if (dst.active) return;
        dst.read(old.write());
        dst.active = true;
        for (PPos tp : dst.targeting) {                       // rewire everything that pointed at the old spot
            Panel tgt = at(w, tp);
            if (tgt == null) continue;
            Conn c = tgt.targetedBy.remove(from);
            if (c != null) { c.from = to; tgt.targetedBy.put(to, c); tgt.te.sync(); }
        }
        for (Conn c : dst.targetedBy.values()) {
            Panel sp = at(w, c.from);
            if (sp != null) { sp.targeting.remove(from); sp.targeting.add(to); sp.te.sync(); }
        }
        for (BlockPos l : dst.links.keySet()) {
            Support s = support(w, l);
            if (s != null) { s.disconnect(from); s.connect(to); markLink(w, l); }
        }
        Panel o = src.panels[from.slot];
        o.targetedBy.clear(); o.links.clear(); o.targeting.clear();
        o.reset();
        o.active = false;
        src.sync();
        dte.sync();
        if (src != dte && src.activePanels() == 0) { src.moving = true; w.setBlockToAir(from.pos); }
        player.sendStatusMessage(new TextComponentString(TextFormatting.GREEN + "Gauge moved to new position"), true);
        w.playSound(null, pos, SoundEvents.BLOCK_METAL_BREAK, SoundCategory.BLOCKS, 1, 1);
    }

    /** Create's FactoryPanelConnectionHandler.checkForIssues (gauge to gauge); 'from' gets 'to' as an input */
    @Nullable
    public static String issue(Panel from, Panel to) {
        if (from.targetedBy.containsKey(to.ppos())) return "Gauges are already connected";
        if (from.ppos().equals(to.ppos())) return "Connection aborted";
        if (from.targetedBy.size() >= 9) return "Cannot add more inputs to this gauge";
        World w = from.world();
        if (w.getBlockState(from.te.getPos()).getValue(FACING) != w.getBlockState(to.te.getPos()).getValue(FACING) || from.te.rot != to.te.rot && from.te.facing().getAxis() == EnumFacing.Axis.Y)
            return "Blocks must have the same orientation";
        BlockPos d = to.te.getPos().subtract(from.te.getPos());
        EnumFacing n = from.te.facing();
        if (d.getX() * n.getFrontOffsetX() + d.getY() * n.getFrontOffsetY() + d.getZ() * n.getFrontOffsetZ() != 0) return "Blocks must be on the same surface";
        if (d.distanceSq(0, 0, 0) >= 16 * 16) return "Blocks are too far away from each other";
        if (to.te.restocker) return "Input gauge cannot be in restock mode";
        if (to.filter.isEmpty() || from.filter.isEmpty()) return "Input gauge must have an item first";
        return null;
    }

    /** Create's checkForIssues (gauge to link) */
    @Nullable
    public static String linkIssue(World w, Panel from, BlockPos link) {
        EnumFacing n = from.te.facing();
        IBlockState s = w.getBlockState(link);
        EnumFacing lf = s.getPropertyKeys().contains(BlockRedstoneLinker.FACING) ? s.getValue(BlockRedstoneLinker.FACING)
                : s.getPropertyKeys().contains(BlockDisplayLink.FACING) ? s.getValue(BlockDisplayLink.FACING) : n;
        if (lf != n) return "Blocks must have the same orientation";
        BlockPos d = link.subtract(from.te.getPos());
        if (d.getX() * n.getFrontOffsetX() + d.getY() * n.getFrontOffsetY() + d.getZ() * n.getFrontOffsetZ() != 0) return "Blocks must be on the same surface";
        if (d.distanceSq(0, 0, 0) >= 16 * 16) return "Blocks are too far away from each other";
        return null;
    }

    // ------------------------------------------------------------------ item
    /** the Factory Gauge item: tuned to a Stock Link's network (Create's LogisticallyLinkedBlockItem), places a gauge per slot */
    public static class GaugeItem extends ItemBlock {
        public GaugeItem(Block b) { super(b); }

        public static String network(ItemStack s) {
            return s.hasTagCompound() && s.getTagCompound().hasKey("Network") ? s.getTagCompound().getString("Network") : "main";
        }

        public static void tune(ItemStack s, String net) {
            if (!s.hasTagCompound()) s.setTagCompound(new NBTTagCompound());
            s.getTagCompound().setString("Network", net);
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World w, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            ItemStack held = player.getHeldItem(hand);
            if (w.getBlockState(pos).getBlock() instanceof BlockStockLink) {
                if (!w.isRemote) {
                    TileEntity t = w.getTileEntity(pos);
                    String net = t instanceof TileEntityStockLink ? ((TileEntityStockLink) t).network() : "main";
                    tune(held, net);
                    player.sendStatusMessage(new TextComponentString(TextFormatting.GREEN + "Tuned to network '" + net + "'"), true);
                    w.playSound(null, pos, SoundEvents.BLOCK_NOTE_PLING, SoundCategory.BLOCKS, 0.5F, 1.8F);
                }
                return EnumActionResult.SUCCESS;
            }
            IBlockState next = w.getBlockState(pos.offset(side));
            TileEntity t = w.getTileEntity(pos.offset(side));
            if (next.getBlock() instanceof PanelBlock && next.getValue(FACING) == side && t instanceof PanelTE) {   // free slot of a gauge block
                PanelTE te = (PanelTE) t;
                int slot = te.slotAt(new Vec3d(hx, hy, hz).subtract(side.getFrontOffsetX(), side.getFrontOffsetY(), side.getFrontOffsetZ()));
                if (te.panels[slot].active) return EnumActionResult.FAIL;
                if (!w.isRemote && te.addPanel(slot, network(held))) {
                    player.sendStatusMessage(new TextComponentString("Gauge connected to network '" + network(held) + "'"), true);
                    w.playSound(null, te.getPos(), SoundEvents.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 1, 1);
                    if (!player.capabilities.isCreativeMode) held.shrink(1);
                }
                return EnumActionResult.SUCCESS;
            }
            return super.onItemUse(player, w, pos, hand, side, hx, hy, hz);
        }

        /** the client's pre-check: a free slot of a gauge block (or tuning on a Stock Link) is a valid target too */
        @net.minecraftforge.fml.relauncher.SideOnly(net.minecraftforge.fml.relauncher.Side.CLIENT)
        @Override
        public boolean canPlaceBlockOnSide(World w, BlockPos pos, EnumFacing side, EntityPlayer player, ItemStack stack) {
            IBlockState next = w.getBlockState(pos.offset(side));
            if (next.getBlock() instanceof PanelBlock && next.getValue(FACING) == side) return true;
            if (w.getBlockState(pos).getBlock() instanceof BlockStockLink) return true;
            return super.canPlaceBlockOnSide(w, pos, side, player, stack);
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World w, EntityPlayer player, EnumHand hand) {
            ItemStack held = player.getHeldItem(hand);
            if (player.isSneaking() && held.hasTagCompound()) {
                held.getTagCompound().removeTag("Network");
                if (held.getTagCompound().hasNoTags()) held.setTagCompound(null);
                if (!w.isRemote) player.sendStatusMessage(new TextComponentString("Frequency cleared (network 'main')"), true);
                return ActionResult.newResult(EnumActionResult.SUCCESS, held);
            }
            return super.onItemRightClick(w, player, hand);
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, IBlockState state) {
            if (!super.placeBlockAt(stack, player, w, pos, side, hx, hy, hz, state)) return false;
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof PanelTE) {
                PanelTE te = (PanelTE) t;
                if (side.getAxis() == EnumFacing.Axis.Y) {
                    EnumFacing look = player.getHorizontalFacing();
                    te.rot = side == EnumFacing.UP ? look : look.getOpposite();
                }
                // the click was on the supporting block's face: same point, seen from the new block
                Vec3d hit = new Vec3d(hx, hy, hz).subtract(side.getFrontOffsetX(), side.getFrontOffsetY(), side.getFrontOffsetZ());
                te.addPanel(te.slotAt(hit), network(stack));
                if (!w.isRemote) player.sendStatusMessage(new TextComponentString("Gauge connected to network '" + network(stack) + "'"), true);
            }
            return true;
        }

        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(TextFormatting.GRAY + "Network: " + TextFormatting.AQUA + network(stack));
            tooltip.add(TextFormatting.DARK_GRAY + "Right-click a Stock Link to tune; sneak in the air to clear");
        }
    }
}
