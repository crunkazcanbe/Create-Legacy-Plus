package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.util.ShipSpace;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clockwork's Delivery Cannon + Delivery Chute (content/logistics/solid/delivery, Apache-2.0): the cannon pulls
 * items from the inventory behind it and shoots each stack to the nearest free chute (within 100 blocks, measured
 * from where ships really are) that has the same frequency item; the chute puts it into the inventory under it
 * (or drops it). Wrench the cannon: nearest / round robin. A gunpowder in the cannon's slot speeds the shots up.
 * Frequency: right-click the cannon / chute with any item (sneak + empty hand clears it).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwDelivery {
    private CwDelivery() { }

    static final double RANGE = 100;
    /** world -> chute positions (loaded chutes register themselves) */
    static final Map<World, Set<BlockPos>> CHUTES = new java.util.WeakHashMap<>();

    static Set<BlockPos> chutes(World w) {
        synchronized (CHUTES) { return CHUTES.computeIfAbsent(w, k -> ConcurrentHashMap.newKeySet()); }
    }

    /** where a block really is (a ship's blocks sit far away in its shipyard) */
    static Vec3d realPos(World w, BlockPos p) {
        if (ShipSpace.hooks != null) {
            Vec3d v = ShipSpace.hooks.toWorld(w, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            if (v != null) return v;
        }
        return new Vec3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
    }

    static boolean freqMatch(ItemStack a, ItemStack b) {
        return a.isEmpty() ? b.isEmpty() : !b.isEmpty() && a.getItem() == b.getItem() && a.getMetadata() == b.getMetadata();
    }

    // ================================================================== blocks
    public static class DeliveryBlock extends Block implements ITileEntityProvider {
        final boolean cannon;

        public DeliveryBlock(boolean cannon) {
            super(Material.IRON, MapColor.IRON);
            this.cannon = cannon;
            this.setHardness(2.5F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(CwGasBlocks.HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, CwGasBlocks.HFACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(CwGasBlocks.HFACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(CwGasBlocks.HFACING, EnumFacing.getHorizontal(m)); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(CwGasBlocks.HFACING, placer.getHorizontalFacing().getOpposite());
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return this.cannon ? new CannonTE() : new ChuteTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof DeliveryTE)) return false;
            DeliveryTE d = (DeliveryTE) te;
            ItemStack held = player.getHeldItem(hand);
            if (world.isRemote) return true;
            if (this.cannon && CwGasBlocks.wrench(held)) {
                ((CannonTE) d).roundRobin = !((CannonTE) d).roundRobin;
                d.sync();
                AeroBlocks.say(player, ((CannonTE) d).roundRobin ? "create.clockwork.cannon_round_robin" : "create.clockwork.cannon_nearest");
                return true;
            }
            if (this.cannon && held.getItem() == Items.GUNPOWDER && !player.isSneaking()) {
                ((CannonTE) d).gunpowder += 200;
                if (!player.capabilities.isCreativeMode) held.shrink(1);
                AeroBlocks.say(player, "create.clockwork.cannon_gunpowder");
                return true;
            }
            if (held.isEmpty()) {
                if (player.isSneaking()) d.freq = ItemStack.EMPTY;
                d.sync();
                AeroBlocks.say(player, this.cannon ? "create.clockwork.cannon_status" : "create.clockwork.chute_status",
                        d.freq.isEmpty() ? "-" : d.freq.getDisplayName(), this.cannon ? ((CannonTE) d).lastTarget : "");
                return true;
            }
            d.freq = held.copy();
            d.freq.setCount(1);
            d.sync();
            AeroBlocks.say(player, "create.clockwork.delivery_freq", d.freq.getDisplayName());
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof CannonTE) {
                CannonTE c = (CannonTE) te;
                for (ItemStack s : new ItemStack[]{c.loaded, c.flying})
                    if (!s.isEmpty()) world.spawnEntity(new EntityItem(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, s));
            }
            chutes(world).remove(pos);
            super.breakBlock(world, pos, state);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }
    }

    // ================================================================== tiles
    public abstract static class DeliveryTE extends LPTileBase implements ITickable {
        ItemStack freq = ItemStack.EMPTY;

        @Override
        protected void save(NBTTagCompound t) { t.setTag("Freq", this.freq.writeToNBT(new NBTTagCompound())); }

        @Override
        protected void load(NBTTagCompound t) { this.freq = new ItemStack(t.getCompoundTag("Freq")); }
    }

    public static class ChuteTE extends DeliveryTE {
        boolean busy;

        @Override
        public void update() {
            if (!this.world.isRemote && (this.world.getTotalWorldTime() & 31) == 0) chutes(this.world).add(this.pos);
        }

        @Override
        public void onLoad() { if (!this.world.isRemote) chutes(this.world).add(this.pos); }

        @Override
        public void invalidate() {
            super.invalidate();
            if (this.world != null && !this.world.isRemote) chutes(this.world).remove(this.pos);
        }

        @Nullable
        IItemHandler below() {
            TileEntity te = this.world.getTileEntity(this.pos.down());
            return te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP)
                    ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP) : null;
        }

        /** take what fits; the rest is dropped on the chute when it is not a simulation */
        boolean receive(ItemStack stack, boolean simulate) {
            IItemHandler h = this.below();
            if (simulate) return h == null || ItemHandlerHelper.insertItemStacked(h, stack.copy(), true).getCount() < stack.getCount();
            ItemStack rest = h == null ? stack : ItemHandlerHelper.insertItemStacked(h, stack, false);
            if (!rest.isEmpty()) this.world.spawnEntity(new EntityItem(this.world, this.pos.getX() + 0.5, this.pos.getY() + 1.1, this.pos.getZ() + 0.5, rest));
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.BLOCKS, 0.6F, 0.8F);
            return true;
        }
    }

    public static class CannonTE extends DeliveryTE {
        ItemStack loaded = ItemStack.EMPTY, flying = ItemStack.EMPTY;
        @Nullable
        BlockPos target;
        /** client-side flight: from the barrel to the target's real position */
        public Vec3d from = Vec3d.ZERO, to = Vec3d.ZERO;
        public int flightTicks, flightAge;
        public ItemStack shown = ItemStack.EMPTY;
        int cooldown, gunpowder;
        boolean roundRobin;
        final List<BlockPos> visited = new ArrayList<>();
        String lastTarget = "-";

        @Override
        public void update() {
            if (this.world.isRemote) { if (this.flightTicks > 0 && this.flightAge < this.flightTicks) this.flightAge++; return; }
            if (this.gunpowder > 0) this.gunpowder--;
            if (!this.flying.isEmpty()) {
                if (++this.flightAge < this.flightTicks) return;
                TileEntity te = this.target == null ? null : this.world.getTileEntity(this.target);
                if (te instanceof ChuteTE) { ((ChuteTE) te).receive(this.flying, false); ((ChuteTE) te).busy = false; }
                else this.world.spawnEntity(new EntityItem(this.world, this.to.x, this.to.y + 0.5, this.to.z, this.flying));
                this.flying = ItemStack.EMPTY;
                this.target = null;
                this.flightTicks = 0;
                this.sync();
                return;
            }
            if (this.cooldown > 0) { this.cooldown--; return; }
            if (this.loaded.isEmpty()) { this.pull(); if (this.loaded.isEmpty()) return; }
            this.fire();
        }

        EnumFacing facing() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof DeliveryBlock ? s.getValue(CwGasBlocks.HFACING) : EnumFacing.NORTH;
        }

        /** a stack (up to 16) from the inventory behind the cannon */
        void pull() {
            EnumFacing back = this.facing().getOpposite();
            TileEntity te = this.world.getTileEntity(this.pos.offset(back));
            if (te == null || !te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, back.getOpposite())) return;
            IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, back.getOpposite());
            if (h == null) return;
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack s = h.extractItem(i, 16, false);
                if (!s.isEmpty()) { this.loaded = s; this.markDirty(); return; }
            }
        }

        void fire() {
            Vec3d me = realPos(this.world, this.pos);
            List<BlockPos> found = new ArrayList<>();
            for (BlockPos p : chutes(this.world)) {
                if (!this.world.isBlockLoaded(p)) continue;
                TileEntity te = this.world.getTileEntity(p);
                if (!(te instanceof ChuteTE) || !freqMatch(this.freq, ((ChuteTE) te).freq) || ((ChuteTE) te).busy) continue;
                if (realPos(this.world, p).distanceTo(me) > RANGE || p.equals(this.pos)) continue;
                found.add(p);
            }
            found.sort((a, b) -> Double.compare(realPos(this.world, a).distanceTo(me), realPos(this.world, b).distanceTo(me)));
            BlockPos pick = null;
            for (BlockPos p : found) {
                if (this.roundRobin && this.visited.contains(p)) continue;
                if (((ChuteTE) this.world.getTileEntity(p)).receive(this.loaded, true)) { pick = p; break; }
            }
            if (pick == null) { if (!this.visited.isEmpty()) this.visited.clear(); this.cooldown = 20; return; }
            if (this.roundRobin) this.visited.add(pick);
            ChuteTE chute = (ChuteTE) this.world.getTileEntity(pick);
            chute.busy = true;
            Vec3d to = realPos(this.world, pick).addVector(0, 0.6, 0);
            double dist = to.distanceTo(me);
            this.target = pick;
            this.flying = this.loaded;
            this.loaded = ItemStack.EMPTY;
            this.from = me.addVector(0, 0.4, 0);
            this.to = to;
            this.flightTicks = Math.max(4, (int) Math.ceil(dist / (this.gunpowder > 0 ? 3.0 : 1.2)));
            this.flightAge = 0;
            this.cooldown = this.gunpowder > 0 ? 4 : 10;
            this.lastTarget = pick.getX() + " " + pick.getY() + " " + pick.getZ();
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 0.35F, 1.7F);
            if (this.world instanceof net.minecraft.world.WorldServer)
                ((net.minecraft.world.WorldServer) this.world).spawnParticle(EnumParticleTypes.SMOKE_LARGE, this.pos.getX() + 0.5, this.pos.getY() + 1.0, this.pos.getZ() + 0.5, 6, 0.1, 0.1, 0.1, 0.02);
            this.sync();
        }

        @Override
        protected void save(NBTTagCompound t) {
            super.save(t);
            t.setTag("Loaded", this.loaded.writeToNBT(new NBTTagCompound()));
            t.setTag("Flying", this.flying.writeToNBT(new NBTTagCompound()));
            t.setBoolean("RoundRobin", this.roundRobin);
            t.setInteger("Gunpowder", this.gunpowder);
            if (this.target != null) t.setLong("Target", this.target.toLong());
            t.setInteger("FlightTicks", this.flightTicks);
            t.setInteger("FlightAge", this.flightAge);
            for (String k : new String[]{"from", "to"}) {
                Vec3d v = k.equals("from") ? this.from : this.to;
                t.setDouble(k + "X", v.x); t.setDouble(k + "Y", v.y); t.setDouble(k + "Z", v.z);
            }
        }

        @Override
        protected void load(NBTTagCompound t) {
            super.load(t);
            this.loaded = new ItemStack(t.getCompoundTag("Loaded"));
            this.flying = new ItemStack(t.getCompoundTag("Flying"));
            this.shown = this.flying;
            this.roundRobin = t.getBoolean("RoundRobin");
            this.gunpowder = t.getInteger("Gunpowder");
            this.target = t.hasKey("Target") ? BlockPos.fromLong(t.getLong("Target")) : null;
            this.flightTicks = t.getInteger("FlightTicks");
            this.flightAge = t.getInteger("FlightAge");
            this.from = new Vec3d(t.getDouble("fromX"), t.getDouble("fromY"), t.getDouble("fromZ"));
            this.to = new Vec3d(t.getDouble("toX"), t.getDouble("toY"), t.getDouble("toZ"));
        }

        @Override
        @SideOnly(Side.CLIENT)
        public double getMaxRenderDistanceSquared() { return 160 * 160; }

        @Override
        @SideOnly(Side.CLIENT)
        public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }
    }
}
