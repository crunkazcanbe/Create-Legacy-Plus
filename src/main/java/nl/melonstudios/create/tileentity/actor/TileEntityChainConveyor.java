package nl.melonstudios.create.tileentity.actor;

import com.melonstudios.melonlib.misc.AABB;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.interfaces.IRotate;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;

/**
 * Create 6 chain conveyor (geometry + speeds from Create, MIT). Each conveyor owns its outgoing chain to every linked
 * conveyor; a package rides a chain, arrives on the next wheel, circles the rim and leaves on its chosen chain.
 * Packages ride on both sides; the logic runs the same on client and server, the server re-syncs on every change.
 */
public class TileEntityChainConveyor extends TileEntityKinetic {
    public static final int MAX_LENGTH = 32;
    public static final double RIM = 1.25, HEIGHT = 6 / 16.0, BRANCH = 35;

    public final List<BlockPos> links = new ArrayList<>();       // relative offsets to linked conveyors
    public final List<Box> boxes = new ArrayList<>();
    private int roundRobin;
    private final java.util.Set<BlockPos> ports = new java.util.HashSet<>();   // frogports on this wheel (they re-register every second)

    public void addPort(BlockPos frog) { this.ports.add(frog.toImmutable()); }

    /** a frogport on this wheel that wants this package and has room for it takes it */
    private boolean tryCatch(ItemStack box) {
        for (Iterator<BlockPos> it = this.ports.iterator(); it.hasNext(); ) {
            TileEntity te = this.world.getTileEntity(it.next());
            if (!(te instanceof nl.melonstudios.create.tileentity.TileEntityFrogport)) { it.remove(); continue; }
            nl.melonstudios.create.tileentity.TileEntityFrogport f = (nl.melonstudios.create.tileentity.TileEntityFrogport) te;
            if (f.wants(box) && f.take(box)) return true;
        }
        return false;
    }

    private boolean hasPortFor(ItemStack box) {
        for (BlockPos p : this.ports) {
            TileEntity te = this.world.getTileEntity(p);
            if (te instanceof nl.melonstudios.create.tileentity.TileEntityFrogport && ((nl.melonstudios.create.tileentity.TileEntityFrogport) te).wants(box)) return true;
        }
        return false;
    }

    /** first chain on the shortest path to a wheel with a frogport for this package, or null */
    @Nullable
    private BlockPos firstHop(ItemStack box) {
        java.util.Map<BlockPos, BlockPos> via = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
        via.put(this.pos, null);
        for (BlockPos rel : this.links) { BlockPos n = this.pos.add(rel); if (!via.containsKey(n)) { via.put(n, rel); todo.add(n); } }
        while (!todo.isEmpty() && via.size() < 128) {
            BlockPos at = todo.poll();
            TileEntity te = this.world.getTileEntity(at);
            if (!(te instanceof TileEntityChainConveyor)) continue;
            TileEntityChainConveyor c = (TileEntityChainConveyor) te;
            if (c.hasPortFor(box)) return via.get(at);
            for (BlockPos rel : c.links) { BlockPos n = at.add(rel); if (!via.containsKey(n)) { via.put(n, via.get(at)); todo.add(n); } }
        }
        return null;
    }

    public static class Box {
        public ItemStack stack;
        @Nullable public BlockPos chain;     // riding this outgoing chain, or null = on the wheel
        @Nullable public BlockPos exit;      // wheel: chain it will leave on (null = not decided yet)
        @Nullable public BlockPos back;      // wheel: chain it arrived from
        public float pos, prevPos;           // chain: distance travelled; wheel: rim angle (deg)
        public float left;                   // wheel: degrees left before the exit

        NBTTagCompound save() {
            NBTTagCompound t = new NBTTagCompound();
            t.setTag("Item", this.stack.writeToNBT(new NBTTagCompound()));
            if (this.chain != null) t.setLong("Chain", this.chain.toLong());
            if (this.exit != null) t.setLong("Exit", this.exit.toLong());
            if (this.back != null) t.setLong("Back", this.back.toLong());
            t.setFloat("Pos", this.pos); t.setFloat("Left", this.left);
            return t;
        }

        static Box load(NBTTagCompound t) {
            Box b = new Box();
            b.stack = new ItemStack(t.getCompoundTag("Item"));
            b.chain = t.hasKey("Chain") ? BlockPos.fromLong(t.getLong("Chain")) : null;
            b.exit = t.hasKey("Exit") ? BlockPos.fromLong(t.getLong("Exit")) : null;
            b.back = t.hasKey("Back") ? BlockPos.fromLong(t.getLong("Back")) : null;
            b.pos = b.prevPos = t.getFloat("Pos"); b.left = t.getFloat("Left");
            return b;
        }
    }

    // ---------------- geometry (Create's calculateConnectionStats) ----------------
    private int sign() { return this.getSpeed() < 0 ? -1 : 1; }

    public static float dirTo(BlockPos rel) { return (float) Math.toDegrees(Math.atan2(rel.getX(), rel.getZ())); }

    public float startAngle(BlockPos rel) { return wrap(dirTo(rel) - (float) BRANCH * this.sign()); }

    /** angle on the next wheel where this chain ends */
    public float endAngle(BlockPos rel) { return wrap(this.startAngle(rel) + 180 + 2 * (float) BRANCH * this.sign()); }

    public Vec3d rimPoint(BlockPos center, float angle) {
        double a = Math.toRadians(angle);
        return new Vec3d(center.getX() + 0.5 + RIM * Math.sin(a), center.getY() + HEIGHT, center.getZ() + 0.5 + RIM * Math.cos(a));
    }

    public Vec3d chainStart(BlockPos rel) { return this.rimPoint(this.pos, this.startAngle(rel)); }

    public Vec3d chainEnd(BlockPos rel) { return this.rimPoint(this.pos.add(rel), this.endAngle(rel)); }

    public float chainLength(BlockPos rel) { return (float) this.chainStart(rel).distanceTo(this.chainEnd(rel)); }

    public static float wrap(float a) { return MathHelper.wrapDegrees(a); }

    // ---------------- links ----------------
    public boolean link(BlockPos other) {
        BlockPos rel = other.subtract(this.pos);
        if (this.links.contains(rel) || this.links.size() >= 4) return false;
        this.links.add(rel);
        this.changed();
        this.detachKinetics(); this.attachKinetics();
        return true;
    }

    public void unlinkAll() {
        for (BlockPos rel : this.links) {
            TileEntity te = this.world.getTileEntity(this.pos.add(rel));
            if (te instanceof TileEntityChainConveyor) {
                TileEntityChainConveyor o = (TileEntityChainConveyor) te;
                if (o.links.remove(BlockPos.ORIGIN.subtract(rel))) {
                    BlockPos toUs = BlockPos.ORIGIN.subtract(rel);
                    o.boxes.removeIf(b -> { boolean gone = toUs.equals(b.chain); if (gone) o.drop(b); return gone; });
                    o.changed();
                }
            }
        }
        for (Box b : this.boxes) this.drop(b);
        this.boxes.clear();
        this.links.clear();
    }

    private void drop(Box b) {
        if (!this.world.isRemote) InventoryHelper.spawnItemStack(this.world, this.pos.getX() + 0.5, this.pos.getY() + 1, this.pos.getZ() + 0.5, b.stack);
    }

    private void changed() {
        this.markDirty();
        if (!this.world.isRemote) this.sync();
    }

    // ---------------- packages ----------------
    public boolean hangPackage(ItemStack box) {
        if (this.boxes.size() >= 16) return false;
        if (this.tryCatch(box)) return true;
        Box b = new Box();
        b.stack = box;
        b.pos = b.prevPos = 0;
        this.route(b);
        this.boxes.add(b);
        this.changed();
        return true;
    }

    /** a box arrives on this wheel from the chain of the conveyor at offset 'from' */
    public void receive(Box b, BlockPos from) {
        b.chain = null;
        b.back = from;
        b.pos = b.prevPos = wrap(dirTo(from) + (float) BRANCH * this.sign());
        b.exit = null;
        if (!this.world.isRemote) {
            if (this.tryCatch(b.stack)) { this.changed(); return; }
            this.route(b);
        }
        this.boxes.add(b);
        if (!this.world.isRemote) this.changed();
    }

    /** pick the chain this box leaves on (server). ponytail: round-robin, never straight back unless it's a dead end; frogport routing plugs in here */
    private void route(Box b) {
        b.exit = null;
        if (this.links.isEmpty()) { b.left = 0; return; }
        BlockPos hop = this.world.isRemote ? null : this.firstHop(b.stack);
        if (hop != null) b.exit = hop;
        else {   // nobody on the network wants it (yet): keep it moving
            List<BlockPos> opts = new ArrayList<>(this.links);
            if (opts.size() > 1 && b.back != null) opts.remove(b.back);
            b.exit = opts.get(Math.floorMod(this.roundRobin++, opts.size()));
        }
        float exitAngle = this.startAngle(b.exit);
        float d = this.sign() > 0 ? exitAngle - b.pos : b.pos - exitAngle;
        b.left = ((d % 360) + 360) % 360;
    }

    @Override
    public void tick() {
        super.tick();
        NBTTagCompound p = this.pending;
        if (p != null) { this.pending = null; this.loadState(p); }
        float rpm = this.getSpeed();
        for (Box b : this.boxes) b.prevPos = b.pos;
        if (rpm == 0 || this.world == null) return;
        float perTick = Math.abs(rpm) / 360F;                                 // blocks per tick along chains
        float degPerTick = (float) (perTick / (Math.PI * 1.5) * 360);          // around the wheel
        boolean dirty = false;
        for (Iterator<Box> it = this.boxes.iterator(); it.hasNext(); ) {
            Box b = it.next();
            if (b.chain == null) {
                b.pos = wrap(b.pos + degPerTick * this.sign());
                if (b.exit == null) continue;                                  // keeps circling until routed
                b.left -= degPerTick;
                if (b.left > 0) continue;
                if (!this.links.contains(b.exit)) { if (!this.world.isRemote) { this.route(b); dirty = true; } continue; }
                b.chain = b.exit; b.exit = null; b.pos = b.prevPos = 0;
            } else {
                if (!this.links.contains(b.chain)) { it.remove(); this.drop(b); dirty = true; continue; }
                b.pos += perTick;
                if (b.pos < this.chainLength(b.chain)) continue;
                it.remove();
                TileEntity te = this.world.getTileEntity(this.pos.add(b.chain));
                if (te instanceof TileEntityChainConveyor) ((TileEntityChainConveyor) te).receive(b, BlockPos.ORIGIN.subtract(b.chain));
                else this.drop(b);
                dirty = true;
            }
        }
        if (dirty && !this.world.isRemote) this.changed();
    }

    // ---------------- kinetics: chains share rotation ----------------
    @Override
    public LinkedList<BlockPos> addPropagationLocations(IRotate block, IBlockState state, LinkedList<BlockPos> neighbours) {
        for (BlockPos rel : this.links) neighbours.add(this.pos.add(rel));
        return neighbours;
    }

    @Override
    public float propagateRotationTo(TileEntityKinetic target, IBlockState stateFrom, IBlockState stateTo, BlockPos diff, boolean viaAxes, boolean viaCogs) {
        return target instanceof TileEntityChainConveyor && this.links.contains(diff) ? 1.0F : 0.0F;
    }

    @Override
    public boolean isCustomConnection(TileEntityKinetic other, IBlockState state, IBlockState otherState) {
        return other instanceof TileEntityChainConveyor && this.links.contains(other.getPos().subtract(this.pos));
    }

    // ---------------- save / sync ----------------
    private NBTTagCompound state() {
        NBTTagCompound t = new NBTTagCompound();
        NBTTagList l = new NBTTagList();
        for (BlockPos p : this.links) { NBTTagCompound c = new NBTTagCompound(); c.setLong("P", p.toLong()); l.appendTag(c); }
        t.setTag("Links", l);
        NBTTagList bl = new NBTTagList();
        for (Box b : this.boxes) bl.appendTag(b.save());
        t.setTag("Boxes", bl);
        return t;
    }

    private void loadState(NBTTagCompound t) {
        this.links.clear();
        NBTTagList l = t.getTagList("Links", 10);
        for (int i = 0; i < l.tagCount(); i++) this.links.add(BlockPos.fromLong(l.getCompoundTagAt(i).getLong("P")));
        this.boxes.clear();
        NBTTagList bl = t.getTagList("Boxes", 10);
        for (int i = 0; i < bl.tagCount(); i++) { Box b = Box.load(bl.getCompoundTagAt(i)); if (!b.stack.isEmpty()) this.boxes.add(b); }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setTag("Conveyor", this.state()); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.loadState(nbt.getCompoundTag("Conveyor")); }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); ByteBufUtils.writeTag(buf.internal(), this.state()); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.pending = ByteBufUtils.readTag(buf); }

    /** packets land on the network thread: park the state and apply it on the next game tick */
    private volatile NBTTagCompound pending;

    @Override
    protected AxisAlignedBB createRenderBoundingBox() {
        AxisAlignedBB bb = AABB.wrap(this.pos, 2);
        for (BlockPos rel : this.links) bb = bb.union(new AxisAlignedBB(this.pos.add(rel)).grow(2));
        return bb;
    }
}
