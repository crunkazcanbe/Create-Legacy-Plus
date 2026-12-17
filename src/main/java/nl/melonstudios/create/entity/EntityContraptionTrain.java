package nl.melonstudios.create.entity;

import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.train.TrackPath;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.GluedSurface;
import nl.melonstudios.create.kinetics.contraption.TrackedPouf;
import nl.melonstudios.create.tileentity.train.TileEntityBogey;
import nl.melonstudios.create.tileentity.train.TileEntityTrainStation;
import nl.melonstudios.create.util.BlockRotationHelper;
import org.joml.Matrix4d;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Train v2 (simplified Create): a contraption whose bogeys follow a polyline through the track (straight + quarter
 * curves). The body turns to the line between its first and last bogey. Drives to the next station, waits, carries
 * on (or turns back at the end of the line). Ride it in a seat.
 * ponytail: the path is never trimmed (fine for normal lines; trim it if someone builds a 10k-block loop).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public class EntityContraptionTrain extends EntityContraptionBase {
    public static final double TOP_SPEED = 0.35, ACCEL = 0.008;
    public Contraption contraption;
    // path
    private final List<Vec3d> path = new ArrayList<>();
    private final List<Double> cum = new ArrayList<>();
    private BlockPos lastCell, firstCell;
    private EnumFacing heading, firstHeading;
    private boolean atEnd;
    public double head, speed;
    // bogeys: contraption-local position + distance behind the head
    private final List<BlockPos> bogeyLocal = new ArrayList<>();
    private final List<Double> back = new ArrayList<>();
    private Vec3d f0 = new Vec3d(1, 0, 0);       // world direction min-bogey -> max-bogey at assembly
    public float theta, prevTheta;               // body yaw relative to assembly (GL degrees)
    public float pitch, prevPitch;               // nose up/down on slopes
    public int dwell = 100;
    public BlockPos departedFrom;
    private double travelled;
    private boolean heldBack;                    // last stop was waiting for another train, not a station
    // schedule: visit these station names in order, choosing switches ourselves
    public final List<String> schedule = new ArrayList<>();
    public final List<int[]> scheduleWait = new ArrayList<>();      // per stop: {condition, value} (Create's schedule conditions)
    public int scheduleIndex;
    public static final String[] CONDITIONS = {"delay", "time", "powered", "full", "empty", "idle", "player"};
    public static final int C_DELAY = 0, C_TIME = 1, C_POWERED = 2, C_FULL = 3, C_EMPTY = 4, C_IDLE = 5, C_PLAYER = 6;
    private int waitType = -1, waitValue;
    private long arrivedAt, lastCargo;
    private java.util.Map<BlockPos, Boolean> route = new java.util.HashMap<>();
    private int heldCount;
    /** Loconautics port (nl.melonstudios.create.loconautics): Analog Controller notch, brakes, gauges, couplers */
    public final nl.melonstudios.create.loconautics.LocoState loco = new nl.melonstudios.create.loconautics.LocoState();

    public EntityContraptionTrain(World world) {
        super(world);
        this.setSize(1.0F, 1.0F);
    }

    @Override
    public Contraption attachedContraption() { return this.contraption; }

    /** set up on straight track: bogeys along +axis, path from the rear bogey's cell to the front one's */
    /** hanging under the track (upside-down bogeys) */
    public boolean hanging;

    public void init(Contraption contraption, BlockPos origin, EnumFacing.Axis axis, BlockPos station) {
        this.contraption = contraption;
        IBlockState ob = contraption.blocks.get(BlockPos.ORIGIN);
        this.hanging = ob != null && ob.getBlock() instanceof nl.melonstudios.create.block.train.BlockBogey && ob.getValue(nl.melonstudios.create.block.train.BlockBogey.UPSIDE_DOWN);
        this.departedFrom = station;
        EnumFacing pos = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis);
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
        for (Map.Entry<BlockPos, IBlockState> e : contraption.blocks.entrySet())
            if (e.getValue().getBlock() instanceof nl.melonstudios.create.block.train.BlockBogey) {
                int a = axis == EnumFacing.Axis.X ? e.getKey().getX() : e.getKey().getZ();
                min = Math.min(min, a); max = Math.max(max, a);
                this.bogeyLocal.add(e.getKey());
            }
        BlockPos rearCell = (this.hanging ? origin.up() : origin.down()).offset(pos, min);
        for (int k = 0; k <= max - min; k++) this.addPoint(TrackPath.centre(rearCell.offset(pos, k)));
        this.firstCell = rearCell; this.firstHeading = pos;
        this.lastCell = rearCell.offset(pos, max - min); this.heading = pos;
        this.head = max - min;
        for (BlockPos b : this.bogeyLocal) this.back.add((double) (max - (axis == EnumFacing.Axis.X ? b.getX() : b.getZ())));
        this.f0 = new Vec3d(pos.getFrontOffsetX(), 0, pos.getFrontOffsetZ());
        this.place();
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
    }

    // ---------------- path ----------------
    private void addPoint(Vec3d p) {
        double d = this.path.isEmpty() ? 0 : this.cum.get(this.cum.size() - 1) + this.path.get(this.path.size() - 1).distanceTo(p);
        this.path.add(p); this.cum.add(d);
    }

    private double length() { return this.cum.isEmpty() ? 0 : this.cum.get(this.cum.size() - 1); }

    private Vec3d pointAt(double d) {
        if (this.path.isEmpty()) return this.getPositionVector();
        if (d <= 0) return this.path.get(0);
        for (int i = 1; i < this.path.size(); i++)
            if (this.cum.get(i) >= d) {
                double seg = this.cum.get(i) - this.cum.get(i - 1), f = seg <= 0 ? 0 : (d - this.cum.get(i - 1)) / seg;
                Vec3d a = this.path.get(i - 1), b = this.path.get(i);
                return a.add(b.subtract(a).scale(f));
            }
        return this.path.get(this.path.size() - 1);
    }

    private void extend() {
        while (!this.atEnd && this.length() - this.head < 3) {
            BlockPos sw = TrackPath.switchAhead(this.world, this.lastCell, this.heading);
            TrackPath.Step s = TrackPath.next(this.world, this.lastCell, this.heading, sw == null ? null : this.route.get(sw));
            if (s == null) { this.atEnd = true; break; }
            for (Vec3d p : s.points) this.addPoint(p);
            this.lastCell = s.cell; this.heading = s.heading;
        }
    }

    /** forget the path ahead of the lead bogey so switches get read again (train is standing on a cell centre) */
    private void trimAhead() {
        int k = 0;
        while (k < this.path.size() - 1 && this.cum.get(k) < this.head - 1e-3) k++;
        if (k < 1) return;
        Vec3d last = this.pointAt(this.head), prev = this.path.get(k - 1);
        // only trim on plain track: stopped inside a curve's cell or on its arc, the cell under the nose is not one the path can
        // be rebuilt from (the train sat there forever with "end of the line" - found with two trains on a figure-8)
        BlockPos cell = new BlockPos(MathHelper.floor(last.x), MathHelper.floor(last.y), MathHelper.floor(last.z));
        if (!(this.world.getBlockState(cell).getBlock() instanceof nl.melonstudios.create.block.train.BlockTrack)) return;
        while (this.path.size() > k) { this.path.remove(this.path.size() - 1); this.cum.remove(this.cum.size() - 1); }
        this.addPoint(last);
        Vec3d d = last.subtract(prev);
        if (d.lengthSquared() < 1e-6) return;
        this.lastCell = new BlockPos(MathHelper.floor(last.x), MathHelper.floor(last.y), MathHelper.floor(last.z));
        this.heading = EnumFacing.getFacingFromVector((float) d.x, 0, (float) d.z);
        this.atEnd = false;
    }

    private double span() { double m = 0; for (double b : this.back) m = Math.max(m, b); return m; }

    /** turn around: the rear bogey leads now */
    private void reverse() {
        List<Vec3d> old = new ArrayList<>(this.path);
        double L = this.length(), span = this.span();
        this.path.clear(); this.cum.clear();
        for (int i = old.size() - 1; i >= 0; i--) this.addPoint(old.get(i));
        BlockPos fc = this.firstCell; EnumFacing fh = this.firstHeading;
        this.firstCell = this.lastCell; this.firstHeading = this.heading.getOpposite();
        this.lastCell = fc; this.heading = fh.getOpposite();
        this.head = L - (this.head - span);
        this.loco.backwards = !this.loco.backwards;
        for (int i = 0; i < this.back.size(); i++) this.back.set(i, span - this.back.get(i));
        this.atEnd = false;
    }

    private Vec3d bogeyPos(int i) { return this.pointAt(this.head - this.back.get(i)).addVector(0, this.hanging ? -1 : 1, 0); }

    /** move the entity + body yaw to where the bogeys are */
    private void place() {
        int o = -1, lo = 0, hi = 0;
        for (int i = 0; i < this.bogeyLocal.size(); i++) {
            BlockPos l = this.bogeyLocal.get(i);
            if (l.equals(BlockPos.ORIGIN)) o = i;
            if (this.dot(l) < this.dot(this.bogeyLocal.get(lo))) lo = i;
            if (this.dot(l) > this.dot(this.bogeyLocal.get(hi))) hi = i;
        }
        Vec3d v = lo == hi ? this.pointAt(this.head - this.back.get(hi) + 0.25).subtract(this.pointAt(this.head - this.back.get(hi) - 0.25))
                : this.bogeyPos(hi).subtract(this.bogeyPos(lo));
        float th = (float) Math.toDegrees(Math.atan2(-v.z, v.x) - Math.atan2(-this.f0.z, this.f0.x));
        // one bogey: the path direction is all there is, and it flips when the car turns round - keep the body facing
        // the way it did (12-03: a single-bogey wagon spun 180 deg on every push/pull, its coupler jumped to the other
        // end and the coupling tore apart)
        if (lo == hi && Math.abs(MathHelper.wrapDegrees(th - this.theta)) > 90) th = MathHelper.wrapDegrees(th + 180);
        this.theta = th;
        this.pitch = lo == hi ? 0 : (float) Math.toDegrees(Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)));
        Vec3d p;
        if (o >= 0) p = this.bogeyPos(o);
        else {   // origin is not a bogey (can't happen with station assembly, but stay safe)
            p = this.bogeyPos(lo).subtract(rotY(new Vec3d(this.bogeyLocal.get(lo)), this.theta));
        }
        this.setPositionInternal(p.x, p.y, p.z);
        this.resetBB();
    }

    private double dot(BlockPos l) { return l.getX() * this.f0.x + l.getZ() * this.f0.z; }

    private static Vec3d rotY(Vec3d v, float deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), s = Math.sin(r);
        return new Vec3d(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    // ---------------- schedule conditions (Create's ScheduleWaitConditions) ----------------
    private boolean waitMet(@Nullable BlockPos st) {
        long now = this.world.getTotalWorldTime();
        switch (this.waitType) {
            case C_DELAY: return now - this.arrivedAt >= this.waitValue * 20L;
            case C_TIME: return ((this.world.getWorldTime() % 24000) / 1000 + 6) % 24 == this.waitValue;
            case C_POWERED: return st != null && this.world.isBlockPowered(st);
            case C_FULL: case C_EMPTY: {
                if (this.contraption.inventory.hasNoInventories()) return true;
                net.minecraftforge.items.IItemHandler inv = this.contraption.inventory.getInventoryRepresentation();
                boolean full = true, empty = true;
                for (int i = 0; i < inv.getSlots(); i++) {
                    net.minecraft.item.ItemStack it = inv.getStackInSlot(i);
                    if (!it.isEmpty()) empty = false;
                    if (it.isEmpty() || it.getCount() < Math.min(it.getMaxStackSize(), inv.getSlotLimit(i))) full = false;
                }
                return this.waitType == C_FULL ? full : empty;
            }
            case C_IDLE: return now - this.lastCargo >= Math.max(1, this.waitValue) * 20L;
            case C_PLAYER:
                for (TrackedPouf p : this.contraption.poufs)
                    if (p.entity != null) for (net.minecraft.entity.Entity e : p.entity.getPassengers()) if (e instanceof net.minecraft.entity.player.EntityPlayer) return true;
                return false;
            default: return true;
        }
    }

    // ---------------- schedules ----------------
    public static String stationName(World w, BlockPos station) {
        TileEntity te = w.getTileEntity(station);   // add-on stops (SnR whistle flag) carry their own name
        String own = te instanceof TileEntityTrainStation ? ((TileEntityTrainStation) te).fixedName() : null;
        return own != null ? own : nl.melonstudios.create.logistics.StockNetworks.signText(w, station, "").trim();
    }

    private boolean stationNamedNear(BlockPos cell, String name) {
        for (EnumFacing f : EnumFacing.HORIZONTALS) for (int d = 1; d <= 2; d++) {
            BlockPos p = cell.offset(f, d);
            if (this.world.getTileEntity(p) instanceof TileEntityTrainStation && stationName(this.world, p).equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** breadth-first through the track from our front; returns which way to take at each switch, or null */
    @Nullable
    private java.util.Map<BlockPos, Boolean> plan(String target) {
        class Node { final BlockPos cell; final EnumFacing h; final Node prev; final BlockPos sw; final Boolean straight;
            Node(BlockPos c, EnumFacing h, Node p, BlockPos sw, Boolean st) { this.cell = c; this.h = h; this.prev = p; this.sw = sw; this.straight = st; } }
        java.util.ArrayDeque<Node> todo = new java.util.ArrayDeque<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        todo.add(new Node(this.lastCell, this.heading, null, null, null));
        int steps = 0;
        while (!todo.isEmpty() && steps++ < 4000) {
            Node n = todo.poll();
            if (n.prev != null && this.stationNamedNear(n.cell, target)) {
                java.util.Map<BlockPos, Boolean> out = new java.util.HashMap<>();
                for (Node k = n; k != null; k = k.prev) if (k.sw != null) out.put(k.sw, k.straight);
                return out;
            }
            BlockPos sw = TrackPath.switchAhead(this.world, n.cell, n.h);
            for (TrackPath.Step st : TrackPath.options(this.world, n.cell, n.h)) {
                if (!seen.add(st.cell + "/" + st.heading)) continue;
                Boolean straight = sw == null ? null : st.heading == n.h;
                todo.add(new Node(st.cell, st.heading, n, sw, straight));
            }
        }
        return null;
    }

    /** stops look like "PEAK" or "PEAK|delay:10", "VALLEY|powered", "MINE|full" ... */
    public static int[] parseWait(String token) {
        int bar = token.indexOf('|');
        if (bar < 0) return new int[]{C_DELAY, 5};
        String c = token.substring(bar + 1).trim().toLowerCase();
        String name = c.contains(":") ? c.substring(0, c.indexOf(':')) : c;
        int v = 0;
        try { if (c.contains(":")) v = Integer.parseInt(c.substring(c.indexOf(':') + 1).trim()); } catch (NumberFormatException ignored) {}
        for (int i = 0; i < CONDITIONS.length; i++) if (CONDITIONS[i].equals(name)) return new int[]{i, Math.max(0, Math.min(3600, v))};
        return new int[]{C_DELAY, 5};
    }

    public static String stopName(String token) { int bar = token.indexOf('|'); return (bar < 0 ? token : token.substring(0, bar)).trim(); }

    public void setSchedule(List<String> stops) {
        this.schedule.clear();
        this.scheduleWait.clear();
        for (String s : stops) if (!stopName(s).isEmpty()) { this.schedule.add(stopName(s)); this.scheduleWait.add(parseWait(s)); }
        this.scheduleIndex = 0;
        this.route.clear();
        this.dwell = Math.min(this.dwell, 20);
    }

    // ---------------- stations ----------------
    @Nullable
    private BlockPos stationHere() {
        // every track cell under the train from the front bogey back to the last one: a station beside any of them
        // counts (12-01 playtest: a station between the two bogeys was never "here", so schedules could not be set)
        if (this.back.isEmpty()) return null;
        double first = Double.MAX_VALUE, last = -Double.MAX_VALUE;
        for (double d : this.back) { first = Math.min(first, d); last = Math.max(last, d); }
        for (double d = first; d <= last + 1e-6; d += 1.0) {
            Vec3d b = this.pointAt(this.head - d).addVector(0, this.hanging ? -1 : 1, 0);
            BlockPos track = new BlockPos(MathHelper.floor(b.x), MathHelper.floor(b.y) + (this.hanging ? 1 : -1), MathHelper.floor(b.z));
            for (EnumFacing f : EnumFacing.HORIZONTALS) for (int k = 1; k <= 2; k++)
                if (this.world.getTileEntity(track.offset(f, k)) instanceof TileEntityTrainStation) return track.offset(f, k);
        }
        return null;
    }

    /** is any part of this train right above this track cell? */
    public boolean occupies(BlockPos track) {
        if (this.contraption == null) return false;
        BlockPos self = new BlockPos(MathHelper.floor(this.posX), MathHelper.floor(this.posY), MathHelper.floor(this.posZ));
        Rotation rot = BlockRotationHelper.getRotationForAngle(this.theta);
        for (BlockPos l : this.contraption.blocks.keySet()) {
            BlockPos w = BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, l);
            if (w.getX() == track.getX() && w.getZ() == track.getZ()
                    && (this.hanging ? w.getY() < track.getY() && w.getY() >= track.getY() - 3 : w.getY() > track.getY() && w.getY() <= track.getY() + 3)) return true;
        }
        return false;
    }

    public boolean isStoppedAt(BlockPos station) { return this.speed == 0 && station.equals(this.stationHere()); }

    // ---------------- driving ----------------
    private int throttle, inputAge = 999;
    private boolean reversedThisPress;

    public boolean hasControls() {
        if (this.contraption == null) return false;
        for (IBlockState s : this.contraption.blocks.values())
            if (s.getBlock() == BlockInit.TRAIN_CONTROLS || s.getBlock() instanceof nl.melonstudios.create.loconautics.LocoBlocks.AnalogController
                    || s.getBlock() instanceof nl.melonstudios.create.block.train.ITrainControls) return true;   // add-on controls (handcar)
        return false;
    }

    /** is this seat (pouf entity) part of this train? */
    public boolean isRiding(@Nullable net.minecraft.entity.Entity seat) {
        if (seat == null || this.contraption == null) return false;
        for (TrackedPouf p : this.contraption.poufs) if (p.entity == seat || seat.getPersistentID().equals(p.entityUUID)) return true;
        return false;
    }

    public void driverInput(int t) {
        boolean changed = t != this.throttle;
        this.throttle = t;
        this.inputAge = 0;
        if (changed) this.sync();   // the Train Controls levers follow it on every client
    }

    /** client: the driver's throttle as last synced (-1 back, 0, 1 ahead) */
    private int clientThrottle;

    public float shownThrottle() { return this.world.isRemote ? this.clientThrottle : this.throttle; }

    private void driveTick() {
        if (++this.inputAge > 10 && this.throttle != 0) { this.throttle = 0; this.sync(); }
        if (this.throttle >= 0) this.reversedThisPress = false;
        if (this.loco.brakeDecel() > 0) this.speed = Math.max(0, this.speed - this.loco.brakeDecel());   // brake key / handbrakes
        else if (this.loco.analog) { if (this.loco.notchDrive(this)) { this.reverse(); this.trimAhead(); this.sync(); } }
        else if (this.throttle > 0 || (this.throttle < 0 && this.reversedThisPress)) this.speed = Math.min(TOP_SPEED, this.speed + ACCEL);
        else if (this.throttle < 0 && this.speed > 0) this.speed = Math.max(0, this.speed - ACCEL * 3);
        else if (this.throttle < 0 && !this.reversedThisPress) {        // standing still + S: back up the other way
            this.reverse(); this.trimAhead(); this.reversedThisPress = true;
            this.speed = ACCEL;
            this.sync();
        } else this.speed = Math.max(0, this.speed - ACCEL / 4);       // coast to a stop
        this.extend();
        if (this.speed > 0 && nl.melonstudios.create.loconautics.LocoTrains.pushingJammed(this)) this.speed = 0;   // shoving a car into the track end
        if (this.speed > 0 && (this.blockedAhead() || this.redSignalAhead())) this.speed = Math.max(0, this.speed - ACCEL * 4);
        if (this.speed == 0) { if (this.ticksExisted % 20 == 0) this.sync(); return; }
        this.head = Math.min(this.head + this.speed, this.length());
        if (this.atEnd && this.length() - this.head < 1e-3) { this.speed = 0; this.sync(); return; }
        if (this.ticksExisted % 5 == 0) this.sync();
    }

    /** a red Train Signal guarding the next cell or two of our path, for our direction of travel? */
    private boolean redSignalAhead() {
        double reach = 1.6 + this.speed * this.speed / (2 * ACCEL * 4);   // stopping distance at our braking rate
        for (double d = 0.6; d <= reach; d += 0.5) {
            Vec3d a = this.pointAt(this.head + d - 0.5), b = this.pointAt(this.head + d);
            Vec3d v = b.subtract(a);
            if (v.lengthSquared() < 1e-6) continue;
            EnumFacing h = EnumFacing.getFacingFromVector((float) v.x, 0, (float) v.z);
            BlockPos cell = new BlockPos(b);
            if (!cell.equals(new BlockPos(this.pointAt(this.head))) && nl.melonstudios.create.block.train.BlockTrackSignal.redFor(this.world, cell, h)) return true;
        }
        return false;
    }

    /** another train's bogey close ahead of us? (a few blocks of look-ahead along our own path) */
    private boolean blockedAhead() {
        Vec3d[] probes = {this.pointAt(this.head + 1.5), this.pointAt(this.head + 3.5)};
        for (EntityContraptionTrain o : this.world.getEntitiesWithinAABB(EntityContraptionTrain.class, this.getEntityBoundingBox().grow(16))) {
            if (o == this || o.bogeyLocal.isEmpty() || this.loco.coupledWith(this.getUniqueID(), o)) continue;
            if (nl.melonstudios.create.loconautics.LocoTrains.closingOnCoupler(this, o)) continue;
            for (int i = 0; i < o.bogeyLocal.size(); i++) {
                Vec3d b = o.bogeyPos(i).addVector(0, o.hanging ? 1 : -1, 0);
                for (Vec3d p : probes) if (p.squareDistanceTo(b) < 2.5 * 2.5) return true;
            }
        }
        return false;
    }

    // ---------------- ticking ----------------
    @Override
    public void onUpdate() {
        super.onUpdate();
        this.setFire(0);
        if (this.contraption == null || this.path.isEmpty()) { if (!this.world.isRemote) this.setDead(); return; }
        this.prevTheta = this.theta;
        this.prevPitch = this.pitch;
        NBTTagCompound pend = this.pending;
        if (pend != null) { this.pending = null; this.loadState(pend, true); }
        if (!this.world.isRemote) this.serverTick();
        else if (this.speed > 0) { this.extend(); this.head = Math.min(this.head + this.speed, this.length()); }
        this.place();
        for (TileEntity te : this.contraption.tileEntities.values())
            if (te instanceof TileEntityBogey) {
                TileEntityBogey b = (TileEntityBogey) te;
                b.prevWheelAngle = b.wheelAngle;
                b.wheelAngle += (float) (this.speed * 360 / (2 * Math.PI * 0.45));
            }
        // each bogey swivels to the track direction under it, like Create's bogeys on curves
        for (int i = 0; i < this.bogeyLocal.size() && i < this.back.size(); i++) {
            TileEntity te = this.contraption.tileEntities.get(this.bogeyLocal.get(i));
            if (!(te instanceof TileEntityBogey)) continue;
            TileEntityBogey b = (TileEntityBogey) te;
            double at = this.head - this.back.get(i);
            Vec3d v = this.pointAt(at + 0.3).subtract(this.pointAt(at - 0.3));
            b.prevYaw = b.yaw;
            if (v.x * v.x + v.z * v.z < 1e-6) continue;
            float track = (float) Math.toDegrees(Math.atan2(-v.z, v.x) - Math.atan2(-this.f0.z, this.f0.x));
            b.yaw = MathHelper.wrapDegrees(track - this.theta);
            boolean flip = Math.abs(b.yaw) > 90;
            if (flip) b.yaw = MathHelper.wrapDegrees(b.yaw + 180);   // a bogey has no front: never flip it
            // the rail line's sideways offset from this bogey's line, 4 blocks either way (long bogeys: each axle on the rail)
            System.arraycopy(b.lat, 0, b.prevLat, 0, 9);
            b.latFlipped = flip;
            Vec3d c0 = this.pointAt(at);
            double fl = Math.sqrt(v.x * v.x + v.z * v.z), fx = v.x / fl, fz = v.z / fl;
            for (int k = 0; k < 9; k++) {
                Vec3d q = this.pointAt(at + k - 4).subtract(c0);
                b.lat[k] = (float) (q.x * fz - q.z * fx);
            }
            // slope tilt: the track's grade under this bogey (signed along the body's min -> max direction) minus the
            // body's own pitch, about the same axis the body pitches on (render: TileEntityBogey.applySwivel)
            double head = Math.toRadians(this.theta) + Math.atan2(-this.f0.z, this.f0.x);
            double along = v.x * Math.cos(head) - v.z * Math.sin(head);
            float grade = (float) Math.toDegrees(Math.atan2(along < 0 ? -v.y : v.y, Math.sqrt(v.x * v.x + v.z * v.z)));
            b.prevPitch = b.pitch;
            b.pitch = grade - this.pitch;
            b.pitchX = (float) -this.f0.z; b.pitchZ = (float) this.f0.x;
        }
        nl.melonstudios.create.loconautics.LocoTrains.tick(this);
        if (!this.contraption.poufs.isEmpty())
            this.contraption.updatePoufs(this.world, this.posX, this.posY, this.posZ,
                    new Matrix4d().rotateY(Math.toRadians(this.theta)).rotate(Math.toRadians(this.pitch), -this.f0.z, 0, this.f0.x));
    }

    /** cargo: while standing still, swap items with Portable Storage Interfaces right next to the train */
    private boolean cargoTick() {
        if (this.contraption.inventory.hasNoInventories() || this.world.getTotalWorldTime() % 4 != 0) return false;
        BlockPos self = new BlockPos(MathHelper.floor(this.posX), MathHelper.floor(this.posY), MathHelper.floor(this.posZ));
        Rotation rot = BlockRotationHelper.getRotationForAngle(this.theta);
        java.util.Set<BlockPos> body = new java.util.HashSet<>();
        for (BlockPos l : this.contraption.blocks.keySet()) body.add(BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, l));
        boolean moved = false;
        for (BlockPos b : body)
            for (EnumFacing f : EnumFacing.VALUES) {
                TileEntity te = this.world.getTileEntity(b.offset(f));
                if (te instanceof nl.melonstudios.create.tileentity.TileEntityPortableStorageInterface
                        && ((nl.melonstudios.create.tileentity.TileEntityPortableStorageInterface) te).facing() == f.getOpposite())
                    moved |= ((nl.melonstudios.create.tileentity.TileEntityPortableStorageInterface) te).transfer(this.contraption.inventory.getInventoryRepresentation());
            }
        // Create 6 postboxes: mail for this station's postboxes is dropped off, outgoing mail picked up
        moved |= nl.melonstudios.create.legacyplus.Postbox.trainAtStation(this.world, this.stationHere(), this.contraption.inventory.getInventoryRepresentation());
        return moved;
    }

    private void serverTick() {
        if (nl.melonstudios.create.loconautics.LocoTrains.serverHold(this)) return;   // coupled car / handbrakes on
        // Create: a train with controls drives itself once it has a schedule, until someone takes the controls
        if (this.hasControls() && (this.schedule.isEmpty() || this.inputAge < 100)) { if (this.speed == 0) this.cargoTick(); this.driveTick(); return; }
        if (this.inputAge < 1000) this.inputAge++;
        if (this.speed == 0) {
            if (this.cargoTick()) { this.dwell = Math.max(this.dwell, 20); this.lastCargo = this.world.getTotalWorldTime(); }   // keep standing while cargo moves
            if (this.dwell > 0) { this.dwell--; return; }
            BlockPos st = this.stationHere();
            if (this.waitType >= 0 && !this.waitMet(st)) return;           // schedule condition for this stop
            if (this.waitType != C_POWERED && st != null && this.world.isBlockPowered(st)) return;   // a powered station holds the train
            this.waitType = -1;
            this.trimAhead();
            if (!this.schedule.isEmpty()) {
                for (int i = 0; i < this.schedule.size() && st != null && stationName(this.world, st).equalsIgnoreCase(this.schedule.get(this.scheduleIndex % this.schedule.size())); i++)
                    this.scheduleIndex++;                                       // already here: next stop
                String target = this.schedule.get(this.scheduleIndex % this.schedule.size());
                java.util.Map<BlockPos, Boolean> r = this.plan(target);
                if (r == null) { this.reverse(); this.trimAhead(); r = this.plan(target); }
                if (r == null) r = new java.util.HashMap<>();                    // needs a turn-around first: drive on, re-plan at the end of the line
                this.route = r;
            }
            this.extend();
            if (this.length() - this.head < 0.5) { this.reverse(); this.trimAhead(); this.extend(); }
            if (this.length() - this.head < 0.5) { this.dwell = 40; return; }
            this.departedFrom = st;
            this.travelled = 0;
            this.speed = ACCEL;
            if (!this.heldBack) this.world.playSound(null, this.posX, this.posY, this.posZ, SoundInit.block_whistle_low, SoundCategory.BLOCKS, 1.2F, 0.9F);
            this.heldBack = false;
            this.sync();
            return;
        }
        this.extend();
        if (this.redSignalAhead()) {                                   // red signal: stop in front of it and wait for green
            this.speed = Math.max(0, this.speed - ACCEL * 4);
            if (this.speed == 0) { this.dwell = 10; this.heldBack = true; this.sync(); return; }
        } else if (this.blockedAhead()) {                              // someone on the line ahead: brake and wait
            this.speed = Math.max(0, this.speed - ACCEL * 4);
            if (this.speed == 0) {
                this.dwell = 20; this.heldBack = true;
                if (++this.heldCount > 3) { this.reverse(); this.trimAhead(); this.heldCount = 0; }   // head-on: give way
                this.sync(); return;
            }
        } else this.speed = Math.min(TOP_SPEED, this.speed + ACCEL);
        double next = Math.min(this.head + this.speed, this.length());
        this.travelled += next - this.head;
        this.head = next;
        BlockPos st = this.stationHere();
        boolean arrive = st != null && (!st.equals(this.departedFrom) || this.travelled > 4) && this.nearCentre()
                && (this.schedule.isEmpty() || stationName(this.world, st).equalsIgnoreCase(this.schedule.get(this.scheduleIndex % this.schedule.size())));
        if (arrive || (this.atEnd && this.length() - this.head < 1e-3)) {
            this.speed = 0;
            this.heldCount = 0;
            this.dwell = arrive ? 100 : 60;
            if (arrive) this.world.playSound(null, this.posX, this.posY, this.posZ, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, 1.0F, 1.2F);
            if (arrive && !this.schedule.isEmpty()) {
                int[] w = this.scheduleWait.get(this.scheduleIndex % this.scheduleWait.size());
                this.waitType = w[0]; this.waitValue = w[1];
                this.arrivedAt = this.lastCargo = this.world.getTotalWorldTime();
                this.dwell = 20;
                this.scheduleIndex = (this.scheduleIndex + 1) % this.schedule.size();
            }
            this.sync();
            return;
        }
        if (this.ticksExisted % 10 == 0) this.sync();
    }

    /** a bogey sits on a cell centre (so stopped trains line up with the blocks) */
    private boolean nearCentre() {
        for (int i = 0; i < this.back.size(); i++) {
            Vec3d b = this.bogeyPos(i);
            double fx = b.x - Math.floor(b.x) - 0.5, fz = b.z - Math.floor(b.z) - 0.5;
            if (Math.abs(fx) < this.speed / 2 + 0.01 && Math.abs(fz) < this.speed / 2 + 0.01) return true;
        }
        return false;
    }

    // ---------------- sync ----------------
    private volatile NBTTagCompound pending;

    private NBTTagCompound state() {
        NBTTagCompound t = new NBTTagCompound();
        t.setBoolean("Hanging", this.hanging);
        NBTTagList p = new NBTTagList();
        for (Vec3d v : this.path) { p.appendTag(new NBTTagDouble(v.x)); p.appendTag(new NBTTagDouble(v.y)); p.appendTag(new NBTTagDouble(v.z)); }
        t.setTag("Path", p);
        NBTTagList b = new NBTTagList();
        for (int i = 0; i < this.bogeyLocal.size(); i++) {
            NBTTagCompound c = new NBTTagCompound();
            c.setLong("L", this.bogeyLocal.get(i).toLong()); c.setDouble("B", this.back.get(i));
            b.appendTag(c);
        }
        t.setTag("Bogeys", b);
        t.setDouble("Head", this.head); t.setDouble("Speed", this.speed);
        t.setDouble("F0x", this.f0.x); t.setDouble("F0z", this.f0.z);
        t.setLong("Last", this.lastCell.toLong()); t.setByte("Heading", (byte) this.heading.getIndex());
        t.setLong("First", this.firstCell.toLong()); t.setByte("FHeading", (byte) this.firstHeading.getIndex());
        t.setBoolean("AtEnd", this.atEnd);
        t.setTag("Loco", this.loco.write(new NBTTagCompound()));
        t.setByte("Thr", (byte) this.throttle);
        return t;
    }

    private void loadState(NBTTagCompound t, boolean smooth) {
        double oldHead = this.head;
        this.hanging = t.getBoolean("Hanging");
        this.path.clear(); this.cum.clear();
        NBTTagList p = t.getTagList("Path", 6);
        for (int i = 0; i + 2 < p.tagCount(); i += 3) this.addPoint(new Vec3d(p.getDoubleAt(i), p.getDoubleAt(i + 1), p.getDoubleAt(i + 2)));
        this.bogeyLocal.clear(); this.back.clear();
        NBTTagList b = t.getTagList("Bogeys", 10);
        for (int i = 0; i < b.tagCount(); i++) { this.bogeyLocal.add(BlockPos.fromLong(b.getCompoundTagAt(i).getLong("L"))); this.back.add(b.getCompoundTagAt(i).getDouble("B")); }
        this.head = t.getDouble("Head");
        if (smooth && Math.abs(this.head - oldHead) < 1.5) this.head = oldHead + (this.head - oldHead) * 0.5;
        this.speed = t.getDouble("Speed");
        this.f0 = new Vec3d(t.getDouble("F0x"), 0, t.getDouble("F0z"));
        this.lastCell = BlockPos.fromLong(t.getLong("Last")); this.heading = EnumFacing.getFront(t.getByte("Heading"));
        this.firstCell = BlockPos.fromLong(t.getLong("First")); this.firstHeading = EnumFacing.getFront(t.getByte("FHeading"));
        this.atEnd = t.getBoolean("AtEnd");
        this.clientThrottle = t.getByte("Thr");
        this.loco.read(t.getCompoundTag("Loco"));
    }

    // ---------------- Loconautics port hooks: coupled cars move along their own path ----------------
    public Vec3d pathPoint(double ahead) { return this.pointAt(this.head + ahead); }

    /** roll forward up to d blocks (stops at the end of the track); returns how far it got */
    public double advance(double d) {
        this.extend();
        double n = Math.min(this.head + d, this.length()), m = Math.max(0, n - this.head);
        this.head = Math.max(this.head, n);
        this.speed = m;
        return m;
    }

    public void turnAround() { this.reverse(); this.trimAhead(); }

    /**
     * Add-on hook (Heavy Machinery transfer table): carry a standing train sideways with the track it stands on.
     * Shifts the whole path; the caller relocates the train onto the track once it is set down again.
     */
    public void translate(Vec3d d) {
        for (int i = 0; i < this.path.size(); i++) this.path.set(i, this.path.get(i).add(d));
        this.place();
    }

    public void syncNow() { this.sync(); }

    /** world direction from the rear to the front bogey at assembly (the contraption's local "forward") */
    public Vec3d assemblyForward() { return this.f0; }

    private void sync() {
        nl.melonstudios.create.network.CreateLegacyPacketManager.sendToAllTracking(
                nl.melonstudios.create.network.CreateLegacyCPackets.TRAIN_STATE.create(this.getEntityId(), this.state()), this);
    }

    /** network thread: park it for the next tick */
    public void applyServerState(NBTTagCompound t) { this.pending = t; }

    // ---------------- relocation (Create's TrainRelocator, MIT) ----------------
    /** where a relocated train would stand: {@code why} is null when it fits, else a lang key */
    public static final class Relocation {
        @Nullable public final String why;
        public final Vec3d pos;
        public final float theta, pitch;
        Relocation(@Nullable String why, Vec3d pos, float theta, float pitch) { this.why = why; this.pos = pos; this.theta = theta; this.pitch = pitch; }
        public boolean ok() { return this.why == null; }
    }

    /**
     * Put the lead bogey on the centre of track cell {@code track}, heading {@code dir}; the rest of the train trails
     * back along the track like Create's probe walking the graph backwards. Fails if there is not enough track behind,
     * another train is in the way or (when standing square) a solid block is. {@code simulate} leaves the train as it was.
     */
    public Relocation relocate(BlockPos track, EnumFacing dir, boolean simulate, boolean evenIfMoving) {
        Vec3d here = this.getPositionVector();
        if (this.contraption == null || this.bogeyLocal.isEmpty() || this.path.isEmpty()) return new Relocation("create.relocate.why.no_train", here, this.theta, this.pitch);
        if (this.speed != 0 && !evenIfMoving) return new Relocation("create.relocate.why.moving", here, this.theta, this.pitch);
        IBlockState s = this.world.getBlockState(track);
        boolean along = dir.getAxis() != EnumFacing.Axis.Y && (s.getBlock() instanceof nl.melonstudios.create.block.train.BlockTrack && s.getValue(nl.melonstudios.create.block.train.BlockTrack.AXIS) == dir.getAxis()
                || s.getBlock() instanceof nl.melonstudios.create.block.train.BlockTrackCurve && s.getValue(nl.melonstudios.create.block.train.BlockTrackCurve.FACING).getAxis() == dir.getAxis());
        if (!along) return new Relocation("create.relocate.why.not_track", here, this.theta, this.pitch);
        List<Vec3d> walked = new ArrayList<>();
        walked.add(TrackPath.centre(track));
        double len = 0, span = this.span();
        BlockPos cell = track;
        EnumFacing h = dir.getOpposite();
        while (len < span + 1e-3) {
            TrackPath.Step st = TrackPath.next(this.world, cell, h);
            if (st == null || walked.size() > 4096) return new Relocation("create.relocate.why.too_short", here, this.theta, this.pitch);
            for (Vec3d p : st.points) { len += walked.get(walked.size() - 1).distanceTo(p); walked.add(p); }
            cell = st.cell; h = st.heading;
        }
        NBTTagCompound saved = this.state();
        float savedTheta = this.theta, savedPitch = this.pitch;
        this.path.clear(); this.cum.clear();
        for (int i = walked.size() - 1; i >= 0; i--) this.addPoint(walked.get(i));
        this.firstCell = cell; this.firstHeading = h.getOpposite();
        this.lastCell = track; this.heading = dir;
        this.head = this.length();
        this.atEnd = false;
        this.place();
        Relocation r = new Relocation(this.relocationBlocked(), this.getPositionVector(), this.theta, this.pitch);
        if (simulate || !r.ok()) {
            this.loadState(saved, false);
            this.place();
            this.theta = savedTheta; this.pitch = savedPitch;
            return r;
        }
        this.speed = 0;
        this.route.clear();
        this.waitType = -1;
        this.dwell = 100;
        this.departedFrom = null;
        this.heldBack = false;
        this.heldCount = 0;
        this.loco.leader = null;   // ponytail: a relocated car leaves its consist; cars coupled behind it stay where they are
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
        this.prevTheta = this.theta; this.prevPitch = this.pitch;
        this.sync();
        return r;
    }

    /** world cells of the body where it stands (yaw snapped to a quarter turn, like placeBlocks) */
    private java.util.Set<BlockPos> bodyCells() {
        java.util.Set<BlockPos> out = new java.util.HashSet<>();
        if (this.contraption == null) return out;
        BlockPos self = new BlockPos(MathHelper.floor(this.posX), MathHelper.floor(this.posY), MathHelper.floor(this.posZ));
        Rotation rot = BlockRotationHelper.getRotationForAngle(this.theta);
        for (BlockPos l : this.contraption.blocks.keySet()) out.add(BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, l));
        return out;
    }

    @Nullable
    private String relocationBlocked() {
        java.util.Set<BlockPos> mine = this.bodyCells();
        for (EntityContraptionTrain o : this.world.getEntitiesWithinAABB(EntityContraptionTrain.class, new net.minecraft.util.math.AxisAlignedBB(this.getPosition()).grow(48))) {
            if (o == this || o.isDead || o.contraption == null) continue;
            for (BlockPos p : o.bodyCells()) if (mine.contains(p)) return "create.relocate.why.train";
        }
        // terrain only when standing square: on curves the snapped grid is just an approximation
        if (Math.abs(this.pitch) < 1 && Math.abs(MathHelper.wrapDegrees(this.theta - Math.round(this.theta / 90F) * 90F)) < 10)
            for (BlockPos p : mine) {
                IBlockState s = this.world.getBlockState(p);
                if (!s.getBlock().isReplaceable(this.world, p) && s.getCollisionBoundingBox(this.world, p) != null && !TrackPath.isTrackCell(this.world, p))
                    return "create.relocate.why.obstructed";
            }
        return null;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void applyRenderTransforms(float pt) {
        GlStateManager.translate(
                MathHelper.clampedLerp(this.prevPosX, this.posX, pt),
                MathHelper.clampedLerp(this.prevPosY, this.posY, pt),
                MathHelper.clampedLerp(this.prevPosZ, this.posZ, pt));
        GlStateManager.rotate(this.prevTheta + MathHelper.wrapDegrees(this.theta - this.prevTheta) * pt, 0, 1, 0);
        // tilt about the carriage's own sideways axis (local frame = assembly orientation)
        // nose up = +pitch: about up x f0 (12-10: was f0 x up, which tipped every car the wrong way on slopes)
        GlStateManager.rotate(this.prevPitch + (this.pitch - this.prevPitch) * pt, (float) -this.f0.z, 0, (float) this.f0.x);
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
    }

    /** turn the train back into blocks where it stands (yaw snapped to a quarter turn) */
    @Override
    public void placeBlocks() {
        if (this.contraption == null) return;
        BlockPos self = new BlockPos(MathHelper.floor(this.posX), MathHelper.floor(this.posY), MathHelper.floor(this.posZ));
        Rotation rot = BlockRotationHelper.getRotationForAngle(this.theta);
        for (Map.Entry<BlockPos, IBlockState> entry : this.contraption.blocks.entrySet()) {
            BlockPos pos = BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, entry.getKey());
            this.world.setBlockState(pos, BlockRotationHelper.rotate(entry.getValue(), EnumFacing.Axis.Y, rot));
            this.world.removeTileEntity(pos);
            TileEntity te = this.contraption.tileEntities.get(entry.getKey());
            if (te != null) {
                te.setPos(pos);
                TileEntity copy = TileEntity.create(this.world, te.writeToNBT(new NBTTagCompound()));
                if (copy != null) { copy.validate(); this.world.setTileEntity(pos, copy); copy.markDirty(); }
            }
        }
        nl.melonstudios.create.entity.EntityGlueBox.respawn(this.world, this.contraption.glueBoxes, q -> BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, q));
        for (GluedSurface surface : this.contraption.gluedSurfaces) {
            EntityGlue glue = new EntityGlue(this.world, new GluedSurface(BlockRotationHelper.transform(self, EnumFacing.Axis.Y, rot, surface.pos),
                    BlockRotationHelper.rotate(surface.side, EnumFacing.Axis.Y, rot)));
            glue.wasCovered = true;
            this.world.spawnEntity(glue);
        }
        for (TrackedPouf pouf : this.contraption.poufs) if (pouf.entity != null) this.world.removeEntity(pouf.entity);
    }

    // ---------------- save / spawn ----------------
    @Override
    protected void readEntityFromNBT(NBTTagCompound c) {
        super.readEntityFromNBT(c);
        this.contraption = new Contraption(this);
        this.contraption.loadNBT(c.getCompoundTag("Contraption"));
        if (c.hasKey("Train")) this.loadState(c.getCompoundTag("Train"), false);
        if (c.hasKey("Schedule")) this.setSchedule(java.util.Arrays.asList(c.getString("Schedule").split(">")));
        this.scheduleIndex = c.getInteger("ScheduleIndex");
        this.speed = 0;
        this.dwell = 100;
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound c) {
        super.writeEntityToNBT(c);
        if (this.contraption != null) c.setTag("Contraption", this.contraption.saveNBT(new NBTTagCompound()));
        if (!this.path.isEmpty()) c.setTag("Train", this.state());
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < this.schedule.size(); i++) {
            int[] w = i < this.scheduleWait.size() ? this.scheduleWait.get(i) : new int[]{C_DELAY, 5};
            tokens.add(this.schedule.get(i) + "|" + CONDITIONS[w[0]] + ":" + w[1]);
        }
        c.setString("Schedule", String.join(">", tokens));
        c.setInteger("ScheduleIndex", this.scheduleIndex);
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        super.writeSpawnData(buf);
        PacketBuffer pb = new PacketBuffer(buf);
        pb.writeCompoundTag(this.contraption.saveNBT(new NBTTagCompound()));
        pb.writeCompoundTag(this.state());
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        try {
            PacketBuffer pb = new PacketBuffer(buf);
            this.contraption = new Contraption(this);
            this.contraption.loadNBT(Objects.requireNonNull(pb.readCompoundTag()));
            this.loadState(Objects.requireNonNull(pb.readCompoundTag()), false);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read train spawn data", e);
        }
        super.readSpawnData(buf);   // finalizes rendering, needs the contraption first
        this.place();
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ; this.prevTheta = this.theta;
    }

    @Override
    public World getWorld() { return this.world; }

    @Override
    public int getCombinedLight(BlockPos contraptionPos, int min) { return this.world.getCombinedLight(this.getPosition(), min); }

    @Override
    public Biome getBiome() { return this.world.getBiome(this.getPosition()); }
}
