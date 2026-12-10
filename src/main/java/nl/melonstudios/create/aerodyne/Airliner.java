package nl.melonstudios.create.aerodyne;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * AIRLINER TURBOFAN: a 3x3x5 high-bypass engine (CFM56 / AeroEngine look, our own models). The controller block sits
 * at the centre of the nacelle and owns everything (force, fuel tank, spool, reverser); the other 44 blocks are
 * invisible, massless {@link Shell}s that collide, take fuel pipes, redstone and clicks and forward them to it.
 *
 * Behaviour: start-up sequence (starter whine, light-off, idle 22 % N1), slow realistic spool up/down (visible fan),
 * thrust ~ N1^1.6, translating-sleeve thrust reverser (deploys ~1 s, cascades open, forward-sideways efflux) for
 * landing, idles 30 s after the last demand then shuts down, jet blast pushes things behind it, the inlet sucks things
 * in front of it. Inputs: ship command (Flight Controller / Physics Helm: W/S, S below 0 = reverse; Gizmos flight
 * computer + OpenComputers through {@link #ocThrottle}, negative = reverse), redstone into any shell of the front 4
 * slices = throttle, redstone into the rear slice = reverse thrust (e.g. a Redstone Link receiver driven by a Linked
 * Typewriter key).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class Airliner {
    private Airliner() { }

    static final float IDLE = 0.22F;
    static final int START_TICKS = 90;

    /** structure positions: k = -2 (inlet) .. +2 (exhaust end) along the exhaust direction, u/v across */
    static List<BlockPos> structure(BlockPos c, EnumFacing f, boolean withCentre) {
        EnumFacing[] ax = EngineTE.gimbalAxes(f);
        List<BlockPos> out = new ArrayList<>();
        for (int k = -2; k <= 2; k++)
            for (int u = -1; u <= 1; u++)
                for (int v = -1; v <= 1; v++) {
                    if (k == 0 && u == 0 && v == 0 && !withCentre) continue;
                    out.add(c.offset(f, k).offset(ax[0], u).offset(ax[1], v));
                }
        return out;
    }

    // ================================================================== controller block
    public static class EngineBlock extends AdBlocks.Engine {
        public EngineBlock() {
            super(EngineTE.Kind.AIRLINER);
            this.setHardness(5.0F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AirlinerTE(); }

        /** room for the whole nacelle? (checked before the block goes in, so a refused placement keeps the item) */
        static boolean fits(World w, BlockPos p, EnumFacing f) {
            for (BlockPos q : structure(p, f, false))
                if (!w.getBlockState(q).getBlock().isReplaceable(w, q)) return false;
            return true;
        }

        @Override
        public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
            if (world.isRemote) return;
            EnumFacing f = state.getValue(AdBlocks.FACING);
            if (!fits(world, pos, f)) {
                world.setBlockToAir(pos);
                if (placer instanceof EntityPlayer) {
                    EntityPlayer p = (EntityPlayer) placer;
                    AdBlocks.say(p, "createaerodyne.airliner.no_room");
                    if (!p.capabilities.isCreativeMode) p.inventory.addItemStackToInventory(new ItemStack(this));
                }
                return;
            }
            build(world, pos, f);
        }

        static void build(World world, BlockPos pos, EnumFacing f) {
            for (BlockPos q : structure(pos, f, false)) {
                world.setBlockState(q, AdContent.NACELLE.getDefaultState(), 2);
                TileEntity te = world.getTileEntity(q);
                if (te instanceof Shell.TE) ((Shell.TE) te).setMaster(q, pos);
            }
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            EnumFacing f = state.getValue(AdBlocks.FACING);
            super.breakBlock(world, pos, state);
            for (BlockPos q : structure(pos, f, false)) {
                TileEntity te = world.getTileEntity(q);
                if (world.getBlockState(q).getBlock() == AdContent.NACELLE && te instanceof Shell.TE && pos.equals(((Shell.TE) te).master()))
                    world.setBlockToAir(q);
            }
        }

        @Override
        public boolean rotateBlock(World world, BlockPos pos, EnumFacing axis) { return false; }   // a 45-block nacelle does not turn in place

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.MODEL; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return AdBlocks.fluidOrStatus(world, pos, player, hand, side);
        }
    }

    // ================================================================== the invisible nacelle shells
    public static class Shell extends Block implements ITileEntityProvider {
        public Shell() {
            super(Material.IRON);
            this.setHardness(5.0F).setResistance(10.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new TE(); }

        @Nullable
        static BlockPos master(IBlockAccess w, BlockPos p) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof TE ? ((TE) te).master() : null;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState state) { return EnumBlockRenderType.INVISIBLE; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            BlockPos m = master(world, pos);
            return m != null && world.getTileEntity(m) instanceof AirlinerTE && AdBlocks.fluidOrStatus(world, m, player, hand, side);
        }

        /** breaking any shell breaks the whole engine (the controller drops the item) */
        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            BlockPos m = master(world, pos);
            super.breakBlock(world, pos, state);
            if (m != null && !world.isRemote && world.getBlockState(m).getBlock() == AdContent.AIRLINER) world.destroyBlock(m, true);
        }

        @Override
        public int quantityDropped(java.util.Random r) { return 0; }

        @Override
        public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
            return new ItemStack(AdContent.AIRLINER);
        }

        @Override
        public boolean canEntityDestroy(IBlockState state, IBlockAccess world, BlockPos pos, Entity entity) { return false; }

        /** stores the master as an OFFSET so the link survives VS copying the engine into the shipyard */
        public static class TE extends TileEntity {
            int dx, dy, dz;
            boolean linked;

            void setMaster(BlockPos self, BlockPos m) {
                this.dx = m.getX() - self.getX();
                this.dy = m.getY() - self.getY();
                this.dz = m.getZ() - self.getZ();
                this.linked = true;
                this.markDirty();
            }

            @Nullable
            BlockPos master() { return this.linked ? this.pos.add(this.dx, this.dy, this.dz) : null; }

            @Nullable
            AirlinerTE engine() {
                BlockPos m = this.master();
                if (m == null || this.world == null) return null;
                TileEntity te = this.world.getTileEntity(m);
                return te instanceof AirlinerTE ? (AirlinerTE) te : null;
            }

            @Override
            public NBTTagCompound writeToNBT(NBTTagCompound tag) {
                super.writeToNBT(tag);
                tag.setInteger("Mdx", this.dx);
                tag.setInteger("Mdy", this.dy);
                tag.setInteger("Mdz", this.dz);
                tag.setBoolean("Linked", this.linked);
                return tag;
            }

            @Override
            public void readFromNBT(NBTTagCompound tag) {
                super.readFromNBT(tag);
                this.dx = tag.getInteger("Mdx");
                this.dy = tag.getInteger("Mdy");
                this.dz = tag.getInteger("Mdz");
                this.linked = tag.getBoolean("Linked");
            }

            @Override
            public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

            @Override
            public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
                if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return this.engine() != null;
                return super.hasCapability(cap, side);
            }

            @Nullable
            @Override
            public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
                if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) {
                    AirlinerTE e = this.engine();
                    if (e != null) return e.getCapability(cap, side);
                }
                return super.getCapability(cap, side);
            }
        }
    }

    // ================================================================== Engine Pylon (decor + the no-gap wing mount)
    public static class Pylon extends Block {
        public Pylon() {
            super(Material.IRON);
            this.setHardness(3.0F).setResistance(8.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AdBlocks.HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AdBlocks.HFACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AdBlocks.HFACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(AdBlocks.HFACING, EnumFacing.getHorizontal(meta & 3)); }

        /** lines up with an engine right below it, else with the player's view */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            BlockPos m = Shell.master(w, p.down());
            if (m == null && w.getBlockState(p.down()).getBlock() == AdContent.AIRLINER) m = p.down();
            if (m != null) {
                IBlockState es = w.getBlockState(m);
                if (es.getBlock() == AdContent.AIRLINER && es.getValue(AdBlocks.FACING).getAxis().isHorizontal())
                    return this.getDefaultState().withProperty(AdBlocks.HFACING, es.getValue(AdBlocks.FACING));
            }
            return this.getDefaultState().withProperty(AdBlocks.HFACING, placer.getHorizontalFacing());
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, net.minecraft.util.Rotation r) { return s.withProperty(AdBlocks.HFACING, r.rotate(s.getValue(AdBlocks.HFACING))); }

        private static final AxisAlignedBB X = new AxisAlignedBB(0, 0, 0.25, 1, 1, 0.75), Z = new AxisAlignedBB(0.25, 0, 0, 0.75, 1, 1);

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(AdBlocks.HFACING).getAxis() == EnumFacing.Axis.X ? X : Z; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    // ================================================================== TESR model parts
    public enum Part implements IStringSerializable {
        AL_FRONT(16), AL_MID(0), AL_CASCADE(0), AL_SLEEVE(0), AL_TAIL(-26), AL_SPINNER(16), AL_BLADE(16), AL_GLOW(-26);

        /** z offset (px) of the part model, see tools/aerodyne/gen_airliner.py OZ */
        public final int oz;

        Part(int oz) { this.oz = oz; }

        @Override
        public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);

    public static class PartBlock extends Block {
        public PartBlock() {
            super(Material.IRON);
            this.setDefaultState(this.blockState.getBaseState().withProperty(PART, Part.AL_FRONT));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(PART).ordinal(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(PART, Part.values()[meta % Part.values().length]); }
    }

    // ================================================================== the engine
    public static class AirlinerTE extends EngineTE {
        /** reverser sleeve 0 stowed .. 1 deployed; N1-ish spool is {@link #spool} */
        public float rev;
        public boolean running;
        public int starting;
        private int idleTicks;
        private double fuelDebt;
        private long lastSync;
        private int sig;
        /** last command input, for status */
        double fwdDemand, revDemand;

        /** client */
        public float cRev, prevRev, blade, prevBlade;

        public AirlinerTE() {
            super(Kind.AIRLINER);
            this.fuel.setCapacity(16000);
            this.formed = true;
        }

        @Override
        public void update() {
            if (this.world == null) return;
            if (this.world.isRemote) {
                this.clientTickAirliner();
                return;
            }
            long t = this.world.getTotalWorldTime();
            EnumFacing f = this.facing();
            PhysicsObject ship = ShipLink.ship(this.world, this.pos);
            ShipLink.Command cmd = ShipLink.command(ship, t);

            // ---------------- inputs: redstone (front 4 slices = throttle, rear slice = reverse), ship command, computer
            int fwdRs = this.world.isBlockIndirectlyGettingPowered(this.pos), revRs = 0;
            EnumFacing[] ax = gimbalAxes(f);
            for (int k = -2; k <= 2; k++)
                for (int u = -1; u <= 1; u++)
                    for (int v = -1; v <= 1; v++) {
                        if (k == 0 && u == 0 && v == 0) continue;
                        int p = this.world.isBlockIndirectlyGettingPowered(this.pos.offset(f, k).offset(ax[0], u).offset(ax[1], v));
                        if (k == 2) revRs = Math.max(revRs, p);
                        else fwdRs = Math.max(fwdRs, p);
                    }
            double fwd = fwdRs / 15.0, rv = revRs / 15.0, trim = 0;
            if (cmd != null) {
                double c = -f.getFrontOffsetY() > 0.7 ? cmd.lift : cmd.throttle;
                if (c >= 0) fwd = Math.max(fwd, c);
                else if (fwdRs == 0) rv = Math.max(rv, -c / Math.max(0.05, AdContent.Cfg.reverseFraction));
                if (ship != null && fwd > 0.02) {                      // differential throttle for yaw, as on the other engines
                    Vector3dc com = ShipLink.com(ship);
                    if (com != null) {
                        Vector3d r = new Vector3d(this.pos.getX() + 0.5 - com.x(), this.pos.getY() + 0.5 - com.y(), this.pos.getZ() + 0.5 - com.z());
                        Vector3d dir = new Vector3d(-f.getFrontOffsetX(), -f.getFrontOffsetY(), -f.getFrontOffsetZ());
                        trim = MathHelper.clamp(0.4 * cmd.demand.dot(r.cross(dir, new Vector3d())) / Math.max(1.5, r.length()), -0.25, 0.25);
                    }
                }
            }
            if (!Double.isNaN(this.ocThrottle)) {
                trim = 0;
                if (this.ocThrottle >= 0) { fwd = this.ocThrottle; rv = 0; }
                else { fwd = 0; rv = -this.ocThrottle / Math.max(0.05, AdContent.Cfg.reverseFraction); }
            }
            fwd = MathHelper.clamp(fwd, 0, 1);
            rv = MathHelper.clamp(rv, 0, 1);
            if (rv > 0.02) fwd = 0;                                  // reverse wins (landing roll)
            this.fwdDemand = fwd;
            this.revDemand = rv;
            this.throttle = rv > 0.02 ? -rv * AdContent.Cfg.reverseFraction : fwd;

            // ---------------- fuel
            if (t % 20 == 0) this.refuelFromShells(f);
            FluidStack fs = this.fuel.getFluid();
            double q = fs == null || fs.amount <= 0 ? 0 : AdContent.quality(fs);
            if (fs != null) this.fuelName = fs.getLocalizedName();
            boolean fed = q > 0;
            double demand = Math.max(fwd, rv);

            // ---------------- start / run / shut down
            if (!this.running && this.starting == 0 && demand > 0.01 && fed) {
                this.starting = 1;
                this.world.playSound(null, this.pos, AdContent.sAirlinerStart, SoundCategory.BLOCKS, 3.0F, 1.0F);
            }
            if (this.starting > 0) {
                if (!fed) this.starting = 0;
                else if (++this.starting >= START_TICKS) { this.starting = 0; this.running = true; this.idleTicks = 0; }
            }
            if (this.running) {
                this.idleTicks = demand > 0.01 ? 0 : this.idleTicks + 1;
                if (!fed || this.idleTicks > AdContent.Cfg.airlinerIdleSeconds * 20) {
                    this.running = false;
                    this.world.playSound(null, this.pos, AdContent.sSpoolDown, SoundCategory.BLOCKS, 3.0F, 0.7F);
                }
            }

            // ---------------- reverser sleeve: deploys / stows at idle, ~1 s
            boolean wantRev = this.running && rv > 0.02;
            float revTarget = wantRev ? 1 : 0;
            boolean nearIdle = this.spool < IDLE + 0.12;
            if (revTarget != this.rev && (nearIdle || revTarget < this.rev && this.rev < 1 || this.rev > 0 && this.rev < 1))
                this.rev += MathHelper.clamp(revTarget - this.rev, -0.05F, 0.05F);

            // ---------------- N1 spool
            double n1;
            if (this.running) {
                if (this.rev > 0.95) n1 = IDLE + (AdContent.Cfg.airlinerReverseN1 - IDLE) * rv;
                else if (this.rev > 0.02 || wantRev) n1 = IDLE;               // sleeve moving: hold idle
                else n1 = IDLE + (1 - IDLE) * fwd;
            } else if (this.starting > 0) n1 = IDLE * Math.min(1, this.starting / (double) (START_TICKS - 20));
            else n1 = 0;
            double up = this.starting > 0 ? 0.004 : 0.0075, down = this.running ? 0.010 : 0.004;
            this.spool += MathHelper.clamp((float) n1 - this.spool, (float) -down, (float) up);
            if (this.spool < 0.002 && n1 == 0) this.spool = 0;

            // ---------------- burn
            if (this.spool > 0 && fed && (this.running || this.starting > 40)) {
                this.fuelDebt += AdContent.Cfg.airlinerFuelPerTick * Math.max(0.12, this.spool * this.spool) / Math.max(0.2, q);
                if (this.fuelDebt >= 1) {
                    int n = (int) this.fuelDebt;
                    this.fuelDebt -= n;
                    FluidStack got = this.fuel.drainInternal(n, true);
                    if (got == null || got.amount < n) this.running = false;
                }
            }

            // ---------------- thrust (~N1^1.6), trim acts on the thrust straight away
            double frac = this.running && this.spool > 0.02 ? Math.pow(this.spool, 1.6) : 0;
            if (frac > 0 && this.rev < 0.05) frac = MathHelper.clamp(frac + trim * frac, 0, 1.1);
            double thrust = AdContent.Cfg.airlinerThrust * frac * Math.min(1.3, Math.max(0.3, q));
            if (this.rev > 0.5) thrust = -thrust * AdContent.Cfg.airlinerReverseEfficiency * this.rev;
            this.thrustN = thrust;
            this.heat = this.spool * 0.6F;
            this.abLit = false;
            this.force = thrust == 0 || ship == null ? null : this.thrustVector(f, thrust);
            if (t % 5 == 0 && this.spool > 0.3) this.blast(f, ship);

            int s = Math.round(this.spool * 60) * 31 + Math.round(this.rev * 20) * 7919 + (this.running ? 1 << 22 : 0) + (this.starting > 0 ? 1 << 23 : 0);
            if (s != this.sig && t - this.lastSync >= 2) { this.sig = s; this.lastSync = t; this.sync(); }
            else if (t % 100 == 0) this.markDirty();
        }

        /** pipes / tanks touching any part of the nacelle feed it */
        private void refuelFromShells(EnumFacing f) {
            for (BlockPos q : structure(this.pos, f, true)) {
                if (this.fuel.getCapacity() - this.fuel.getFluidAmount() < this.fuel.getCapacity() / 4) return;
                AdTiles.pullInto(this.world, q, null, this.fuel);
            }
        }

        /** jet blast behind (pushes, burns close to the nozzle), inlet suction in front */
        private void blast(EnumFacing f, @Nullable PhysicsObject ship) {
            double s = this.spool * (this.rev > 0.5 ? 0.4 : 1);
            Vector3d e = new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ());
            Vector3d tail = new Vector3d(this.pos.getX() + 0.5 + e.x * 2.6, this.pos.getY() + 0.5 + e.y * 2.6, this.pos.getZ() + 0.5 + e.z * 2.6);
            Vector3d inlet = new Vector3d(this.pos.getX() + 0.5 - e.x * 2.6, this.pos.getY() + 0.5 - e.y * 2.6, this.pos.getZ() + 0.5 - e.z * 2.6);
            Vector3d d = new Vector3d(e).mul(10 * s);
            if (ship != null) {
                ShipLink.posToWorld(ship, tail, false);
                ShipLink.posToWorld(ship, inlet, false);
                ShipLink.dirToWorld(ship, d, false);
                ShipLink.dirToWorld(ship, e, false);
            }
            if (this.rev < 0.5) {
                AxisAlignedBB box = new AxisAlignedBB(tail.x, tail.y, tail.z, tail.x + d.x, tail.y + d.y, tail.z + d.z).grow(1.4);
                for (Entity en : this.world.getEntitiesWithinAABB(Entity.class, box)) {
                    if (en.noClip) continue;
                    en.addVelocity(e.x * 0.18 * s, e.y * 0.18 * s + 0.02, e.z * 0.18 * s);
                    en.velocityChanged = true;
                    if (AdContent.Cfg.plumeDamage && en instanceof EntityLivingBase && en.getDistanceSq(tail.x, tail.y, tail.z) < 4 && s > 0.6) {
                        en.attackEntityFrom(DamageSource.IN_FIRE, 2.0F);
                    }
                }
            }
            if (!AdContent.Cfg.airlinerInletSuction) return;
            AxisAlignedBB in = new AxisAlignedBB(inlet.x - e.x * 3, inlet.y - e.y * 3, inlet.z - e.z * 3, inlet.x, inlet.y, inlet.z).grow(1.6);
            for (Entity en : this.world.getEntitiesWithinAABB(Entity.class, in)) {
                if (en.noClip || (en instanceof EntityPlayer && ((EntityPlayer) en).capabilities.isFlying)) continue;
                Vector3d pull = new Vector3d(inlet.x - en.posX, inlet.y - en.posY - en.height / 2, inlet.z - en.posZ);
                double dist = pull.length();
                if (dist < 0.01) continue;
                pull.mul(0.05 * s / dist);
                en.addVelocity(pull.x, pull.y, pull.z);
                en.velocityChanged = true;
                if (AdContent.Cfg.plumeDamage && dist < 1.3 && s > 0.5 && en instanceof EntityLivingBase)
                    en.attackEntityFrom(DamageSource.GENERIC, 3.0F);
            }
        }

        private void clientTickAirliner() {
            this.prevSpool = this.cSpool;
            this.prevRev = this.cRev;
            this.prevBlade = this.blade;
            this.cSpool += (this.spool - this.cSpool) * 0.25F;
            this.cRev += (this.rev - this.cRev) * 0.3F;
            // visible fan: slow enough at idle to count blades, a blur at take-off power; windmills a little when off
            this.blade = (this.blade + this.cSpool * 31F + 0.35F) % 360F;
            AdFx.airlinerTick(this);
        }

        @Override
        protected void save(NBTTagCompound tag) {
            super.save(tag);
            tag.setFloat("Rev", this.rev);
            tag.setBoolean("Run", this.running);
            tag.setInteger("Start", this.starting);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            super.load(tag);
            this.kind = Kind.AIRLINER;
            this.formed = true;
            this.rev = tag.getFloat("Rev");
            this.running = tag.getBoolean("Run");
            this.starting = tag.getInteger("Start");
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return true;
            return super.hasCapability(cap, side);
        }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY.cast(this.fuel);
            return super.getCapability(cap, side);
        }

        @Override
        public ITextComponent status() {
            String state = this.starting > 0 ? "STARTING" : !this.running ? "OFF" : this.rev > 0.5 ? "REVERSE" : this.rev > 0.02 ? "REVERSER MOVING" : "RUN";
            return new TextComponentTranslation("createaerodyne.status.airliner", state, Math.round(this.spool * 100),
                    Math.round(this.thrustN / 100) / 10.0, this.fuel.getFluidAmount(), this.fuelName.isEmpty() ? "-" : this.fuelName,
                    Math.round(this.rev * 100));
        }

        @Override
        java.util.Map<String, Object> statusMap() {
            java.util.Map<String, Object> m = super.statusMap();
            m.put("n1", this.spool);
            m.put("reverser", this.rev);
            m.put("running", this.running);
            m.put("starting", this.starting > 0);
            return m;
        }

        @Override
        void creativeFill() {
            FluidStack k = AdTiles.defaultFuel(this.fuel.getCapacity());
            if (k != null && (this.fuel.getFluid() == null || this.fuel.getFluid().isFluidEqual(k))) this.fuel.setFluid(k);
            this.sync();
        }

        @Override
        @SideOnly(Side.CLIENT)
        public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(4); }
    }

    static Item itemOf(Block b) { return Item.getItemFromBlock(b); }
}
