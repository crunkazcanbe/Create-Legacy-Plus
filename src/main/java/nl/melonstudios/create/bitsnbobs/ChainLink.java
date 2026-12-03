package nl.melonstudios.create.bitsnbobs;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockCogwheel;
import nl.melonstudios.create.tileentity.TileEntityCogwheel;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.interfaces.ICogwheel;

import javax.annotation.Nullable;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The chain drive part of a cogwheel's tile entity. The controller cog stores the whole {@link CogChain}; every other
 * cog only stores the offset to its controller. Chain-linked cogs are extra propagation neighbours of each other and
 * turn the same way, speed scaled by cog radius (and reversed for a crossed run).
 * Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT): CogwheelChainBehaviour.
 */
public final class ChainLink {
    /** client: loaded chain controllers, for picking a chain with the wrench and for the placement preview */
    public static final Set<TileEntityCogwheel> CLIENT_CONTROLLERS = Collections.newSetFromMap(new WeakHashMap<>());

    /** chain membership waiting for the tile entity that replaces this one at the same spot */
    private static final java.util.Map<PendingKey, NBTTagCompound> PENDING = new java.util.HashMap<>();

    private static final class PendingKey {
        final World world;
        final BlockPos pos;

        PendingKey(World world, BlockPos pos) {
            this.world = world;
            this.pos = pos.toImmutable();
        }

        @Override
        public boolean equals(Object o) { return o instanceof PendingKey && ((PendingKey) o).world == this.world && ((PendingKey) o).pos.equals(this.pos); }

        @Override
        public int hashCode() { return this.pos.hashCode() * 31 + System.identityHashCode(this.world); }
    }

    private final TileEntityCogwheel te;
    @Nullable private CogChain chain;
    @Nullable private BlockPos controllerOffset;   // controller pos - my pos
    private int chainsToRefund;
    private boolean checkNextTick;
    private int lazy;

    public ChainLink(TileEntityCogwheel te) { this.te = te; }

    // ------------------------------------------------------------------ candidates
    /** CogwheelChainCandidate#getForBlock: a dedicated cogwheel block with a chain-capable tile entity (not encased) */
    @Nullable
    public static ChainNode candidate(World world, BlockPos pos) {
        IBlockState s = world.getBlockState(pos);
        Block b = s.getBlock();
        if (!(b instanceof BlockCogwheel) && !(b instanceof nl.melonstudios.create.block.BlockEncasedCogwheel)) return null;
        ICogwheel cog = (ICogwheel) b;
        boolean large = cog.isLargeCog();
        return new ChainNode(pos, cog.getRotationAxis(s), large, !large && !(b instanceof IFlangedCog), 0);
    }

    @Nullable
    public static ChainLink at(World world, BlockPos pos) {
        TileEntity t = world.getTileEntity(pos);
        return t instanceof TileEntityCogwheel ? ((TileEntityCogwheel) t).chain : null;
    }

    // ------------------------------------------------------------------ state
    public boolean isPart() { return this.chain != null || this.controllerOffset != null; }

    public boolean isController() { return this.chain != null; }

    @Nullable
    public CogChain chain() { return this.chain; }

    public TileEntityCogwheel tile() { return this.te; }

    @Nullable
    public BlockPos controllerPos() {
        if (this.chain != null) return this.te.getPos();
        return this.controllerOffset == null ? null : this.te.getPos().add(this.controllerOffset);
    }

    @Nullable
    public ChainLink controller() {
        if (this.chain != null) return this;
        if (this.controllerOffset == null || this.te.getWorld() == null) return null;
        ChainLink c = at(this.te.getWorld(), this.te.getPos().add(this.controllerOffset));
        return c != null && c.chain != null ? c : null;
    }

    boolean inSameChain(ChainLink o) {
        BlockPos a = this.controllerPos(), b = o.controllerPos();
        return a != null && a.equals(b);
    }

    /** speed along the chain per unit of this cog's speed (CogwheelChainBehaviour#getChainRotationFactor) */
    public float rotationFactor() {
        ChainLink c = this.controller();
        if (c == null) return 0;
        ChainNode n = c.chain.nodeAt(this.te.getPos().subtract(c.te.getPos()));
        return n == null ? 0 : n.sideFactor();
    }

    // ------------------------------------------------------------------ kinetics
    public float propagateRotationTo(TileEntityKinetic target, BlockPos diff, boolean connectedViaAxes) {
        if (!this.isPart() || !(target instanceof TileEntityCogwheel)) return 0;
        if (connectedViaAxes && Math.abs(ChainGeometry.comp(diff, ((ICogwheel) this.te.getBlockType()).getRotationAxis(this.te.getState()))) == 1) return 0;
        ChainLink o = ((TileEntityCogwheel) target).chain;
        if (!o.isPart() || !this.inSameChain(o)) return 0;
        float other = o.rotationFactor();
        return other == 0 ? 0 : this.rotationFactor() / other;
    }

    public void addPropagationLocations(LinkedList<BlockPos> neighbours) {
        ChainLink c = this.controller();
        if (c == null) return;
        for (ChainNode n : c.chain.nodes) {
            BlockPos p = c.te.getPos().add(n.pos);
            if (!p.equals(this.te.getPos()) && !neighbours.contains(p)) neighbours.add(p);
        }
    }

    // ------------------------------------------------------------------ lifecycle
    public void tick() {
        World w = this.te.getWorld();
        if (w == null || w.isRemote) return;
        if (!PENDING.isEmpty()) {
            NBTTagCompound t = PENDING.remove(new PendingKey(w, this.te.getPos()));
            if (t != null) {
                this.read(t);
                this.te.updateSpeed = true;
                this.changed();
            }
        }
        if (!this.isPart()) return;
        if (this.checkNextTick || ++this.lazy >= 20) {
            this.lazy = 0;
            this.checkNextTick = false;
            this.checkIntegrity();
        }
    }

    private void checkIntegrity() {
        World w = this.te.getWorld();
        if (this.chain != null) {
            if (!this.chain.checkIntegrity(w, this.te.getPos())) this.destroyChain(true, true);
        } else if (this.controllerOffset != null) {
            BlockPos cp = this.te.getPos().add(this.controllerOffset);
            if (!w.isBlockLoaded(cp) || PENDING.containsKey(new PendingKey(w, cp))) return;
            ChainLink c = at(w, cp);
            if (c == null || c.chain == null || c.chain.nodeAt(this.te.getPos().subtract(cp)) == null) this.disconnect();
        }
    }

    /** tile entity removed for good (block broken, replaced, exploded...) - kinetics already detached by the caller */
    public void onRemoved() {
        World w = this.te.getWorld();
        if (w == null || w.isRemote) { CLIENT_CONTROLLERS.remove(this.te); return; }
        // picked up by a contraption: the chain rides along in the NBT and is re-checked when it is placed again
        if (!this.isPart() || this.te.wasMoved) return;
        // swapped for an equal cogwheel (encased / un-encased, ...): hand the membership over (tryTransferOnRemoval)
        ChainLink cl = this.controller();
        ChainNode here = candidate(w, this.te.getPos());
        if (cl != null && here != null && cl.chain.type.acceptsCog(w.getBlockState(this.te.getPos()).getBlock())
                && here.sameShape(cl.chain.nodeAt(this.te.getPos().subtract(cl.te.getPos())))) {
            NBTTagCompound t = new NBTTagCompound();
            this.write(t);
            PENDING.put(new PendingKey(w, this.te.getPos()), t);
            return;
        }
        if (this.chain != null) this.destroyChain(true, true);
        else {
            ChainLink c = this.controller();
            if (c != null) c.checkNextTick = true;
        }
    }

    public void onUnload() { CLIENT_CONTROLLERS.remove(this.te); }

    /**
     * Break the whole chain this cog is in. Returns the refunded items (dropped at this cog when asked).
     * CogwheelChainBehaviour#destroyChain + CogwheelChain#destroy.
     */
    public ItemStack destroyChain(boolean dropInWorld, boolean effects) {
        World w = this.te.getWorld();
        if (w == null || !this.isPart()) return ItemStack.EMPTY;
        ChainLink c = this.controller();
        if (c == null) { this.disconnect(); return ItemStack.EMPTY; }
        CogChain ch = c.chain;
        ItemStack drops = ch.drops(c.chainsToRefund);
        c.chainsToRefund = 0;
        if (dropInWorld && !drops.isEmpty()) InventoryHelper.spawnItemStack(w, this.te.getPos().getX(), this.te.getPos().getY(), this.te.getPos().getZ(), drops);
        if (effects) ch.destroyEffects(w, c.te.getPos());

        // three phases (see CogwheelChain#destroy): forget the chain everywhere first, so the propagator cannot walk the
        // dead links while the members detach; then let them pick up speed again from their own shafts
        List<ChainLink> members = new ArrayList<>();
        for (ChainNode n : ch.nodes) {
            ChainLink m = at(w, c.te.getPos().add(n.pos));
            if (m != null && m.inSameChain(c)) members.add(m);
        }
        if (!members.contains(c)) members.add(c);
        for (ChainLink m : members) m.clear();
        for (ChainLink m : members) if (m.te.getTheoreticalSpeed() != 0) m.te.detachKinetics();
        for (ChainLink m : members) {
            if (m.te.getTheoreticalSpeed() != 0) m.te.removeSource();
            m.te.updateSpeed = true;
            m.changed();
        }
        return drops;
    }

    private void disconnect() {
        this.te.detachKinetics();
        this.clear();
        this.changed();
    }

    private void clear() {
        this.chain = null;
        this.controllerOffset = null;
        this.chainsToRefund = 0;
    }

    void setAsController(CogChain chain, int chainsUsed) {
        this.chain = chain;
        this.controllerOffset = null;
        this.chainsToRefund = chainsUsed;
    }

    void setController(BlockPos offset) {
        this.chain = null;
        this.controllerOffset = offset;
        this.chainsToRefund = 0;
    }

    int refund() { return this.chainsToRefund; }

    void changed() {
        this.te.invalidateRenderBoundingBox();
        this.te.sync();
    }

    /**
     * Put a finished chain into the world: the first cog becomes the controller (CogwheelChain#placeInLevel).
     * {@code world} = the placed cogs in world space, in click order.
     */
    public static void place(World world, List<ChainNode> worldNodes, CogChain chain, int chainsUsed, boolean creative) {
        BlockPos controllerPos = worldNodes.get(0).pos;
        for (ChainNode n : worldNodes) {
            ChainLink l = at(world, n.pos);
            if (l != null) l.te.detachKinetics();
        }
        boolean first = true;
        for (ChainNode n : worldNodes) {
            ChainLink l = at(world, n.pos);
            if (l == null) continue;
            if (l.isPart()) l.destroyChain(!creative, true);
            if (first) l.setAsController(chain, chainsUsed);
            else l.setController(controllerPos.subtract(n.pos));
            first = false;
            l.changed();
        }
        for (ChainNode n : worldNodes) {
            ChainLink l = at(world, n.pos);
            if (l != null) l.te.updateSpeed = true;
        }
    }

    /**
     * Player broke this cog: if the other cogs still make a valid loop, re-thread the chain round them and refund the
     * difference (CogwheelChainBehaviour#tryReplaceWithResidualChain). Otherwise break it and drop everything.
     */
    public void onBrokenByPlayer(boolean creative) {
        if (!this.isPart()) return;
        ChainLink c = this.controller();
        if (c != null && this.tryResidual(c, creative)) return;
        this.destroyChain(!creative, true);
    }

    private boolean tryResidual(ChainLink c, boolean creative) {
        World w = this.te.getWorld();
        CogChain old = c.chain;
        BlockPos origin = c.te.getPos();
        BlockPos removed = this.te.getPos().subtract(origin);
        List<ChainNode> rest = new ArrayList<>();
        for (ChainNode n : old.nodes) if (!n.pos.equals(removed)) rest.add(n.at(origin.add(n.pos)).withSide(0));
        if (rest.size() < 2) return false;
        List<ChainNode> path;
        try {
            path = ChainGeometry.buildChainPath(rest);
        } catch (ChainException e) {
            return false;
        }
        CogChain residual = new CogChain(path, old.type, old.returnedItem, old.returnedMeta);
        int oldCost = c.chainsToRefund;
        int newCost = Placement.chainsRequiredInLoop(rest);
        c.destroyChain(false, true);
        if (!residual.checkIntegrity(w, rest.get(0).pos)) return false;
        place(w, rest, residual, newCost, creative);
        if (!creative && oldCost > newCost)
            InventoryHelper.spawnItemStack(w, this.te.getPos().getX(), this.te.getPos().getY(), this.te.getPos().getZ(), old.drops(oldCost - newCost));
        return true;
    }

    /**
     * Put the cogwheel the player holds at {@code at}, in the straight run that leaves node {@code startIndex}, and
     * re-thread the chain through it (CogwheelChainPartialEditInsertionPlanner + PartialEditCogwheelChainPacket).
     */
    public static void insert(net.minecraft.entity.player.EntityPlayer player, BlockPos controllerPos, int startIndex, BlockPos at,
                              net.minecraft.util.EnumHand hand) throws ChainException {
        World w = player.world;
        if (player.getDistanceSq(at) > 64 || !w.isBlockLoaded(controllerPos)) return;
        ChainLink c = at(w, controllerPos);
        if (c == null || c.chain == null) return;
        CogChain old = c.chain;
        int n = old.nodes.size();
        if (startIndex < 0 || startIndex >= n) return;
        ItemStack held = player.getHeldItem(hand);
        if (!(held.getItem() instanceof net.minecraft.item.ItemBlock)) return;
        Block block = ((net.minecraft.item.ItemBlock) held.getItem()).getBlock();
        if (!(block instanceof BlockCogwheel)) return;
        if (!old.type.acceptsCog(block)) throw new ChainException("invalid_cogwheel_type." + old.type.id);
        if (!w.getBlockState(at).getBlock().isReplaceable(w, at)) return;

        List<ChainNode> world = new ArrayList<>();
        for (ChainNode node : old.nodes) world.add(node.at(controllerPos.add(node.pos)).withSide(0));
        for (ChainNode node : world) if (node.pos.equals(at)) return;
        ChainNode start = world.get(startIndex), end = world.get((startIndex + 1) % n);
        ICogwheel cog = (ICogwheel) block;
        boolean large = cog.isLargeCog();
        ChainNode added = new ChainNode(at, start.axis, large, !large && !(block instanceof IFlangedCog), 0);
        ChainGeometry.validateConnection(start, added, null, old.type);
        ChainGeometry.validateConnection(added, end, start, old.type);
        List<ChainNode> rebuilt = new ArrayList<>(world);
        rebuilt.add(startIndex + 1, added);
        if (rebuilt.size() > ChainGeometry.maxNodes()) throw new ChainException("out_of_node_count");
        List<ChainNode> path = ChainGeometry.buildChainPath(rebuilt);

        boolean creative = player.capabilities.isCreativeMode;
        int oldCost = Placement.chainsRequiredInLoop(world), newCost = Placement.chainsRequiredInLoop(rebuilt);
        int extra = Math.max(0, newCost - oldCost);
        ItemStack kind = old.drops(1);
        if (!creative && extra > 0 && !CogChain.takeFromInventory(player, kind, extra, true)) throw new ChainException("not_enough_material");

        IBlockState placed = block.getDefaultState().withProperty(nl.melonstudios.create.block.BlockSimpleShaftBase.AXIS, start.axis);
        w.setBlockState(at, placed, 3);
        net.minecraft.block.SoundType st = block.getSoundType(placed, w, at, player);
        w.playSound(null, at, st.getPlaceSound(), net.minecraft.util.SoundCategory.BLOCKS, (st.getVolume() + 1) / 2F, st.getPitch() * 0.8F);
        if (!creative) {
            held.shrink(1);
            if (extra > 0) CogChain.takeFromInventory(player, kind, extra, false);
        }
        int refund = c.chainsToRefund + (creative ? 0 : extra);
        if (!creative && newCost < oldCost && refund > newCost) {
            ItemStack back = old.drops(refund - newCost);
            if (!player.inventory.addItemStackToInventory(back)) player.dropItem(back, false);
            refund = newCost;
        }
        c.chainsToRefund = 0;
        c.destroyChain(false, false);
        place(w, rebuilt, new CogChain(path, old.type, old.returnedItem, old.returnedMeta), refund, creative);
    }

    // ------------------------------------------------------------------ rendering bounds
    @Nullable
    public AxisAlignedBB renderBounds() {
        if (this.chain == null) return null;
        AxisAlignedBB b = this.chain.bounds();
        return b == null ? null : b.offset(this.te.getPos());
    }

    // ------------------------------------------------------------------ save / sync
    public void write(NBTTagCompound nbt) {
        if (this.controllerOffset != null) {
            nbt.setInteger("ControllerOffsetX", this.controllerOffset.getX());
            nbt.setInteger("ControllerOffsetY", this.controllerOffset.getY());
            nbt.setInteger("ControllerOffsetZ", this.controllerOffset.getZ());
        }
        if (this.chain != null) {
            nbt.setTag("Chain", this.chain.write());
            nbt.setInteger("ChainsToRefund", this.chainsToRefund);
        }
    }

    public void read(NBTTagCompound nbt) {
        this.controllerOffset = nbt.hasKey("ControllerOffsetX")
                ? new BlockPos(nbt.getInteger("ControllerOffsetX"), nbt.getInteger("ControllerOffsetY"), nbt.getInteger("ControllerOffsetZ")) : null;
        if (nbt.hasKey("Chain", 10)) {
            this.chainsToRefund = nbt.getInteger("ChainsToRefund");
            this.chain = CogChain.read(nbt.getCompoundTag("Chain"));
            this.controllerOffset = null;
        } else {
            this.chain = null;
        }
        this.te.invalidateRenderBoundingBox();
        World w = this.te.getWorld();
        if (w != null && w.isRemote) {
            if (this.chain != null) CLIENT_CONTROLLERS.add(this.te);
            else CLIENT_CONTROLLERS.remove(this.te);
        }
    }

    public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws IOException {
        NBTTagCompound t = new NBTTagCompound();
        this.write(t);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompressedStreamTools.write(t, new DataOutputStream(bytes));
        byte[] b = bytes.toByteArray();
        buf.writeInt(b.length);
        buf.writeBytes(io.netty.buffer.Unpooled.wrappedBuffer(b));
    }

    public void readPacket(ByteBuf buf) throws IOException {
        byte[] b = new byte[buf.readInt()];
        buf.readBytes(b);
        this.read(CompressedStreamTools.read(new DataInputStream(new ByteArrayInputStream(b)), NBTSizeTracker.INFINITE));
    }
}
