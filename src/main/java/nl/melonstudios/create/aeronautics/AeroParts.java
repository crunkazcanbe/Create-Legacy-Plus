package nl.melonstudios.create.aeronautics;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockBlazeBurner;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.actor.BlockBearing;
import nl.melonstudios.create.block.actor.BlockBearingBase;
import nl.melonstudios.create.entity.EntityContraptionBearing;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.IDisplaySource;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.actor.TileEntityBearing;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Aeronautics port, phase 2b: Propeller Bearing + Gyroscopic Propeller Bearing, Steam Vent, Rope Winch + Rope
 * Connector, Altitude / Velocity / Tilt sensors, Wheel Mount (Offroad) and the Physics Staff. Behaviour after Create
 * Aeronautics / Simulated / Offroad (code MIT, Simulated Team); every push goes through {@link AeroForces}.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AeroParts {
    private AeroParts() { }

    @Nullable
    static Vector3d world(World w, BlockPos pos, double ox, double oy, double oz) {
        Vector3d v = new Vector3d(pos.getX() + ox, pos.getY() + oy, pos.getZ() + oz);
        PhysicsObject ship = AeroContent.ship(w, pos);
        if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return v;
    }

    // ================================================================== Propeller Bearing / Gyroscopic Propeller Bearing
    /**
     * A mechanical bearing that turns its sails into a propeller: thrust = sails x RPM x Cfg.bearingThrustPerSailRpm
     * toward its back (reversed by spinning the other way). The gyroscopic one keeps its thrust pointing straight up
     * in the world when it faces up / down (its rotor self-levels) and pulls the deck level, more the faster it spins.
     */
    public static class PropellerBearing extends BlockBearing {
        final boolean gyro;

        public PropellerBearing(boolean gyro) {
            this.gyro = gyro;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new PropBearingTE(); }
    }

    public static class PropBearingTE extends TileEntityBearing implements AeroForces.Source {
        volatile int sails;
        volatile EnumFacing face = EnumFacing.UP;
        volatile boolean gyro;

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.world.getTotalWorldTime() % 10 != 0) return;
            IBlockState s = this.getState();
            if (s.getBlock() instanceof PropellerBearing) {
                this.face = s.getValue(BlockBearingBase.FACING);
                this.gyro = ((PropellerBearing) s.getBlock()).gyro;
            }
            EntityContraptionBearing c = this.attachedContraptionEntity;
            int n = 0;
            if (c != null && c.contraption != null) {
                for (IBlockState b : c.contraption.blocks.values()) if (BlockDictionary.isBlockTagged(b, "create:sail")) n++;
            } else n = this.sailsInFront();
            this.sails = n;
        }

        /**
         * Create's bearing contraption does not assemble inside a Valkyrien Skies shipyard (yet), so on a ship the sails
         * stay blocks: count the sails joined to the bearing's front instead (they push, they just don't turn).
         */
        private int sailsInFront() {
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            java.util.Set<BlockPos> seen = new java.util.HashSet<>();
            BlockPos start = this.pos.offset(this.face);
            todo.add(start);
            seen.add(start);
            int n = 0;
            while (!todo.isEmpty() && n < 256) {
                BlockPos b = todo.poll();
                if (!BlockDictionary.isBlockTagged(this.world.getBlockState(b), "create:sail")) continue;
                n++;
                for (EnumFacing d : EnumFacing.VALUES) {
                    BlockPos o = b.offset(d);
                    if (!o.equals(this.pos) && seen.add(o)) todo.add(o);
                }
            }
            return n;
        }

        @Override
        public void physics(AeroForces.Phys p) {
            float speed = this.getSpeed();
            EnumFacing f = this.face;
            Vector3d at = new Vector3d(this.pos.getX() + 0.5 + f.getFrontOffsetX(), this.pos.getY() + 0.5 + f.getFrontOffsetY(), this.pos.getZ() + 0.5 + f.getFrontOffsetZ());
            if (this.gyro && speed != 0) p.level(Math.min(1, Math.abs(speed) / 64.0) * AeroContent.Cfg.gyroLevelStrength);
            if (this.sails == 0 || speed == 0) return;
            double n = this.sails * speed * AeroContent.Cfg.bearingThrustPerSailRpm * p.throttle();
            Vector3d d = new Vector3d(-f.getFrontOffsetX(), -f.getFrontOffsetY(), -f.getFrontOffsetZ()).mul(n);
            if (this.gyro && f.getAxis() == EnumFacing.Axis.Y) p.push(at, d);     // self-levelled rotor: world vertical
            else p.pushLocal(at, d);
        }
    }

    // ================================================================== Steam Vent
    /**
     * Steam: water in (pipes or a bucket), heat behind it (a lit Hot Air Burner, a heated Blaze Burner, fire, lava or
     * magma). Facing up under an envelope it fills the balloon with steam (Cfg.steamLiftFactor x hot-air lift);
     * otherwise it is a steam jet that pushes the ship away from where it points (Cfg.steamVentThrust).
     * Output like the burner: click / redstone / helm Space-X.
     */
    public static class SteamVent extends AeroBlocks.HotAirBurner {
        public SteamVent() {
            this.setDefaultState(this.blockState.getBaseState().withProperty(AeroBlocks.LIT, false).withProperty(BlockBearingBase.FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AeroBlocks.LIT, BlockBearingBase.FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockBearingBase.FACING).getIndex() | (s.getValue(AeroBlocks.LIT) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(BlockBearingBase.FACING, EnumFacing.VALUES[(meta & 7) % 6]).withProperty(AeroBlocks.LIT, (meta & 8) != 0);
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(BlockBearingBase.FACING, side);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new VentTE(); }
    }

    public static class VentTE extends AeroBlocks.BurnerTE implements AeroForces.Source {
        final FluidTank tank = new FluidTank(FluidRegistry.WATER, 0, 4000) {
            @Override
            public boolean canFillFluidType(FluidStack fluid) { return fluid != null && fluid.getFluid() == FluidRegistry.WATER; }
        };
        /** newtons of jet thrust (when not filling a balloon); read by the physics thread */
        volatile double jet;
        private float used;

        EnumFacing facing() {
            IBlockState s = this.world.getBlockState(this.pos);
            return s.getBlock() instanceof SteamVent ? s.getValue(BlockBearingBase.FACING) : EnumFacing.UP;
        }

        @Override
        double gasFactor() { return AeroContent.Cfg.steamLiftFactor; }

        @Override
        boolean canRun() { return this.tank.getFluidAmount() > 0 && this.heated(); }

        @Override
        void consume(double out) {
            this.used += (float) (out * AeroContent.Cfg.steamWaterPerTick);
            int mb = (int) this.used;
            if (mb > 0) { this.used -= mb; this.tank.drain(mb, true); }
        }

        boolean heated() {
            BlockPos b = this.pos.offset(this.facing().getOpposite());
            IBlockState s = this.world.getBlockState(b);
            Block k = s.getBlock();
            if (k instanceof AeroBlocks.HotAirBurner) return s.getValue(AeroBlocks.LIT);
            if (k instanceof BlockBlazeBurner) {
                BlockBlazeBurner.Variant v = s.getValue(BlockBlazeBurner.VARIANT);
                return v == BlockBlazeBurner.Variant.HEATED || v == BlockBlazeBurner.Variant.SUPERHEATED;
            }
            return k == Blocks.FIRE || k == Blocks.LAVA || k == Blocks.FLOWING_LAVA || k == Blocks.MAGMA;
        }

        @Override
        BlockPos balloonStart() { return this.pos.offset(this.facing()); }

        @Override
        void scan() {
            if (this.facing() == EnumFacing.UP) super.scan();
            else { this.volume = 0; this.centre = null; }
        }

        @Override
        public void update() {
            super.update();
            if (!this.world.isRemote) this.jet = this.volume == 0 ? this.heat * AeroContent.Cfg.steamVentThrust : 0;
        }

        @Override
        public void physics(AeroForces.Phys p) {
            double j = this.jet;
            if (j <= 0) return;
            EnumFacing f = this.facing();
            p.pushLocal(new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5),
                    new Vector3d(-f.getFrontOffsetX(), -f.getFrontOffsetY(), -f.getFrontOffsetZ()).mul(j));
        }

        @Override
        void effects() {
            EnumFacing f = this.facing();
            java.util.Random r = this.world.rand;
            double s = 0.25 + this.heat * 0.35;
            for (int i = 0; i < 2; i++) {
                double x = this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.6 + (r.nextDouble() - 0.5) * 0.3;
                double y = this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.6 + (r.nextDouble() - 0.5) * 0.3;
                double z = this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.6 + (r.nextDouble() - 0.5) * 0.3;
                this.world.spawnParticle(EnumParticleTypes.CLOUD, x, y, z, f.getFrontOffsetX() * s, f.getFrontOffsetY() * s, f.getFrontOffsetZ() * s);
            }
            if (r.nextInt(40) == 0) this.world.playSound(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.3F, 1.6F, false);
        }

        @Override
        boolean accepts(ItemStack s) { return s.getItem() == Items.WATER_BUCKET; }

        @Override
        ItemStack useItem(ItemStack s, @Nullable EntityPlayer p) {
            if (s.getItem() != Items.WATER_BUCKET || this.tank.fill(new FluidStack(FluidRegistry.WATER, 1000), false) < 1000) return s;
            this.tank.fill(new FluidStack(FluidRegistry.WATER, 1000), true);
            this.world.playSound(null, this.pos, SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 0.6F, 1.0F);
            return new ItemStack(Items.BUCKET);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }

        @Override
        String heatName() { return this.heated() ? "hot" : "cold (no heat behind it)"; }

        @Override
        void status(EntityPlayer p) {
            AeroBlocks.say(p, "create.aeronautics.vent_status", this.output(), this.heatName(), this.tank.getFluidAmount(),
                    this.volume > 0 ? this.volume + " balloon blocks" : Math.round(this.jet / 1000) + " kN jet");
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing f) {
            return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY || super.hasCapability(cap, f);
        }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing f) {
            return cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? (T) this.tank : super.getCapability(cap, f);
        }

        @Override
        protected void save(NBTTagCompound tag) { super.save(tag); tag.setInteger("Water", this.tank.getFluidAmount()); }

        @Override
        protected void load(NBTTagCompound tag) {
            super.load(tag);
            int w = tag.getInteger("Water");
            this.tank.setFluid(w > 0 ? new FluidStack(FluidRegistry.WATER, w) : null);
        }
    }

    // ================================================================== Rope Winch + Rope Connector
    /** NBT key on a lead that is "holding" the free end of a winch's rope */
    static final String ROPE_TAG = "CreateRopeWinch";

    /**
     * Both rope ends carry the rope's id, not each other's position: assembling or landing either ship moves its
     * blocks (new positions), the id survives the copy. Each side (client / server) keeps its own live ends.
     */
    @SuppressWarnings("unchecked")
    static final Map<UUID, WinchTE>[] WINCHES = new Map[]{new ConcurrentHashMap<>(), new ConcurrentHashMap<>()};
    @SuppressWarnings("unchecked")
    static final Map<UUID, ConnectorTE>[] CONNECTORS = new Map[]{new ConcurrentHashMap<>(), new ConcurrentHashMap<>()};

    @Nullable
    static <T extends TileEntity> T live(Map<UUID, T>[] map, World w, @Nullable UUID id) {
        if (id == null) return null;
        T t = map[w.isRemote ? 1 : 0].get(id);
        return t == null || t.isInvalid() || t.getWorld() != w ? null : t;
    }

    /**
     * Rope Winch: a drum on a shaft (axis = its facing's axis). Right-click it with a Lead to take the rope's end,
     * then right-click a Rope Connector (on another ship, or on the ground) to tie it. Turning the drum one way reels
     * in, the other way pays out (|RPM| / 256 x 2 blocks a second). Sneak + empty hand cuts the rope.
     */
    public static class Winch extends BlockKineticHorizontalBase implements ITileEntityProvider {
        public Winch() {
            super(Material.WOOD, MapColor.WOOD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.WOOD);
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            return side.getAxis() == state.getValue(FACING).getAxis();
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().rotateY());
        }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new WinchTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            ItemStack held = player.getHeldItem(hand);
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof WinchTE)) return false;
            WinchTE w = (WinchTE) te;
            if (held.getItem() == Items.LEAD) {
                if (!world.isRemote) {
                    if (w.rope == null) { w.rope = UUID.randomUUID(); w.sync(); }
                    NBTTagCompound tag = new NBTTagCompound();
                    tag.setUniqueId("Rope", w.rope);
                    held.setTagInfo(ROPE_TAG, tag);
                    AeroBlocks.say(player, "create.aeronautics.rope_taken");
                }
                return true;
            }
            if (!held.isEmpty()) return false;
            if (!world.isRemote) {
                if (player.isSneaking() && w.rope != null) { w.cut(); AeroBlocks.say(player, "create.aeronautics.rope_cut"); }
                else {
                    w.mode = (w.mode + 1) % 3;
                    w.sync();
                    AeroBlocks.say(player, "create.aeronautics.winch_mode", new net.minecraft.util.text.TextComponentTranslation("create.aeronautics.winch_mode_" + w.mode),
                            w.connector() == null ? "-" : String.format("%.1f", w.length));
                }
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            // a real break (not VS moving the block into / out of a ship) cuts the rope
            if (te instanceof WinchTE && ((WinchTE) te).rope != null && !world.isRemote && AeroContent.ship(world, pos) == null && !te.isInvalid())
                ((WinchTE) te).forget();
            super.breakBlock(world, pos, state);
        }
    }

    public static class WinchTE extends TileEntityKinetic implements AeroForces.Source {
        @Nullable
        volatile UUID rope;
        volatile double length = 4;
        /** who drives the drum: 0 = the shaft (direction = reel in / pay out), 1 = redstone (signal x 4 = rope length,
         * 0 = hold), 2 = the helm (Space reels in, X pays out); 1 and 2 still need the shaft turning (either way) */
        int mode;

        Vector3d attach() { return new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.1, this.pos.getZ() + 0.5); }

        @Nullable
        ConnectorTE connector() { return live(CONNECTORS, this.world, this.rope); }

        /** tie to a connector (server) */
        void tie(ConnectorTE c) {
            Vector3d a = world(this.world, this.pos, 0.5, 0.1, 0.5), b = world(this.world, c.getPos(), 0.5, 0.5, 0.5);
            this.length = MathHelper.clamp(a.distance(b), 1, AeroContent.Cfg.ropeMaxLength);
            c.rope = this.rope;
            c.sync();
            this.sync();
        }

        void cut() {
            ConnectorTE c = this.connector();
            if (c != null) { c.rope = null; c.sync(); }
            this.forget();
        }

        void forget() {
            if (this.rope != null) WINCHES[this.world.isRemote ? 1 : 0].remove(this.rope, this);
            this.rope = null;
            this.sync();
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.isVirtual() || this.rope == null) return;
            WINCHES[this.world.isRemote ? 1 : 0].put(this.rope, this);
            float speed = this.getSpeed();
            if (speed != 0 && this.connector() != null) {
                double step = Math.abs(speed) / 256.0 * 0.1;
                double change = 0;
                if (this.mode == 0) change = -speed / 256.0 * 0.1;
                else if (this.mode == 1 && !this.world.isRemote) {
                    int sig = this.world.isBlockIndirectlyGettingPowered(this.pos);
                    if (sig > 0) change = MathHelper.clamp(sig * AeroContent.Cfg.winchBlocksPerSignal - this.length, -step, step);
                } else if (this.mode == 2 && !this.world.isRemote) {
                    int keys = AeroContent.helmKeys(AeroContent.ship(this.world, this.pos), this.world.getTotalWorldTime());
                    if (keys > 0) change = (keys & AeroContent.UP) != 0 ? -step : (keys & AeroContent.DOWN) != 0 ? step : 0;
                }
                this.length = MathHelper.clamp(this.length + change, 1, AeroContent.Cfg.ropeMaxLength);
            }
            if (!this.world.isRemote && this.world.getTotalWorldTime() % 10 == 0 && Math.abs(this.length - this.sentLength) > 0.05) {
                this.sentLength = this.length;
                this.sync();
            }
        }

        private double sentLength;

        @Override
        public void physics(AeroForces.Phys p) {
            ConnectorTE c = this.connector();
            if (c == null) return;
            BlockPos t = c.getPos();
            Vector3d f = AeroForces.ropeForce(p, this.attach(), new Vector3d(t.getX() + 0.5, t.getY() + 0.5, t.getZ() + 0.5), c.ship, this.length);
            if (f != null) p.push(this.attach(), f);
        }

        @Nullable
        volatile PhysicsObject ship;

        @Override
        public void tickLazy() {
            super.tickLazy();
            if (this.world != null) this.ship = AeroContent.ship(this.world, this.pos);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.rope != null) tag.setUniqueId("Rope", this.rope);
            tag.setDouble("RopeLength", this.length);
            tag.setInteger("WinchMode", this.mode);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.rope = tag.hasUniqueId("Rope") ? tag.getUniqueId("Rope") : null;
            this.length = tag.hasKey("RopeLength") ? tag.getDouble("RopeLength") : 4;
            this.mode = tag.getInteger("WinchMode");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeBoolean(this.rope != null);
            if (this.rope != null) { buf.writeLong(this.rope.getMostSignificantBits()); buf.writeLong(this.rope.getLeastSignificantBits()); }
            buf.writeDouble(this.length);
            buf.writeByte(this.mode);
        }

        @Override
        public void readPacket(ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.rope = buf.readBoolean() ? new UUID(buf.readLong(), buf.readLong()) : null;
            this.length = buf.readDouble();
            this.mode = buf.readByte();
        }
    }

    /** the other end of a rope: an eyelet to tie a winch's rope to (on a load, another ship or the ground) */
    public static class RopeConnector extends Block implements ITileEntityProvider {
        private static final AxisAlignedBB BOX = new AxisAlignedBB(4 / 16.0, 0, 4 / 16.0, 12 / 16.0, 10 / 16.0, 12 / 16.0);

        public RopeConnector() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(1.5F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.CENTER : BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ConnectorTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            ItemStack held = player.getHeldItem(hand);
            if (held.getItem() != Items.LEAD || held.getTagCompound() == null || !held.getTagCompound().hasKey(ROPE_TAG)) return false;
            if (world.isRemote) return true;
            UUID id = held.getTagCompound().getCompoundTag(ROPE_TAG).getUniqueId("Rope");
            WinchTE w = live(WINCHES, world, id);
            TileEntity c = world.getTileEntity(pos);
            if (w == null || !(c instanceof ConnectorTE)) { AeroBlocks.say(player, "create.aeronautics.rope_lost"); return true; }
            ConnectorTE old = w.connector();
            if (old != null && old != c) { old.rope = null; old.sync(); }
            w.tie((ConnectorTE) c);
            held.getTagCompound().removeTag(ROPE_TAG);
            if (!player.capabilities.isCreativeMode) held.shrink(1);
            AeroBlocks.say(player, "create.aeronautics.rope_tied", String.format("%.1f", w.length));
            return true;
        }
    }

    public static class ConnectorTE extends LPTileBase implements ITickable, AeroForces.Source {
        @Nullable
        volatile UUID rope;
        @Nullable
        volatile PhysicsObject ship;

        @Override
        public void update() {
            if (this.rope == null) return;
            CONNECTORS[this.world.isRemote ? 1 : 0].put(this.rope, this);
            if (this.world.getTotalWorldTime() % 10 == 0) this.ship = AeroContent.ship(this.world, this.pos);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            WinchTE w = live(WINCHES, this.world, this.rope);
            if (w == null) return;
            Vector3d me = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
            Vector3d f = AeroForces.ropeForce(p, me, w.attach(), w.ship, w.length);
            if (f != null) p.push(me, f);
        }

        @Override
        protected void save(NBTTagCompound tag) { if (this.rope != null) tag.setUniqueId("Rope", this.rope); }

        @Override
        protected void load(NBTTagCompound tag) { this.rope = tag.hasUniqueId("Rope") ? tag.getUniqueId("Rope") : null; }
    }

    // ================================================================== Sensors
    public enum SensorKind { ALTITUDE, VELOCITY, TILT, PILOT, NAVIGATION, OPTICAL, GIMBAL }

    /** what a Pilot Link answers to (Simulated's directional / modulating linked receivers, keyed to our helm) */
    static final String[] PILOT_KEYS = {"forward", "back", "left", "right", "up", "down", "boost", "throttle"};
    static final int[] PILOT_BITS = {AeroContent.FORWARD, AeroContent.BACK, AeroContent.LEFT, AeroContent.RIGHT, AeroContent.UP, AeroContent.DOWN, AeroContent.SPRINT, 0};

    /**
     * Redstone out from the ship's state, for lamps, gearshifts, smart propellers and Display Links. Works on the ground
     * too (no ship = still / level). Slab-shaped, no facing: the per-side ones read the ship's own directions.
     * - altitude: one level per Cfg.altitudePerLevel blocks above sea level; velocity: 15 at Cfg.velocityForMax m/s;
     *   tilt: one level per 3 degrees off level
     * - gimbal: each side gives how far that side of the ship dips (one level per 3 degrees)
     * - optical: looks straight down, 15 when touching the ground, one level less per block (landing aid)
     * - pilot link: the helm's keys as redstone (click to pick forward / back / left / right / Space / X / boost, or
     *   "throttle" = 0-15 analog), so W/A/S/D can drive gearshifts, winches, smart propellers, anything
     * - navigation table: points at a target (click with a Compass = world spawn, or with a Name Tag / Paper renamed
     *   "x z" or "x y z"); each side gives 15 when the target lies straight out from that side of the ship
     */
    public static class Sensor extends Block implements ITileEntityProvider {
        final SensorKind kind;
        private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 6 / 16.0, 1);

        public Sensor(SensorKind kind) {
            super(Material.IRON, MapColor.IRON);
            this.kind = kind;
            this.setHardness(1.5F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState state) { return true; }

        /** `side` is the direction from the asking neighbour to us: our face toward it is side.getOpposite() */
        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof SensorTE ? ((SensorTE) te).faces[side.getOpposite().getIndex()] : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return side == EnumFacing.UP ? this.getWeakPower(s, w, pos, side) : 0; }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) { return true; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new SensorTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            ItemStack held = player.getHeldItem(hand);
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof SensorTE)) return false;
            SensorTE t = (SensorTE) te;
            if (this.kind == SensorKind.NAVIGATION && !held.isEmpty()) {
                if (world.isRemote) return true;
                if (held.getItem() == Items.COMPASS) t.setTarget(world.getSpawnPoint().getX() + 0.5, world.getSpawnPoint().getZ() + 0.5);
                else {
                    String[] n = held.getDisplayName().trim().split("[ ,]+");
                    try {
                        if (n.length == 2) t.setTarget(Double.parseDouble(n[0]), Double.parseDouble(n[1]));
                        else if (n.length == 3) t.setTarget(Double.parseDouble(n[0]), Double.parseDouble(n[2]));
                        else { AeroBlocks.say(player, "create.aeronautics.nav_how"); return true; }
                    } catch (NumberFormatException e) { AeroBlocks.say(player, "create.aeronautics.nav_how"); return true; }
                }
                AeroBlocks.say(player, "create.aeronautics.nav_set", Math.round(t.tx), Math.round(t.tz));
                return true;
            }
            if (!held.isEmpty()) return false;
            if (world.isRemote) return true;
            if (this.kind == SensorKind.PILOT && !player.isSneaking()) { t.mode = (t.mode + 1) % PILOT_KEYS.length; t.markDirty(); }
            AeroBlocks.say(player, "create.aeronautics.sensor_status", t.displayText().replace('|', ' '), t.power);
            return true;
        }
    }

    public static class SensorTE extends LPTileBase implements ITickable, IDisplaySource {
        int power;
        /** redstone per face (EnumFacing index of OUR face) */
        final int[] faces = new int[6];
        double value;
        int mode;
        double tx, tz;
        boolean hasTarget;
        @Nullable
        private Vector3d last;

        SensorKind kind() {
            Block b = this.world.getBlockState(this.pos).getBlock();
            return b instanceof Sensor ? ((Sensor) b).kind : SensorKind.ALTITUDE;
        }

        void setTarget(double x, double z) {
            this.tx = x; this.tz = z; this.hasTarget = true;
            this.markDirty();
        }

        @Override
        public void update() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 4 != 0) return;
            Vector3d at = world(this.world, this.pos, 0.5, 0.5, 0.5);
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            SensorKind k = this.kind();
            int[] out = new int[6];
            int p = 0;
            boolean perSide = false;
            if (k == SensorKind.ALTITUDE) {
                this.value = at.y;
                p = (int) Math.floor((at.y - this.world.getSeaLevel()) / AeroContent.Cfg.altitudePerLevel);
            } else if (k == SensorKind.VELOCITY) {
                this.value = this.last == null ? 0 : at.distance(this.last) * 5;     // every 4 ticks = 1/5 s
                p = (int) Math.round(this.value / AeroContent.Cfg.velocityForMax * 15);
            } else if (k == SensorKind.TILT) {
                Vector3d up = this.dir(ship, 0, 1, 0);
                this.value = Math.toDegrees(Math.acos(MathHelper.clamp(up.y / up.length(), -1, 1)));
                p = (int) Math.floor(this.value / 3);
            } else if (k == SensorKind.GIMBAL) {
                perSide = true;
                double worst = 0;
                for (EnumFacing f : EnumFacing.HORIZONTALS) {
                    Vector3d d = this.dir(ship, f.getFrontOffsetX(), 0, f.getFrontOffsetZ());
                    double dip = Math.toDegrees(Math.asin(MathHelper.clamp(-d.y, -1, 1)));
                    out[f.getIndex()] = MathHelper.clamp((int) Math.floor(dip / 3), 0, 15);
                    worst = Math.max(worst, Math.abs(dip));
                }
                this.value = worst;
                p = MathHelper.clamp((int) Math.floor(worst / 3), 0, 15);
            } else if (k == SensorKind.OPTICAL) {
                double g = WheelTE.groundBelow(this.world, at.x, at.y - 0.3, at.z, 15.5);
                this.value = Double.isNaN(g) ? -1 : at.y - 0.3 - g;
                p = Double.isNaN(g) ? 0 : 15 - (int) Math.floor(this.value);
            } else if (k == SensorKind.PILOT) {
                AeroForces.Hub h = AeroForces.hub(ship);
                int keys = h == null ? -1 : h.keys;
                if (this.mode == 7) {
                    double thr = h == null ? 0 : Math.abs(h.throttle);
                    this.value = thr;
                    p = (int) Math.round(Math.min(1, thr) * 15);
                } else {
                    this.value = keys >= 0 && (keys & PILOT_BITS[this.mode]) != 0 ? 1 : 0;
                    p = this.value > 0 ? 15 : 0;
                }
            } else if (k == SensorKind.NAVIGATION) {
                perSide = true;
                if (this.hasTarget) {
                    Vector3d to = new Vector3d(this.tx - at.x, 0, this.tz - at.z);
                    this.value = to.length();
                    if (this.value > 0.5) {
                        to.div(this.value);
                        for (EnumFacing f : EnumFacing.HORIZONTALS) {
                            Vector3d d = this.dir(ship, f.getFrontOffsetX(), 0, f.getFrontOffsetZ());
                            d.y = 0;
                            if (d.lengthSquared() < 1e-6) continue;
                            d.normalize();
                            out[f.getIndex()] = MathHelper.clamp((int) Math.round(d.dot(to) * 15), 0, 15);
                        }
                    }
                    p = MathHelper.clamp(15 - (int) (this.value / 16), 0, 15);       // top: closer = stronger
                }
            }
            this.last = at;
            p = MathHelper.clamp(p, 0, 15);
            if (!perSide) java.util.Arrays.fill(out, p);
            else { out[EnumFacing.UP.getIndex()] = p; out[EnumFacing.DOWN.getIndex()] = p; }
            if (p != this.power || !java.util.Arrays.equals(out, this.faces)) {
                this.power = p;
                System.arraycopy(out, 0, this.faces, 0, 6);
                if (k == SensorKind.PILOT) this.sync();                     // its lamp shows the key to everyone near
                else this.markDirty();
                this.world.notifyNeighborsOfStateChange(this.pos, this.getBlockType(), false);
                for (EnumFacing f : EnumFacing.VALUES) this.world.notifyNeighborsOfStateChange(this.pos.offset(f), this.getBlockType(), false);
            }
        }

        private Vector3d dir(@Nullable PhysicsObject ship, double x, double y, double z) {
            Vector3d d = new Vector3d(x, y, z);
            if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(d, TransformType.SUBSPACE_TO_GLOBAL);
            return d;
        }

        @Override
        public String displayText() {
            switch (this.kind()) {
                case VELOCITY: return "SPEED|" + String.format("%.1f m/s", this.value);
                case TILT: return "TILT|" + Math.round(this.value) + " DEG";
                case GIMBAL: return "GIMBAL|" + Math.round(this.value) + " DEG";
                case OPTICAL: return "GROUND|" + (this.value < 0 ? "-" : String.format("%.1f M", this.value));
                case PILOT: return "PILOT|" + PILOT_KEYS[this.mode].toUpperCase(java.util.Locale.ROOT) + (this.mode == 7 ? String.format(" %d%%", Math.round(this.value * 100)) : this.value > 0 ? " ON" : " OFF");
                case NAVIGATION: return this.hasTarget ? "TARGET|" + Math.round(this.value) + " M" : "TARGET|NONE";
                default: return "ALTITUDE|" + Math.round(this.value) + " M";
            }
        }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setInteger("Power", this.power);
            tag.setIntArray("Faces", this.faces);
            tag.setInteger("Mode", this.mode);
            if (this.hasTarget) { tag.setDouble("TX", this.tx); tag.setDouble("TZ", this.tz); }
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.power = tag.getInteger("Power");
            int[] f = tag.getIntArray("Faces");
            if (f.length == 6) System.arraycopy(f, 0, this.faces, 0, 6);
            else java.util.Arrays.fill(this.faces, this.power);
            this.mode = tag.getInteger("Mode");
            this.hasTarget = tag.hasKey("TX");
            this.tx = tag.getDouble("TX"); this.tz = tag.getDouble("TZ");
        }
    }

    // ================================================================== Offroad: Wheel Mount
    /**
     * A sprung wheel for rovers (Create Offroad). FACING = the side the tyre is on, the shaft goes in from the other
     * side. Each wheel casts a ray down: a spring-damper holds the hull up (Cfg.suspensionLength), the tyre grips
     * sideways, and the shaft's RPM drives it forward (x the helm's W/S throttle; nothing pressed = brake). Wheels in
     * front of the centre of mass (helm side) steer with A/D.
     */
    public static class Wheel extends BlockKineticHorizontalBase implements ITileEntityProvider {
        private static final AxisAlignedBB COLLIDE = new AxisAlignedBB(0, 12 / 16.0, 0, 1, 1, 1);

        public Wheel() {
            super(Material.IRON, MapColor.BLACK);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        /** redstone dust links to the two steering sides (Offroad: left / right of the tyre) */
        @Override
        public boolean canConnectRedstone(IBlockState state, net.minecraft.world.IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) {
            return side != null && side.getAxis() != state.getValue(FACING).getAxis() && side.getAxis() != EnumFacing.Axis.Y;
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            return side == state.getValue(FACING).getOpposite();
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hitX, float hitY, float hitZ, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, facing.getAxis() == EnumFacing.Axis.Y ? placer.getHorizontalFacing().rotateY() : facing);
        }

        /** only the mount's top plate is solid: the tyre must not drag on the ground (the suspension carries it) */
        @Nullable
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return COLLIDE; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.UP ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new WheelTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            ItemStack held = player.getHeldItem(hand);
            TileEntity te = world.getTileEntity(pos);
            if (held.getItem() == AeroContent.TIRE && te instanceof WheelTE) {        // swap the tyre
                if (world.isRemote) return true;
                WheelTE w = (WheelTE) te;
                int size = MathHelper.clamp(held.getMetadata(), 0, TIRE_NAMES.length - 1);
                if (size == w.size) return true;
                ItemStack old = new ItemStack(AeroContent.TIRE, 1, w.size);
                w.size = size;
                w.sync();
                if (!player.capabilities.isCreativeMode) {
                    held.shrink(1);
                    if (!player.inventory.addItemStackToInventory(old)) player.dropItem(old, false);
                }
                world.playSound(null, pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 0.8F, 0.7F);
                AeroBlocks.say(player, "create.aeronautics.tire_fitted", new net.minecraft.util.text.TextComponentTranslation("item.create.tire_" + TIRE_NAMES[size] + ".name"));
                return true;
            }
            if (!held.isEmpty()) return false;
            if (!world.isRemote && te instanceof WheelTE) {
                WheelTE w = (WheelTE) te;
                Vector3d c = world(world, pos, 0.5, 0.5, 0.5);
                AeroBlocks.say(player, "create.aeronautics.wheel_status", Math.round(w.getSpeed()),
                        Double.isNaN(w.ground) ? "-" : String.format("%.2f", c.y - w.ground), Math.round(Math.toDegrees(w.steer)));
            }
            return true;
        }
    }

    /** tyre sizes (Offroad: small / normal / large / monstrous): radius in blocks, grip x, top speed x */
    static final String[] TIRE_NAMES = {"small", "normal", "large", "monstrous"};
    static final double[] TIRE_RADIUS = {0.3125, 0.5, 0.75, 1.125};
    static final double[] TIRE_GRIP = {0.8, 1.0, 1.25, 1.6};

    /** a tyre to fit on a Wheel Mount (right-click the mount with it); metadata = size */
    public static class Tire extends Item {
        public Tire() {
            this.setHasSubtypes(true);
            this.setMaxStackSize(16);
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) { return "item.create.tire_" + TIRE_NAMES[MathHelper.clamp(stack.getMetadata(), 0, 3)]; }

        @Override
        public void getSubItems(net.minecraft.creativetab.CreativeTabs tab, net.minecraft.util.NonNullList<ItemStack> items) {
            if (this.isInCreativeTab(tab)) for (int i = 0; i < TIRE_NAMES.length; i++) items.add(new ItemStack(this, 1, i));
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            int i = MathHelper.clamp(stack.getMetadata(), 0, 3);
            tooltip.add(net.minecraft.client.resources.I18n.format("create.aeronautics.tire_tip", String.format("%.2f", TIRE_RADIUS[i] * 2), String.format("%.2f", TIRE_GRIP[i])));
        }
    }

    public static class WheelTE extends TileEntityKinetic implements AeroForces.Source {
        /** tyre size index (TIRE_NAMES), synced */
        int size = 1;

        double radius() { return TIRE_RADIUS[MathHelper.clamp(this.size, 0, 3)]; }
        /** world Y of the ground under the wheel (NaN = nothing within reach); from the server tick */
        volatile double ground = Double.NaN;
        /** steering angle in radians (+ = left), synced for the renderer */
        volatile float steer;
        /** redstone: brake 0..1 (signal on top), steering signals per side (synced for the side indicators) */
        volatile double brake;
        int sigLeft, sigRight;
        volatile EnumFacing face = EnumFacing.EAST;
        /** client: how far the tyre has rolled (degrees) */
        float roll, prevRoll;

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.isVirtual()) return;
            IBlockState s = this.getState();
            if (s.getBlock() instanceof Wheel) this.face = s.getValue(Wheel.FACING);
            if (this.world.isRemote) return;
            Vector3d c = world(this.world, this.pos, 0.5, 0.5, 0.5);
            this.ground = groundBelow(this.world, c.x, c.y, c.z, AeroContent.Cfg.suspensionLength - 0.5 + this.radius() + 1.5);
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            AeroForces.Hub h = AeroForces.hub(ship);
            // Offroad redstone steering (WheelMountBlockEntity.getSteeringSignal / computeYaw, MIT): the signal on the
            // tyre's clockwise side minus the one on its counter-clockwise side, 15 = 30 degrees; a signal on top brakes
            EnumFacing f = this.face;
            int left = this.world.getRedstonePower(this.pos.offset(f.rotateY()), f.rotateY());
            int right = this.world.getRedstonePower(this.pos.offset(f.rotateYCCW()), f.rotateYCCW());
            this.brake = this.world.getRedstonePower(this.pos.up(), EnumFacing.UP) / 15.0;
            float target = (float) (-(left - right) / 15.0 * Math.PI / 6.0);
            if (h != null && h.keys >= 0 && this.isFront(h, ship)) {
                int turn = ((h.keys & AeroContent.LEFT) != 0 ? 1 : 0) - ((h.keys & AeroContent.RIGHT) != 0 ? 1 : 0);
                if (turn != 0) target = (float) Math.toRadians(turn * AeroContent.Cfg.steerAngle);   // helm A/D wins while held
            }
            if (left != this.sigLeft || right != this.sigRight) { this.sigLeft = left; this.sigRight = right; this.sync(); }
            if (Math.abs(target - this.steer) > 1e-3) {
                this.steer += MathHelper.clamp(target - this.steer, -0.08F, 0.08F);
                this.sync();
            }
        }

        private boolean isFront(AeroForces.Hub h, @Nullable PhysicsObject ship) {
            Vector3d fwd = h.forward;
            if (fwd == null || ship == null || ship.getInertiaData() == null) return false;
            org.joml.Vector3dc com = ship.getInertiaData().getGameTickCenterOfMass();
            if (com == null) return false;
            return (this.pos.getX() + 0.5 - com.x()) * fwd.x + (this.pos.getZ() + 0.5 - com.z()) * fwd.z > 0.5;
        }

        /** top of the first solid world block under (x, y, z) within reach, or NaN */
        static double groundBelow(World w, double x, double y, double z, double reach) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            int bx = MathHelper.floor(x), bz = MathHelper.floor(z);
            for (int by = MathHelper.floor(y); by >= MathHelper.floor(y - reach); by--) {
                m.setPos(bx, by, bz);
                IBlockState s = w.getBlockState(m);
                AxisAlignedBB bb = s.getCollisionBoundingBox(w, m);
                if (bb == null || bb == Block.NULL_AABB) continue;
                double top = by + bb.maxY;
                if (top <= y + 1e-3) return top;
            }
            return Double.NaN;
        }

        @Override
        public void physics(AeroForces.Phys p) {
            double g = this.ground;
            if (Double.isNaN(g)) return;
            Vector3d c = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
            Vector3d wc = p.worldPos(c);
            double rest = AeroContent.Cfg.suspensionLength - 0.5 + this.radius();      // bigger tyres stand taller
            double h = wc.y - g;
            if (h >= rest) return;                                         // airborne
            double x = Math.min(rest, rest - h);
            double m = p.mass() / p.wheels();
            double k = m * 9.81 / AeroContent.Cfg.suspensionSag;
            double damp = 2 * Math.sqrt(k * m) * 0.6;
            Vector3d v = p.velocityAt(c);
            double normal = Math.max(0, k * x - damp * v.y);
            // tyre frame: axle along the facing axis (positive direction), steered about the deck's up
            EnumFacing f = this.face;
            Vector3d axle = new Vector3d(Math.abs(f.getFrontOffsetX()), 0, Math.abs(f.getFrontOffsetZ()));
            if (this.steer != 0) axle.rotateAxis(this.steer, 0, 1, 0);
            Vector3d fwdLocal = new Vector3d(0, 1, 0).cross(axle, new Vector3d());
            Vector3d a = p.worldDir(axle), fw = p.worldDir(fwdLocal);
            double grip = AeroContent.Cfg.wheelGrip * TIRE_GRIP[MathHelper.clamp(this.size, 0, 3)] * normal;
            double lat = MathHelper.clamp(-v.dot(a) * m * 10, -grip, grip);
            double vLong = v.dot(fw);
            float rpm = this.getSpeed();
            double drive;
            if (rpm != 0) {
                double target = rpm / 60.0 * Math.PI * 2 * this.radius() * p.throttle() * (1 - this.brake);   // nobody at the helm: throttle 0 = parked
                drive = (target - vLong) * m * 4;
            } else drive = -vLong * m * (AeroContent.Cfg.rollingResistance + this.brake * 4);
            drive = MathHelper.clamp(drive, -grip, grip);
            Vector3d force = new Vector3d(0, normal, 0).add(a.mul(lat)).add(fw.mul(drive));
            p.push(c, force);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(2); }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("Tire", this.size);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.size = tag.hasKey("Tire") ? tag.getInteger("Tire") : 1;
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeFloat(this.steer);
            buf.writeByte(this.size);
        }

        @Override
        public void readPacket(ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.steer = buf.readFloat();
            this.size = buf.readByte();
        }
    }

    // ================================================================== Physics Staff
    /**
     * Creative tool (Simulated's physics staff): right-click a ship block to grab the ship at that point - it follows
     * your look at the same distance, gravity held off - right-click again to let go. Sneak + right-click flicks it
     * where you look. The ship needs a Physics Assembler on board (that block applies the force).
     */
    public static class PhysicsStaff extends Item {
        static final Map<UUID, Grab> GRABS = new ConcurrentHashMap<>();

        public PhysicsStaff() {
            this.setMaxStackSize(1);
        }

        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return EnumActionResult.PASS;          // a click on a ship block never reaches us reliably: onItemRightClick does it all
        }

        @Override
        public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
            if (!world.isRemote) use(player, world);
            return new ActionResult<>(EnumActionResult.SUCCESS, player.getHeldItem(hand));
        }

        /** server: let go, or find the ship block the player looks at (our own ray into every ship) and grab / nudge it */
        static void use(EntityPlayer player, World world) { use(player, world, Double.MAX_VALUE, 15); }

        /**
         * Pride: shared with the Clockwork port's Gravitrons - heaviest ship (kg) it can hold, and how hard a sneak-click
         * shoves (m/s^2 for 12 physics steps). Sneak-clicking while holding a ship throws it.
         */
        public static void use(EntityPlayer player, World world, double maxMass, double shove) {
            if (player.isSneaking()) {
                Grab held = GRABS.get(player.getUniqueID());
                if (held != null) {
                    release(player);
                    Vec3d l = player.getLookVec();
                    held.hub.staff = new Nudge(held.local, new Vector3d(l.x, l.y, l.z), 12, shove);
                    AeroBlocks.say(player, "create.aeronautics.staff_nudge");
                    return;
                }
            } else if (release(player)) return;
            Vec3d eye = player.getPositionEyes(1), look = player.getLookVec();
            PhysicsObject best = null;
            Vector3d bestLocal = null;
            double bestT = 32;
            Iterable<PhysicsObject> ships = org.valkyrienskies.mod.common.util.ValkyrienUtils.getPhysosLoadedInWorld(world);
            if (ships != null) for (PhysicsObject ship : ships) {
                org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform tr = ship.getShipTransformationManager().getCurrentTickTransform();
                Vector3d o = new Vector3d(eye.x, eye.y, eye.z), d = new Vector3d(look.x, look.y, look.z);
                tr.transformPosition(o, TransformType.GLOBAL_TO_SUBSPACE);
                tr.transformDirection(d, TransformType.GLOBAL_TO_SUBSPACE);
                for (double t = 0; t < bestT; t += 0.1) {          // ponytail: 0.1-block steps, fine for a creative tool
                    BlockPos b = new BlockPos(o.x + d.x * t, o.y + d.y * t, o.z + d.z * t);
                    if (!world.isAirBlock(b) && AeroContent.ship(world, b) == ship) {
                        bestT = t; best = ship; bestLocal = new Vector3d(o.x + d.x * t, o.y + d.y * t, o.z + d.z * t);
                        break;
                    }
                }
            }
            if (best == null) { AeroBlocks.say(player, "create.aeronautics.staff_no_ship"); return; }
            double mass = best.getInertiaData() == null ? 0 : best.getInertiaData().getGameTickMass();
            if (mass > maxMass) { AeroBlocks.say(player, "create.aeronautics.staff_too_heavy", Math.round(mass / 1000), Math.round(maxMass / 1000)); return; }
            AeroForces.Hub hub = AeroForces.hub(best);
            if (hub == null) { AeroBlocks.say(player, "create.aeronautics.staff_no_assembler"); return; }
            if (player.isSneaking()) {
                hub.staff = new Nudge(bestLocal, new Vector3d(look.x, look.y, look.z), 12, shove);
                AeroBlocks.say(player, "create.aeronautics.staff_nudge");
                return;
            }
            Grab g = new Grab(best, hub, bestLocal, Math.max(2, bestT));
            g.item = player.getHeldItemMainhand().getItem();
            g.aim(player);
            GRABS.put(player.getUniqueID(), g);
            hub.staff = g;
            AeroBlocks.say(player, "create.aeronautics.staff_grab");
        }

        static boolean release(EntityPlayer player) {
            Grab g = GRABS.remove(player.getUniqueID());
            if (g == null) return false;
            if (g.hub.staff == g) g.hub.staff = null;
            AeroBlocks.say(player, "create.aeronautics.staff_release");
            return true;
        }

        @Override
        public void onUpdate(ItemStack stack, World world, Entity entity, int slot, boolean selected) { follow(stack, world, entity, selected); }

        /** Pride: shared with the Clockwork Gravitrons */
        public static void follow(ItemStack stack, World world, Entity entity, boolean selected) {
            if (world.isRemote || !(entity instanceof EntityPlayer)) return;
            Grab g = GRABS.get(entity.getUniqueID());
            if (g == null || (g.item != null && g.item != stack.getItem())) return;     // only the tool that grabbed decides
            if (!selected || g.hub.staff != g) release((EntityPlayer) entity);
            else g.aim((EntityPlayer) entity);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
            tooltip.add(net.minecraft.client.resources.I18n.format("create.aeronautics.staff_tip"));
        }
    }

    /** the staff holding a ship: a spring-damper pulling the grabbed point to where the player looks */
    static final class Grab implements AeroForces.Source {
        final AeroForces.Hub hub;
        final Vector3d local;
        final double dist;
        volatile Vector3d target;
        @Nullable
        net.minecraft.item.Item item;

        Grab(PhysicsObject ship, AeroForces.Hub hub, Vector3d local, double dist) {
            this.hub = hub;
            this.local = local;
            this.dist = dist;
        }

        void aim(EntityPlayer p) {
            Vec3d e = p.getPositionEyes(1), l = p.getLookVec();
            this.target = new Vector3d(e.x + l.x * this.dist, e.y + l.y * this.dist, e.z + l.z * this.dist);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            Vector3d t = this.target;
            if (t == null) return;
            double m = p.mass();
            Vector3d off = new Vector3d(t).sub(p.worldPos(this.local));
            Vector3d acc = off.mul(8).sub(p.velocityAt(this.local).mul(5));
            if (acc.length() > 40) acc.normalize(40);
            acc.y += 9.81;
            p.push(this.local, acc.mul(m));
            p.level(0.5);
        }
    }

    /** a short shove: Cfg-free, 15 m/s^2 along the look for `ticks` physics steps */
    static final class Nudge implements AeroForces.Source {
        final Vector3d local, dir;
        int left;

        final double accel;

        Nudge(Vector3d local, Vector3d dir, int ticks, double accel) {
            this.local = local;
            this.dir = dir;
            this.left = ticks;
            this.accel = accel;
        }

        @Override
        public void physics(AeroForces.Phys p) {
            if (this.left <= 0) return;
            this.left--;
            p.push(this.local, new Vector3d(this.dir).mul(this.accel * p.mass()));
        }
    }
}
