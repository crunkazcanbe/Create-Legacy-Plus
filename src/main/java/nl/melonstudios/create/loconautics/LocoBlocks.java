package nl.melonstudios.create.loconautics;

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
import net.minecraft.client.Minecraft;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.Mirror;
import net.minecraft.util.NonNullList;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.bitsnbobs.BnbPackets;
import nl.melonstudios.create.bitsnbobs.Throttle;
import nl.melonstudios.create.entity.EntityContraptionTrain;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Loconautics port blocks. Based on Create: Loconautics by Lycoris (MIT): AnalogControllerBlock, DashboardBlock, the
 * locomotive gauge panel (GaugeBlock / GaugeMetric), HandbrakeBlock, BufferBlock, KnuckleBlock, ScrewLinkBlock,
 * SmokestackBlock and the bolted casings. Every model and texture is our own (tools/gen_loconautics.py).
 * All directional models are drawn facing north; the blockstates turn them.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class LocoBlocks {
    private LocoBlocks() { }

    public static final PropertyDirection FACING = BlockHorizontal.FACING;

    /** box in pixels drawn for FACING = north, turned like the blockstate's y rotation */
    static AxisAlignedBB box(EnumFacing f, double x0, double y0, double z0, double x1, double y1, double z1) {
        double ax = x0, az = z0, bx = x1, bz = z1;
        for (int i = 0; i < ((f.getHorizontalIndex() + 2) & 3); i++) {   // north = 0 turns, east 1, south 2, west 3
            double nx0 = 16 - bz, nx1 = 16 - az, nz0 = ax, nz1 = bx;
            ax = nx0; bx = nx1; az = nz0; bz = nz1;
        }
        return new AxisAlignedBB(ax / 16, y0 / 16, az / 16, bx / 16, y1 / 16, bz / 16);
    }

    // ------------------------------------------------------------------ shared horizontal block
    public abstract static class Facing extends Block {
        /** placed against a wall: point out of it (gauges, couplers, buffers); otherwise use the player's look */
        private final boolean fromSide, towardsPlayer;

        Facing(Material m, MapColor c, SoundType sound, boolean fromSide, boolean towardsPlayer) {
            super(m, c);
            this.fromSide = fromSide;
            this.towardsPlayer = towardsPlayer;
            this.setSoundType(sound);
            this.setHardness(2.0F);
            this.setResistance(6.0F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing f = this.fromSide && side.getAxis() != EnumFacing.Axis.Y ? side
                    : this.towardsPlayer ? placer.getHorizontalFacing().getOpposite() : placer.getHorizontalFacing();
            return this.getStateFromMeta(meta).withProperty(FACING, f);
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Override
        public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(FACING))); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    /** the TE a block of ours keeps on a train (contraption) knows its train; the block state then comes from there */
    static IBlockState stateOf(TileEntity te, @Nullable EntityContraptionTrain train) {
        if (train != null && train.contraption != null) {
            IBlockState s = train.contraption.blocks.get(te.getPos());
            if (s != null) return s;
        }
        return te.getWorld() == null ? te.getBlockType().getStateFromMeta(te.getBlockMetadata()) : te.getWorld().getBlockState(te.getPos());
    }

    // ------------------------------------------------------------------ Analog Controller
    /**
     * Cab controller (AnalogControllerBlock): one lever, -15 (full back) .. +15 (full ahead). On a train you drive it
     * from a seat: hold W / S to notch the lever, space brakes, sprint sounds the horn; the train holds the notch's
     * speed by itself. In the world: hold right-click and drag up / down like a Throttle Lever; it gives off a redstone
     * signal of the lever's strength.
     */
    public static class AnalogController extends Facing implements ITileEntityProvider, BnbPackets.IIntValueBlock {
        public final EnumDyeColor color;

        public AnalogController(EnumDyeColor color) {
            super(Material.IRON, MapColor.getBlockColor(color), SoundType.METAL, false, false);
            this.color = color;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return box(s.getValue(FACING), 1, 0, 2, 15, 12, 15); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return LocoPhysInit.newController(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND) return true;
            if (LocoPhysInit.controllerClicked(w, pos, p)) return true;   // on a physics car: take the driver's seat
            TileEntity te = w.getTileEntity(pos);
            if (w.isRemote && te instanceof ControllerTE) openDrag(pos, ((ControllerTE) te).notch);
            return true;
        }

        @SideOnly(Side.CLIENT)
        private static void openDrag(BlockPos pos, int value) {
            Minecraft.getMinecraft().displayGuiScreen(new Throttle.DragScreen(pos, value, -LocoState.MAX_NOTCH, LocoState.MAX_NOTCH));
        }

        @Override
        public void setValue(World w, BlockPos pos, int value) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof ControllerTE)) return;
            int v = Math.max(-LocoState.MAX_NOTCH, Math.min(LocoState.MAX_NOTCH, value));
            if (((ControllerTE) te).notch == v) return;
            ((ControllerTE) te).notch = v;
            ((ControllerTE) te).sync();
            w.notifyNeighborsOfStateChange(pos, this, false);
            w.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.3F, 0.6F + Math.abs(v) / 30F);
        }

        @Override
        public boolean canProvidePower(IBlockState state) { return true; }

        @Override
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof ControllerTE ? Math.abs(((ControllerTE) te).notch) : 0;
        }
    }

    public static class ControllerTE extends LPTileBase implements ITickable, LocoTrains.Part {
        public int notch;
        public float shown, prevShown;   // client: animated lever (notches)
        @Nullable public transient EntityContraptionTrain train;

        @Override
        protected void save(NBTTagCompound t) { t.setInteger("Notch", this.notch); }

        @Override
        protected void load(NBTTagCompound t) { this.notch = t.getInteger("Notch"); }

        private void animate() {
            this.prevShown = this.shown;
            this.shown += (this.notch - this.shown) * 0.35F;
        }

        @Override
        public void update() { if (this.world.isRemote) this.animate(); }

        @Override
        public void trainTick(EntityContraptionTrain t) {
            this.train = t;
            this.notch = t.loco.notch;
            this.animate();
        }
    }

    // ------------------------------------------------------------------ gauges
    /** what a dial shows (GaugeMetric, the train-side ones our trains have) */
    public enum Metric {
        SPEED("Speed", TextFormatting.AQUA), NOTCH("Throttle", TextFormatting.GOLD), BRAKE("Brake Cylinder", TextFormatting.RED),
        DISTANCE("Odometer", TextFormatting.WHITE), REDSTONE("Redstone", TextFormatting.DARK_RED),
        // part 2 (physics trains): brake pipe, pull at the rails, flange force against the derail limit
        PIPE("Brake Pipe", TextFormatting.BLUE), TRACTION("Tractive Effort", TextFormatting.GREEN), FLANGE("Flange Load", TextFormatting.LIGHT_PURPLE);

        public final String label;
        public final TextFormatting color;

        Metric(String label, TextFormatting color) { this.label = label; this.color = color; }

        /** needle position 0..1 */
        float frac(@Nullable EntityContraptionTrain t, World w, BlockPos pos) {
            LocoPhysInit.PhysView v = t == null ? LocoPhysInit.view(w, pos) : null;
            if (v != null) return this.frac(v, w, pos);
            switch (this) {
                case PIPE: return t == null ? 0 : 1 - t.loco.brake;
                case TRACTION: return t == null ? 0 : Math.abs(t.loco.notch) / (float) LocoState.MAX_NOTCH;
                case FLANGE: return 0;
                case SPEED: return t == null ? 0 : (float) Math.min(1, t.speed / (EntityContraptionTrain.TOP_SPEED * 1.2));
                case NOTCH: return t == null ? 0.5F : (t.loco.notch + LocoState.MAX_NOTCH) / (2F * LocoState.MAX_NOTCH);
                case BRAKE: return t == null ? 0 : t.loco.brake;
                case DISTANCE: return t == null ? 0 : (float) (t.loco.odometer % 1000 / 1000);
                default: return t != null ? 0 : w.isBlockIndirectlyGettingPowered(pos) / 15F;
            }
        }

        /** a gauge on a physics car (Loconautics part 2): speed in m/s, forces in kN */
        float frac(LocoPhysInit.PhysView v, World w, BlockPos pos) {
            switch (this) {
                case SPEED: return (float) Math.min(1, Math.abs(v.speed()) / 25.0);
                case NOTCH: return (v.notch() + LocoState.MAX_NOTCH) / (2F * LocoState.MAX_NOTCH);
                case BRAKE: return (float) v.brake();
                case PIPE: return (float) v.pipe();
                case DISTANCE: return (float) (v.odometer() % 1000 / 1000);
                case TRACTION: return (float) Math.min(1, v.traction() / 500.0);
                case FLANGE: return (float) Math.min(1, v.flange());
                default: return w.isBlockIndirectlyGettingPowered(pos) / 15F;
            }
        }

        String value(@Nullable EntityContraptionTrain t, World w, BlockPos pos) {
            LocoPhysInit.PhysView v = t == null ? LocoPhysInit.view(w, pos) : null;
            if (v != null) switch (this) {
                case SPEED: return String.format(Locale.ROOT, "%.1f km/h", Math.abs(v.speed()) * 3.6);
                case NOTCH: return (v.notch() > 0 ? "+" : "") + v.notch() + " / " + LocoState.MAX_NOTCH;
                case BRAKE: return String.format(Locale.ROOT, "%.1f bar", v.brake() * 3.8);
                case PIPE: return String.format(Locale.ROOT, "%.1f bar", v.pipe() * 5.0);
                case DISTANCE: return String.format(Locale.ROOT, "%,.0f m", v.odometer());
                case TRACTION: return String.format(Locale.ROOT, "%.0f kN", v.traction());
                case FLANGE: return String.format(Locale.ROOT, "%.0f %% of derail limit%s", v.flange() * 100, v.derailed() > 0 ? " (DERAILED)" : "");
                default: return String.valueOf(w.isBlockIndirectlyGettingPowered(pos));
            }
            switch (this) {
                case PIPE: return t == null ? "-" : String.format(Locale.ROOT, "%.1f bar", (1 - t.loco.brake) * 5.0);
                case TRACTION: case FLANGE: return "-";
                case SPEED: return t == null ? "-" : String.format(Locale.ROOT, "%.1f km/h", t.speed * 20 * 3.6);
                case NOTCH: return t == null ? "-" : (t.loco.notch > 0 ? "+" : "") + t.loco.notch + " / " + LocoState.MAX_NOTCH;
                case BRAKE: return t == null ? "-" : String.format(Locale.ROOT, "%.1f bar", t.loco.brake * 3.8);
                case DISTANCE: return t == null ? "-" : String.format(Locale.ROOT, "%,.0f m", t.loco.odometer);
                default: return String.valueOf(w.isBlockIndirectlyGettingPowered(pos));
            }
        }
    }

    /** one or two dials: [0] = the locomotive gauge's own (pick with right-click), dashboards show speed + brake */
    public static class GaugeTE extends LPTileBase implements ITickable, LocoTrains.Part {
        public Metric metric = Metric.SPEED;
        public final float[] needle = new float[2], prevNeedle = new float[2];
        @Nullable public transient EntityContraptionTrain train;

        public Metric[] dials(IBlockState s) { return s.getBlock() instanceof Dashboard ? new Metric[]{Metric.SPEED, Metric.BRAKE} : new Metric[]{this.metric}; }

        @Override
        protected void save(NBTTagCompound t) { t.setByte("Metric", (byte) this.metric.ordinal()); }

        @Override
        protected void load(NBTTagCompound t) { this.metric = Metric.values()[Math.floorMod(t.getByte("Metric"), Metric.values().length)]; }

        private void chase(@Nullable EntityContraptionTrain t) {
            Metric[] d = this.dials(stateOf(this, t));
            for (int i = 0; i < d.length; i++) {
                this.prevNeedle[i] = this.needle[i];
                this.needle[i] += (d[i].frac(t, this.world, this.pos) - this.needle[i]) * 0.25F;
            }
        }

        @Override
        public void update() { if (this.world.isRemote) this.chase(null); }

        @Override
        public void trainTick(EntityContraptionTrain t) {
            this.train = t;
            if (t.world.isRemote) this.chase(t);
        }

        void cycle(EntityPlayer p) {
            this.metric = Metric.values()[(this.metric.ordinal() + 1) % Metric.values().length];
            this.sync();
            p.sendStatusMessage(new TextComponentString(this.metric.color + "Shows: " + this.metric.label), true);
        }
    }

    abstract static class GaugeBlock extends Facing implements ITileEntityProvider, IGoggleInfo {
        GaugeBlock(MapColor c, boolean fromSide) { super(Material.IRON, c, SoundType.METAL, fromSide, true); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new GaugeTE(); }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState state) {
            List<String> out = new ArrayList<>();
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof GaugeTE)) return out;
            out.add("Gauge:");
            for (Metric m : ((GaugeTE) te).dials(state)) out.add(m.color + " " + m.label + TextFormatting.GRAY + "  " + m.value(null, w, pos));
            out.add(TextFormatting.DARK_GRAY + " Reads the train it is built into");
            return out;
        }
    }

    /** wall-mounted round dial (Loconautics' locomotive gauge panel, one dial); right-click picks what it shows */
    public static class LocomotiveGauge extends GaugeBlock {
        public LocomotiveGauge() { super(MapColor.IRON, true); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return box(s.getValue(FACING), 2, 2, 12, 14, 14, 16); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState state, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = w.getTileEntity(pos);
            if (!w.isRemote && te instanceof GaugeTE) ((GaugeTE) te).cycle(p);
            return true;
        }
    }

    /** a desk with two dials (DashboardBlock): speed + brake cylinder */
    public static class Dashboard extends GaugeBlock {
        public final EnumDyeColor color;

        public Dashboard(EnumDyeColor color) {
            super(MapColor.getBlockColor(color), false);
            this.color = color;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return FULL_BLOCK_AABB; }
    }

    // ------------------------------------------------------------------ Handbrake
    /**
     * HandbrakeBlock: on (red) while powered by redstone; right-click flips it. On a train every applied handbrake
     * brakes, harder the more of them there are for the train's weight (Loconautics TrainBrakes.handbrakeStrength);
     * a train standing with its handbrakes on does not leave the station. Click it on a moving train to flip it.
     */
    public static class Handbrake extends Facing {
        public static final PropertyBool POWERED = PropertyBool.create("powered");

        public Handbrake() {
            super(Material.IRON, MapColor.OBSIDIAN, SoundType.METAL, false, true);
            this.setDefaultState(this.getDefaultState().withProperty(POWERED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POWERED); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return super.getStateFromMeta(meta).withProperty(POWERED, (meta & 4) != 0); }

        @Override
        public int getMetaFromState(IBlockState s) { return super.getMetaFromState(s) | (s.getValue(POWERED) ? 4 : 0); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return true; }

        @Override
        public boolean isFullCube(IBlockState state) { return true; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.SOLID; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.SOLID; }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return super.getStateForPlacement(w, pos, side, hx, hy, hz, meta, placer, hand).withProperty(POWERED, w.isBlockPowered(pos));
        }

        @Override
        public void neighborChanged(IBlockState s, World w, BlockPos pos, Block block, BlockPos from) {
            boolean signal = w.isBlockPowered(pos);
            if (!w.isRemote && signal != s.getValue(POWERED) && signal == w.isBlockPowered(pos)) w.setBlockState(pos, s.withProperty(POWERED, signal), 2);
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND) return false;
            if (!w.isRemote) {
                w.setBlockState(pos, s.cycleProperty(POWERED), 2);
                w.playSound(null, pos, SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.6F, s.getValue(POWERED) ? 0.5F : 0.6F);
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ Brake Lever (part 2)
    /**
     * Train brake valve: four handle positions - Release, Service, Full Service, Emergency (right-click moves it on,
     * sneak + right-click back). On a physics train the whole consist brakes at least this hard (brake pipe through the
     * couplers); in the world it gives off redstone 0 / 5 / 10 / 15. The driver's Space key adds to it.
     */
    public static class BrakeLever extends Facing {
        public static final net.minecraft.block.properties.PropertyInteger POSITION = net.minecraft.block.properties.PropertyInteger.create("position", 0, 3);
        static final String[] NAMES = {"Release", "Service", "Full Service", "Emergency"};

        public BrakeLever() {
            super(Material.IRON, MapColor.RED, SoundType.METAL, false, true);
            this.setDefaultState(this.getDefaultState().withProperty(POSITION, 0));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, POSITION); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return super.getStateFromMeta(meta).withProperty(POSITION, (meta >> 2) & 3); }

        @Override
        public int getMetaFromState(IBlockState s) { return super.getMetaFromState(s) | s.getValue(POSITION) << 2; }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return box(s.getValue(FACING), 3, 0, 3, 13, 9, 13); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND) return false;
            if (!w.isRemote) {
                int n = Math.max(0, Math.min(3, s.getValue(POSITION) + (p.isSneaking() ? -1 : 1)));
                if (n != s.getValue(POSITION)) {
                    w.setBlockState(pos, s.withProperty(POSITION, n), 3);
                    w.playSound(null, pos, n == 3 ? SoundEvents.BLOCK_PISTON_CONTRACT : SoundEvents.BLOCK_LEVER_CLICK, SoundCategory.BLOCKS, 0.6F, 0.5F + n * 0.15F);
                }
                p.sendStatusMessage(new TextComponentString((n == 0 ? TextFormatting.GREEN : n == 3 ? TextFormatting.DARK_RED : TextFormatting.RED) + "Train brake: " + NAMES[n]), true);
            }
            return true;
        }

        @Override
        public boolean canProvidePower(IBlockState state) { return true; }

        @Override
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return s.getValue(POSITION) * 5; }
    }

    // ------------------------------------------------------------------ Buffer, couplers, smokestack, casings
    /** BufferBlock: a sprung buffer for the end of a car or a buffer stop (the spring contact itself needs physics) */
    public static class Buffer extends Facing {
        public final EnumDyeColor color;

        public Buffer(EnumDyeColor color) {
            super(Material.IRON, MapColor.getBlockColor(color), SoundType.METAL, true, true);
            this.color = color;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return box(s.getValue(FACING), 0, 3, 0, 16, 16, 16); }
    }

    /**
     * Knuckle coupler / Screw link (KnuckleBlock, ScrewLinkBlock): put one on the end of each train, pointing out. When
     * a moving train's coupler touches another train's, they snap together and the second car follows the first on its
     * own track (pulled or pushed). Right-click a coupler on a train to let go.
     */
    public static class Coupler extends Facing {
        public final boolean screw;

        public Coupler(boolean screw) {
            super(Material.IRON, MapColor.IRON, SoundType.METAL, true, true);
            this.screw = screw;
        }

        /** on a physics car (part 2) a coupler has no hull of its own: two coupled cars in a tight curve would otherwise
         *  shove each other off the rails through their coupler heads (the pull itself runs bogey to bogey) */
        @Nullable
        @Override
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) {
            return LocoPhysInit.inShipyard(pos) ? NULL_AABB : super.getCollisionBoundingBox(s, w, pos);
        }

        /** on a physics car (part 2): right-click lets go of the car it holds */
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            return hand == EnumHand.MAIN_HAND && LocoPhysInit.couplerClicked(w, pos, p);
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return box(s.getValue(FACING), 3, 4, 0, 13, 14, 16); }
    }

    /** SmokestackBlock: puffs on a working train (harder with more notch / speed), or while powered in the world */
    public static class Smokestack extends Block {
        private static final AxisAlignedBB SHAPE = new AxisAlignedBB(3 / 16D, 0, 3 / 16D, 13 / 16D, 1, 13 / 16D);

        public Smokestack() {
            super(Material.IRON, MapColor.BLACK);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos pos) { return SHAPE; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER_BIG : BlockFaceShape.UNDEFINED;
        }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @SideOnly(Side.CLIENT)
        @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos pos, Random r) {
            if (!w.isBlockPowered(pos) || w.getBlockState(pos.up()).getBlock() == this) return;
            for (int i = 0; i < 3; i++)
                w.spawnParticle(EnumParticleTypes.SMOKE_LARGE, pos.getX() + 0.5 + (r.nextFloat() - 0.5) * 0.3, pos.getY() + 1.05, pos.getZ() + 0.5 + (r.nextFloat() - 0.5) * 0.3, 0, 0.07, 0);
        }
    }

    /** the bolted casings (16 colours in one block, plus the industrial one) */
    public static class BoltedCasing extends Block {
        public BoltedCasing() {
            super(Material.IRON, MapColor.IRON);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
            this.setResistance(6.0F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BlockColored.COLOR, EnumDyeColor.WHITE));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BlockColored.COLOR); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BlockColored.COLOR, EnumDyeColor.byMetadata(meta)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BlockColored.COLOR).getMetadata(); }

        @Override
        public int damageDropped(IBlockState s) { return this.getMetaFromState(s); }

        @Override
        public MapColor getMapColor(IBlockState s, IBlockAccess w, BlockPos p) { return MapColor.getBlockColor(s.getValue(BlockColored.COLOR)); }

        @Override
        public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) {
            for (EnumDyeColor c : EnumDyeColor.values()) items.add(new ItemStack(this, 1, c.getMetadata()));
        }
    }
}
