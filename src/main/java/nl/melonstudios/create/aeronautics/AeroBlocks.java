package nl.melonstudios.create.aeronautics;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockColored;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.block.IBlockTorqueProvider;
import org.valkyrienskies.mod.common.network.MessageStartPiloting;
import org.valkyrienskies.mod.common.network.MessageStopPiloting;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.piloting.ITileEntityPilotable;
import org.valkyrienskies.mod.common.piloting.PilotControlsMessage;
import org.valkyrienskies.mod.common.ships.block_relocation.BlockFinder;
import org.valkyrienskies.mod.common.ships.chunk_claims.ShipChunkAllocator;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Aeronautics port blocks. Behaviour ported from Create Simulated's PhysicsAssemblerBlock and Create Aeronautics'
 * BasePropellerBlockEntity (thrust = config thrust x RPM), HotAirBurnerBlockEntity + Balloon (lift = hot air volume
 * under an envelope), the Levitite block and the steering/helm controls - code MIT, by the Simulated Team. The forces
 * go into Valkyrien Skies through its IBlockForceProvider / IBlockTorqueProvider hooks, which its physics thread polls.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AeroBlocks {
    private AeroBlocks() { }

    public static void say(EntityPlayer p, String key, Object... args) {
        p.sendStatusMessage(new TextComponentTranslation(key, args), true);
    }

    // ================================================================== Physics Assembler
    /**
     * Right-click: every connected block (not dirt/stone/water - VS's spawn blacklist) becomes one physics ship.
     * On a ship: right-click lands it (aligns to the grid, puts the blocks back); sneak + right-click drops/raises
     * the anchor (physics off = it hangs still in the air).
     */
    public static class PhysicsAssembler extends Block implements ITileEntityProvider, IBlockTorqueProvider {
        public PhysicsAssembler() {
            super(Material.IRON, MapColor.YELLOW);
            this.setHardness(2.0F).setResistance(6.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AssemblerTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            if (world.isRemote) return true;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof AssemblerTE) || !(player instanceof EntityPlayerMP)) return true;
            AssemblerTE a = (AssemblerTE) te;
            PhysicsObject ship = AeroContent.ship(world, pos);
            if (ship == null) {
                if (ShipChunkAllocator.isBlockInShipyard(pos)) return true;
                a.wantPhysics = true;
                a.sync();
                AeroShips.landContraptions(AeroShips.tilesAround(world, pos, 8192));      // rotors go back to blocks first: VS copies blocks only
                ValkyrienUtils.assembleShipAsOrderedByPlayer(world, (EntityPlayerMP) player, pos, BlockFinder.BlockFinderType.FIND_ALLOWED_BLOCKS);
                world.playSound(null, pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.8F, 0.6F);
                say(player, "create.aeronautics.assembled");
                return true;
            }
            if (player.isSneaking()) {
                a.wantPhysics = !a.wantPhysics;
                ship.setPhysicsEnabled(a.wantPhysics);
                a.sync();
                say(player, a.wantPhysics ? "create.aeronautics.anchor_up" : "create.aeronautics.anchor_down");
            } else {
                a.wantPhysics = false;
                a.sync();
                AeroShips.landContraptions(AeroShips.shipTiles(ship));
                ship.setPhysicsEnabled(true);
                ship.setShipAligningToGrid(true);
                ship.setDeconstructState(PhysicsObject.DeconstructState.DECONSTRUCT_NORMAL);
                world.playSound(null, pos, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.8F, 0.6F);
                say(player, "create.aeronautics.disassembling");
            }
            return true;
        }

        /** physics thread: every fan / vent / wheel / rope / staff push on this ship (AeroForces hub) */
        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }
    }

    /** remembers "this ship should fly" through the block copy into the shipyard and switches VS physics on */
    public static class AssemblerTE extends LPTileBase implements ITickable {
        boolean wantPhysics;
        /** null = not looked yet; flips when the blocks move into / out of the shipyard */
        @Nullable
        private Boolean onShip;
        private int resetIn = -1;

        @Override
        public void update() {
            if (this.world.isRemote) return;
            if (this.resetIn > 0 && --this.resetIn == 0) resetKinetics(this.world, this.pos);
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship != null) AeroForces.serverTick(this.world, this.pos, ship);
            if (this.world.getTotalWorldTime() % 5 != 0) return;
            boolean now = ship != null;
            if (this.onShip == null || this.onShip != now) { this.onShip = now; this.resetIn = 10; }
            if (ship != null && this.wantPhysics && !ship.isPhysicsEnabled() && ship.getDeconstructState() == PhysicsObject.DeconstructState.NOT_DECONSTRUCTING)
                ship.setPhysicsEnabled(true);
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setBoolean("WantPhysics", this.wantPhysics); }

        @Override
        protected void load(NBTTagCompound tag) { this.wantPhysics = tag.getBoolean("WantPhysics"); }
    }

    /**
     * After a copy into (or out of) the shipyard every kinetic tile still names its old network / source. Forget it
     * and let every tile re-attach, so motors on board start a fresh network at the new place - what Create does when
     * a contraption puts its blocks down.
     */
    static void resetKinetics(World world, BlockPos centre) {
        int r = 48;
        java.util.List<TileEntityKinetic> found = new java.util.ArrayList<>();
        for (TileEntity te : new java.util.ArrayList<>(world.loadedTileEntityList))
            if (te instanceof TileEntityKinetic && !te.isInvalid() && te.getPos().distanceSq(centre) <= r * r) found.add((TileEntityKinetic) te);
        for (TileEntityKinetic k : found) k.clearKineticInformation();
        for (TileEntityKinetic k : found)
            if (k instanceof nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase) ((nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase) k).updateGeneratedRotation();
        for (TileEntityKinetic k : found) { k.updateSpeed = true; k.sync(); }
    }

    // ================================================================== Propellers (andesite / wooden / smart)
    public enum PropKind { ANDESITE, WOODEN, SMART, AUGER }

    /**
     * FACING = the blades' side; the shaft goes in at the back. Spinning "forward" blows air out the front.
     * Andesite: Cfg.propellerThrustPerRpm. Wooden: lighter, Cfg.woodenPropellerThrustPerRpm. Smart (brass): a redstone
     * signal tilts its thrust up to Cfg.smartPropellerMaxTilt degrees (horizontal ones aim up, vertical ones aim north).
     */
    public static class Propeller extends BlockKineticDirectionalBase implements ITileEntityProvider, IBlockForceProvider {
        final PropKind kind;

        public Propeller(PropKind kind) {
            super(kind == PropKind.WOODEN ? Material.WOOD : Material.ROCK, kind == PropKind.WOODEN ? MapColor.WOOD : kind == PropKind.SMART ? MapColor.GOLD : MapColor.STONE);
            this.kind = kind;
            this.setHardness(2.0F);
            this.setSoundType(kind == PropKind.WOODEN ? SoundType.WOOD : kind == PropKind.SMART ? SoundType.METAL : SoundType.STONE);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropellerTE(); }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            return side == state.getValue(FACING).getOpposite();
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        double thrustPerRpm() {
            return this.kind == PropKind.WOODEN ? AeroContent.Cfg.woodenPropellerThrustPerRpm
                    : this.kind == PropKind.SMART ? AeroContent.Cfg.smartPropellerThrustPerRpm
                    : this.kind == PropKind.AUGER ? AeroContent.Cfg.augerThrustPerRpm : AeroContent.Cfg.propellerThrustPerRpm;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PropellerTE)) return null;
            double t = ((PropellerTE) te).thrust;
            if (t == 0) return null;
            return thrustDir(state.getValue(FACING), ((PropellerTE) te).tilt).mul(t);
        }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return true; }
    }

    /** the axis a smart propeller tilts about (also used by the renderer) */
    static EnumFacing tiltAxis(EnumFacing f) {
        return f.getAxis() == EnumFacing.Axis.Y ? EnumFacing.EAST : f.rotateY();
    }

    /** unit push direction (toward the propeller's back) tilted by `tilt` radians */
    static Vector3d thrustDir(EnumFacing f, double tilt) {
        Vector3d d = new Vector3d(-f.getFrontOffsetX(), -f.getFrontOffsetY(), -f.getFrontOffsetZ());
        if (tilt != 0) {
            EnumFacing a = tiltAxis(f);
            d.rotateAxis(-tilt, a.getFrontOffsetX(), a.getFrontOffsetY(), a.getFrontOffsetZ());
        }
        return d;
    }

    public static class PropellerTE extends TileEntityKinetic {
        /** newtons pushing the ship toward the propeller's back; read by the VS physics thread */
        volatile double thrust;
        /** smart propeller: redstone 0-15 (synced) and the current tilt in radians */
        int aim;
        volatile double tilt;

        /** add-on hook (Heavy Machinery variable-pitch propeller): thrust share of the blade pitch, -1 (reverse) .. 1 */
        protected double pitchFactor() { return 1; }

        PropKind kind() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof Propeller ? ((Propeller) s.getBlock()).kind : PropKind.ANDESITE;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.isVirtual() || this.world == null) return;
            float speed = this.getSpeed();
            if (this.kind() == PropKind.SMART) {
                if (!this.world.isRemote && this.world.getTotalWorldTime() % 4 == 0) {
                    int p = this.world.isBlockIndirectlyGettingPowered(this.pos);
                    if (p != this.aim) { this.aim = p; this.sync(); }
                }
                double target = Math.toRadians(this.aim / 15.0 * AeroContent.Cfg.smartPropellerMaxTilt);
                this.tilt += (target - this.tilt) * 0.15;
            }
            if (this.world.isRemote) {
                if (speed != 0 && this.world.rand.nextInt(Math.max(1, 6 - (int) Math.abs(speed / 48))) == 0) this.puff(speed);
                return;
            }
            Block b = this.getState().getBlock();
            double perRpm = b instanceof Propeller ? ((Propeller) b).thrustPerRpm() : AeroContent.Cfg.propellerThrustPerRpm;
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (this.kind() == PropKind.AUGER && !this.inWater(ship)) perRpm = 0;          // a screw only bites in water
            this.thrust = speed * perRpm * AeroForces.throttle(ship) * this.pitchFactor();
            if (speed != 0 && this.world.getTotalWorldTime() % 2 == 0) this.blow(ship, speed);
        }

        /** is the world around this block (where the ship really is) water? */
        boolean inWater(@Nullable PhysicsObject ship) {
            Vector3d w = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
            if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(w, TransformType.SUBSPACE_TO_GLOBAL);
            return this.world.getBlockState(new BlockPos(w.x, w.y, w.z)).getMaterial() == Material.WATER;
        }

        /** the air (or water) it throws pushes mobs, players and items in front of it, like an encased fan */
        private void blow(@Nullable PhysicsObject ship, float speed) {
            EnumFacing f = this.getState().getValue(Propeller.FACING);
            double reach = Math.min(AeroContent.Cfg.airflowReach, Math.abs(speed) / 32.0);
            if (reach < 0.5) return;
            Vector3d out = thrustDir(f, this.tilt).mul(-Math.signum(speed));                 // the wind goes against the thrust
            Vector3d from = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
            if (ship != null) {
                ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(from, TransformType.SUBSPACE_TO_GLOBAL);
                ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(out, TransformType.SUBSPACE_TO_GLOBAL);
            }
            Vector3d to = new Vector3d(out).mul(reach).add(from);
            AxisAlignedBB box = new AxisAlignedBB(from.x, from.y, from.z, to.x, to.y, to.z).grow(0.6);
            double push = AeroContent.Cfg.airflowStrength * Math.min(1, Math.abs(speed) / 128.0);
            for (net.minecraft.entity.Entity e : this.world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class, box)) {
                if (e instanceof EntityPlayer && ((EntityPlayer) e).isSpectator() || e.isRiding()) continue;
                double d = Math.max(1, new Vector3d(e.posX, e.posY, e.posZ).distance(from));
                e.motionX += out.x * push / d; e.motionY += out.y * push / d; e.motionZ += out.z * push / d;
                e.fallDistance = 0;
                e.velocityChanged = true;
            }
        }

        private void puff(float speed) {
            EnumFacing f = this.getState().getValue(Propeller.FACING);
            Vector3d d = thrustDir(f, this.tilt).mul(-Math.signum(speed) * 0.3);
            double x = this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.7 + (this.world.rand.nextDouble() - 0.5) * 0.8;
            double y = this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.7 + (this.world.rand.nextDouble() - 0.5) * 0.8;
            double z = this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.7 + (this.world.rand.nextDouble() - 0.5) * 0.8;
            this.world.spawnParticle(EnumParticleTypes.CLOUD, x, y, z, d.x, d.y, d.z);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("Aim", this.aim);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.aim = tag.getInteger("Aim");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeByte(this.aim);
        }

        @Override
        public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.aim = buf.readByte();
        }
    }

    // ================================================================== Hot Air Burner + Envelope
    public static final PropertyBool LIT = PropertyBool.create("lit");

    /**
     * Heats the air above it. Every air block that has an envelope somewhere straight above it and is joined to the
     * burner's top counts as balloon. Like Create's blaze burner it needs fuel: furnace fuel by hand or by hopper /
     * funnel (Cfg.burnerNeedsFuel), a blaze cake makes it seethe (x1.5). Output 0-15: empty hand +1, sneak -1, a
     * redstone signal raises it, a helm's Space / X steps it. Every heater under one balloon shares it: each keeps up
     * to Cfg.burnerCapacity blocks hot, lift = min(volume, sum of what they heat) x Cfg.hotAirLiftPerBlock, acting at
     * the balloon's centre (so a balloon above the hull keeps the ship upright like a pendulum).
     */
    public static class HotAirBurner extends Block implements ITileEntityProvider, IBlockForceProvider {
        public HotAirBurner() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.0F).setResistance(6.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, LIT); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(LIT) ? 1 : 0; }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(LIT, (meta & 1) != 0); }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(LIT) ? 13 : 0; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new BurnerTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof BurnerTE)) return false;
            BurnerTE b = (BurnerTE) te;
            ItemStack held = player.getHeldItem(hand);
            if (!held.isEmpty() && !b.accepts(held)) return false;
            if (world.isRemote) return true;
            if (!held.isEmpty()) {
                ItemStack left = b.useItem(held.copy(), player);
                if (!player.capabilities.isCreativeMode) player.setHeldItem(hand, left);
            } else b.level = MathHelper.clamp(b.level + (player.isSneaking() ? -1 : 1), 0, 15);
            b.scan();
            b.sync();
            b.status(player);
            return true;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof BurnerTE)) return null;
            double lift = ((BurnerTE) te).lift;
            return lift <= 0 ? null : new Vector3d(0, lift, 0);
        }

        /** hot air pushes straight up in the world, whatever the ship's tilt */
        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }

        @Nullable
        @Override
        public Vector3dc getCustomBlockForcePosition(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof BurnerTE ? ((BurnerTE) te).centre : null;
        }
    }

    /** balloon (key = its lowest block) -> heater pos -> {heated blocks, world tick} */
    static final Map<Long, Map<BlockPos, double[]>> BALLOONS = new ConcurrentHashMap<>();

    public static class BurnerTE extends LPTileBase implements ITickable, IItemHandler {
        int level;
        /** 0..1(.5 seething), follows the output slowly (air takes time to heat and cool) */
        volatile double heat;
        volatile int volume;
        volatile Vector3d centre;
        /** newtons of lift this heater gives right now (its share of the balloon) */
        volatile double lift;
        int redstone;
        /** burner: ticks of fuel left (furnace burn time) and seething ticks left (blaze cake) */
        int fuel, seethe;
        private float burnt;
        private long balloon = Long.MIN_VALUE;
        int sharedBy = 1;

        /** what this heater does to a balloon: x hot-air lift per heated block (steam: Cfg.steamLiftFactor) */
        double gasFactor() { return 1.0; }

        /** fuel / water / heat present? (a missing fuel stops it) */
        boolean canRun() { return !AeroContent.Cfg.burnerNeedsFuel || this.fuel > 0; }

        /** the output 0..1 is running at: use up fuel */
        void consume(double out) {
            if (!AeroContent.Cfg.burnerNeedsFuel) return;
            this.burnt += (float) out;
            while (this.burnt >= 1 && this.fuel > 0) { this.burnt -= 1; this.fuel--; }
            if (this.seethe > 0) this.seethe--;
        }

        int output() { return Math.max(this.level, this.redstone); }

        @Override
        public void update() {
            if (this.world.isRemote) {
                IBlockState s = this.world.getBlockState(this.pos);
                if (s.getBlock() instanceof HotAirBurner && s.getValue(LIT)) this.effects();
                return;
            }
            long t = this.world.getTotalWorldTime();
            if (t % 20 == 0) { this.scan(); this.redstone = this.world.isBlockIndirectlyGettingPowered(this.pos); }
            if (t % 5 == 0) {
                int keys = AeroContent.helmKeys(AeroContent.ship(this.world, this.pos), t);
                if (keys > 0 && (keys & (AeroContent.UP | AeroContent.DOWN)) != 0) {
                    int was = this.level;
                    this.level = MathHelper.clamp(this.level + ((keys & AeroContent.UP) != 0 ? 1 : -1), 0, 15);
                    if (was != this.level) this.markDirty();
                }
            }
            boolean run = this.output() > 0 && this.canRun();
            double target = run ? this.output() / 15.0 * (this.seethe > 0 ? 1.5 : 1.0) : 0;
            if (run) this.consume(this.output() / 15.0);
            this.heat += (target - this.heat) * 0.02;
            if (Math.abs(target - this.heat) < 1e-3) this.heat = target;
            this.share(t);
            boolean lit = target > 0;
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof HotAirBurner && s.getValue(LIT) != lit) {
                this.world.setBlockState(this.pos, s.withProperty(LIT, lit), 3);
            }
            if (t % 100 == 0) this.markDirty();
        }

        /** our part of the balloon's lift: every heater keeps up to Cfg.burnerCapacity blocks hot */
        private void share(long t) {
            double mine = this.heat * AeroContent.Cfg.burnerCapacity;
            if (this.volume == 0 || this.balloon == Long.MIN_VALUE) { this.lift = 0; return; }
            Map<BlockPos, double[]> heaters = BALLOONS.computeIfAbsent(this.balloon, k -> new ConcurrentHashMap<>());
            heaters.put(this.pos, new double[]{mine, t});
            double total = 0;
            int n = 0;
            for (Map.Entry<BlockPos, double[]> e : heaters.entrySet()) {
                if (t - (long) e.getValue()[1] > 40) { heaters.remove(e.getKey()); continue; }
                total += e.getValue()[0];
                n++;
            }
            this.sharedBy = Math.max(1, n);
            double scale = total <= this.volume ? 1 : this.volume / total;       // more heat than balloon: capped
            this.lift = mine * scale * this.gasFactor() * AeroContent.Cfg.hotAirLiftPerBlock * this.airDensity();
        }

        BlockPos balloonStart() { return this.pos.up(); }

        /** thinner air up high lifts less, so every output level has a height it settles at */
        double airDensity() {
            Vector3d c = this.centre;
            if (c == null) return 1;
            Vector3d w = new Vector3d(c);
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(w, TransformType.SUBSPACE_TO_GLOBAL);
            return Math.min(1, Math.exp(-(w.y - this.world.getSeaLevel()) / AeroContent.Cfg.airScaleHeight));
        }

        /** flood-fill the hot air above the heater (see HotAirBurner) */
        void scan() {
            BlockPos start = this.balloonStart();
            int max = AeroContent.Cfg.maxBalloonVolume;
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> todo = new ArrayDeque<>();
            int n = 0;
            long key = Long.MAX_VALUE;
            double sx = 0, sy = 0, sz = 0;
            if (this.world.isAirBlock(start)) { todo.add(start); seen.add(start); }
            while (!todo.isEmpty() && n < max) {
                BlockPos c = todo.poll();
                if (!this.roofed(c)) continue;          // air escapes here: not balloon, and do not spread from it
                n++;
                key = Math.min(key, c.toLong());
                sx += c.getX() + 0.5; sy += c.getY() + 0.5; sz += c.getZ() + 0.5;
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos o = c.offset(f);
                    if (o.getY() < start.getY() || !seen.add(o) || !this.world.isAirBlock(o)) continue;
                    todo.add(o);
                }
            }
            this.volume = n;
            this.balloon = n == 0 ? Long.MIN_VALUE : key;
            this.centre = n == 0 ? null : new Vector3d(sx / n, sy / n, sz / n);
        }

        private boolean roofed(BlockPos c) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(c);
            for (int dy = 1; dy <= 32; dy++) {
                m.setY(c.getY() + dy);
                IBlockState s = this.world.getBlockState(m);
                if (s.getBlock() instanceof Envelope || s.getBlock() instanceof AeroMore.EnvelopeShaft) return true;
                if (!this.world.isAirBlock(m)) return false;
            }
            return false;
        }

        /** client: flames + the hot-air shimmer rising into the balloon */
        void effects() {
            java.util.Random r = this.world.rand;
            double x = this.pos.getX() + 0.5 + (r.nextDouble() - 0.5) * 0.3, y = this.pos.getY() + 0.9, z = this.pos.getZ() + 0.5 + (r.nextDouble() - 0.5) * 0.3;
            this.world.spawnParticle(EnumParticleTypes.FLAME, x, y, z, 0, 0.06 + r.nextDouble() * 0.04, 0);
            if (r.nextInt(3) == 0) this.world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, y + 0.3, z, 0, 0.05, 0);
            if (r.nextInt(2) == 0) AeroClient.shimmer(this.world, x + (r.nextDouble() - 0.5) * 0.6, y + 0.4, z + (r.nextDouble() - 0.5) * 0.6);
        }

        // ---- fuel (Create blaze burner style)
        boolean accepts(ItemStack s) {
            return isCake(s) || TileEntityFurnace.getItemBurnTime(s) > 0;
        }

        static boolean isCake(ItemStack s) {
            return !s.isEmpty() && net.minecraftforge.oredict.OreDictionary.containsMatch(true, net.minecraftforge.oredict.OreDictionary.getOres("create:blazecake"), s);
        }

        /** feed one item; returns what is left in the hand */
        ItemStack useItem(ItemStack s, @Nullable EntityPlayer p) {
            if (isCake(s)) {
                this.seethe = 4000;
                this.fuel = Math.max(this.fuel, 4000);
            } else {
                int burn = TileEntityFurnace.getItemBurnTime(s);
                if (burn <= 0 || this.fuel + burn > AeroContent.Cfg.burnerMaxFuel) return s;
                this.fuel += burn;
            }
            this.world.playSound(null, this.pos, SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.BLOCKS, 0.5F, 1.2F);
            ItemStack container = s.getItem().getContainerItem(s);
            s.shrink(1);
            if (!container.isEmpty() && p != null && !p.inventory.addItemStackToInventory(container)) p.dropItem(container, false);
            return s;
        }

        String heatName() {
            return this.heat <= 0.01 ? "cold" : this.seethe > 0 ? "seething" : this.heat < 0.5 ? "smouldering" : "kindled";
        }

        void status(EntityPlayer p) {
            say(p, "create.aeronautics.burner_status2", this.output(), this.heatName(), this.fuel / 20, this.volume, this.sharedBy);
        }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing f) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, f);
        }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing f) {
            return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this : super.getCapability(cap, f);
        }

        // hoppers / funnels / chutes: a one-slot fuel input that burns straight away
        @Override
        public int getSlots() { return 1; }

        @Override
        public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !this.accepts(stack)) return stack;
            int burn = isCake(stack) ? 0 : TileEntityFurnace.getItemBurnTime(stack);
            if (!isCake(stack) && this.fuel + burn > AeroContent.Cfg.burnerMaxFuel) return stack;
            if (simulate) { ItemStack r = stack.copy(); r.shrink(1); return r; }
            ItemStack r = this.useItem(stack.copy(), null);
            this.markDirty();
            return r;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @Override
        public int getSlotLimit(int slot) { return 64; }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setInteger("Level", this.level); tag.setDouble("Heat", this.heat);
            tag.setInteger("Fuel", this.fuel); tag.setInteger("Seethe", this.seethe);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.level = tag.getInteger("Level"); this.heat = tag.getDouble("Heat");
            this.fuel = tag.getInteger("Fuel"); this.seethe = tag.getInteger("Seethe");
        }
    }

    /** balloon cloth, 16 colours like wool; weighs nothing to VS (AeroContent.tuneMasses) */
    public static class Envelope extends BlockColored {
        public Envelope() {
            super(Material.CLOTH);
            this.setHardness(0.8F);
            this.setSoundType(SoundType.CLOTH);
        }
    }

    // ================================================================== Levitite
    /** a magic floating rock: pushes up with Cfg.levititeLift newtons, straight up in the world */
    public static class Levitite extends Block implements IBlockForceProvider {
        public Levitite() {
            super(Material.ROCK, MapColor.PINK);
            this.setHardness(1.5F).setResistance(6.0F);
            this.setSoundType(SoundType.GLASS);
            this.setLightLevel(0.4F);
        }

        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            return new Vector3d(0, AeroContent.Cfg.levititeLift, 0);
        }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }
    }

    // ================================================================== Physics Helm
    public static final PropertyDirection HFACING = BlockHorizontal.FACING;

    /**
     * Stand behind the wheel and right-click it (on an assembled ship): W/S throttle every propeller on board (Ctrl =
     * full), A/D turn, Space / X raise / lower every hot air burner, Left Shift lets go (Valkyrien Skies' pilot keys,
     * rebindable under Controls > Valkyrien Skies). The helm itself adds the turning torque and, while held, keeps the
     * deck level - like Simulated's steering wheel and Aeronautics' gyroscopic bearing working together.
     */
    public static class Helm extends Block implements ITileEntityProvider, IBlockTorqueProvider {
        public Helm() {
            super(Material.WOOD, MapColor.WOOD);
            this.setHardness(1.5F);
            this.setSoundType(SoundType.WOOD);
            this.setDefaultState(this.blockState.getBaseState().withProperty(HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HFACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(HFACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(HFACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(HFACING, placer.getHorizontalFacing());   // wheel faces away from you
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(HFACING, r.rotate(s.getValue(HFACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(HFACING))); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        private static final AxisAlignedBB BOX = new AxisAlignedBB(1 / 16.0, 0, 1 / 16.0, 15 / 16.0, 15 / 16.0, 15 / 16.0);

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new HelmTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            if (world.isRemote) return true;
            TileEntity te = world.getTileEntity(pos);
            PhysicsObject ship = AeroContent.ship(world, pos);
            if (ship == null) { say(player, "create.aeronautics.helm_no_ship"); return true; }
            if (!(te instanceof HelmTE) || player.isRiding()) return true;
            // VS hands us the player in ship space here; mounting must happen with world coordinates (as VS's own chairs do)
            Vector3d p = new Vector3d(player.posX, player.posY, player.posZ);
            ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
            player.posX = p.x; player.posY = p.y; player.posZ = p.z;
            seat(player, pos, state, ship);
            ((HelmTE) te).setPilotEntity(player);
            ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(p, TransformType.GLOBAL_TO_SUBSPACE);
            player.posX = p.x; player.posY = p.y; player.posZ = p.z;
            say(player, "create.aeronautics.helm_taken");
            return true;
        }

        /** put the player (world coordinates) on the seat behind the wheel */
        static void seat(EntityPlayer player, BlockPos pos, IBlockState state, PhysicsObject ship) {
            EnumFacing f = state.getValue(HFACING);
            Vector3d seat = new Vector3d(pos.getX() + 0.5 - f.getFrontOffsetX() * 0.9, pos.getY(), pos.getZ() + 0.5 - f.getFrontOffsetZ() * 0.9);
            ValkyrienUtils.fixEntityToShip(player, seat, ship);
        }

        @Override
        @SideOnly(Side.CLIENT)
        public void addInformation(ItemStack stack, @Nullable World world, java.util.List<String> tooltip, net.minecraft.client.util.ITooltipFlag flag) {
            AeroClient.helmTooltip(tooltip);
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof HelmTE) ((HelmTE) te).onBlockBroken();
            super.breakBlock(world, pos, state);
        }

        /** physics thread: turn rate controller about the deck's up axis + level assist (pitch / roll) */
        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            PhysicsObject ship = calc.getParent();
            if (ship == null) return null;
            TileEntity te = ship.getWorld().getTileEntity(pos);
            if (!(te instanceof HelmTE) || ((HelmTE) te).pilot == null) return null;
            AeroForces.Hub hub = AeroForces.HUBS.get(ship.getUuid());
            if (hub != null && hub.wheels > 0) return null;          // a rover steers with its wheels
            int keys = ((HelmTE) te).keys;
            Matrix3d inertia = calc.getPhysMOITensor();
            Vector3d w = calc.getAngularVelocity();
            if (inertia == null || w == null) return null;
            Vector3d up = new Vector3d(0, 1, 0);
            ship.getShipTransformationManager().getCurrentPhysicsTransform().transformDirection(up, TransformType.SUBSPACE_TO_GLOBAL);
            double wUp = w.dot(up);
            double turn = ((keys & AeroContent.LEFT) != 0 ? 1 : 0) - ((keys & AeroContent.RIGHT) != 0 ? 1 : 0);
            Vector3d alpha = new Vector3d(up).mul((turn * AeroContent.Cfg.helmYawRate - wUp) * 2.0);
            if (AeroContent.Cfg.helmLevelAssist) {
                Vector3d tilt = up.cross(0, 1, 0, new Vector3d());               // axis * sin(angle) toward upright
                Vector3d wTilt = new Vector3d(w).sub(new Vector3d(up).mul(wUp));
                alpha.add(tilt.mul(4.0)).sub(wTilt.mul(3.0));
            }
            return inertia.transform(alpha, new Vector3d());
        }
    }

    /**
     * the pilot seat logic of VS's TileEntityPilotableImpl, re-done here so we never extend a VS class. The pilot is
     * saved: after a world reload the helm puts the same player back on the seat and VS's pilot link is re-sent.
     */
    public static class HelmTE extends LPTileBase implements ITickable, ITileEntityPilotable {
        @Nullable
        volatile UUID pilot;
        volatile int keys;
        /** loaded from disk with a pilot: re-seat / re-link them once they are back */
        private boolean relink;
        /** ticks to wait once the pilot is back: the client must know the ship before VS's start-piloting message */
        private int relinkDelay;
        /** the throttle the pilot left it at: held while a redstone signal reaches the helm (synced for the HUD) */
        double cruise;

        void setCruise(double c) {
            if (Math.abs(c - this.cruise) < 0.04) return;
            this.cruise = c;
            this.sync();
        }

        /** client: wheel angle in degrees (+ = turned left, as the pilot sees it), eased toward the held A/D */
        float wheel, prevWheel;
        /** server: the keys last sent to clients (everyone watching sees the wheel turn, not only the pilot) */
        private int sentKeys;

        @Override
        public void update() {
            if (this.world.isRemote) {
                this.prevWheel = this.wheel;
                int turn = ((this.keys & AeroContent.LEFT) != 0 ? 1 : 0) - ((this.keys & AeroContent.RIGHT) != 0 ? 1 : 0);
                // held: spin the wheel round (a ship's wheel takes turns, up to 1.5 of them); let go: it runs back to centre
                if (turn != 0) this.wheel = MathHelper.clamp(this.wheel + turn * 12F, -540F, 540F);
                else this.wheel -= Math.signum(this.wheel) * Math.min(Math.abs(this.wheel), 6F + Math.abs(this.wheel) * 0.08F);
                if (this.pilot != null) AeroClient.helmTick(this);
                return;
            }
            if (this.keys != this.sentKeys) { this.sentKeys = this.keys; this.sync(); }
            if (this.pilot == null) return;
            EntityPlayer p = this.getPilotEntity();
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship == null) {                                          // landed: don't leave the pilot on a VS seat of a ship that is gone
                if (p != null && p.isRiding()) p.dismountRidingEntity();
                this.setPilotEntity(null);
                return;
            }
            if (p == null) return;                                       // not back yet (world loading / relog): keep the seat
            if (this.relink) {
                // VS's client sets the piloted position even when it does not know the ship yet, and then crashes the
                // connection on the next key (null ship id): wait 3 s, and send it once more later to repair that state
                this.relinkDelay++;
                if (this.relinkDelay == 60) {
                    if (!p.isRiding()) seatAgain(p, ship);
                    if (p instanceof EntityPlayerMP) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStartPiloting(this.pos), (EntityPlayerMP) p);
                } else if (this.relinkDelay >= 140) {
                    this.relink = false;
                    if (p instanceof EntityPlayerMP) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStartPiloting(this.pos), (EntityPlayerMP) p);
                }
                if (this.relinkDelay < 60) return;
            } else if (!p.isRiding()) {
                this.setPilotEntity(null);
                return;
            }
            AeroContent.reportHelm(ship, this.world.getTotalWorldTime(), this.keys);
            if (this.world.getTotalWorldTime() % 20 == 0) this.measureLift(ship);
        }

        /** full-burner balloon lift as % of the ship's weight, for the pilot HUD (-1 = no burners / unknown) */
        int liftPct = -1;

        private void measureLift(PhysicsObject ship) {
            double lift = 0;
            for (TileEntity te : AeroShips.shipTiles(ship)) {
                if (!(te instanceof BurnerTE)) continue;
                BurnerTE b = (BurnerTE) te;
                if (b.volume > 0) lift += Math.min(AeroContent.Cfg.burnerCapacity, b.volume / (double) Math.max(1, b.sharedBy))
                        * b.gasFactor() * AeroContent.Cfg.hotAirLiftPerBlock * b.airDensity();
            }
            double weight = ship.getInertiaData() == null ? 0 : ship.getInertiaData().getGameTickMass() * 9.81;
            int pct = lift <= 0 || weight <= 0 ? -1 : (int) Math.round(lift / weight * 100);
            if (pct != this.liftPct) { this.liftPct = pct; this.sync(); }
        }

        private void seatAgain(EntityPlayer p, PhysicsObject ship) {
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof Helm) Helm.seat(p, this.pos, s, ship);
        }

        @Override
        public void onPilotControlsMessage(PilotControlsMessage message, EntityPlayerMP sender) {
            if (sender.getUniqueID().equals(this.pilot)) this.keys = message.getUsedControls();
        }

        @Nullable
        @Override
        public EntityPlayer getPilotEntity() { return this.pilot == null ? null : this.world.getPlayerEntityByUUID(this.pilot); }

        @Override
        public void setPilotEntity(@Nullable EntityPlayer player) {
            if (!this.world.isRemote) {
                EntityPlayer old = this.getPilotEntity();
                if (old instanceof EntityPlayerMP && old != player) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStopPiloting(this.pos), (EntityPlayerMP) old);
                if (player instanceof EntityPlayerMP) ValkyrienSkiesMod.controlNetwork.sendTo(new MessageStartPiloting(this.pos), (EntityPlayerMP) player);
            }
            this.pilot = player == null ? null : player.getUniqueID();
            this.keys = 0;
            this.relink = false;
            if (!this.world.isRemote) this.sync();
        }

        @Override
        public void playerWantsToStopPiloting(EntityPlayer player) {
            if (player == this.getPilotEntity()) {
                this.setPilotEntity(null);
                player.dismountRidingEntity();
            }
        }

        @Nullable
        @Override
        public PhysicsObject getParentPhysicsEntity() { return AeroContent.ship(this.world, this.pos); }

        @Override
        public void onBlockBroken() {
            EntityPlayer p = this.getPilotEntity();
            if (p != null) p.dismountRidingEntity();
            this.setPilotEntity(null);
        }

        @Override
        public void onStartTileUsage() { }

        @Override
        public void onStopTileUsage() { }

        @Override
        protected void save(NBTTagCompound tag) {
            if (this.pilot != null) tag.setUniqueId("Pilot", this.pilot);
            tag.setDouble("Cruise", this.cruise);
            tag.setInteger("LiftPct", this.liftPct);
            tag.setInteger("Keys", this.keys);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.cruise = tag.getDouble("Cruise");
            this.liftPct = tag.hasKey("LiftPct") ? tag.getInteger("LiftPct") : -1;
            if (this.world != null && this.world.isRemote) this.keys = tag.getInteger("Keys");   // for the wheel; never restore stale keys from disk
            this.pilot = tag.hasUniqueId("Pilot") ? tag.getUniqueId("Pilot") : null;
            this.relink = this.pilot != null;
            this.relinkDelay = 0;
        }
    }

    // ================================================================== render-only part
    public static class RenderPart extends Block {
        public RenderPart() {
            super(Material.ROCK);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockKineticDirectionalBase.FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockKineticDirectionalBase.FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, EnumFacing.VALUES[(meta & 7) % 6]); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }
}
