package nl.melonstudios.create.nuclear;

import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.loconautics.Panels;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** the Going Nuclear blocks: reactor walls and core parts, nozzle, control desk, stack, steam turbine + casing, corium */
public final class NucBlocks {
    private NucBlocks() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyDirection HFACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyBool LIT = PropertyBool.create("lit");
    public static final PropertyInteger MODE = PropertyInteger.create("mode", 0, 3);
    public static final String[] MODES = {"Cold Leg (water in)", "Hot Leg (steam out)", "Fuel (rods in, spent out)", "Relief (vents steam)"};

    static void say(EntityPlayer p, String s) { p.sendStatusMessage(new TextComponentString(s), true); }

    public static class Plain extends Block {
        public Plain(Material m, int light) {
            super(m, m == Material.ROCK ? MapColor.BLACK : MapColor.IRON);
            this.setHardness(4F).setResistance(30F); this.setLightLevel(light / 15F);
            this.setSoundType(m == Material.ROCK ? SoundType.STONE : SoundType.METAL);
        }
    }

    /** a block of the reactor shell: casing, glass, controller, nozzle, control rod drive */
    public interface Shell { }

    public static class Wall extends Plain implements Shell, IGoggleInfo {
        final boolean glass;
        public Wall(boolean glass) { super(glass ? Material.GLASS : Material.IRON, 0); this.glass = glass; this.setResistance(glass ? 20F : 60F); if (glass) this.setSoundType(SoundType.GLASS); }
        @Override public boolean isOpaqueCube(IBlockState s) { return !this.glass; }
        @Override public boolean isFullCube(IBlockState s) { return !this.glass; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return this.glass ? BlockRenderLayer.TRANSLUCENT : BlockRenderLayer.SOLID; }
        @SideOnly(Side.CLIENT) @Override @SuppressWarnings("deprecation")
        public boolean shouldSideBeRendered(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing f) {
            return !(this.glass && w.getBlockState(p.offset(f)).getBlock() == this) && super.shouldSideBeRendered(s, w, p, f);
        }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return ReactorTE.goggles(w, pos); }
    }

    /** a fuel channel: one fuel rod; glows while the core is critical */
    public static class Channel extends Block {
        public Channel() { super(Material.IRON, MapColor.CYAN); this.setHardness(4F).setResistance(30F); this.setSoundType(SoundType.METAL); this.setDefaultState(this.blockState.getBaseState().withProperty(LIT, false)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, LIT); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(LIT) ? 1 : 0; }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(LIT, m == 1); }
        @Override @SuppressWarnings("deprecation") public int getLightValue(IBlockState s) { return s.getValue(LIT) ? 14 : 3; }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip.add(TextFormatting.GRAY + "Inside the reactor. Holds one fuel rod; graphite and water beside it moderate"); }
    }

    /** sits on the reactor roof; drives the rods of the channel columns within 2 blocks. Panel binding: SCRAM */
    public static class RodDrive extends Plain implements Shell, Panels.Target, IGoggleInfo {
        public RodDrive() { super(Material.IRON, 0); }
        @Override public void panelSignal(World w, BlockPos pos, int power) { ReactorTE r = ReactorTE.at(w, pos); if (r != null && power > 0) r.scram("SCRAM (panel)"); }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return ReactorTE.goggles(w, pos); }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Reactor roof: moves the rods of the fuel columns within 2 blocks");
            tip.add(TextFormatting.DARK_GRAY + "Bind a gauge button / lever to it (sneak-click): SCRAM");
        }
    }

    /** the reactor's brain: forms the structure, holds the core. Panel binding: START */
    public static class Controller extends Plain implements Shell, ITileEntityProvider, Panels.Target, IGoggleInfo {
        public Controller() { super(Material.IRON, 0); this.setDefaultState(this.blockState.getBaseState().withProperty(HFACING, EnumFacing.NORTH)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HFACING); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(HFACING).getHorizontalIndex(); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(HFACING, EnumFacing.getHorizontal(m)); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int m, EntityLivingBase pl, EnumHand h) { return this.getDefaultState().withProperty(HFACING, pl.getHorizontalFacing().getOpposite()); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new ReactorTE(); }
        @Override public void panelSignal(World w, BlockPos pos, int power) { TileEntity te = w.getTileEntity(pos); if (te instanceof ReactorTE && power > 0) ((ReactorTE) te).start(); }
        @Override public boolean hasComparatorInputOverride(IBlockState s) { return true; }
        @Override public int getComparatorInputOverride(IBlockState s, World w, BlockPos p) { TileEntity te = w.getTileEntity(p); return te instanceof ReactorTE ? ((ReactorTE) te).comparator() : 0; }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return ReactorTE.goggles(w, pos); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof ReactorTE) || hand != EnumHand.MAIN_HAND) return false;
            if (w.isRemote) return true;
            ReactorTE r = (ReactorTE) te;
            ItemStack held = p.getHeldItem(hand);
            if (held.getItem() == Nuclear.FUEL_ROD) { int n = r.loadFuel(held.getCount()); held.shrink(n); say(p, n > 0 ? "Loaded " + n + " fuel rod" + (n == 1 ? "" : "s") : r.formed ? "No free fuel channel" : r.problem); return true; }
            if (held.isEmpty() && p.isSneaking()) {
                int n = r.spent; r.spent = 0; r.markDirty();
                if (n > 0) p.inventory.addItemStackToInventory(new ItemStack(Nuclear.DEPLETED_ROD, n));
                say(p, n > 0 ? "Took " + n + " spent rod" + (n == 1 ? "" : "s") : "No spent fuel");
                return true;
            }
            if (held.isEmpty()) { r.rescan(); say(p, r.formed ? TextFormatting.GREEN + "Reactor " + r.dims() + ": " + r.channels.size() + " fuel channels, " + r.loaded() + " rods, " + r.state : TextFormatting.RED + r.problem); return true; }
            return false;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "In a wall of a Reactor Casing box (3-15 blocks a side). Right-click: check the structure");
            tip.add(TextFormatting.GRAY + "Fuel rods in hand: load them. Sneak + empty hand: take spent rods");
            tip.add(TextFormatting.DARK_GRAY + "Bind a gauge button / lever to it (sneak-click): START");
        }
    }

    /** reactor nozzle: Cold Leg / Hot Leg / Fuel / Relief (empty hand cycles). Panel binding: PUMP */
    public static class Nozzle extends Plain implements Shell, ITileEntityProvider, Panels.Target, IGoggleInfo {
        public Nozzle() { super(Material.IRON, 0); this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(MODE, 0)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, MODE); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m % 6)); }
        @Override @SuppressWarnings("deprecation") public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos p) {
            TileEntity te = w.getTileEntity(p); return te instanceof NucTiles.NozzleTE ? s.withProperty(MODE, ((NucTiles.NozzleTE) te).mode) : s;
        }
        @Override public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int m, EntityLivingBase pl, EnumHand h) { return this.getDefaultState().withProperty(FACING, f); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new NucTiles.NozzleTE(); }
        @Override public void panelSignal(World w, BlockPos pos, int power) { ReactorTE r = ReactorTE.at(w, pos); if (r != null) r.setPump(power > 0); }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            List<String> l = new ArrayList<>();
            if (te instanceof NucTiles.NozzleTE) {
                NucTiles.NozzleTE n = (NucTiles.NozzleTE) te;
                l.add(TextFormatting.GOLD + "Reactor Nozzle: " + MODES[n.mode]);
                if (n.mode == 0) l.add(TextFormatting.GRAY + " Feedwater " + TextFormatting.AQUA + n.water.getFluidAmount() + " / " + n.water.getCapacity() + " mB");
            }
            l.addAll(ReactorTE.goggles(w, pos));
            return l;
        }
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof NucTiles.NozzleTE && !w.isRemote) {
                NucTiles.NozzleTE n = (NucTiles.NozzleTE) te;
                n.mode = (n.mode + 1) % 4; n.sync();
                say(p, "Nozzle: " + MODES[n.mode]);
            }
            return true;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "In a reactor wall. Empty hand: Cold Leg / Hot Leg / Fuel / Relief");
            tip.add(TextFormatting.DARK_GRAY + "Bind a gauge lever to it (sneak-click): PUMP on/off");
        }
    }

    /** the SCADA control desk: links to the nearest reactor, opens the panel */
    public static class Desk extends Block implements ITileEntityProvider {
        private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 0.875, 1);
        public Desk() { super(Material.WOOD, MapColor.WOOD); this.setHardness(2.5F); this.setSoundType(SoundType.WOOD); this.setDefaultState(this.blockState.getBaseState().withProperty(HFACING, EnumFacing.NORTH)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HFACING); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(HFACING).getHorizontalIndex(); }
        @Override @SuppressWarnings("deprecation") public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(HFACING, EnumFacing.getHorizontal(m)); }
        @Override public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int m, EntityLivingBase pl, EnumHand h) { return this.getDefaultState().withProperty(HFACING, pl.getHorizontalFacing().getOpposite()); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new NucTiles.DeskTE(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override @SuppressWarnings("deprecation") public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            if (!w.isRemote) {
                TileEntity te = w.getTileEntity(pos);
                if (te instanceof NucTiles.DeskTE && ((NucTiles.DeskTE) te).link == null) ((NucTiles.DeskTE) te).relink();
                p.openGui("create", Nuclear.GUI_ID, w, pos.getX(), pos.getY(), pos.getZ());
            }
            return true;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip.add(TextFormatting.GRAY + "Links to the nearest reactor (24 blocks). Plant / Core / Power / Trends, START, SCRAM, PUMP, rods"); }
    }

    /** a lattice exhaust stack on the reactor roof: puffs while the core below runs */
    public static class Stack extends Block {
        private static final AxisAlignedBB BOX = new AxisAlignedBB(0.1875, 0, 0.1875, 0.8125, 1, 0.8125);
        public Stack() { super(Material.IRON, MapColor.GOLD); this.setHardness(3F); this.setSoundType(SoundType.METAL); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override @SuppressWarnings("deprecation") public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }
        @Override public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER_BIG : BlockFaceShape.UNDEFINED; }
        @SideOnly(Side.CLIENT) @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
        @SideOnly(Side.CLIENT) @Override
        public void randomDisplayTick(IBlockState s, World w, BlockPos pos, Random r) {
            if (w.getBlockState(pos.up()).getBlock() == this) return;
            BlockPos p = pos.down();
            while (w.getBlockState(p).getBlock() == this) p = p.down();
            for (int i = 0; i < 16; i++, p = p.down()) {   // through the roof to a glowing fuel channel
                IBlockState b = w.getBlockState(p);
                if (b.getBlock() == Nuclear.FUEL_CHANNEL) {
                    if (!b.getValue(LIT)) return;
                    for (int k = 0; k < 3; k++) w.spawnParticle(EnumParticleTypes.CLOUD, pos.getX() + 0.5 + (r.nextDouble() - 0.5) * 0.4, pos.getY() + 1.1, pos.getZ() + 0.5 + (r.nextDouble() - 0.5) * 0.4, (r.nextDouble() - 0.5) * 0.02, 0.08 + r.nextDouble() * 0.05, (r.nextDouble() - 0.5) * 0.02);
                    return;
                }
            }
        }
    }

    /** a steam turbine stage: the rotor inside a 3x3 ring of turbine casing; rotors in a line on one axis = one stacked turbine */
    public static class Turbine extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
        public Turbine() { super(Material.IRON, MapColor.IRON); this.setHardness(4F); this.setSoundType(SoundType.METAL); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(AXIS); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(AXIS); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new NucTiles.TurbineTE(); }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof NucTiles.TurbineTE) l.addAll(((NucTiles.TurbineTE) te).info());
            return l;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Inside a 3x3 ring of Steam Turbine Casing; rotation out along its axis");
            tip.add(TextFormatting.GRAY + "Stack stages in a line: each takes up to " + NucTiles.STAGE_FLOW + " mB/t steam for " + String.format("%,d", (int) (NucTiles.STAGE_FLOW * NucTiles.SU_PER_MB)) + " SU");
        }
    }

    /** turbine casing: pipe steam into any casing of a stack */
    public static class TurbineCasing extends Plain implements ITileEntityProvider, IGoggleInfo {
        public TurbineCasing() { super(Material.IRON, 0); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new NucTiles.CasingTE(); }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            NucTiles.TurbineTE t = NucTiles.CasingTE.rotor(w, pos);
            return t == null ? Collections.singletonList(TextFormatting.RED + "Not around a Steam Turbine") : t.info();
        }
    }

    public static class RodItem extends Item {
        final boolean spent;
        public RodItem(boolean spent) { this.spent = spent; this.setMaxStackSize(16); }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + (this.spent ? "Burnt-out fuel assembly from a reactor" : "Enriched uranium in zirconium cladding. Load it into a reactor (controller or a Fuel nozzle)"));
        }
    }
}
