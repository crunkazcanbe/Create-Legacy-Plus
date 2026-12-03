package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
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
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroForces;
import nl.melonstudios.create.aeronautics.AeroJoints;
import nl.melonstudios.create.aeronautics.AeroMore;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.kinetics.KineticPropagator;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.IDisplaySource;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockTorqueProvider;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clockwork's physicalities and small curiosities on VS1 (Apache-2.0 logic, our own art): Gyro, Reaction Wheel, Grip
 * Pad, Sugar Rocket, Extendon, Magnet / Electromagnet, Redstone Resistor, Clock. Every ship force goes through our
 * Aeronautics force hub (AeroForces): the tiles are Sources and call its server tick, the blocks are VS torque
 * providers that run the hub, so they work on a ship with or without a Physics Assembler.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwPhysicalities {
    private CwPhysicalities() { }

    static final PropertyDirection FACING = BlockKineticDirectionalBase.FACING;

    static Vector3d centre(BlockPos p) { return new Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5); }

    /** a server tile on a ship keeps the ship's force hub alive; returns the ship (or null) */
    @Nullable
    static PhysicsObject hubTick(TileEntity te) {
        PhysicsObject s = AeroContent.ship(te.getWorld(), te.getPos());
        if (s != null) AeroForces.serverTick(te.getWorld(), te.getPos(), s);
        return s;
    }

    static void torque(PhysicsCalculations calc, Vector3d worldTorque) {
        if (worldTorque.isFinite()) calc.addTorque(worldTorque);
    }

    // ================================================================== directional block base (facing = clicked side)
    /** six-way facing, set from the clicked face (sneak: the opposite); a VS torque provider that runs the force hub */
    public abstract static class DirBlock extends Block implements ITileEntityProvider, IBlockTorqueProvider {
        DirBlock(Material m, MapColor c) {
            super(m, c);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side.getOpposite() : side);
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
    }

    // ================================================================== Gyro
    /**
     * Clockwork's Gyro (GyroShipControl): a shaft from below spins it, and it turns its ship's deck toward level.
     * Redstone on the sides tilts the wanted "up" (north/south signals pitch it, east/west roll it, up to 90 degrees at
     * 15). Strength follows Clockwork's curve of the RPM (128 / (1 + e^(6 - RPM / 20)), 0 below ~60 RPM, full at ~256)
     * x Cfg.gyroStrength. Like Clockwork (one control per ship), only the fastest gyro on a ship works.
     */
    public static class Gyro extends BlockKineticBase implements ITileEntityProvider, IBlockTorqueProvider {
        static final AxisAlignedBB BOX = new AxisAlignedBB(1 / 16.0, 0, 1 / 16.0, 15 / 16.0, 14 / 16.0, 15 / 16.0);

        public Gyro() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return EnumFacing.Axis.Y; }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == EnumFacing.DOWN; }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new GyroTE(); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }
    }

    /** ship id -> the gyro that steers it */
    static final Map<UUID, GyroTE> GYROS = new ConcurrentHashMap<>();

    public static class GyroTE extends TileEntityKinetic implements AeroForces.Source {
        /** the wanted deck "up" in ship space */
        volatile Vector3d up = new Vector3d(0, 1, 0);
        volatile float rpm;
        @Nullable
        volatile PhysicsObject ship;

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            PhysicsObject s = hubTick(this);
            this.ship = s;
            this.rpm = Math.abs(this.getSpeed());
            int zn = this.world.getRedstonePower(this.pos.north(), EnumFacing.NORTH), zp = this.world.getRedstonePower(this.pos.south(), EnumFacing.SOUTH);
            int xn = this.world.getRedstonePower(this.pos.west(), EnumFacing.WEST), xp = this.world.getRedstonePower(this.pos.east(), EnumFacing.EAST);
            Vector3d u = new Vector3d(0, 1, 0);
            u.rotateX((zn - zp) / 15.0 * Math.PI / 2);
            u.rotateZ((xn - xp) / 15.0 * Math.PI / 2);
            this.up = u;
            if (s == null) return;
            GyroTE cur = GYROS.get(s.getUuid());
            if (cur == null || cur == this || cur.isInvalid() || cur.ship != s || cur.rpm < this.rpm) GYROS.put(s.getUuid(), this);
        }

        static double speedToForce(double rpm) { return MathHelper.clamp(128.0 / (1 + Math.exp(6 - rpm * 0.05)), 0, 100); }

        @Override
        public void physics(AeroForces.Phys p) {
            if (GYROS.get(p.ship.getUuid()) != this) return;
            double k = speedToForce(this.rpm) / 100.0 * CwContent.Cfg.gyroStrength;
            Matrix3d inertia = p.calc.getPhysMOITensor();
            Vector3d w = p.calc.getAngularVelocity();
            if (k <= 0 || inertia == null || w == null) return;
            Vector3d up = p.worldDir(this.up).normalize();
            Vector3d off = new Vector3d(w).sub(new Vector3d(up).mul(w.dot(up)));
            Vector3d alpha = up.cross(0, 1, 0, new Vector3d()).mul(4.0 * k).sub(off.mul(3.0 * k));
            torque(p.calc, inertia.transform(alpha, new Vector3d()));
        }
    }

    // ================================================================== Reaction Wheel
    /**
     * Clockwork's Reaction Wheel: a heavy flywheel on a shaft (any axis). Its spin lags the shaft (10 % of the gap a
     * tick) and it twists the ship the other way: torque = -axis x RPM x 64 x Cfg.reactionWheelEffectiveness N m.
     */
    public static class ReactionWheel extends BlockKineticRotatedPillarBase implements ITileEntityProvider, IBlockTorqueProvider {
        public ReactionWheel() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.5F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(AXIS); }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(AXIS); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AXIS).ordinal(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[meta % 3]); }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ReactionWheelTE(); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }
    }

    public static class ReactionWheelTE extends TileEntityKinetic implements AeroForces.Source {
        volatile double realSpeed;
        volatile EnumFacing.Axis axis = EnumFacing.Axis.Y;

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.isVirtual()) return;
            this.realSpeed += (this.getSpeed() - this.realSpeed) * 0.1;
            if (this.world.isRemote) return;
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof ReactionWheel) this.axis = s.getValue(BlockKineticRotatedPillarBase.AXIS);
            hubTick(this);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            double t = this.realSpeed * 64.0 * CwContent.Cfg.reactionWheelEffectiveness;
            if (t == 0) return;
            Vector3d a = p.worldDir(CwSensors.vec(EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, this.axis))).normalize();
            torque(p.calc, a.mul(-t));
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setDouble("WheelSpeed", this.realSpeed);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.realSpeed = tag.getDouble("WheelSpeed");
        }
    }

    // ================================================================== Grip Pad
    /**
     * Clockwork's Grip Pad: a rubber slab on a ship. When its face touches the ground and it gets a redstone signal it
     * grips: the touch point is held where it landed (static friction, slips past 0.35 blocks and re-grips), so a
     * rover parks on a slope or a walker plants a foot. A comparator reads 15 while it touches anything.
     */
    public static class GripPad extends DirBlock {
        public GripPad() {
            super(Material.ROCK, MapColor.BLACK);
            this.setHardness(1.0F);
            this.setSoundType(SoundType.SLIME);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(FACING)) {
                case DOWN: return new AxisAlignedBB(0, 0.5, 0, 1, 1, 1);
                case NORTH: return new AxisAlignedBB(0, 0, 0.5, 1, 1, 1);
                case SOUTH: return new AxisAlignedBB(0, 0, 0, 1, 1, 0.5);
                case WEST: return new AxisAlignedBB(0.5, 0, 0, 1, 1, 1);
                case EAST: return new AxisAlignedBB(0, 0, 0, 0.5, 1, 1);
                default: return new AxisAlignedBB(0, 0, 0, 1, 0.5, 1);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean hasComparatorInputOverride(IBlockState state) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof GripTE && ((GripTE) te).contact ? 15 : 0;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new GripTE(); }
    }

    /** ship id -> {tick, pads touching this tick, pads touching last tick} */
    static final Map<UUID, long[]> GRIP_COUNT = new ConcurrentHashMap<>();
    static final double GRIP_CONTACT = 0.08, GRIP_RELEASE = 0.14, GRIP_SLIP = 0.35;

    public static class GripTE extends LPTileBase implements ITickable, AeroForces.Source {
        boolean contact;
        @Nullable
        volatile Vector3d anchor;
        volatile Vector3d normal = new Vector3d(0, 1, 0);
        volatile int share = 1;
        private int landingCooldown;

        /** the pad face centre, ship space (cached by the server tick for the physics thread) */
        volatile Vector3d local = new Vector3d();

        @Override
        public void update() {
            if (this.world.isRemote || !(this.world.getBlockState(this.pos).getBlock() instanceof GripPad)) return;
            if (this.landingCooldown > 0) this.landingCooldown--;
            PhysicsObject ship = hubTick(this);
            EnumFacing f = this.world.getBlockState(this.pos).getValue(FACING);
            this.local = centre(this.pos).add(CwSensors.vec(f).mul(0.5));
            Vector3d at = CwSensors.toWorld(ship, new Vector3d(this.local));
            Vector3d n = CwSensors.dirToWorld(ship, CwSensors.vec(f)).normalize();
            this.normal = n;
            double reach = this.anchor != null ? GRIP_RELEASE : GRIP_CONTACT;
            Vector3d probe = new Vector3d(n).mul(reach).add(at);
            BlockPos bp = new BlockPos(MathHelper.floor(probe.x), MathHelper.floor(probe.y), MathHelper.floor(probe.z));
            IBlockState g = this.world.getBlockState(bp);
            boolean touch = ship != null && g.getCollisionBoundingBox(this.world, bp) != null;
            boolean grip = touch && this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
            if (grip) {
                Vector3d a = this.anchor;
                if (a == null || tangent(new Vector3d(a).sub(at), n).length() > GRIP_SLIP) this.anchor = at;
                long[] c = GRIP_COUNT.computeIfAbsent(ship.getUuid(), k -> new long[3]);
                long t = this.world.getTotalWorldTime();
                if (c[0] != t) { c[2] = c[1]; c[1] = 0; c[0] = t; }
                c[1]++;
                this.share = (int) Math.max(1, Math.max(c[1], c[2]));
            } else this.anchor = null;
            if (touch != this.contact) {
                if (touch && this.landingCooldown == 0) {
                    this.world.playSound(null, at.x, at.y, at.z, SoundEvents.BLOCK_SLIME_HIT, SoundCategory.BLOCKS, 0.45F, 0.7F);
                    this.landingCooldown = 10;
                }
                this.contact = touch;
                this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
                this.sync();
            }
        }

        static Vector3d tangent(Vector3d v, Vector3dc n) { return v.sub(new Vector3d(n).mul(v.dot(n))); }

        /** Clockwork's GripPadPhysics: stiff tangential spring-damper, solved semi-implicitly, capped at 35 x the load share */
        @Override
        public void physics(AeroForces.Phys p) {
            Vector3d a = this.anchor;
            if (a == null) return;
            Vector3d local = this.local;
            Vector3d n = this.normal;
            Vector3d err = tangent(new Vector3d(a).sub(p.worldPos(local)), n);
            Vector3d vel = tangent(p.velocityAt(local), n);
            double load = p.mass() * 9.81 / this.share;
            double dt = 1 / 60.0, k = load * 240, d = load * 32;
            Vector3d f = err.mul(k).sub(vel.mul(d + k * dt)).div(1 + this.share / p.mass() * dt * (d + k * dt));
            double cap = load * CwContent.Cfg.gripPadFriction;
            if (f.length() > cap) f.normalize(cap);
            p.push(local, f);
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setBoolean("Contact", this.contact); }

        @Override
        protected void load(NBTTagCompound tag) { this.contact = tag.getBoolean("Contact"); }
    }

    // ================================================================== Sugar Rocket
    /**
     * Clockwork's Sugar Rocket: a block of fuel. Right-click with Sugar to pack more in (+1 s burn, +1 power each);
     * Flint and Steel / a Fire Charge (ours: also a redstone pulse) lights it and every rocket beside it facing the
     * same way. It pushes its ship toward its facing with power x Cfg.sugarRocketThrust x 10 N while it burns, then
     * crumbles and lights the next rocket in line ahead of it (stages).
     */
    public static class SugarRocket extends DirBlock {
        public SugarRocket() {
            super(Material.TNT, MapColor.SNOW);
            this.setHardness(0.5F);
            this.setSoundType(SoundType.CLOTH);
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(p, placer));
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new RocketTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof RocketTE)) return false;
            RocketTE r = (RocketTE) te;
            ItemStack held = player.getHeldItem(hand);
            if (held.getItem() == Items.SUGAR) {
                if (!world.isRemote && !r.burning && r.cooldown == 0) {
                    r.burnTime += 20;
                    r.burnPower++;
                    r.cooldown = 4;
                    if (!player.capabilities.isCreativeMode) held.shrink(1);
                    r.sync();
                    AeroBlocks.say(player, "create.clockwork.sugar_rocket", r.burnPower, r.burnTime / 20.0);
                }
                return true;
            }
            boolean flint = held.getItem() == Items.FLINT_AND_STEEL, charge = held.getItem() == Items.FIRE_CHARGE;
            if (!flint && !charge) return false;
            if (!world.isRemote && !r.burning) {
                ignite(world, pos, state);
                if (flint) held.damageItem(1, player);
                else if (!player.capabilities.isCreativeMode) held.shrink(1);
                world.playSound(null, pos, flint ? SoundEvents.ITEM_FLINTANDSTEEL_USE : SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 1F, 1F);
            }
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block block, BlockPos from) {
            if (world.isRemote) return;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof RocketTE)) return;
            boolean on = world.isBlockIndirectlyGettingPowered(pos) > 0;
            RocketTE r = (RocketTE) te;
            if (on && !r.wasPowered && !r.burning) ignite(world, pos, state);
            r.wasPowered = on;
        }

        /** Clockwork's triggerAdjacent: every rocket joined to this one across its facing (same facing) lights together */
        static void ignite(World w, BlockPos start, IBlockState state) {
            EnumFacing f = state.getValue(FACING);
            java.util.ArrayDeque<BlockPos> open = new java.util.ArrayDeque<>();
            java.util.Set<BlockPos> seen = new java.util.HashSet<>();
            java.util.List<RocketTE> hit = new java.util.ArrayList<>();
            open.add(start);
            int power = 0;
            while (!open.isEmpty() && seen.size() < 256) {
                BlockPos p = open.poll();
                if (!seen.add(p)) continue;
                IBlockState s = w.getBlockState(p);
                TileEntity te = w.getTileEntity(p);
                if (!(s.getBlock() instanceof SugarRocket) || s.getValue(FACING) != f || !(te instanceof RocketTE)) continue;
                hit.add((RocketTE) te);
                power = Math.max(power, ((RocketTE) te).burnPower);
                for (EnumFacing d : EnumFacing.VALUES) if (d.getAxis() != f.getAxis()) open.add(p.offset(d));
            }
            for (RocketTE r : hit) r.ignite(20 * power, power);
        }
    }

    public static class RocketTE extends LPTileBase implements ITickable, AeroForces.Source {
        int burnTime = 20, burnPower = 1, progress, cooldown;
        volatile boolean burning;
        boolean wasPowered;
        volatile EnumFacing facing = EnumFacing.UP;

        void ignite(int time, int power) {
            if (this.burning) return;
            this.burning = true;
            this.burnTime = time;
            this.burnPower = power;
            this.progress = 0;
            Vector3d at = CwSensors.toWorld(AeroContent.ship(this.world, this.pos), centre(this.pos));
            this.world.playSound(null, at.x, at.y, at.z, SoundEvents.ENTITY_FIREWORK_LAUNCH, SoundCategory.BLOCKS, 1.0F, 0.05F);
            this.sync();
        }

        @Override
        public void update() {
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof SugarRocket)) return;
            this.facing = s.getValue(FACING);
            if (this.world.isRemote) {
                if (this.burning) this.flames();
                return;
            }
            if (this.cooldown > 0) this.cooldown--;
            hubTick(this);
            if (!this.burning) return;
            if (++this.progress < this.burnTime) return;
            this.burning = false;
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.4F, 0.35F);
            BlockPos next = this.pos.offset(this.facing);
            TileEntity n = this.world.getTileEntity(next);
            IBlockState ns = this.world.getBlockState(next);
            if (n instanceof RocketTE && ns.getBlock() instanceof SugarRocket && ns.getValue(FACING) == this.facing) ((RocketTE) n).ignite(this.burnTime, this.burnPower);
            this.world.destroyBlock(this.pos, false);
        }

        @SideOnly(Side.CLIENT)
        private void flames() {
            Random r = this.world.rand;
            EnumFacing back = this.facing.getOpposite();
            double x = this.pos.getX() + 0.5 + back.getFrontOffsetX() * 0.55, y = this.pos.getY() + 0.5 + back.getFrontOffsetY() * 0.55,
                    z = this.pos.getZ() + 0.5 + back.getFrontOffsetZ() * 0.55;
            double v = 0.15 + 0.05 * this.burnPower;
            for (int i = 0; i < 4; i++)
                this.world.spawnParticle(EnumParticleTypes.FLAME, x, y, z, back.getFrontOffsetX() * v + (r.nextDouble() - 0.5) * 0.15,
                        back.getFrontOffsetY() * v + (r.nextDouble() - 0.5) * 0.15, back.getFrontOffsetZ() * v + (r.nextDouble() - 0.5) * 0.15);
            this.world.spawnParticle(EnumParticleTypes.SMOKE_LARGE, x, y, z, back.getFrontOffsetX() * v * 2, back.getFrontOffsetY() * v * 2, back.getFrontOffsetZ() * v * 2);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            if (!this.burning) return;
            p.pushLocal(centre(this.pos), CwSensors.vec(this.facing).mul(this.burnPower * CwContent.Cfg.sugarRocketThrust * 10.0));
        }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setBoolean("Burning", this.burning);
            tag.setInteger("BurnProgress", this.progress);
            tag.setInteger("BurnTime", this.burnTime);
            tag.setInteger("BurnPower", this.burnPower);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            this.burning = tag.getBoolean("Burning");
            this.progress = tag.getInteger("BurnProgress");
            this.burnTime = tag.hasKey("BurnTime") ? tag.getInteger("BurnTime") : 20;
            this.burnPower = tag.hasKey("BurnPower") ? tag.getInteger("BurnPower") : 1;
        }
    }

    // ================================================================== Extendon
    /**
     * Clockwork's Extendon: a gas-filled ram between two Extendons (on two ships, or a ship and the ground). The rod
     * length is Clockwork's ideal-gas cylinder: the gas in each end, let out to the outside air pressure, fills a
     * cylinder of 1 m^2 section (height = 4 V / pi, V = p x volume / 1 atm); both ends add up (clamped 1.5 ..
     * Cfg.extendonMaxLength), and the length follows it at up to 4 blocks a second. Pump gas in (ducts on any side but
     * the front) and it pushes the ends apart; let it out and it pulls them in. Link: right-click one Extendon with an
     * empty hand, then the other (sneak + empty hand unlinks). The coordinator's hose item will replace this click link.
     */
    public static class Extendon extends DirBlock implements CwGas.GasBlock {
        public Extendon() {
            super(Material.IRON, MapColor.ADOBE);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side != state.getValue(FACING); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ExtendonTE(); }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof ExtendonTE && !world.isRemote && AeroContent.ship(world, pos) == null) ((ExtendonTE) te).unlink();
            CwGas.remove(world, pos);
            super.breakBlock(world, pos, state);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (world.isRemote || !(te instanceof ExtendonTE)) return true;
            ((ExtendonTE) te).click(player);
            return true;
        }
    }

    /** extendon id -> live tile [server, client] */
    @SuppressWarnings("unchecked")
    static final Map<UUID, ExtendonTE>[] EXTENDONS = new Map[]{new ConcurrentHashMap<>(), new ConcurrentHashMap<>()};
    static final Map<UUID, UUID> EXTENDON_PICKED = new ConcurrentHashMap<>();

    public static class ExtendonTE extends LPTileBase implements ITickable, AeroForces.Source {
        UUID self = UUID.randomUUID();
        @Nullable
        volatile UUID partner;
        volatile double length = 2, target = 2;
        @Nullable
        volatile PhysicsObject ship;
        private double sentLength;

        /** the rod end, ship space; cached each tick (the physics thread reads it) */
        volatile Vector3d attachPt = new Vector3d();

        Vector3d attach() {
            if (this.world == null) return new Vector3d(this.attachPt);
            IBlockState s = this.world.getBlockState(this.pos);
            EnumFacing f = s.getBlock() instanceof Extendon ? s.getValue(FACING) : EnumFacing.UP;
            return centre(this.pos).add(CwSensors.vec(f).mul(0.5));
        }

        Vector3d worldAttach() { return CwSensors.toWorld(this.ship, this.attach()); }

        @Nullable
        ExtendonTE partner() {
            ExtendonTE t = this.partner == null ? null : EXTENDONS[this.world.isRemote ? 1 : 0].get(this.partner);
            return t == null || t.isInvalid() || t.getWorld() != this.world ? null : t;
        }

        /** Clockwork's gasToDistance: the end's gas let out to 1 atm, as a cylinder of 1 m^2 section */
        double gasLength() {
            CwGas.Node n = CwGas.node(this.world, this.pos);
            if (n == null) return 0;
            double v = n.pressure() * n.volume / CwGas.AMBIENT_P;
            double h = 4 * v / Math.PI;
            return Double.isFinite(h) ? Math.max(0, h) : 0;
        }

        void click(EntityPlayer player) {
            if (player.isSneaking()) {
                this.unlink();
                AeroBlocks.say(player, "create.clockwork.extendon_unlinked");
                return;
            }
            if (this.partner != null) {
                AeroBlocks.say(player, "create.clockwork.extendon_status", String.format("%.1f", this.length), String.format("%.1f", this.target),
                        String.format("%.2f", this.gasNodePressure() / 1e5));
                return;
            }
            UUID first = EXTENDON_PICKED.remove(player.getUniqueID());
            ExtendonTE o = first == null ? null : EXTENDONS[0].get(first);
            if (o == null || o == this || o.isInvalid() || o.partner != null) {
                EXTENDON_PICKED.put(player.getUniqueID(), this.self);
                EXTENDONS[0].put(this.self, this);
                AeroBlocks.say(player, "create.clockwork.extendon_picked");
                return;
            }
            this.ship = AeroContent.ship(this.world, this.pos);
            o.ship = AeroContent.ship(o.world, o.pos);
            double d = this.worldAttach().distance(o.worldAttach());
            if (d > CwContent.Cfg.extendonMaxLength) {
                AeroBlocks.say(player, "create.clockwork.extendon_too_far", String.format("%.1f", d));
                return;
            }
            this.length = o.length = Math.max(1.5, d);
            this.partner = o.self;
            o.partner = this.self;
            this.sync();
            o.sync();
            AeroBlocks.say(player, "create.clockwork.extendon_linked", String.format("%.1f", this.length));
        }

        double gasNodePressure() {
            CwGas.Node n = CwGas.node(this.world, this.pos);
            return n == null ? 0 : n.pressure();
        }

        void unlink() {
            ExtendonTE o = this.partner();
            if (o != null) { o.partner = null; o.sync(); }
            this.partner = null;
            this.sync();
        }

        @Override
        public void update() {
            EXTENDONS[this.world.isRemote ? 1 : 0].put(this.self, this);
            if (this.world.isRemote) return;
            this.attachPt = this.attach();
            this.ship = hubTick(this);
            ExtendonTE o = this.partner();
            if (o == null) return;
            // both ends work out the same length; the one with the smaller id leads, the other copies it
            if (this.self.compareTo(o.self) < 0) {
                this.target = MathHelper.clamp(this.gasLength() + o.gasLength(), 1.5, CwContent.Cfg.extendonMaxLength);
                this.length += MathHelper.clamp(this.target - this.length, -0.2, 0.2);
                o.length = this.length;
                o.target = this.target;
            }
            if (this.world.getTotalWorldTime() % 5 == 0 && Math.abs(this.length - this.sentLength) > 0.02) {
                this.sentLength = this.length;
                this.sync();
            }
        }

        @Override
        public void physics(AeroForces.Phys p) {
            ExtendonTE o = this.partner();
            if (o == null) return;
            AeroJoints.link(p, new Vector3d(this.attachPt), o.ship, new Vector3d(o.attachPt), this.length, CwContent.Cfg.extendonStiffnessHz, 0.7, false);
        }

        @Override
        public AxisAlignedBB getRenderBoundingBox() { return INFINITE_EXTENT_AABB; }

        @Override
        protected void save(NBTTagCompound tag) {
            tag.setUniqueId("Self", this.self);
            if (this.partner != null) tag.setUniqueId("Partner", this.partner);
            tag.setDouble("Length", this.length);
        }

        @Override
        protected void load(NBTTagCompound tag) {
            if (tag.hasUniqueId("Self")) this.self = tag.getUniqueId("Self");
            this.partner = tag.hasUniqueId("Partner") ? tag.getUniqueId("Partner") : null;
            this.length = tag.hasKey("Length") ? tag.getDouble("Length") : 2;
        }
    }

    // ================================================================== Magnet / Electromagnet
    /**
     * Clockwork's Magnet and Electromagnet, as thin variants of our Aeronautics Redstone Magnet (AeroJoints.MagnetTE:
     * magnets on different ships - or a ship and the ground - pull each other, Cfg.magnetForce x a/15 x b/15 / d^2).
     * The Electromagnet IS that block with Clockwork's look (strength = redstone); the Magnet is always at full strength.
     * They pull on the Aeronautics magnets too.
     */
    public static class Magnet extends AeroJoints.RedstoneMagnet {
        final boolean permanent;

        public Magnet(boolean permanent) {
            this.permanent = permanent;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return this.permanent ? new PermanentMagnetTE() : new AeroJoints.MagnetTE(); }
    }

    public static class PermanentMagnetTE extends AeroJoints.MagnetTE {
        @Override
        protected int strength() { return 15; }
    }

    // ================================================================== Redstone Resistor
    /**
     * Clockwork's Redstone Resistor: an encased shaft whose far side turns at the signal's share of the input -
     * MAX_TO_NONE (default): ratio = (15 - signal) / 15, NONE_TO_MAX: signal / 15 (rounded to tenths, as Clockwork).
     * Right-click with an empty hand to switch. Built on our Analog Transmission (same re-linking on signal changes).
     */
    public static class Resistor extends AeroMore.Transmission {
        public Resistor() { super(false); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new ResistorTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty() || player.isSneaking()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof ResistorTE)) return false;
            if (world.isRemote) return true;
            ResistorTE r = (ResistorTE) te;
            KineticPropagator.handleRemoved(world, pos, r);
            r.noneToMax = !r.noneToMax;
            r.markDirty();
            world.scheduleUpdate(pos, this, 1);
            AeroBlocks.say(player, "create.clockwork.resistor_" + (r.noneToMax ? "none_to_max" : "max_to_none"));
            return true;
        }
    }

    public static class ResistorTE extends AeroMore.TransmissionTE {
        boolean noneToMax;

        @Override
        public float getRotationSpeedModifier(EnumFacing side) {
            if (!this.hasSource() || side == this.getSourceFacing() || this.world == null) return 1.0F;
            int p = this.world.isBlockIndirectlyGettingPowered(this.pos);
            float r = (this.noneToMax ? p : 15 - p) / 15.0F;
            return Math.round(r * 10) / 10.0F;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setBoolean("NoneToMax", this.noneToMax);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.noneToMax = tag.getBoolean("NoneToMax");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeBoolean(this.noneToMax);
        }

        @Override
        public void readPacket(ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.noneToMax = buf.readBoolean();
        }
    }

    // ================================================================== Clock
    public static final PropertyDirection HFACING = BlockHorizontal.FACING;

    /**
     * Clockwork's Clock: a wall placard face showing the world's time (hour and minute hands; the second hand runs on
     * real seconds) and ticking quietly. Facing = the side the dial looks at.
     */
    public static class Clock extends Block implements ITileEntityProvider {
        public Clock() {
            super(Material.WOOD, MapColor.WOOD);
            this.setHardness(1.0F);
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
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(HFACING, side.getAxis().isHorizontal() ? side : placer.getHorizontalFacing().getOpposite());
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(HFACING, r.rotate(s.getValue(HFACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(HFACING)) {
                case SOUTH: return new AxisAlignedBB(0, 0, 0, 1, 1, 3 / 16.0);
                case WEST: return new AxisAlignedBB(13 / 16.0, 0, 0, 1, 1, 1);
                case EAST: return new AxisAlignedBB(0, 0, 0, 3 / 16.0, 1, 1);
                default: return new AxisAlignedBB(0, 0, 13 / 16.0, 1, 1, 1);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == s.getValue(HFACING).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ClockTE(); }
    }

    public static class ClockTE extends TileEntity implements ITickable, IDisplaySource {
        boolean tock;

        @Override
        public void update() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 20 != 0) return;
            this.tock = !this.tock;
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_ON, SoundCategory.BLOCKS, 0.15F, this.tock ? 1.6F : 1.9F);
        }

        /** {hours 0..12, minutes 0..60} of the world clock (dawn = 6:00) */
        static double[] time(World w) {
            long t = w.getWorldTime() % 24000;
            double hours = (t / 1000.0 + 6) % 12;
            return new double[]{hours, (t % 1000) / 1000.0 * 60};
        }

        @Override
        public String displayText() {
            long t = (this.world.getWorldTime() % 24000 + 6000) % 24000;
            return "TIME|" + String.format("%02d:%02d", t / 1000, (t % 1000) * 60 / 1000);
        }
    }
}
