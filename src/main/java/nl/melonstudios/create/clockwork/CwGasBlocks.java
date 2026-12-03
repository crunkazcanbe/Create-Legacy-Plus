package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityFurnace;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.block.BlockKineticBase;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Clockwork's gas blocks on the {@link CwGas} network (Clockwork content/logistics/gas, Apache-2.0): Duct, Valve
 * Duct, Pump Duct, Redstone Duct, Gas Tank, Creative Gas Generator, Exhaust, Air Compressor, Coal Burner, Gas Engine
 * and the Gas Backtank. Sneak + right-click any of them with an empty hand: pressure, temperature, mixture, flow.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwGasBlocks {
    private CwGasBlocks() { }

    public static final PropertyBool[] SIDES = {PropertyBool.create("down"), PropertyBool.create("up"), PropertyBool.create("north"),
            PropertyBool.create("south"), PropertyBool.create("west"), PropertyBool.create("east")};
    public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class);
    public static final PropertyBool OPEN = PropertyBool.create("open");
    public static final PropertyBool POWERED = PropertyBool.create("powered");
    public static final PropertyBool LIT = PropertyBool.create("lit");
    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyDirection HFACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);

    static void status(EntityPlayer player, World world, BlockPos pos) {
        CwGas.Node n = CwGas.node(world, pos);
        if (n != null) AeroBlocks.say(player, "create.clockwork.gas_status", world.getBlockState(pos).getBlock().getLocalizedName(), n.describe());
    }

    static boolean wrench(ItemStack s) { return !s.isEmpty() && s.getItem() == nl.melonstudios.create.init.ItemInit.WRENCH; }

    // ================================================================== shared tile: node summary for the client
    public static class GasTE extends LPTileBase implements ITickable {
        /** bar, K, kg/s, colour of the main gas (synced every half second when it changed) */
        public float bar = 1.013F, kelvin = 293, flow;
        public int color = CwGas.AIR.color;

        @Override
        public void update() {
            if (this.world.isRemote) { this.clientTick(); return; }
            CwGas.Node n = CwGas.node(this.world, this.pos);
            if (n == null) return;
            this.serverTick(n);
            if ((this.world.getTotalWorldTime() + (this.pos.hashCode() & 7)) % 10 == 0) this.refresh(n);
        }

        void refresh(CwGas.Node n) {
            float b = (float) (n.pressure() / 1e5), k = (float) n.temperature(), f = (float) Math.max(n.flowIn, n.flowOut);
            int c = CwGas.AIR.color;
            double best = 0, m = n.totalMass();
            for (int i = 0; i < CwGas.N; i++) if (n.mass[i] > best) { best = n.mass[i]; c = CwGas.GASES.get(i).color; }
            if (m <= 0) c = 0;
            if (Math.abs(b - this.bar) > 0.02 || Math.abs(k - this.kelvin) > 2 || Math.abs(f - this.flow) > 0.01 || c != this.color || this.extraChanged()) {
                this.bar = b; this.kelvin = k; this.flow = f; this.color = c;
                this.sync();
            }
        }

        boolean extraChanged() { return false; }

        protected void serverTick(CwGas.Node n) { }

        protected void clientTick() { }

        @Override
        protected void save(NBTTagCompound t) {
            t.setFloat("Bar", this.bar); t.setFloat("K", this.kelvin); t.setFloat("Flow", this.flow); t.setInteger("Color", this.color);
        }

        @Override
        protected void load(NBTTagCompound t) {
            if (t.hasKey("Bar")) { this.bar = t.getFloat("Bar"); this.kelvin = t.getFloat("K"); this.flow = t.getFloat("Flow"); this.color = t.getInteger("Color"); }
        }
    }

    // ================================================================== base block
    public static class GasBlockBase extends Block implements ITileEntityProvider, CwGas.GasBlock {
        final double volume;

        public GasBlockBase(double volume) {
            super(Material.IRON, MapColor.ADOBE);
            this.volume = volume;
            this.setHardness(2.0F).setResistance(6.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public double gasVolume(IBlockState state) { return this.volume; }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return true; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new GasTE(); }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            CwGas.remove(world, pos);
            super.breakBlock(world, pos, state);
        }

        @Override
        public void onBlockExploded(World world, BlockPos pos, net.minecraft.world.Explosion explosion) {
            super.onBlockExploded(world, pos, explosion);
            breachAround(world, pos);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.isSneaking() || !player.getHeldItem(hand).isEmpty()) return false;
            if (!world.isRemote) status(player, world, pos);
            return true;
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
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }
    }

    /** both sides open towards each other (for the duct arms) */
    static boolean linked(IBlockAccess w, BlockPos p, EnumFacing f) {
        if (!(w instanceof World)) return false;
        World world = (World) w;
        IBlockState a = w.getBlockState(p), b = w.getBlockState(p.offset(f));
        return a.getBlock() instanceof CwGas.GasBlock && b.getBlock() instanceof CwGas.GasBlock
                && ((CwGas.GasBlock) a.getBlock()).gasConnects(world, p, a, f)
                && ((CwGas.GasBlock) b.getBlock()).gasConnects(world, p.offset(f), b, f.getOpposite());
    }

    // ================================================================== Duct
    /** Clockwork's Duct: joins every gas block around it; wrench a side to close / open it */
    public static class Duct extends GasBlockBase {
        static final AxisAlignedBB CORE = new AxisAlignedBB(3 / 16D, 3 / 16D, 3 / 16D, 13 / 16D, 13 / 16D, 13 / 16D);

        public Duct() {
            super(CwGas.DUCT_VOLUME);
            IBlockState d = this.blockState.getBaseState();
            for (PropertyBool p : SIDES) d = d.withProperty(p, false);
            this.setDefaultState(d);
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SIDES); }

        @Override
        public int getMetaFromState(IBlockState s) { return 0; }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            for (EnumFacing f : EnumFacing.VALUES) s = s.withProperty(SIDES[f.getIndex()], linked(w, p, f));
            return s;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new DuctTE(); }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            TileEntity te = world.getTileEntity(pos);
            return !(te instanceof DuctTE) || ((((DuctTE) te).closed | ((DuctTE) te).leaks) & (1 << side.getIndex())) == 0;
        }

        /** Clockwork DuctPipeNode: every broken-open side lets out a sixth of the gas a tick */
        @Override
        public double gasLeak(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof DuctTE ? Integer.bitCount(((DuctTE) te).leaks) / 6.0 : 0;
        }

        /** hissing jets out of the broken sides */
        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof DuctTE) || ((DuctTE) te).leaks == 0) return;
            DuctTE d = (DuctTE) te;
            for (EnumFacing f : EnumFacing.VALUES) {
                if ((d.leaks & (1 << f.getIndex())) == 0) continue;
                double sp = Math.min(0.4, 0.05 + Math.max(0, d.bar - 1) * 0.05);
                for (int i = 0; i < 3; i++)
                    w.spawnParticle(EnumParticleTypes.CLOUD, p.getX() + 0.5 + f.getFrontOffsetX() * 0.4, p.getY() + 0.5 + f.getFrontOffsetY() * 0.4,
                            p.getZ() + 0.5 + f.getFrontOffsetZ() * 0.4, f.getFrontOffsetX() * sp + (r.nextDouble() - 0.5) * 0.03,
                            f.getFrontOffsetY() * sp + (r.nextDouble() - 0.5) * 0.03, f.getFrontOffsetZ() * sp + (r.nextDouble() - 0.5) * 0.03);
            }
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand == EnumHand.MAIN_HAND && wrench(player.getHeldItem(hand)) && !player.isSneaking()) {
                TileEntity te = world.getTileEntity(pos);
                if (!world.isRemote && te instanceof DuctTE && ((DuctTE) te).leaks != 0) {
                    // Clockwork: the screwdriver seals a leak (we use the wrench): the side it was aimed at, else any
                    DuctTE d = (DuctTE) te;
                    int bit = (d.leaks & (1 << side.getIndex())) != 0 ? 1 << side.getIndex() : Integer.lowestOneBit(d.leaks);
                    d.leaks &= ~bit;
                    d.sync();
                    world.notifyNeighborsOfStateChange(pos, this, false);
                    AeroBlocks.say(player, "create.clockwork.duct_sealed");
                    return true;
                }
                if (!world.isRemote && te instanceof DuctTE) {
                    ((DuctTE) te).closed ^= 1 << side.getIndex();
                    ((DuctTE) te).sync();
                    world.notifyNeighborsOfStateChange(pos, this, false);
                }
                return true;
            }
            return super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            AxisAlignedBB b = CORE;
            for (EnumFacing f : EnumFacing.VALUES) if (linked(w, p, f)) b = b.union(CORE.offset(f.getFrontOffsetX() * 3 / 16D, f.getFrontOffsetY() * 3 / 16D, f.getFrontOffsetZ() * 3 / 16D));
            return b;
        }
    }

    public static class DuctTE extends GasTE {
        int closed;
        /** sides torn open by an explosion / a neighbour that burst or melted (Clockwork DuctConnectionType.LEAK) */
        public int leaks;

        @Override
        protected void save(NBTTagCompound t) { super.save(t); t.setInteger("Closed", this.closed); t.setInteger("Leaks", this.leaks); }

        @Override
        protected void load(NBTTagCompound t) {
            int old = this.closed | this.leaks << 6;
            super.load(t);
            this.closed = t.getInteger("Closed");
            this.leaks = t.getInteger("Leaks");
            if (old != (this.closed | this.leaks << 6) && this.world != null && this.world.isRemote) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
        }
    }

    /** a gas block at `pos` blew up / melted / was blown away: the ducts joined to it are left open on that side */
    public static void breachAround(World world, BlockPos pos) {
        if (world.isRemote) return;
        for (EnumFacing f : EnumFacing.VALUES) {
            TileEntity te = world.getTileEntity(pos.offset(f));
            if (!(te instanceof DuctTE)) continue;
            DuctTE d = (DuctTE) te;
            int bit = 1 << f.getOpposite().getIndex();
            if ((d.closed & bit) != 0 || (d.leaks & bit) != 0) continue;
            d.leaks |= bit;
            d.sync();
        }
    }

    // ================================================================== axis blocks (valve, redstone duct, gas engine)
    public abstract static class AxisGasBlock extends GasBlockBase {
        AxisGasBlock(double volume) {
            super(volume);
        }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(AXIS); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            // line up with a duct it is placed against, else with the look direction
            return this.getStateFromMeta(meta).withProperty(AXIS, placer.isSneaking() ? EnumFacing.getDirectionFromEntityLiving(p, placer).getAxis() : side.getAxis());
        }
    }

    /** Clockwork's Valve Duct: right-click opens / shuts it; redstone closes it in proportion (15 = shut) */
    public static class ValveDuct extends AxisGasBlock {
        public ValveDuct() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Y).withProperty(OPEN, true));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, OPEN); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AXIS).ordinal() | (s.getValue(OPEN) ? 4 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, m & 3)]).withProperty(OPEN, (m & 4) != 0); }

        @Override
        public double gasOpening(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            return state.getValue(OPEN) ? 1 - world.isBlockIndirectlyGettingPowered(pos) / 15.0 : 0;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz)) return true;
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            if (!world.isRemote) {
                world.setBlockState(pos, state.cycleProperty(OPEN), 3);
                world.playSound(null, pos, net.minecraft.init.SoundEvents.BLOCK_IRON_TRAPDOOR_OPEN, net.minecraft.util.SoundCategory.BLOCKS, 0.6F, state.getValue(OPEN) ? 0.7F : 1.0F);
            }
            return true;
        }
    }

    /** Clockwork's Redstone Duct: gives 15 while what it measures is above the set value; a comparator reads it analog */
    public static class RedstoneDuct extends AxisGasBlock {
        public RedstoneDuct() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Y).withProperty(POWERED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, POWERED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AXIS).ordinal() | (s.getValue(POWERED) ? 4 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, m & 3)]).withProperty(POWERED, (m & 4) != 0); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new RedstoneDuctTE(); }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) { return s.getValue(POWERED) ? 15 : 0; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean hasComparatorInputOverride(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof RedstoneDuctTE ? ((RedstoneDuctTE) te).analog() : 0;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof RedstoneDuctTE)) return false;
            if (!world.isRemote) {
                RedstoneDuctTE r = (RedstoneDuctTE) te;
                if (player.isSneaking()) r.step = (r.step + 1) % RedstoneDuctTE.STEPS[r.mode].length;
                else { r.mode = (r.mode + 1) % 3; r.step = Math.min(r.step, RedstoneDuctTE.STEPS[r.mode].length - 1); }
                r.sync();
                AeroBlocks.say(player, "create.clockwork.redstone_duct", r.describe());
            }
            return true;
        }
    }

    public static class RedstoneDuctTE extends GasTE {
        static final String[] MODES = {"pressure", "temperature", "flow"};
        static final double[][] STEPS = {{1.5, 2, 3, 5, 8, 12}, {350, 450, 600, 800, 1000, 1200}, {0.1, 0.5, 1, 2, 5}};
        static final String[] UNITS = {"bar", "K", "kg/s"};
        int mode, step = 1;

        double value() { return this.mode == 0 ? this.bar : this.mode == 1 ? this.kelvin : this.flow; }

        String describe() { return MODES[this.mode] + " > " + STEPS[this.mode][this.step] + " " + UNITS[this.mode]; }

        int analog() { return (int) Math.max(0, Math.min(15, Math.round(this.value() / STEPS[this.mode][this.step] * 7.5))); }

        @Override
        protected void serverTick(CwGas.Node n) {
            if (this.world.getTotalWorldTime() % 4 != 0) return;
            double v = this.mode == 0 ? n.pressure() / 1e5 : this.mode == 1 ? n.temperature() : Math.max(n.flowIn, n.flowOut);
            boolean on = v > STEPS[this.mode][this.step];
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof RedstoneDuct && s.getValue(POWERED) != on) {
                this.world.setBlockState(this.pos, s.withProperty(POWERED, on), 3);
                this.world.notifyNeighborsOfStateChange(this.pos, s.getBlock(), true);
            }
            this.world.updateComparatorOutputLevel(this.pos, s.getBlock());
        }

        @Override
        protected void save(NBTTagCompound t) { super.save(t); t.setInteger("Mode", this.mode); t.setInteger("Step", this.step); }

        @Override
        protected void load(NBTTagCompound t) { super.load(t); this.mode = t.getInteger("Mode") % 3; this.step = Math.min(t.getInteger("Step"), STEPS[this.mode].length - 1); }
    }

    // ================================================================== Gas Tank, Exhaust
    /** a big volume: smooths pressure, stores gas */
    public static class GasTank extends GasBlockBase {
        public GasTank() { super(4.0); }

        @Override
        public double gasWallCapacity(IBlockState state) { return 450; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.SOLID; }
    }

    /** Clockwork's Exhaust: an open end - gas above world pressure puffs out of its face, below it air comes in */
    public static class Exhaust extends GasBlockBase {
        public Exhaust() {
            super(CwGas.DUCT_VOLUME);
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

        @Override
        public double gasVent(World world, BlockPos pos, IBlockState state) {
            IBlockState out = world.getBlockState(pos.offset(state.getValue(FACING)));
            return out.getMaterial().isSolid() ? 0 : 0.5;
        }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof GasTE) || ((GasTE) te).flow < 0.02) return;
            EnumFacing f = s.getValue(FACING);
            int n = Math.min(6, 1 + (int) (((GasTE) te).flow * 3));
            for (int i = 0; i < n; i++) {
                double x = p.getX() + 0.5 + f.getFrontOffsetX() * 0.55 + (r.nextDouble() - 0.5) * 0.3, y = p.getY() + 0.5 + f.getFrontOffsetY() * 0.55 + (r.nextDouble() - 0.5) * 0.3,
                        z = p.getZ() + 0.5 + f.getFrontOffsetZ() * 0.55 + (r.nextDouble() - 0.5) * 0.3;
                // dark gases (exhaust) smoke, light ones (air, steam) puff white
                int c = ((GasTE) te).color;
                boolean dark = ((c >> 16 & 255) + (c >> 8 & 255) + (c & 255)) < 300;
                w.spawnParticle(dark ? EnumParticleTypes.SMOKE_LARGE : EnumParticleTypes.CLOUD, x, y, z,
                        f.getFrontOffsetX() * 0.12, f.getFrontOffsetY() * 0.12 + 0.02, f.getFrontOffsetZ() * 0.12);
            }
        }
    }

    // ================================================================== Creative Gas Generator
    /** holds its node at a set gas, temperature and pressure. Right-click: gas; sneak + right-click: temperature; wrench: pressure */
    public static class CreativeGenerator extends GasBlockBase {
        public CreativeGenerator() {
            super(CwGas.DUCT_VOLUME);
            this.setBlockUnbreakable().setResistance(6000000.0F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CreativeGeneratorTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            ItemStack held = player.getHeldItem(hand);
            if (!held.isEmpty() && !wrench(held)) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof CreativeGeneratorTE)) return false;
            if (!world.isRemote) {
                CreativeGeneratorTE g = (CreativeGeneratorTE) te;
                if (wrench(held)) g.pIdx = (g.pIdx + 1) % CreativeGeneratorTE.BARS.length;
                else if (player.isSneaking()) g.tIdx = (g.tIdx + 1) % CreativeGeneratorTE.KELVIN.length;
                else g.gas = (g.gas + 1) % CwGas.N;
                g.sync();
                AeroBlocks.say(player, "create.clockwork.creative_generator", CwGas.GASES.get(g.gas).name, CreativeGeneratorTE.KELVIN[g.tIdx], CreativeGeneratorTE.BARS[g.pIdx]);
            }
            return true;
        }
    }

    public static class CreativeGeneratorTE extends GasTE {
        static final double[] KELVIN = {293, 450, 600, 900, 1200, 1450};
        static final double[] BARS = {1, 2, 5, 10, 20};
        int gas, tIdx = 3, pIdx = 1;

        @Override
        protected void serverTick(CwGas.Node n) {
            CwGas.GasType g = CwGas.GASES.get(this.gas);
            double t = KELVIN[this.tIdx], kg = BARS[this.pIdx] * 1e5 * n.volume / (g.r * t);
            java.util.Arrays.fill(n.mass, 0);
            n.mass[g.id] = kg;
            n.energy = (kg * g.cv + n.wall) * t;
        }

        @Override
        protected void save(NBTTagCompound t) { super.save(t); t.setInteger("Gas", this.gas); t.setInteger("T", this.tIdx); t.setInteger("P", this.pIdx); }

        @Override
        protected void load(NBTTagCompound t) {
            super.load(t);
            this.gas = Math.min(CwGas.N - 1, t.getInteger("Gas"));
            if (t.hasKey("T")) { this.tIdx = t.getInteger("T") % KELVIN.length; this.pIdx = t.getInteger("P") % BARS.length; }
        }
    }

    // ================================================================== Coal Burner
    /** Clockwork's Coal Burner: burns furnace fuel and heats its node towards 850 K, at most 10 kJ a tick */
    public static class CoalBurner extends GasBlockBase {
        public CoalBurner() {
            super(CwGas.DUCT_VOLUME);
            this.setDefaultState(this.blockState.getBaseState().withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, LIT); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(LIT) ? 1 : 0; }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(LIT, m == 1); }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(LIT) ? 13 : 0; }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side != EnumFacing.DOWN; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CoalBurnerTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz)) return true;
            ItemStack held = player.getHeldItem(hand);
            TileEntity te = world.getTileEntity(pos);
            if (hand != EnumHand.MAIN_HAND || !(te instanceof CoalBurnerTE)) return false;
            if (held.isEmpty()) {
                if (!world.isRemote) AeroBlocks.say(player, "create.clockwork.coal_burner", ((CoalBurnerTE) te).fuel.getCount(), ((CoalBurnerTE) te).burn / 20);
                return true;
            }
            if (TileEntityFurnace.getItemBurnTime(held) <= 0) return false;
            if (!world.isRemote) {
                ItemStack in = ((CoalBurnerTE) te).fuel;
                if (in.isEmpty()) { ((CoalBurnerTE) te).fuel = held.splitStack(held.getCount()); }
                else if (ItemStack.areItemsEqual(in, held) && ItemStack.areItemStackTagsEqual(in, held)) {
                    int move = Math.min(held.getCount(), in.getMaxStackSize() - in.getCount());
                    in.grow(move);
                    held.shrink(move);
                }
                te.markDirty();
            }
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof CoalBurnerTE && !((CoalBurnerTE) te).fuel.isEmpty())
                world.spawnEntity(new EntityItem(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, ((CoalBurnerTE) te).fuel));
            super.breakBlock(world, pos, state);
        }

        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos p, Random r) {
            if (!s.getValue(LIT)) return;
            w.spawnParticle(EnumParticleTypes.FLAME, p.getX() + 0.3 + r.nextDouble() * 0.4, p.getY() + 0.2, p.getZ() + 0.02, 0, 0, 0);
            w.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, p.getX() + 0.3 + r.nextDouble() * 0.4, p.getY() + 0.4, p.getZ() + 0.02, 0, 0.02, 0);
        }
    }

    public static class CoalBurnerTE extends GasTE {
        static final double TARGET = 850, MAX_J = 10000;
        ItemStack fuel = ItemStack.EMPTY;
        int burn;
        final net.minecraftforge.items.ItemStackHandler inv = new net.minecraftforge.items.ItemStackHandler(1) {
            @Override
            public ItemStack getStackInSlot(int slot) { return CoalBurnerTE.this.fuel; }

            @Override
            public void setStackInSlot(int slot, ItemStack stack) { CoalBurnerTE.this.fuel = stack; CoalBurnerTE.this.markDirty(); }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) { return TileEntityFurnace.getItemBurnTime(stack) > 0; }

            @Override
            protected void onContentsChanged(int slot) { CoalBurnerTE.this.markDirty(); }
        };

        @Override
        protected void serverTick(CwGas.Node n) {
            if (this.burn <= 0 && !this.fuel.isEmpty()) {
                this.burn = TileEntityFurnace.getItemBurnTime(this.fuel);
                ItemStack box = this.fuel.getItem().getContainerItem(this.fuel);
                this.fuel.shrink(1);
                if (this.fuel.isEmpty()) this.fuel = box;
                this.markDirty();
            }
            boolean lit = this.burn > 0;
            if (lit) {
                this.burn--;
                double c = n.gasCapacity() + n.wall;
                double add = Math.min(c * (TARGET - n.temperature()), MAX_J);
                if (add > 0) n.heat(add);
            }
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof CoalBurner && s.getValue(LIT) != lit) this.world.setBlockState(this.pos, s.withProperty(LIT, lit), 3);
        }

        @Override
        public boolean hasCapability(net.minecraftforge.common.capabilities.Capability<?> cap, @Nullable EnumFacing f) {
            return cap == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, f);
        }

        @Nullable
        @Override
        public <T> T getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, @Nullable EnumFacing f) {
            return cap == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY
                    ? net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY.cast(this.inv) : super.getCapability(cap, f);
        }

        @Override
        protected void save(NBTTagCompound t) { super.save(t); t.setTag("Fuel", this.fuel.writeToNBT(new NBTTagCompound())); t.setInteger("Burn", this.burn); }

        @Override
        protected void load(NBTTagCompound t) { super.load(t); this.fuel = new ItemStack(t.getCompoundTag("Fuel")); this.burn = t.getInteger("Burn"); }
    }

    // ================================================================== Gas Engine
    /**
     * Clockwork's Gas Engine (GasEngineLogic): hot gas flowing THROUGH it (in one end, out the other) works the Create
     * Steam Engines mounted on its sides, like a boiler. Efficiency = temperature bars (one per 60 K above 290 K, 20
     * = full) x flow (0.5 kg/s starts it, 5 kg/s = full) x 3, shared by the engines; it takes up to 5 kJ of heat a tick.
     */
    public static class GasEngine extends AxisGasBlock {
        public GasEngine() {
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
        public TileEntity createNewTileEntity(World world, int meta) { return new GasEngineTE(); }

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
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof GasEngineTE) {
                GasEngineTE g = (GasEngineTE) te;
                AeroBlocks.say(player, "create.clockwork.gas_engine", Math.round(g.tempEff * 20), String.format("%.2f", g.through),
                        Math.round(g.total / 3 * 100), g.engines, g.steamEngineLevel());
                if (player.isSneaking()) status(player, world, pos);
            }
            return true;
        }
    }

    public static class GasEngineTE extends GasTE implements nl.melonstudios.create.util.SteamHeatSource {
        float tempEff, total;
        double through;
        int engines;

        @Override
        protected void serverTick(CwGas.Node n) {
            if (this.world.getTotalWorldTime() % 10 == 0) {
                this.tempEff = CwEngine.efficiency(n.temperature());
                this.through = Math.min(n.flowIn, n.flowOut);
                double t = this.through < 0.5 ? 0 : Math.floor(this.through / 0.25) * 0.25;  // Clockwork: 0.25 kg/s steps
                float flowEff = (float) Math.min(1, t / 5.0);
                this.total = this.tempEff * flowEff * 3;
                this.engines = this.countEngines();
            }
            if (this.total > 0 && this.engines > 0) n.heat(-Math.min(1, this.total / 3) * 5000);
        }

        int countEngines() {
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof GasEngine)) return 0;
            int c = 0;
            for (EnumFacing f : EnumFacing.VALUES) {
                if (f.getAxis() == s.getValue(AXIS)) continue;
                TileEntity te = this.world.getTileEntity(this.pos.offset(f));
                if (te instanceof nl.melonstudios.create.tileentity.generator.TileEntitySteamEngine
                        && ((nl.melonstudios.create.tileentity.generator.TileEntitySteamEngine) te).facing() == f) c++;
            }
            return c;
        }

        /** level 0..9 for every attached Steam Engine (they share the efficiency) */
        @Override
        public int steamEngineLevel() {
            if (this.engines <= 0) return 0;
            return (int) Math.floor(Math.min(1, this.total / this.engines) * 9);
        }

        @Override
        boolean extraChanged() { return false; }
    }

    // ================================================================== Gas Backtank (block)
    public static class Backtank extends GasBlockBase {
        static final AxisAlignedBB BOX = new AxisAlignedBB(3 / 16D, 0, 3 / 16D, 13 / 16D, 14 / 16D, 13 / 16D);

        public Backtank() {
            super(0.75);
            this.setDefaultState(this.blockState.getBaseState().withProperty(HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HFACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(HFACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(HFACING, EnumFacing.getHorizontal(m)); }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side != EnumFacing.UP; }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess w, BlockPos p, IBlockState s, int fortune) { }

        @Override
        public ItemStack getPickBlock(IBlockState s, net.minecraft.util.math.RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(CwContent.GAS_BACKTANK); }

        /** the tank goes back into an item with its gas */
        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            if (!world.isRemote) {
                ItemStack st = new ItemStack(CwContent.GAS_BACKTANK);
                CwGas.Node n = CwGas.existing(world, pos);           // the block is already gone here: node() would say null
                if (n != null) GasBacktankItem.store(st, n);
                world.spawnEntity(new EntityItem(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, st));
            }
            super.breakBlock(world, pos, state);
        }
    }

    /** worn like Create's Backtank: its air feeds the diving helmet / air tools; places as the block, gas and all */
    public static class GasBacktankItem extends nl.melonstudios.create.equipment.ItemBacktank {
        public GasBacktankItem() {
            super("gas", nl.melonstudios.create.equipment.EquipmentInit.COPPER, false);
        }

        static void store(ItemStack st, CwGas.Node n) {
            NBTTagCompound t = st.hasTagCompound() ? st.getTagCompound() : new NBTTagCompound();
            t.setTag("Gas", n.save());
            st.setTagCompound(t);
            nl.melonstudios.create.equipment.AirUtil.setAir(st, (int) Math.min(nl.melonstudios.create.equipment.AirUtil.MAX_AIR, n.mass[CwGas.AIR.id] * 100));
        }

        @Override
        public net.minecraft.util.EnumActionResult onItemUse(EntityPlayer player, World world, BlockPos pos, EnumHand hand, EnumFacing facing, float hx, float hy, float hz) {
            ItemStack stack = player.getHeldItem(hand);
            if (!world.getBlockState(pos).getBlock().isReplaceable(world, pos)) pos = pos.offset(facing);
            if (!player.canPlayerEdit(pos, facing, stack) || !world.mayPlace(CwContent.GAS_BACKTANK_BLOCK, pos, false, facing, player))
                return net.minecraft.util.EnumActionResult.FAIL;
            if (world.isRemote) return net.minecraft.util.EnumActionResult.SUCCESS;
            world.setBlockState(pos, CwContent.GAS_BACKTANK_BLOCK.getDefaultState().withProperty(HFACING, player.getHorizontalFacing().getOpposite()), 11);
            CwGas.Node n = CwGas.node(world, pos);
            if (n != null && stack.hasTagCompound() && stack.getTagCompound().hasKey("Gas")) {
                n.load(stack.getTagCompound().getCompoundTag("Gas"));
                // air used up while worn comes off the stored air
                double air = nl.melonstudios.create.equipment.AirUtil.getAir(stack) / 100.0;
                if (air < n.mass[CwGas.AIR.id]) {
                    double t = n.temperature();
                    n.mass[CwGas.AIR.id] = air;
                    n.energy = (n.gasCapacity() + n.wall) * t;
                }
            }
            if (!player.capabilities.isCreativeMode) stack.shrink(1);
            return net.minecraft.util.EnumActionResult.SUCCESS;
        }

        @Override
        public void getSubItems(net.minecraft.creativetab.CreativeTabs tab, NonNullList<ItemStack> items) {
            if (this.isInCreativeTab(tab)) items.add(new ItemStack(this));
        }
    }

    // ================================================================== kinetic: Air Compressor, Pump Duct
    /** Clockwork's Air Compressor: needs open air above; 0.0001 kg of air a tick per RPM until 10 bar. Shaft from below */
    public static class AirCompressor extends BlockKineticBase implements ITileEntityProvider, CwGas.GasBlock {
        public AirCompressor() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return EnumFacing.Axis.Y; }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == EnumFacing.DOWN; }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() != EnumFacing.Axis.Y; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CompressorTE(); }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            CwGas.remove(world, pos);
            super.breakBlock(world, pos, state);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.isSneaking() || !player.getHeldItem(hand).isEmpty()) return false;
            if (!world.isRemote) status(player, world, pos);
            return true;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    public static class CompressorTE extends TileEntityKinetic {
        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            float rpm = Math.abs(this.getSpeed());
            if (rpm <= 0 || !this.world.isAirBlock(this.pos.up())) return;
            CwGas.Node n = CwGas.node(this.world, this.pos);
            if (n != null && n.pressure() < 1e6) n.add(CwGas.AIR, 0.0001 * rpm, CwGas.AMBIENT_T);
        }
    }

    /** Clockwork's Pump Duct: pushes gas out of its front (reverse rotation: out of its back), up to 10.2 bar at 256 RPM */
    public static class PumpDuct extends BlockKineticDirectionalBase implements ITileEntityProvider, CwGas.GasBlock {
        public PumpDuct() {
            super(Material.IRON, MapColor.ADOBE);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        /** the cog turns across the flow (like Create's mechanical pump) */
        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) {
            return state.getValue(FACING).getAxis() == EnumFacing.Axis.Y ? EnumFacing.Axis.Z : EnumFacing.Axis.Y;
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == this.getRotationAxis(state); }

        @Override
        public boolean gasConnects(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side.getAxis() == state.getValue(FACING).getAxis(); }

        @Override
        public double gasPump(World world, BlockPos pos, IBlockState state, EnumFacing side) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof TileEntityKinetic)) return 0;
            float speed = ((TileEntityKinetic) te).getSpeed();
            double p = Math.min(1, Math.abs(speed) / 256.0) * 1023440.0 / 2;
            EnumFacing out = speed >= 0 ? state.getValue(FACING) : state.getValue(FACING).getOpposite();
            return side == out ? p : side == out.getOpposite() ? -p : 0;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PumpTE(); }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            CwGas.remove(world, pos);
            super.breakBlock(world, pos, state);
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.isSneaking() || !player.getHeldItem(hand).isEmpty()) return false;
            if (!world.isRemote) status(player, world, pos);
            return true;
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
    }

    public static class PumpTE extends TileEntityKinetic {
        @Override
        public void tick() {
            super.tick();
            // join the gas network (gas tiles do this by ticking; this one only pushes)
            if (this.world != null && !this.world.isRemote && !this.isVirtual() && (this.world.getTotalWorldTime() & 15) == 0) CwGas.node(this.world, this.pos);
        }
    }
}
