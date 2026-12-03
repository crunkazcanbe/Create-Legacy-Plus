package nl.melonstudios.create.newage;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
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
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.legacyplus.LPTileBase;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Create: New Age's wire network on Forge Energy: connectors joined by wires form a network; energy pushed into any
 * connector goes to every FE block a connector sits on (Mekanism, diesel generators' consumers, our motors and
 * energisers ...), each wire carrying at most its conductivity per tick along the shortest path. Connectors in Pull
 * mode (wrench) also draw from the block they sit on. Ported from AbstractElectricalConnector / ElectricalNetwork /
 * NetworkPathManager / NetworkPathConductivityContext / ElectricWireItem / WireType.
 * Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
public final class Electric {
    private Electric() { }

    public enum WireType {
        COPPER(1024), OVERCHARGED_IRON(2048), OVERCHARGED_GOLD(4096), OVERCHARGED_DIAMOND(8192);

        private final int conductivity;

        WireType(int conductivity) { this.conductivity = conductivity; }

        public int conductivity() { return (int) Math.min(Integer.MAX_VALUE, this.conductivity * NAConfig.conductivityMultiplier); }

        public String texture() { return this.name().toLowerCase(Locale.ROOT); }

        public ItemStack drop() {
            switch (this) {
                case OVERCHARGED_IRON: return new ItemStack(NAInit.OVERCHARGED_IRON_WIRE);
                case OVERCHARGED_GOLD: return new ItemStack(NAInit.OVERCHARGED_GOLDEN_WIRE);
                case OVERCHARGED_DIAMOND: return new ItemStack(NAInit.OVERCHARGED_DIAMOND_WIRE);
                default: return new ItemStack(NAInit.COPPER_WIRE);
            }
        }

        static WireType of(String s) {
            try { return valueOf(s); } catch (IllegalArgumentException e) { return COPPER; }
        }
    }

    // ------------------------------------------------------------------------------------------------ connector
    public static class ConnectorTE extends LPTileBase implements ITickable {
        public final Map<BlockPos, WireType> connections = new LinkedHashMap<>();
        @Nullable Network network;

        private final IEnergyStorage port = new IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                return world == null || world.isRemote ? 0 : network().insert(ConnectorTE.this, max, simulate);
            }
            @Override public int extractEnergy(int max, boolean simulate) { return 0; }
            @Override public int getEnergyStored() { return 0; }
            @Override public int getMaxEnergyStored() { return Integer.MAX_VALUE; }
            @Override public boolean canExtract() { return false; }
            @Override public boolean canReceive() { return true; }
        };

        /** the side the block it powers / pulls from touches (connector: its back; street light: none = itself) */
        @Nullable
        public EnumFacing facing() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof NABlocks.Connector ? s.getValue(NABlocks.FACING) : null;
        }

        public BlockPos supportPos() {
            EnumFacing f = this.facing();
            return f == null ? this.pos : this.pos.offset(f.getOpposite());
        }

        public boolean pull() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof NABlocks.Connector && s.getValue(NABlocks.Connector.MODE) == NABlocks.Connector.Mode.PULL;
        }

        public Vec3d connectionPoint() { return new Vec3d(0.5, 0.5, 0.5); }

        /** the energy this node hands out to / takes from (null = none) */
        @Nullable
        IEnergyStorage target() {
            BlockPos sp = this.supportPos();
            if (!this.world.isBlockLoaded(sp)) return null;
            TileEntity te = this.world.getTileEntity(sp);
            if (te == null || te.isInvalid() || te instanceof ConnectorTE && te != this) return null;
            EnumFacing f = this.facing();
            return te.hasCapability(CapabilityEnergy.ENERGY, f) ? te.getCapability(CapabilityEnergy.ENERGY, f) : null;
        }

        public Network network() {
            if (this.network == null || !this.network.valid) this.network = Network.build(this);
            return this.network;
        }

        void invalidateNetwork() {
            if (this.network != null) this.network.invalidate();
            this.network = null;
        }

        @Override
        public void update() {
            if (this.world.isRemote) return;
            this.network().tick(this.world.getTotalWorldTime());
        }

        public boolean isConnected(BlockPos other) { return this.connections.containsKey(other); }

        public void connect(ConnectorTE other, WireType type) {
            this.invalidateNetwork();
            other.invalidateNetwork();
            this.connections.put(other.pos.toImmutable(), type);
            other.connections.put(this.pos.toImmutable(), type);
            this.sync();
            other.sync();
        }

        /** block broken: cut every wire, the other ends forget us, wires drop */
        public void removeAll() {
            this.invalidateNetwork();
            for (Map.Entry<BlockPos, WireType> e : this.connections.entrySet()) {
                if (this.world.isBlockLoaded(e.getKey())) {
                    TileEntity te = this.world.getTileEntity(e.getKey());
                    if (te instanceof ConnectorTE) {
                        ((ConnectorTE) te).connections.remove(this.pos);
                        ((ConnectorTE) te).invalidateNetwork();
                        ((ConnectorTE) te).sync();
                    }
                }
                if (!this.world.isRemote)
                    InventoryHelper.spawnItemStack(this.world, this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, e.getValue().drop());
            }
            this.connections.clear();
        }

        public void neighborChanged() {
            if (this.network != null) this.network.consumersDirty = true;
        }

        @Override
        public void onChunkUnload() {
            this.invalidateNetwork();
        }

        @Override
        public void invalidate() {
            super.invalidate();
            this.invalidateNetwork();
        }

        @Override
        protected void save(NBTTagCompound tag) {
            NBTTagList list = new NBTTagList();
            for (Map.Entry<BlockPos, WireType> e : this.connections.entrySet()) {
                NBTTagCompound c = new NBTTagCompound();
                c.setLong("Pos", e.getKey().toLong());
                c.setString("Wire", e.getValue().name());
                list.appendTag(c);
            }
            tag.setTag("Connections", list);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.connections.clear();
            NBTTagList list = tag.getTagList("Connections", 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound c = list.getCompoundTagAt(i);
                this.connections.put(BlockPos.fromLong(c.getLong("Pos")), WireType.of(c.getString("Wire")));
            }
            this.invalidateNetwork();
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(this.port) : super.getCapability(cap, side);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public AxisAlignedBB getRenderBoundingBox() {
            return this.connections.isEmpty() ? super.getRenderBoundingBox() : INFINITE_EXTENT_AABB;
        }

        @SideOnly(Side.CLIENT)
        @Override
        public double getMaxRenderDistanceSquared() { return 128 * 128; }
    }

    // ------------------------------------------------------------------------------------------------ street light
    /** a connector that is its own consumer: stores FE and burns light level x streetLightLevelExtraction per tick */
    public static class StreetLightTE extends ConnectorTE {
        public final Energising.Battery storage = new Energising.Battery(NAConfig.streetLightCapacity, Integer.MAX_VALUE, 0);
        public int level = 15;
        private int lastSynced = -1;

        private final IEnergyStorage own = new IEnergyStorage() {
            @Override public int receiveEnergy(int max, boolean simulate) { return storage.receiveEnergy(max, simulate); }
            @Override public int extractEnergy(int max, boolean simulate) { return 0; }
            @Override public int getEnergyStored() { return storage.energy; }
            @Override public int getMaxEnergyStored() { return storage.capacity; }
            @Override public boolean canExtract() { return false; }
            @Override public boolean canReceive() { return true; }
        };

        @Override
        public Vec3d connectionPoint() { return new Vec3d(0.5, 1 / 16.0, 0.5); }

        @Nullable
        @Override
        IEnergyStorage target() { return this.own; }

        @Override
        public void update() {
            super.update();
            if (this.world.isRemote) return;
            this.storage.setCapacity(NAConfig.streetLightCapacity);
            int need = this.level * NAConfig.streetLightLevelExtraction;
            int got = this.storage.extractInternal(need);
            int lit = got > 0 || need == 0 && this.storage.energy > 0 ? this.level : 0;
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof NABlocks.StreetLight && s.getValue(NABlocks.StreetLight.LIGHT) != lit)
                this.world.setBlockState(this.pos, s.withProperty(NABlocks.StreetLight.LIGHT, lit), 3);
            if (this.world.getTotalWorldTime() % 20 == 0 && this.storage.energy != this.lastSynced) {
                this.lastSynced = this.storage.energy;
                this.sync();
            }
        }

        @Override
        protected void save(NBTTagCompound tag) {
            super.save(tag);
            tag.setInteger("Energy", this.storage.energy);
            tag.setByte("Level", (byte) this.level);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            super.load(tag);
            this.storage.energy = tag.getInteger("Energy");
            this.level = tag.hasKey("Level") ? tag.getByte("Level") : 15;
        }

        @Override
        public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
    }

    // ------------------------------------------------------------------------------------------------ network
    public static final class Network {
        final List<ConnectorTE> nodes = new ArrayList<>();
        boolean valid = true, consumersDirty = true;
        private long lastTick = Long.MIN_VALUE, budgetTick = Long.MIN_VALUE;
        private final Map<ConnectorTE, IEnergyStorage> consumers = new LinkedHashMap<>();
        private final Map<ConnectorTE, IEnergyStorage> sources = new LinkedHashMap<>();
        private final Map<Long, List<ConnectorTE>> paths = new HashMap<>();
        /** per wire (unordered pair): conductivity left this tick */
        private final Map<Edge, int[]> budget = new HashMap<>();
        private boolean ticking;

        static Network build(ConnectorTE start) {
            Network n = new Network();
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<ConnectorTE> queue = new ArrayDeque<>();
            queue.add(start);
            seen.add(start.getPos());
            while (!queue.isEmpty()) {
                ConnectorTE c = queue.poll();
                n.nodes.add(c);
                c.network = n;
                for (BlockPos p : new ArrayList<>(c.connections.keySet())) {
                    if (!c.getWorld().isBlockLoaded(p)) continue;
                    TileEntity te = c.getWorld().getTileEntity(p);
                    if (!(te instanceof ConnectorTE) || te.isInvalid() || !((ConnectorTE) te).connections.containsKey(c.getPos())) {
                        if (!c.getWorld().isRemote) { c.connections.remove(p); c.sync(); }   // dangling end (block gone)
                        continue;
                    }
                    if (seen.add(p)) queue.add((ConnectorTE) te);
                }
            }
            return n;
        }

        void invalidate() {
            this.valid = false;
            for (ConnectorTE c : this.nodes) if (c.network == this) c.network = null;
        }

        private void refreshEnds() {
            this.consumersDirty = false;
            this.consumers.clear();
            this.sources.clear();
            for (ConnectorTE c : this.nodes) {
                if (c.isInvalid()) continue;
                IEnergyStorage s = c.target();
                if (s == null) continue;
                if (s.canReceive()) this.consumers.put(c, s);
                if (c.pull() && s.canExtract()) this.sources.put(c, s);
            }
        }

        void tick(long now) {
            if (this.lastTick == now) return;
            this.lastTick = now;
            if (now % 20 == 0) this.consumersDirty = true;   // TEs come and go without neighbour updates
            if (this.consumersDirty) this.refreshEnds();
            if (this.sources.isEmpty()) return;
            for (Map.Entry<ConnectorTE, IEnergyStorage> e : new ArrayList<>(this.sources.entrySet())) {
                int max = e.getValue().extractEnergy(Integer.MAX_VALUE, true);
                if (max <= 0) continue;
                int sent = this.insert(e.getKey(), max, false);
                if (sent > 0) e.getValue().extractEnergy(sent, false);
            }
        }

        /** ElectricalNetwork#insert: share evenly between consumers, each over its shortest path's spare conductivity */
        int insert(ConnectorTE from, int amount, boolean simulate) {
            if (!this.valid || amount <= 0 || this.ticking) return 0;
            if (this.consumersDirty) this.refreshEnds();
            List<Map.Entry<ConnectorTE, IEnergyStorage>> targets = new ArrayList<>();
            for (Map.Entry<ConnectorTE, IEnergyStorage> e : this.consumers.entrySet())
                if (e.getKey() != from && !e.getKey().isInvalid()) targets.add(e);
            if (targets.isEmpty()) return 0;
            long now = from.getWorld().getTotalWorldTime();
            if (this.budgetTick != now) { this.budgetTick = now; this.budget.clear(); }
            this.ticking = true;   // a consumer that feeds straight back into a connector must not recurse
            try {
                int per = (int) Math.ceil(amount / (double) targets.size()), inserted = 0;
                boolean any = true;
                while (inserted < amount && any) {
                    any = false;
                    for (Map.Entry<ConnectorTE, IEnergyStorage> t : targets) {
                        if (inserted >= amount) break;
                        int got = this.insertInto(from, t.getKey(), t.getValue(), Math.min(per, amount - inserted), simulate);
                        if (got > 0) { any = true; inserted += got; }
                    }
                    if (simulate) break;   // simulated budgets never shrink: one round is the estimate
                }
                return inserted;
            } finally {
                this.ticking = false;
            }
        }

        private int insertInto(ConnectorTE from, ConnectorTE to, IEnergyStorage storage, int amount, boolean simulate) {
            List<ConnectorTE> path = this.path(from, to);
            if (path == null) return 0;
            int cond = Integer.MAX_VALUE;
            for (int i = 1; i < path.size(); i++) cond = Math.min(cond, this.spare(path.get(i - 1), path.get(i)));
            if (cond <= 0) return 0;
            int got = storage.receiveEnergy(Math.min(cond, amount), simulate);
            if (got > 0 && !simulate) {
                for (int i = 1; i < path.size(); i++) this.slot(path.get(i - 1), path.get(i))[0] -= got;
                TileEntity te = to.getWorld().getTileEntity(to.supportPos());
                if (te != null) te.markDirty();
            }
            return got;
        }

        private int spare(ConnectorTE a, ConnectorTE b) { return this.slot(a, b)[0]; }

        private int[] slot(ConnectorTE a, ConnectorTE b) {
            Edge key = new Edge(a.getPos(), b.getPos());
            int[] s = this.budget.get(key);
            if (s == null) {
                WireType w = a.connections.get(b.getPos());
                s = new int[]{w == null ? 0 : w.conductivity()};
                this.budget.put(key, s);
            }
            return s;
        }

        /** NetworkPathManager#findPath: breadth first, maxPathfindingDepth hops; only the shortest route counts */
        @Nullable
        private List<ConnectorTE> path(ConnectorTE a, ConnectorTE b) {
            long key = a.getPos().toLong() * 31 + b.getPos().toLong();
            if (this.paths.containsKey(key)) return this.paths.get(key);
            Map<ConnectorTE, ConnectorTE> parent = new HashMap<>();
            Map<ConnectorTE, Integer> depth = new HashMap<>();
            Map<BlockPos, ConnectorTE> byPos = new HashMap<>();
            for (ConnectorTE c : this.nodes) byPos.put(c.getPos(), c);
            ArrayDeque<ConnectorTE> queue = new ArrayDeque<>();
            queue.add(a);
            depth.put(a, 0);
            List<ConnectorTE> found = null;
            while (!queue.isEmpty()) {
                ConnectorTE c = queue.poll();
                if (c == b) {
                    found = new ArrayList<>();
                    for (ConnectorTE x = b; x != null; x = parent.get(x)) found.add(x);
                    Collections.reverse(found);
                    break;
                }
                int d = depth.get(c);
                if (d >= NAConfig.maxPathfindingDepth) continue;
                for (BlockPos p : c.connections.keySet()) {
                    ConnectorTE n = byPos.get(p);
                    if (n != null && !depth.containsKey(n)) {
                        depth.put(n, d + 1);
                        parent.put(n, c);
                        queue.add(n);
                    }
                }
            }
            if (found != null && found.size() < 2) found = null;
            this.paths.put(key, found);
            return found;
        }
    }

    private static final class Edge {
        final long a, b;

        Edge(BlockPos x, BlockPos y) {
            long p = x.toLong(), q = y.toLong();
            this.a = Math.min(p, q);
            this.b = Math.max(p, q);
        }

        @Override
        public boolean equals(Object o) { return o instanceof Edge && ((Edge) o).a == this.a && ((Edge) o).b == this.b; }

        @Override
        public int hashCode() { return Long.hashCode(this.a) * 31 + Long.hashCode(this.b); }
    }

    // ------------------------------------------------------------------------------------------------ wire item
    public static class WireItem extends Item {
        public final WireType type;

        public WireItem(WireType type) { this.type = type; }

        @Nullable
        public static BlockPos bound(ItemStack stack) {
            return stack.hasTagCompound() && stack.getTagCompound().hasKey("BoundTo") ? BlockPos.fromLong(stack.getTagCompound().getLong("BoundTo")) : null;
        }

        private static void unbind(ItemStack stack) {
            if (stack.hasTagCompound()) {
                stack.getTagCompound().removeTag("BoundTo");
                if (stack.getTagCompound().hasNoTags()) stack.setTagCompound(null);
            }
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
            ItemStack stack = player.getHeldItem(hand);
            if (bound(stack) != null && player.isSneaking()) {
                unbind(stack);
                player.playSound(SoundEvents.ENTITY_LEASHKNOT_BREAK, 1F, 1F);
                if (!world.isRemote) player.sendStatusMessage(new TextComponentTranslation("create.newage.wire.unbound"), true);
                return new ActionResult<>(EnumActionResult.SUCCESS, stack);
            }
            return new ActionResult<>(EnumActionResult.PASS, stack);
        }

        @Override
        public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
            if (!selected || world.isRemote) return;
            BlockPos b = bound(stack);
            if (b == null) return;
            int max = NAConfig.maxWireLength;
            if (world.isBlockLoaded(b) && !(world.getTileEntity(b) instanceof ConnectorTE)) unbind(stack);
            else if (entity.getDistanceSq(b) > max * max * 3) {
                unbind(stack);
                world.playSound(null, entity.posX, entity.posY, entity.posZ, SoundEvents.ENTITY_LEASHKNOT_BREAK, SoundCategory.PLAYERS, 1F, 1F);
                if (entity instanceof EntityPlayer)
                    ((EntityPlayer) entity).sendStatusMessage(new TextComponentTranslation("create.newage.wire.too_far", max), true);
            }
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity clicked = world.getTileEntity(pos);
            if (!(clicked instanceof ConnectorTE)) return EnumActionResult.PASS;
            if (world.isRemote) return EnumActionResult.SUCCESS;
            ItemStack stack = player.getHeldItem(hand);
            BlockPos b = bound(stack);
            if (b == null) {
                if (!stack.hasTagCompound()) stack.setTagCompound(new NBTTagCompound());
                stack.getTagCompound().setLong("BoundTo", pos.toLong());
                world.playSound(null, pos, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.PLAYERS, 1F, 1F);
                return EnumActionResult.SUCCESS;
            }
            int max = NAConfig.maxWireLength;
            ConnectorTE c = (ConnectorTE) clicked;
            if (b.equals(pos)) {
                unbind(stack);
                player.sendStatusMessage(new TextComponentTranslation("create.newage.wire.self_connect"), true);
                return EnumActionResult.FAIL;
            }
            if (pos.distanceSq(b) > max * max) {
                player.sendStatusMessage(new TextComponentTranslation("create.newage.wire.too_far", max), true);
                return EnumActionResult.FAIL;
            }
            if (c.isConnected(b)) {
                unbind(stack);
                player.sendStatusMessage(new TextComponentTranslation("create.newage.wire.already_connected"), true);
                return EnumActionResult.FAIL;
            }
            TileEntity other = world.getTileEntity(b);
            if (!(other instanceof ConnectorTE)) { unbind(stack); return EnumActionResult.FAIL; }
            unbind(stack);
            ((ConnectorTE) other).connect(c, this.type);
            if (!player.capabilities.isCreativeMode) stack.shrink(1);
            world.playSound(null, pos, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.PLAYERS, 1F, 1F);
            player.sendStatusMessage(new TextComponentTranslation("create.newage.wire.connected"), true);
            return EnumActionResult.SUCCESS;
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(TextFormatting.GRAY + NAInit.tr("create.newage.transfers"));
            tooltip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_per_tick", String.format("%,d", this.type.conductivity())));
        }

        @Override
        public boolean hasEffect(ItemStack stack) { return bound(stack) != null; }
    }
}
