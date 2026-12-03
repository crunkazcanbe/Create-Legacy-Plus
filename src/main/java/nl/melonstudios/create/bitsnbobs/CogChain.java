package nl.melonstudios.create.bitsnbobs;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.block.SoundType;
import net.minecraft.block.Block;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A placed chain drive, stored on its controller cog. Node positions are relative to the controller.
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): CogwheelChain.
 */
public final class CogChain {
    public final List<ChainNode> nodes;
    public final List<ChainGeometry.PathPoint> path;
    public final ChainType type;
    public final Item returnedItem;
    public final int returnedMeta;
    public final boolean flipInsideOutside;
    private Object renderCache;   // client: ChainRenderer.Mesh

    public CogChain(List<ChainNode> nodes, ChainType type, Item returned, int meta) {
        this.nodes = nodes;
        this.path = ChainGeometry.buildFullChain(nodes);
        this.type = type;
        this.returnedItem = returned;
        this.returnedMeta = meta;
        int sum = 0;
        for (ChainNode n : nodes) sum += n.side;
        this.flipInsideOutside = type.consistentInsideOutside && sum < 0;
    }

    public static CogChain read(NBTTagCompound t) {
        List<ChainNode> nodes = new ArrayList<>();
        int n = t.getInteger("cogwheel_pos_count");
        for (int i = 0; i < n; i++) nodes.add(ChainNode.read(t.getCompoundTag("cogwheel_pos_" + i)));
        Item item = Item.REGISTRY.getObject(new ResourceLocation(t.getString("returned_item")));
        return new CogChain(nodes, ChainType.byId(t.getString("chain_type")), item == null || item == Items.AIR ? BnbInit.CHAIN : item, t.getInteger("returned_meta"));
    }

    public NBTTagCompound write() {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("cogwheel_pos_count", this.nodes.size());
        for (int i = 0; i < this.nodes.size(); i++) t.setTag("cogwheel_pos_" + i, this.nodes.get(i).write());
        t.setString("chain_type", this.type.id);
        ResourceLocation id = this.returnedItem.getRegistryName();
        t.setString("returned_item", id == null ? "create:chain" : id.toString());
        t.setInteger("returned_meta", this.returnedMeta);
        return t;
    }

    @Nullable
    public ChainNode nodeAt(BlockPos rel) {
        for (ChainNode n : this.nodes) if (n.pos.equals(rel)) return n;
        return null;
    }

    /** every cog still there with the same shape (unloaded spots are trusted) */
    public boolean checkIntegrity(World world, BlockPos origin) {
        for (ChainNode n : this.nodes) {
            BlockPos p = origin.add(n.pos);
            if (!world.isBlockLoaded(p)) continue;
            ChainNode c = ChainLink.candidate(world, p);
            if (c == null || !c.sameShape(n) || !this.type.acceptsCog(world.getBlockState(p).getBlock())) return false;
        }
        return true;
    }

    public int chainsRequired() {
        double len = 0;
        for (int i = 0; i < this.nodes.size(); i++) len += this.nodes.get(i).dist(this.nodes.get((i + 1) % this.nodes.size()));
        return chainsForLength(len);
    }

    /** PlacingCogwheelChain#getChainsRequiredForLength: one chain per 5 blocks of loop (x cost factor), at least one; factor 0 = free */
    public static int chainsForLength(double length) {
        double f = BnbConfig.cogwheelChainDriveCostFactor;
        return f == 0 ? 0 : (int) Math.max(Math.round(f * length / 5), 1);
    }

    public ItemStack drops(int count) { return count <= 0 ? ItemStack.EMPTY : new ItemStack(this.returnedItem, count, this.returnedMeta); }

    @Nullable
    public AxisAlignedBB bounds() {
        AxisAlignedBB bb = null;
        for (ChainGeometry.PathPoint p : this.path) {
            Vec3d v = p.position();
            AxisAlignedBB b = new AxisAlignedBB(v, v);
            bb = bb == null ? b : bb.union(b);
        }
        return bb == null ? null : bb.grow(0.5);
    }

    // ------------------------------------------------------------------ distance along the chain (CogwheelChainAttachment)
    private double[] cumulative;   // cumulative[i] = distance from path point 0 to path point i; [n] = total

    private double[] cumulative() {
        if (this.cumulative == null) {
            int n = this.path.size();
            double[] c = new double[n + 1];
            for (int i = 0; i < n; i++) c[i + 1] = c[i] + this.path.get(i).position().distanceTo(this.path.get((i + 1) % n).position());
            this.cumulative = c;
        }
        return this.cumulative;
    }

    public double totalLength() { return this.path.size() < 2 ? 0 : this.cumulative()[this.path.size()]; }

    public double wrap(double d) {
        double t = this.totalLength();
        if (t <= 0) return 0;
        double w = d % t;
        return w < 0 ? w + t : w;
    }

    /** index of the run that contains distance d (wrapped) */
    public int runAt(double d) {
        double[] c = this.cumulative();
        d = this.wrap(d);
        int lo = 0, hi = this.path.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (c[mid + 1] <= d) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    /** point at distance d along the chain, relative to the controller block corner */
    public Vec3d positionAt(double d) {
        if (this.path.size() < 2) return Vec3d.ZERO;
        double[] c = this.cumulative();
        d = this.wrap(d);
        int i = this.runAt(d);
        double len = c[i + 1] - c[i];
        Vec3d a = this.path.get(i).position(), b = this.path.get((i + 1) % this.path.size()).position();
        return ChainGeometry.lerp(a, b, len > 0 ? (d - c[i]) / len : 0);
    }

    /** smoothed travel direction at distance d */
    public Vec3d directionAt(double d) {
        Vec3d v = this.positionAt(d + 0.2).subtract(this.positionAt(d - 0.2));
        return v.lengthSquared() < 1e-8 ? Vec3d.ZERO : v.normalize();
    }

    /** distance along the chain of the point nearest to rel (relative to the controller corner) */
    public double closestDistance(Vec3d rel) {
        double[] c = this.cumulative();
        int n = this.path.size();
        double best = Double.MAX_VALUE, bestD = 0;
        for (int i = 0; i < n; i++) {
            Vec3d a = this.path.get(i).position(), b = this.path.get((i + 1) % n).position();
            Vec3d ab = b.subtract(a);
            double l2 = ab.lengthSquared();
            double t = l2 < 1e-9 ? 0 : ChainGeometry.clamp(rel.subtract(a).dotProduct(ab) / l2, 0, 1);
            double dist = ChainGeometry.lerp(a, b, t).squareDistanceTo(rel);
            if (dist < best) { best = dist; bestD = c[i] + t * (c[i + 1] - c[i]); }
        }
        return bestD;
    }

    /** a run between two different cogs (not an arc round one): CogwheelChainSegment.SegmentType.BETWEEN_NODES */
    public boolean isStraightRun(int i) {
        return !this.path.get(i).rel.equals(this.path.get((i + 1) % this.path.size()).rel);
    }

    public Object renderCache() { return this.renderCache; }

    public void renderCache(Object o) { this.renderCache = o; }

    /** chain-break particles along the whole loop + the chain sound (CogwheelChain#createDestroyEffects) */
    public void destroyEffects(World world, BlockPos origin) {
        if (!(world instanceof WorldServer) || this.path.size() < 2) return;
        WorldServer ws = (WorldServer) world;
        Block b = this.type.breakEffect;
        SoundType st = b.getSoundType();
        ws.playSound(null, origin, st.getBreakSound(), SoundCategory.BLOCKS, (st.getVolume() + 1.0F) / (this.nodes.size() * 3F), st.getPitch() * 0.8F);
        int stateId = Block.getStateId(b.getDefaultState());
        int size = this.path.size();
        Vec3d o = new Vec3d(origin);
        for (int i = 0; i < size; i++) {
            Vec3d a = this.path.get(i).position().add(o), c = this.path.get((i + 1) % size).position().add(o);
            double d = a.distanceTo(c);
            if (d < 1e-6) continue;
            int samples = Math.max(2, (int) Math.ceil(d * 1.5));
            for (int s = 0; s <= samples; s++) {
                Vec3d p = ChainGeometry.lerp(a, c, s / (double) samples);
                ws.spawnParticle(EnumParticleTypes.BLOCK_CRACK, p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0.01, stateId);
            }
        }
    }

    /** count (simulate) or take the chain items from a player's inventory (ChainConveyorBlockEntity#getChainsFromInventory) */
    public static boolean takeFromInventory(EntityPlayer player, ItemStack kind, int count, boolean simulate) {
        int found = 0;
        for (ItemStack s : player.inventory.mainInventory) found += matches(s, kind) ? s.getCount() : 0;
        for (ItemStack s : player.inventory.offHandInventory) found += matches(s, kind) ? s.getCount() : 0;
        if (found < count) return false;
        if (simulate) return true;
        int left = count;
        for (List<ItemStack> inv : java.util.Arrays.asList(player.inventory.offHandInventory, player.inventory.mainInventory)) {
            for (ItemStack s : inv) {
                if (left <= 0) break;
                if (!matches(s, kind)) continue;
                int t = Math.min(left, s.getCount());
                s.shrink(t);
                left -= t;
            }
        }
        player.inventoryContainer.detectAndSendChanges();
        return true;
    }

    private static boolean matches(ItemStack s, ItemStack kind) {
        return !s.isEmpty() && s.getItem() == kind.getItem() && (!s.getHasSubtypes() || s.getMetadata() == kind.getMetadata());
    }
}
