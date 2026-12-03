package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroMore;
import nl.melonstudios.create.tileentity.TileEntityBasin;
import nl.melonstudios.create.util.interfaces.IHeatProvider;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static nl.melonstudios.create.clockwork.CwGasBlocks.*;

/**
 * Clockwork phase 3 gas content (Clockwork content/logistics/gas + physicalities/gas_thruster, Apache-2.0): Smart Duct
 * (gas filter + one-way), Gas Heater, Gas Thruster, Gas Combustor, Air Intake, Gas Nozzle (gas pockets: fills an
 * envelope balloon above it with duct gas, buoyancy lifts the ship), Hose Port + Extendon Hose, Gas Crafter.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwGas3 {
    private CwGas3() { }

    // ================================================================== Smart Duct (filter + one-way)
    /**
     * Clockwork's smart duct / gas filter: only the chosen gas passes (moved by its own partial pressure, so air stays
     * behind while steam goes on), and Clockwork's input/output toggle: both ways, or one way along its axis.
     * Right-click: next gas filter; wrench: direction.
     */
    public static class SmartDuct extends AxisGasBlock {
        public SmartDuct() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.X));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AXIS).ordinal(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, m)]); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new SmartDuctTE(); }

        @Override
        public int gasFilter(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof SmartDuctTE ? ((SmartDuctTE) te).filter : -1;
        }

        @Override
        public boolean gasPasses(World world, BlockPos pos, IBlockState state, EnumFacing side, boolean out) {
            TileEntity te = world.getTileEntity(pos);
            int dir = te instanceof SmartDuctTE ? ((SmartDuctTE) te).dir : 0;
            if (dir == 0) return true;
            boolean towardsPositive = side.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE;
            return dir == 1 ? out == towardsPositive : out != towardsPositive;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz)) return true;
            if (hand != EnumHand.MAIN_HAND) return false;
            ItemStack held = player.getHeldItem(hand);
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof SmartDuctTE) || (!held.isEmpty() && !wrench(held))) return false;
            if (!world.isRemote) {
                SmartDuctTE d = (SmartDuctTE) te;
                if (wrench(held)) d.dir = (d.dir + 1) % 3;
                else d.filter = d.filter + 1 >= CwGas.N ? -1 : d.filter + 1;
                d.sync();
                world.notifyNeighborsOfStateChange(pos, this, false);
                String axis = state.getValue(AXIS).getName().toUpperCase(java.util.Locale.ROOT);
                AeroBlocks.say(player, "create.clockwork.smart_duct", d.filter < 0 ? "any gas" : CwGas.GASES.get(d.filter).name,
                        d.dir == 0 ? "both ways" : (d.dir == 1 ? "+" : "-") + axis + " only");
            }
            return true;
        }
    }

    public static class SmartDuctTE extends GasTE {
        int filter = -1, dir;

        @Override
        protected void save(NBTTagCompound t) { super.save(t); t.setInteger("Filter", this.filter); t.setInteger("Dir", this.dir); }

        @Override
        protected void load(NBTTagCompound t) {
            super.load(t);
            this.filter = t.hasKey("Filter") ? Math.max(-1, Math.min(CwGas.N - 1, t.getInteger("Filter"))) : -1;
            this.dir = Math.max(0, Math.min(2, t.getInteger("Dir")));
        }
    }

    // ================================================================== Gas Heater
    public static final PropertyInteger HEAT = PropertyInteger.create("heat", 0, 3);

    /**
     * Clockwork's Gas Heater: hot duct gas acts as a blaze burner for the basin / boiler above it. 500 K smoulders
     * (passive), 800 K kindled (heated), 1300 K seething (superheated); it takes Cfg.heaterHeatPerLevel J a tick per level from the gas.
     */
    public static class GasHeater extends GasBlockBase implements IHeatProvider {
        public GasHeater() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(HEAT, 0));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HEAT); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(HEAT); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(HEAT, m & 3); }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side != EnumFacing.UP; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new HeaterTE(); }

        @Override
        public int getHeat(World world, BlockPos pos, IBlockState state) { return Math.max(0, state.getValue(HEAT) - 1); }

        @Override
        public int boilerHeat(World world, BlockPos pos, IBlockState state) { return new int[]{0, 1, 4, 8}[state.getValue(HEAT)]; }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(HEAT) * 4; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.SOLID; }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            int h = s.getValue(HEAT);
            if (h == 0) return;
            for (int i = 0; i < h; i++)
                w.spawnParticle(h == 3 ? EnumParticleTypes.SPELL_MOB : EnumParticleTypes.FLAME, p.getX() + 0.2 + r.nextDouble() * 0.6, p.getY() + 1.02,
                        p.getZ() + 0.2 + r.nextDouble() * 0.6, h == 3 ? 0.4 : 0, h == 3 ? 0.7 : 0.01, h == 3 ? 1.0 : 0);
        }
    }

    public static class HeaterTE extends GasTE {
        @Override
        protected void serverTick(CwGas.Node n) {
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof GasHeater)) return;
            double t = n.temperature();
            int level = t >= CwContent.Cfg.heaterSeethingTemp ? 3 : t >= CwContent.Cfg.heaterKindledTemp ? 2 : t >= CwContent.Cfg.heaterSmoulderingTemp ? 1 : 0;
            // hold the level until 25 K under its threshold (no flicker while the drain and the feed balance)
            int old = s.getValue(HEAT);
            double[] th = {0, CwContent.Cfg.heaterSmoulderingTemp, CwContent.Cfg.heaterKindledTemp, CwContent.Cfg.heaterSeethingTemp};
            if (level < old && t >= th[old] - 25) level = old;
            n.heat(-level * CwContent.Cfg.heaterHeatPerLevel);
            if (old != level && this.world.getTotalWorldTime() % 10 == 0) this.world.setBlockState(this.pos, s.withProperty(HEAT, level), 3);
        }
    }

    // ================================================================== Gas Thruster
    /**
     * Clockwork's Gas Thruster: the nozzle faces out of its front; gas fed in at the back leaves through it by the
     * nozzle equations (CwGas.nozzle: choked flow, exhaust speed from the expansion) and the reaction pushes the ship
     * the other way: thrust = mdot x ve + (exit - world pressure) x area, x a gameplay multiplier (VS weighs blocks).
     * Hot, high-pressure gas (a combustor behind it) pushes far harder than cold air.
     */
    public static class GasThruster extends GasBlockBase implements IBlockForceProvider {
        @Override
        public double gasMaxTemperature(IBlockState state) { return 1900; }

        public GasThruster() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m)); }

        /** the nozzle points away from the clicked face (placed on the back of a ship it pushes forward) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side.getOpposite() : side);
        }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public double gasNozzle(World world, BlockPos pos, IBlockState state) {
            IBlockState out = world.getBlockState(pos.offset(state.getValue(FACING)));
            return out.getMaterial().isSolid() ? 0 : CwContent.Cfg.thrusterNozzleArea;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new ThrusterTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof ThrusterTE) {
                AeroBlocks.say(player, "create.clockwork.gas_thruster", Math.round(((ThrusterTE) te).force / 1000.0), Math.round(((ThrusterTE) te).speed),
                        String.format("%.2f", ((ThrusterTE) te).flow));
                if (player.isSneaking()) status(player, world, pos);
            }
            return true;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof ThrusterTE) || ((ThrusterTE) te).force <= 0) return null;
            EnumFacing f = state.getValue(FACING);
            double n = ((ThrusterTE) te).force;
            return new Vector3d(-f.getFrontOffsetX() * n, -f.getFrontOffsetY() * n, -f.getFrontOffsetZ() * n);
        }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return true; }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof ThrusterTE) || ((ThrusterTE) te).flow < 0.01) return;
            ThrusterTE t = (ThrusterTE) te;
            EnumFacing f = s.getValue(FACING);
            boolean hot = t.kelvin > 700;
            double sp = Math.min(1.2, 0.2 + t.speed / 600.0);
            int n = Math.min(10, 2 + (int) (t.flow * 6));
            for (int i = 0; i < n; i++) {
                double x = p.getX() + 0.5 + f.getFrontOffsetX() * 0.6, y = p.getY() + 0.5 + f.getFrontOffsetY() * 0.6, z = p.getZ() + 0.5 + f.getFrontOffsetZ() * 0.6;
                w.spawnParticle(hot ? EnumParticleTypes.FLAME : EnumParticleTypes.CLOUD, x + (r.nextDouble() - 0.5) * 0.2, y + (r.nextDouble() - 0.5) * 0.2, z + (r.nextDouble() - 0.5) * 0.2,
                        f.getFrontOffsetX() * sp, f.getFrontOffsetY() * sp, f.getFrontOffsetZ() * sp);
            }
            if (hot && r.nextBoolean()) w.spawnParticle(EnumParticleTypes.SMOKE_LARGE, p.getX() + 0.5 + f.getFrontOffsetX() * 1.5, p.getY() + 0.5 + f.getFrontOffsetY() * 1.5,
                    p.getZ() + 0.5 + f.getFrontOffsetZ() * 1.5, f.getFrontOffsetX() * sp * 0.5, f.getFrontOffsetY() * sp * 0.5, f.getFrontOffsetZ() * sp * 0.5);
        }
    }

    public static class ThrusterTE extends GasTE {
        /** newtons on the ship (after the multiplier and cap), exhaust speed m/s (the physics thread reads force) */
        volatile double force;
        float speed;

        @Override
        protected void serverTick(CwGas.Node n) {
            double f = n.thrust * CwContent.Cfg.thrusterForceMultiplier;
            if (CwContent.Cfg.thrusterMaxForce > 0) f = Math.min(f, CwContent.Cfg.thrusterMaxForce);
            this.force = f > 1 ? f : 0;
            this.speed = (float) n.exhaustSpeed;
        }

        @Override
        protected void save(NBTTagCompound t) { super.save(t); t.setFloat("Ve", this.speed); }

        @Override
        protected void load(NBTTagCompound t) { super.load(t); this.speed = t.getFloat("Ve"); }
    }

    // ================================================================== Gas Combustor
    /**
     * Clockwork's Gas Combustor (combustion chamber): fuel + air come in through its sides and back, a spark plug lights
     * them, the burnt gas leaves out of its front (into a thruster / gas engine / exhaust). Redstone = throttle: the
     * inlets open by signal / 15 (no signal = shut, like Clockwork). It sparks by itself every half second when the
     * mixture is too cold to burn; right-click sparks it by hand.
     */
    public static class GasCombustor extends GasBlockBase {
        @Override
        public double gasMaxTemperature(IBlockState state) { return 1900; }

        public GasCombustor() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(HFACING, EnumFacing.NORTH).withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HFACING, LIT); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(HFACING).getHorizontalIndex() | (s.getValue(LIT) ? 4 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(HFACING, EnumFacing.getHorizontal(m & 3)).withProperty(LIT, (m & 4) != 0); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(HFACING, placer.getHorizontalFacing());
        }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(LIT) ? 12 : 0; }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() != EnumFacing.Axis.Y; }

        @Override
        public double gasOpening(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            return side == state.getValue(HFACING) ? 1 : world.isBlockIndirectlyGettingPowered(pos) / 15.0;
        }

        /** burnt gas only leaves through the front; nothing comes back in through it */
        @Override
        public boolean gasPasses(World world, BlockPos pos, IBlockState state, EnumFacing side, boolean out) {
            return (side == state.getValue(HFACING)) == out;
        }

        @Override
        public double gasAmbientConductance(IBlockState state) { return 0.2; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CombustorTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz)) return true;
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof CombustorTE) {
                CwGas.Node n = CwGas.node(world, pos);
                if (n != null) ((CombustorTE) te).spark(n);
                AeroBlocks.say(player, "create.clockwork.combustor", Math.round(world.isBlockIndirectlyGettingPowered(pos) / 15.0 * 100), Math.round(((CombustorTE) te).kelvin));
            }
            return true;
        }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            if (!s.getValue(LIT)) return;
            EnumFacing f = s.getValue(HFACING);
            w.spawnParticle(EnumParticleTypes.FLAME, p.getX() + 0.5 + f.getFrontOffsetX() * 0.52, p.getY() + 0.4 + r.nextDouble() * 0.2, p.getZ() + 0.5 + f.getFrontOffsetZ() * 0.52, 0, 0, 0);
        }
    }

    public static class CombustorTE extends GasTE {
        int cooldown;

        @Override
        protected void serverTick(CwGas.Node n) {
            if (this.cooldown > 0) this.cooldown--;
            if (this.cooldown == 0 && this.world.isBlockIndirectlyGettingPowered(this.pos) > 0) {
                this.spark(n);
                this.cooldown = 10;
            }
            IBlockState s = this.world.getBlockState(this.pos);
            boolean lit = n.temperature() > 700 && n.flowOut > 0.01;
            if (s.getBlock() instanceof GasCombustor && s.getValue(LIT) != lit && this.world.getTotalWorldTime() % 10 == 0)
                this.world.setBlockState(this.pos, s.withProperty(LIT, lit), 3);
        }

        /** Clockwork CombustionSpark: heat the mixture to the lowest ignition point of a reaction it can run */
        void spark(CwGas.Node n) {
            double t = n.temperature(), need = Double.MAX_VALUE;
            for (CwGas.Reaction r : CwGas.REACTIONS) {
                boolean ok = true, any = false;
                for (int i = 0; i < CwGas.N; i++) if (r.in[i] > 0) { any = true; if (n.mass[i] < r.in[i] * 0.5) ok = false; }
                if (any && ok && t < r.minT) need = Math.min(need, r.minT);
            }
            if (need == Double.MAX_VALUE) return;
            n.energy += (need + 25 - t) * (n.gasCapacity() + n.wall);
            CwGas.react(n);
            this.world.playSound(null, this.pos, SoundEvents.ITEM_FIRECHARGE_USE, SoundCategory.BLOCKS, 0.4F, 1.3F);
        }
    }

    // ================================================================== Air Intake
    /** Clockwork's Air Intake: an open mouth that only lets air IN (to world pressure); its front must be open */
    public static class AirIntake extends CwGasBlocks.Exhaust {
        @Override
        public double gasVent(World world, BlockPos pos, IBlockState state) {
            if (world.getBlockState(pos.offset(state.getValue(FACING))).getMaterial().isSolid()) return 0;
            CwGas.Node n = CwGas.node(world, pos);
            return n != null && n.pressure() < CwGas.AMBIENT_P ? 0.5 : 0;
        }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof GasTE) || ((GasTE) te).flow < 0.02) return;
            EnumFacing f = s.getValue(FACING);
            double x = p.getX() + 0.5 + f.getFrontOffsetX() * 1.4, y = p.getY() + 0.5 + f.getFrontOffsetY() * 1.4, z = p.getZ() + 0.5 + f.getFrontOffsetZ() * 1.4;
            w.spawnParticle(EnumParticleTypes.CLOUD, x, y, z, -f.getFrontOffsetX() * 0.1, -f.getFrontOffsetY() * 0.1, -f.getFrontOffsetZ() * 0.1);
        }
    }

    // ================================================================== Gas Nozzle (gas pockets)
    /**
     * Clockwork's Gas Nozzle + balloon pockets: duct gas goes up through the nozzle into the envelope balloon above
     * (the air under Aeronautics envelope blocks, flood-filled like the hot-air burner). The pocket holds its own
     * mixture at world pressure: what does not fit spills out of the bottom, it loses heat through the cloth and seeps
     * slowly (Clockwork BalloonThermodynamics). Lift = (air it pushes aside - its own mass) x g x multiplier, so
     * aether / stellane / hot air lift, exhaust sinks. Redstone: the nozzle shuts and the balloon vents (to come down).
     */
    public static class GasNozzle extends GasBlockBase implements IBlockForceProvider {
        public GasNozzle() { super(CwGas.DUCT_VOLUME); }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side != EnumFacing.UP; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new NozzleTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof NozzleTE) {
                NozzleTE t = (NozzleTE) te;
                t.scan();
                AeroBlocks.say(player, "create.clockwork.gas_nozzle", t.volume, t.describePocket(), Math.round(t.lift / 1000.0));
                if (player.isSneaking()) status(player, world, pos);
            }
            return true;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            double lift = te instanceof NozzleTE ? ((NozzleTE) te).lift : 0;
            return lift <= 0 ? null : new Vector3d(0, lift, 0);
        }

        /** buoyancy points up in the world whatever the ship's tilt */
        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }

        @Nullable
        @Override
        public Vector3dc getCustomBlockForcePosition(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof NozzleTE ? ((NozzleTE) te).centre : null;
        }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof GasTE) || ((GasTE) te).flow < 0.01) return;
            for (int i = 0; i < 3; i++) AeroClientShim.shimmer(w, p.getX() + 0.3 + r.nextDouble() * 0.4, p.getY() + 1.1, p.getZ() + 0.3 + r.nextDouble() * 0.4);
        }
    }

    public static class NozzleTE extends GasTE {
        static final double MOUTH = 0.02;                         // m^2, the nozzle's opening into the balloon
        final double[] pocket = new double[CwGas.N];
        double pocketE;
        int volume;
        volatile Vector3d centre;
        volatile double lift;

        @Override
        protected void serverTick(CwGas.Node n) {
            if ((this.world.getTotalWorldTime() + (this.pos.hashCode() & 31)) % 40 == 0) this.scan();
            boolean venting = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
            if (this.volume <= 0) { java.util.Arrays.fill(this.pocket, 0); this.pocketE = 0; this.lift = 0; return; }
            double pAmb = CwGas.AMBIENT_P, tAmb = CwGas.AMBIENT_T;
            // 1. duct -> pocket through the mouth (only above world pressure: the balloon is open at the bottom)
            double p = n.pressure();
            if (!venting && p > pAmb) {
                double m = n.totalMass(), g = n.gammaMix(m), r = n.rMix(m), t = Math.max(1e-3, n.temperature());
                double amb = pAmb / p, crit = Math.pow(2 / (g + 1), g / (g - 1));
                double mdot = amb <= crit ? 0.8 * MOUTH * p * Math.sqrt(g / (r * t)) * Math.pow(2 / (g + 1), (g + 1) / (2 * (g - 1)))
                        : 0.8 * MOUTH * p * Math.sqrt(Math.max(0, 2 * g / (r * t * (g - 1)) * (Math.pow(amb, 2 / g) - Math.pow(amb, (g + 1) / g))));
                double kg = Math.min(mdot * CwGas.DT, m * (1 - amb) * 0.5);
                if (kg > 0) {
                    double[] gas = n.take(kg);
                    for (int i = 0; i < CwGas.N; i++) this.pocket[i] += gas[i];
                    this.pocketE += gas[CwGas.N];
                    n.accOut += kg;
                }
            }
            double m = 0, c = 0, moles = 0;
            for (int i = 0; i < CwGas.N; i++) { m += this.pocket[i]; c += this.pocket[i] * CwGas.GASES.get(i).cv; moles += this.pocket[i] * CwGas.GASES.get(i).r; }
            if (m < 1e-6 || c <= 0) { this.lift = 0; return; }
            double t = this.pocketE / c;
            // 2. at world pressure the gas fills gasVol; more than the balloon holds spills out of the bottom
            double gasVol = moles * t / pAmb, keep = 1;
            if (gasVol > this.volume) keep = this.volume / gasVol;
            // 3. Clockwork step(): seeping through the cloth (permeability x area) + venting under redstone
            double area = 4.84 * Math.pow(this.volume, 2.0 / 3.0);
            keep *= 1 - Math.min(1, CwContent.Cfg.pocketSeepPerTick * area / Math.max(1, this.volume));
            if (venting) keep *= 0.97;
            if (keep < 1) {
                for (int i = 0; i < CwGas.N; i++) this.pocket[i] *= keep;
                this.pocketE *= keep; m *= keep; c *= keep; moles *= keep;
            }
            // heat through the cloth (Clockwork heatTransferCoefficient 0.01 W/K per m^2)
            double cond = CwContent.Cfg.pocketHeatTransfer * area;
            this.pocketE += (tAmb * c - this.pocketE) * -Math.expm1(-cond * CwGas.DT / Math.max(c, 1e-9) * 20);
            t = this.pocketE / c;
            gasVol = Math.min(this.volume, moles * t / pAmb);
            double rhoAir = pAmb / (CwGas.AIR.r * tAmb) * this.airDensity();
            double f = (rhoAir * gasVol - m) * 9.81 * CwContent.Cfg.pocketForceMultiplier;
            this.lift = f > 0 ? f : 0;
        }

        double airDensity() {
            Vector3d ce = this.centre;
            if (ce == null) return 1;
            Vector3d w = new Vector3d(ce);
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(w, TransformType.SUBSPACE_TO_GLOBAL);
            return Math.min(1, Math.exp(-(w.y - this.world.getSeaLevel()) / AeroContent.Cfg.airScaleHeight));
        }

        String describePocket() {
            double m = 0, c = 0;
            for (int i = 0; i < CwGas.N; i++) { m += this.pocket[i]; c += this.pocket[i] * CwGas.GASES.get(i).cv; }
            if (m < 1e-6) return "empty";
            StringBuilder s = new StringBuilder(String.format("%.1f kg, %.0f K", m, this.pocketE / c));
            for (int i = 0; i < CwGas.N; i++) if (this.pocket[i] / m > 0.05) s.append(", ").append(CwGas.GASES.get(i).name.toLowerCase()).append(' ').append(Math.round(this.pocket[i] / m * 100)).append('%');
            return s.toString();
        }

        /** the air under the envelope, joined to the nozzle's top (same rule as the Aeronautics hot-air burner) */
        void scan() {
            BlockPos start = this.pos.up();
            int max = AeroContent.Cfg.maxBalloonVolume, n = 0;
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> todo = new ArrayDeque<>();
            double sx = 0, sy = 0, sz = 0;
            if (this.world.isAirBlock(start)) { todo.add(start); seen.add(start); }
            while (!todo.isEmpty() && n < max) {
                BlockPos c = todo.poll();
                if (!this.roofed(c)) continue;
                n++;
                sx += c.getX() + 0.5; sy += c.getY() + 0.5; sz += c.getZ() + 0.5;
                for (EnumFacing f : EnumFacing.VALUES) {
                    BlockPos o = c.offset(f);
                    if (o.getY() < start.getY() || !seen.add(o) || !this.world.isAirBlock(o)) continue;
                    todo.add(o);
                }
            }
            this.volume = n;
            this.centre = n == 0 ? null : new Vector3d(sx / n, sy / n, sz / n);
        }

        private boolean roofed(BlockPos c) {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(c);
            for (int dy = 1; dy <= 32; dy++) {
                m.setY(c.getY() + dy);
                IBlockState s = this.world.getBlockState(m);
                if (s.getBlock() instanceof AeroBlocks.Envelope || s.getBlock() instanceof AeroMore.EnvelopeShaft) return true;
                if (!this.world.isAirBlock(m)) return false;
            }
            return false;
        }

        @Override
        protected void save(NBTTagCompound t) {
            super.save(t);
            NBTTagCompound p = new NBTTagCompound();
            for (int i = 0; i < CwGas.N; i++) if (this.pocket[i] > 0) p.setDouble(CwGas.GASES.get(i).key, this.pocket[i]);
            p.setDouble("E", this.pocketE);
            t.setTag("Pocket", p);
            t.setInteger("Vol", this.volume);
            t.setDouble("Lift", this.lift);
        }

        @Override
        protected void load(NBTTagCompound t) {
            super.load(t);
            NBTTagCompound p = t.getCompoundTag("Pocket");
            for (int i = 0; i < CwGas.N; i++) this.pocket[i] = p.getDouble(CwGas.GASES.get(i).key);
            this.pocketE = p.getDouble("E");
            this.volume = t.getInteger("Vol");
            this.lift = t.getDouble("Lift");
        }
    }

    /** client particles without loading AeroClient on the server */
    static final class AeroClientShim {
        static void shimmer(World w, double x, double y, double z) {
            w.spawnParticle(EnumParticleTypes.CLOUD, x, y, z, 0, 0.05, 0);
        }
    }

    // ================================================================== Hose Port + Extendon Hose
    /**
     * Clockwork's Hose Port: two ports joined by an Extendon Hose share their gas, wherever they are - two ships, a
     * ship and a dock (refuelling). The hose hangs between them like a rope (on ships it holds like one) and snaps
     * past Cfg.hoseMaxLength. Right-click a joined port with an empty hand to take the hose off.
     */
    public static class HosePort extends GasBlockBase {
        public HosePort() {
            super(0.25);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m)); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side != state.getValue(FACING); }

        @Nullable
        @Override
        public BlockPos gasHose(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof HoseTE ? ((HoseTE) te).other : null;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new HoseTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz)) return true;
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof HoseTE)) return false;
            if (!world.isRemote) {
                HoseTE h = (HoseTE) te;
                if (h.other == null) AeroBlocks.say(player, "create.clockwork.hose_port_free");
                else {
                    h.disconnect(false);
                    if (!player.capabilities.isCreativeMode) player.inventory.addItemStackToInventory(new ItemStack(CwContent.EXTENDON_HOSE));
                    AeroBlocks.say(player, "create.clockwork.hose_port_off");
                }
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof HoseTE && ((HoseTE) te).other != null) ((HoseTE) te).disconnect(true);
            super.breakBlock(world, pos, state);
        }
    }

    public static class HoseTE extends GasTE {
        @Nullable
        BlockPos other;
        @Nullable
        UUID link;

        /** the point on the port's face the hose hangs from, in its own block space */
        Vector3d face() {
            IBlockState s = this.world.getBlockState(this.pos);
            EnumFacing f = s.getBlock() instanceof HosePort ? s.getValue(FACING) : EnumFacing.UP;
            return new Vector3d(this.pos.getX() + 0.5 + f.getFrontOffsetX() * 0.5, this.pos.getY() + 0.5 + f.getFrontOffsetY() * 0.5, this.pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.5);
        }

        Vector3d faceWorld() { return CwWand.worldOf(AeroContent.ship(this.world, this.pos), this.face()); }

        @Override
        protected void serverTick(CwGas.Node n) {
            if (this.other == null || this.world.getTotalWorldTime() % 20 != (this.pos.hashCode() & 15)) return;
            if (!this.world.isBlockLoaded(this.other)) return;
            TileEntity te = this.world.getTileEntity(this.other);
            if (!(te instanceof HoseTE) || !this.pos.equals(((HoseTE) te).other)) { this.other = null; this.link = null; this.sync(); return; }
            HoseTE o = (HoseTE) te;
            double d = this.faceWorld().distance(o.faceWorld());
            if (d > CwContent.Cfg.hoseMaxLength * 1.25) {                      // pulled too far: it snaps
                this.disconnect(true);
                this.world.playSound(null, this.pos, SoundEvents.ENTITY_LEASHKNOT_BREAK, SoundCategory.BLOCKS, 1F, 0.8F);
                return;
            }
            // the hanging hose (an entity at the middle) - respawn it if it was lost; the lower port owns it
            if (this.pos.toLong() < this.other.toLong()) {
                net.minecraft.entity.Entity e = this.link == null ? null : ((WorldServer) this.world).getEntityFromUuid(this.link);
                if (e == null || e.isDead) this.spawnHose(o);
            }
        }

        void spawnHose(HoseTE o) {
            CwWand.LinkEntity e = new CwWand.LinkEntity(this.world);
            e.rope = true;
            e.hose = true;
            PhysicsObject a = AeroContent.ship(this.world, this.pos), b = AeroContent.ship(this.world, o.pos);
            e.shipA = a == null ? null : a.getUuid();
            e.shipB = b == null ? null : b.getUuid();
            e.la = this.face();
            e.lb = o.face();
            Vector3d wa = this.faceWorld(), wb = o.faceWorld();
            e.length = Math.min(CwContent.Cfg.hoseMaxLength, wa.distance(wb) * 1.15 + 1);
            Vector3d mid = new Vector3d(wa).add(wb).mul(0.5);
            e.setPosition(mid.x, mid.y, mid.z);
            e.syncData();
            this.world.spawnEntity(e);
            this.link = e.getUniqueID();
            this.markDirty();
        }

        void disconnect(boolean dropHose) {
            BlockPos o = this.other;
            this.other = null;
            if (this.link != null && this.world instanceof WorldServer) {
                net.minecraft.entity.Entity e = ((WorldServer) this.world).getEntityFromUuid(this.link);
                if (e != null) e.setDead();
            }
            this.link = null;
            this.sync();
            if (o != null) {
                TileEntity te = this.world.getTileEntity(o);
                if (te instanceof HoseTE && this.pos.equals(((HoseTE) te).other)) {
                    HoseTE h = (HoseTE) te;
                    if (h.link != null) {
                        net.minecraft.entity.Entity e = ((WorldServer) this.world).getEntityFromUuid(h.link);
                        if (e != null) e.setDead();
                    }
                    h.other = null;
                    h.link = null;
                    h.sync();
                }
            }
            if (dropHose && o != null)
                this.world.spawnEntity(new EntityItem(this.world, this.pos.getX() + 0.5, this.pos.getY() + 1, this.pos.getZ() + 0.5, new ItemStack(CwContent.EXTENDON_HOSE)));
        }

        @Override
        protected void save(NBTTagCompound t) {
            super.save(t);
            if (this.other != null) t.setLong("Other", this.other.toLong());
            if (this.link != null) t.setUniqueId("Link", this.link);
        }

        @Override
        protected void load(NBTTagCompound t) {
            super.load(t);
            this.other = t.hasKey("Other") ? BlockPos.fromLong(t.getLong("Other")) : null;
            this.link = t.hasUniqueId("Link") ? t.getUniqueId("Link") : null;
        }
    }

    /** Clockwork's Extendon Hose: click one Hose Port, then another, to join them */
    public static class ExtendonHose extends Item {
        @Override
        public EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hx, float hy, float hz) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof HoseTE)) return EnumActionResult.PASS;
            if (world.isRemote) return EnumActionResult.SUCCESS;
            ItemStack stack = player.getHeldItem(hand);
            HoseTE here = (HoseTE) te;
            if (here.other != null) { AeroBlocks.say(player, "create.clockwork.hose_port_taken"); return EnumActionResult.FAIL; }
            NBTTagCompound tag = stack.hasTagCompound() ? stack.getTagCompound() : new NBTTagCompound();
            if (!tag.hasKey("First") || tag.getInteger("Dim") != world.provider.getDimension()) {
                tag.setLong("First", pos.toLong());
                tag.setInteger("Dim", world.provider.getDimension());
                stack.setTagCompound(tag);
                AeroBlocks.say(player, "create.clockwork.hose_first");
                return EnumActionResult.SUCCESS;
            }
            BlockPos first = BlockPos.fromLong(tag.getLong("First"));
            tag.removeTag("First");
            stack.setTagCompound(tag.hasNoTags() ? null : tag);
            TileEntity fte = world.getTileEntity(first);
            if (first.equals(pos) || !(fte instanceof HoseTE) || ((HoseTE) fte).other != null) { AeroBlocks.say(player, "create.clockwork.hose_port_taken"); return EnumActionResult.FAIL; }
            HoseTE a = (HoseTE) fte;
            double d = a.faceWorld().distance(here.faceWorld());
            if (d > CwContent.Cfg.hoseMaxLength) { AeroBlocks.say(player, "create.clockwork.hose_too_far", Math.round(d), Math.round(CwContent.Cfg.hoseMaxLength)); return EnumActionResult.FAIL; }
            a.other = pos;
            here.other = first;
            a.sync();
            here.sync();
            if (first.toLong() < pos.toLong()) a.spawnHose(here); else here.spawnHose(a);
            if (!player.capabilities.isCreativeMode) stack.shrink(1);
            AeroBlocks.say(player, "create.clockwork.hose_joined", Math.round(d * 10) / 10.0);
            world.playSound(null, pos, SoundEvents.ENTITY_LEASHKNOT_PLACE, SoundCategory.BLOCKS, 0.8F, 0.8F);
            return EnumActionResult.SUCCESS;
        }

        @Override
        public boolean hasEffect(ItemStack stack) { return stack.hasTagCompound() && stack.getTagCompound().hasKey("First"); }
    }

    // ================================================================== Gas Crafter
    /** a Gas Crafter recipe (Clockwork data/recipes/gas_crafting, with 1.12 items) */
    static final class GasRecipe {
        final String name;
        final List<Predicate<ItemStack>> items = new ArrayList<>();
        final List<Integer> counts = new ArrayList<>();
        int waterMb, heat, ticks = 100;
        final double[] gasIn = new double[CwGas.N], gasOut = new double[CwGas.N];
        double minT, maxT = Double.MAX_VALUE, maxAir = 1, minP;
        ItemStack[] results = new ItemStack[0];

        GasRecipe(String name) { this.name = name; }

        GasRecipe item(Predicate<ItemStack> p, int n) { this.items.add(p); this.counts.add(n); return this; }

        GasRecipe in(CwGas.GasType g, double kg) { this.gasIn[g.id] = kg; return this; }

        GasRecipe out(CwGas.GasType g, double kg) { this.gasOut[g.id] = kg; return this; }

        GasRecipe give(ItemStack... s) { this.results = s; return this; }
    }

    static Predicate<ItemStack> is(Item i, int meta) { return s -> s.getItem() == i && (meta < 0 || s.getMetadata() == meta); }

    static Predicate<ItemStack> ore(String name) {
        return s -> { for (int id : OreDictionary.getOreIDs(s)) if (OreDictionary.getOreName(id).equals(name)) return true; return false; };
    }

    static Predicate<ItemStack> named(String reg, int meta) {
        return s -> s.getItem().getRegistryName() != null && reg.equals(s.getItem().getRegistryName().toString()) && (meta < 0 || s.getMetadata() == meta);
    }

    static Predicate<ItemStack> potion(PotionType t) { return s -> s.getItem() == Items.POTIONITEM && PotionUtils.getPotionFromItem(s) == t; }

    static final List<GasRecipe> RECIPES = new ArrayList<>();

    static {
        CwGas.GasType STEAM = CwGas.STEAM, BOG = CwGas.BOG, EXH = CwGas.EXHAUST, STEL = CwGas.STELLANE, VIT = CwGas.VITRIOL;
        RECIPES.add(new GasRecipe("charcoal_retort").item(ore("logWood"), 1).in(STEAM, 0.025).out(BOG, 0.015).give(new ItemStack(Items.COAL, 1, 1)));
        RECIPES.get(RECIPES.size() - 1).minT = 350; RECIPES.get(RECIPES.size() - 1).maxAir = 0.1;
        GasRecipe r = new GasRecipe("coal_gasification").item(is(Items.COAL, 0), 1).in(STEAM, 0.05).out(BOG, 0.03).out(EXH, 0.05).out(STEL, 0.2);
        r.minT = 700; r.maxAir = 0.1; RECIPES.add(r);
        r = new GasRecipe("methane_reforming").item(is(Items.IRON_NUGGET, -1), 1).in(STEAM, 0.05).in(BOG, 0.05).out(EXH, 0.05).out(STEL, 0.05);
        r.minT = 900; RECIPES.add(r);
        r = new GasRecipe("phlogiston").item(is(Items.BLAZE_POWDER, -1), 1).in(STEL, 0.0667).in(VIT, 0.0333).out(CwGas.PHLOGISTON, 0.1);
        r.minT = 900; RECIPES.add(r);
        r = new GasRecipe("soot_dye").in(EXH, 0.05).give(new ItemStack(Items.DYE, 1, 0));
        r.waterMb = 100; r.maxT = 450; r.ticks = 60; RECIPES.add(r);
        for (String p : new String[]{"awkward", "mundane", "thick"}) {
            PotionType t = PotionType.getPotionTypeForName(p);
            r = new GasRecipe("vitriol_" + p).item(potion(t), 1).out(VIT, 0.05).give(new ItemStack(Items.GLASS_BOTTLE));
            r.heat = 1; RECIPES.add(r);
        }
        r = new GasRecipe("vitriol_purification").item(is(Items.ROTTEN_FLESH, -1), 1).in(VIT, 0.025).out(CwGas.OZONITE, 0.002).out(CwGas.AIR, 0.005)
                .give(new ItemStack(Items.LEATHER));
        r.minT = 500; RECIPES.add(r);
        // Clockwork's pressure mold: a duct wrapped in kelp + iron sheets at 50 bar (1.12 has no kelp: leather)
        r = new GasRecipe("pressure_mold_extendon_hose").item(named("create:duct", -1), 1).item(is(Items.LEATHER, -1), 4).item(named("create:ingredient", 24), 2);
        r.minP = 5e6; RECIPES.add(r);
    }

    /** Clockwork's Gas Crafter: on top of a basin, runs gas recipes with what is in the basin and the gas in its node */
    public static class GasCrafter extends GasBlockBase {
        public GasCrafter() { super(CwGas.DUCT_VOLUME); }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side != EnumFacing.DOWN; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CrafterTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof CrafterTE) {
                CrafterTE c = (CrafterTE) te;
                AeroBlocks.say(player, "create.clockwork.gas_crafter", c.current == null ? "-" : c.current.name, c.current == null ? 0 : c.progress * 100 / c.current.ticks);
                if (player.isSneaking()) status(player, world, pos);
            }
            return true;
        }
    }

    public static class CrafterTE extends GasTE {
        @Nullable
        GasRecipe current;
        int progress;

        @Override
        protected void serverTick(CwGas.Node n) {
            TileEntity te = this.world.getTileEntity(this.pos.down());
            if (!(te instanceof TileEntityBasin)) { this.current = null; this.progress = 0; return; }
            TileEntityBasin basin = (TileEntityBasin) te;
            if (this.current == null || !this.matches(this.current, basin, n)) {
                this.current = null;
                this.progress = 0;
                if (this.world.getTotalWorldTime() % 10 != 0) return;
                for (GasRecipe r : RECIPES) if (this.matches(r, basin, n)) { this.current = r; break; }
                return;
            }
            if (++this.progress < this.current.ticks) {
                if (this.progress % 10 == 0) ((WorldServer) this.world).spawnParticle(EnumParticleTypes.CLOUD, this.pos.getX() + 0.5, this.pos.getY() - 0.2, this.pos.getZ() + 0.5, 3, 0.2, 0.05, 0.2, 0.01);
                return;
            }
            this.craft(this.current, basin, n);
            this.progress = 0;
        }

        boolean matches(GasRecipe r, TileEntityBasin basin, CwGas.Node n) {
            double t = n.temperature(), m = n.totalMass();
            if (t < r.minT || t > r.maxT || n.pressure() < r.minP) return false;
            if (r.maxAir < 1 && m > 0 && n.mass[CwGas.AIR.id] / m > r.maxAir) return false;
            for (int i = 0; i < CwGas.N; i++) if (n.mass[i] < r.gasIn[i]) return false;
            if (r.heat > 0 && basin.getHeat() < r.heat) return false;
            if (r.waterMb > 0) {
                FluidStack w = basin.fluid.drain(new FluidStack(FluidRegistry.WATER, r.waterMb), false);
                if (w == null || w.amount < r.waterMb) return false;
            }
            for (int k = 0; k < r.items.size(); k++) {
                int have = 0;
                for (ItemStack s : basin.inventory) if (!s.isEmpty() && r.items.get(k).test(s)) have += s.getCount();
                if (have < r.counts.get(k)) return false;
            }
            return true;
        }

        void craft(GasRecipe r, TileEntityBasin basin, CwGas.Node n) {
            for (int k = 0; k < r.items.size(); k++) {
                int need = r.counts.get(k);
                for (ItemStack s : basin.inventory) {
                    if (need <= 0) break;
                    if (s.isEmpty() || !r.items.get(k).test(s)) continue;
                    int take = Math.min(need, s.getCount());
                    s.shrink(take);
                    need -= take;
                }
            }
            basin.inventory.removeIf(ItemStack::isEmpty);
            if (r.waterMb > 0) basin.fluid.drain(new FluidStack(FluidRegistry.WATER, r.waterMb), true);
            double t = n.temperature();
            for (int i = 0; i < CwGas.N; i++) if (r.gasIn[i] > 0) n.takeGas(i, r.gasIn[i]);
            for (int i = 0; i < CwGas.N; i++) if (r.gasOut[i] > 0) n.add(CwGas.GASES.get(i), r.gasOut[i], t);
            for (ItemStack res : r.results) basin.tryInsertItem(res.copy());
            if (r.name.startsWith("pressure_mold")) basin.tryInsertItem(new ItemStack(CwContent.EXTENDON_HOSE));
            basin.sync();
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_FIRE_EXTINGUISH, SoundCategory.BLOCKS, 0.3F, 1.6F);
        }

        @Override
        protected void save(NBTTagCompound t) { super.save(t); t.setInteger("Progress", this.progress); }

        @Override
        protected void load(NBTTagCompound t) { super.load(t); this.progress = t.getInteger("Progress"); }
    }

    /** /clockwork gas: what the phase-3 block there is doing (tests, command blocks) */
    static String probe(World w, BlockPos p) {
        TileEntity te = w.getTileEntity(p);
        IBlockState s = w.getBlockState(p);
        if (te instanceof ThrusterTE) return String.format(" | thrust %.0f N, ve %.0f m/s", ((ThrusterTE) te).force, ((ThrusterTE) te).speed);
        if (te instanceof NozzleTE) return String.format(" | balloon %d, pocket %s, lift %.0f N", ((NozzleTE) te).volume, ((NozzleTE) te).describePocket(), ((NozzleTE) te).lift);
        if (te instanceof HeaterTE && s.getBlock() instanceof GasHeater) return " | heat level " + s.getValue(HEAT);
        if (te instanceof CrafterTE) return " | recipe " + (((CrafterTE) te).current == null ? "-" : ((CrafterTE) te).current.name) + " " + ((CrafterTE) te).progress;
        if (te instanceof HoseTE) return " | hose to " + ((HoseTE) te).other;
        if (te instanceof CwGasBlocks.DuctTE) return " | leaks " + Integer.toBinaryString(((CwGasBlocks.DuctTE) te).leaks);
        if (te instanceof SmartDuctTE) return " | filter " + ((SmartDuctTE) te).filter + " dir " + ((SmartDuctTE) te).dir;
        return "";
    }
}
