package nl.melonstudios.create.engines;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRotatedPillar;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.kinetics.contraption.IWrenchable;
import nl.melonstudios.create.loconautics.LocoExtras;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** the engine part blocks (Create: Engine Engineer by R-unic, MIT) */
@SuppressWarnings("deprecation")
public final class EngBlocks {
    private EngBlocks() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");

    static void tip(Block b, List<String> tip) {
        String k = "tooltip.create.engines." + b.getRegistryName().getResourcePath();
        if (!I18n.canTranslate(k)) return;
        StringBuilder line = new StringBuilder();   // wrap at ~45 characters
        for (String w : I18n.translateToLocal(k).split(" ")) {
            if (line.length() + w.length() > 45) { tip.add(TextFormatting.GRAY + line.toString().trim()); line.setLength(0); }
            line.append(w).append(' ');
        }
        if (line.length() > 0) tip.add(TextFormatting.GRAY + line.toString().trim());
    }

    static List<String> partLines(BlockPos pos) {
        String s = EngTiles.PART_LINES.get(pos.toLong());
        return s == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }

    static void say(EntityPlayer p, String s) { p.sendStatusMessage(new TextComponentString(s), true); }

    // ------------------------------------------------------------------ crankshaft, crank throws
    public static class Crank extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
        /** 0 journal, 1 throw, 2 lightweight throw, 3 heavy-duty throw, 4 balanced throw (counterweights, upstream ff6b626) */
        public final int kind;
        Crank(int kind) { super(Material.IRON, MapColor.IRON); this.kind = kind; this.setSoundType(SoundType.METAL); this.setHardness(3F); }
        public boolean isThrow() { return this.kind > 0; }
        @Override public EnumBlockRenderType getRenderType(IBlockState s) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(AXIS); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(AXIS); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new EngTiles.CrankTE(); }

        /** a wrench turns a throw's pin 15 degrees (the original's value panel) */
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!this.isThrow() || !(te instanceof EngTiles.CrankTE)) return super.onWrenched(w, pos, s, side, hx, hy, hz);
            if (w.isRemote) return true;
            EngTiles.CrankTE c = (EngTiles.CrankTE) te;
            c.throwAngle = (c.throwAngle + 15) % 360;
            c.sync();
            EntityPlayer p = w.getClosestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, false);
            if (p != null) say(p, "Throw angle: " + c.throwAngle + "°");
            return true;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof EngTiles.CrankTE)) return l;
            EngTiles.CrankTE c = (EngTiles.CrankTE) te, pr = c.primary();
            if (this.isThrow()) l.add(TextFormatting.GRAY + "Throw angle: " + TextFormatting.WHITE + c.throwAngle + "°");
            if (this.isThrow() && c.splitPin) l.add(TextFormatting.GRAY + "Split pin: " + TextFormatting.WHITE + c.splitAngle + "°"
                    + TextFormatting.GRAY + " (pins at " + Math.floorMod(Math.round(c.throwAngle - c.splitAngle / 2f), 360) + "° / " + Math.floorMod(Math.round(c.throwAngle + c.splitAngle / 2f), 360) + "°)");
            if (this.kind == 4) l.add(TextFormatting.GRAY + "Counterweights: " + TextFormatting.WHITE + "-30% ripple");
            if (pr != null) l.addAll(Arrays.asList(pr.lines));
            return l;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip(this, tip); }

        /** Split Pin: right-click a throw with one to fit it (two pins, so a V-twin / V4 / V6 fires evenly); sneak + empty hand takes it off */
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (this.isThrow() && te instanceof EngTiles.CrankTE) {
                EngTiles.CrankTE c = (EngTiles.CrankTE) te;
                ItemStack held = p.getHeldItem(hand);
                if (held.getItem() == Engines.SPLIT_PIN && !c.splitPin) {
                    if (w.isRemote) return true;
                    c.splitPin = true;
                    if (!p.capabilities.isCreativeMode) held.shrink(1);
                    c.sync();
                    say(p, "Split pin fitted: sneak + wrench sets the split angle (5° steps), or use the Timing Tool");
                    return true;
                }
                if (held.isEmpty() && p.isSneaking() && c.splitPin) {
                    if (w.isRemote) return true;
                    c.splitPin = false; c.splitAngle = 0;
                    give(p, new ItemStack(Engines.SPLIT_PIN));
                    c.sync();
                    return true;
                }
            }
            return super.onBlockActivated(w, pos, s, p, hand, f, hx, hy, hz);
        }

        /** with a split pin, sneak + wrench steps the split angle 5 degrees (the original's second value box) */
        @Override
        public boolean onSneakWrenched(World w, BlockPos pos, IBlockState s, EntityPlayer p) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof EngTiles.CrankTE) || !((EngTiles.CrankTE) te).splitPin) return false;
            if (w.isRemote) return true;
            EngTiles.CrankTE c = (EngTiles.CrankTE) te;
            c.splitAngle = (c.splitAngle + 5) % 360;
            c.sync();
            say(p, "Split angle: " + c.splitAngle + "°");
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof EngTiles.CrankTE && ((EngTiles.CrankTE) te).splitPin)
                InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Engines.SPLIT_PIN));
            super.breakBlock(w, pos, s);
        }
    }

    // ------------------------------------------------------------------ camshaft, cam lobe
    public static class Cam extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
        public final boolean lobe;
        Cam(boolean lobe) { super(Material.IRON, MapColor.IRON); this.lobe = lobe; this.setSoundType(SoundType.METAL); this.setHardness(3F); }
        @Override public EnumBlockRenderType getRenderType(IBlockState s) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(AXIS); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(AXIS); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new EngTiles.CamTE(); }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!this.lobe || !(te instanceof EngTiles.CamTE)) return super.onWrenched(w, pos, s, side, hx, hy, hz);
            if (w.isRemote) return true;
            ((EngTiles.CamTE) te).set(((EngTiles.CamTE) te).lobeAngle + 7.5);
            EntityPlayer p = w.getClosestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, false);
            if (p != null) say(p, "Lobe angle: " + ((EngTiles.CamTE) te).lobeAngle + "°");
            return true;
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (this.lobe && te instanceof EngTiles.CamTE) l.add(TextFormatting.GRAY + "Lobe angle: " + TextFormatting.WHITE + ((EngTiles.CamTE) te).lobeAngle + "°");
            l.addAll(partLines(pos));
            return l;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip(this, tip); }
    }

    public static class CastFlywheel extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
        CastFlywheel() { super(Material.IRON, MapColor.IRON); this.setSoundType(SoundType.METAL); this.setHardness(3F); }
        @Override public EnumBlockRenderType getRenderType(IBlockState s) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(AXIS); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(AXIS); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new EngTiles.CastFlyTE(); }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip(this, tip); }
    }

    /** cranks the crankshaft block it faces while powered by redstone; rotation comes in at its back */
    public static class Starter extends BlockKineticDirectionalBase implements ITileEntityProvider {
        Starter() { super(Material.IRON, MapColor.IRON); this.setSoundType(SoundType.METAL); this.setHardness(3F); }
        @Override public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING).getOpposite(); }
        @Override public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new EngTiles.StarterTE(); }
        /** points at the crank it is placed against */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, face.getOpposite());
        }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s)); l.addAll(partLines(pos)); return l; }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip(this, tip); }
    }

    // ------------------------------------------------------------------ static parts
    public static class Plain extends Block implements IGoggleInfo {
        Plain(Material m) { super(m); this.setSoundType(SoundType.METAL); this.setHardness(3F); }
        @Override public boolean isOpaqueCube(IBlockState s) { return this == Engines.CASING; }
        @Override public boolean isFullCube(IBlockState s) { return this == Engines.CASING; }
        @Override public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return partLines(pos); }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip(this, tip); }
    }

    public abstract static class Faced extends Plain {
        Faced() { super(Material.IRON); this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP)); }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }
        @Override public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }
        @Override public IBlockState getStateFromMeta(int m) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(m & 7)); }
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, face);
        }
    }

    static void give(EntityPlayer p, ItemStack s) { if (!p.inventory.addItemStackToInventory(s)) p.dropItem(s, false); }

    public static class Cylinder extends Faced implements ITileEntityProvider {
        public final boolean precision;
        Cylinder(boolean precision) { this.precision = precision; }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new EngTiles.CylTE(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof EngTiles.CylTE)) return false;
            EngTiles.CylTE te = (EngTiles.CylTE) t;
            ItemStack held = p.getHeldItem(hand);
            Item i = held.getItem();
            if (held.isEmpty() && p.isSneaking()) {   // take the parts out again
                if (w.isRemote) return true;
                if (te.piston > 0) { give(p, new ItemStack(te.piston == 2 ? Engines.FORGED_PISTON : Engines.PISTON)); te.piston = 0; }
                else if (te.rod) { give(p, new ItemStack(Engines.ROD)); te.rod = false; }
                te.changed();
                return true;
            }
            boolean piston = (i == Engines.PISTON || i == Engines.FORGED_PISTON) && te.piston == 0, rod = i == Engines.ROD && !te.rod;
            if (!piston && !rod) return false;
            if (w.isRemote) return true;
            if (piston) te.piston = i == Engines.FORGED_PISTON ? 2 : 1; else te.rod = true;
            if (!p.capabilities.isCreativeMode) held.shrink(1);
            te.changed();
            return true;
        }
        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof EngTiles.CylTE) {
                EngTiles.CylTE te = (EngTiles.CylTE) t;
                if (te.piston > 0) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(te.piston == 2 ? Engines.FORGED_PISTON : Engines.PISTON));
                if (te.rod) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Engines.ROD));
            }
            super.breakBlock(w, pos, s);
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof EngTiles.CylTE) {
                EngTiles.CylTE te = (EngTiles.CylTE) t;
                l.add(TextFormatting.GRAY + "Piston: " + TextFormatting.WHITE + (te.piston == 0 ? "none" : te.piston == 2 ? "Forged Piston" : "Engine Piston")
                        + TextFormatting.GRAY + "  Rod: " + TextFormatting.WHITE + (te.rod ? "Connecting Rod" : "none"));
            }
            l.addAll(partLines(pos));
            return l;
        }
    }

    public static class Head extends Faced implements ITileEntityProvider, IWrenchable {
        public static final PropertyBool INJECTOR = PropertyBool.create("injector"), PLUG = PropertyBool.create("plug");
        public final boolean precision;
        Head(boolean precision) { this.precision = precision; }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, INJECTOR, PLUG); }
        @Override public TileEntity createNewTileEntity(World w, int meta) { return new EngTiles.HeadTE(); }
        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            TileEntity t = w.getTileEntity(pos);
            return t instanceof EngTiles.HeadTE ? s.withProperty(INJECTOR, ((EngTiles.HeadTE) t).injector > 0).withProperty(PLUG, ((EngTiles.HeadTE) t).plug) : s;
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity t = w.getTileEntity(pos);
            if (!(t instanceof EngTiles.HeadTE)) return false;
            EngTiles.HeadTE te = (EngTiles.HeadTE) t;
            ItemStack held = p.getHeldItem(hand);
            Item i = held.getItem();
            if (held.isEmpty() && p.isSneaking()) {
                if (w.isRemote) return true;
                if (te.plug) { give(p, new ItemStack(Engines.SPARK_PLUG)); te.plug = false; }
                else if (te.injector > 0) { give(p, new ItemStack(te.injector == 2 ? Engines.PRECISION_INJECTOR : LocoExtras.FUEL_INJECTOR)); te.injector = 0; }
                te.changed();
                return true;
            }
            boolean inj = (i == LocoExtras.FUEL_INJECTOR || i == Engines.PRECISION_INJECTOR) && te.injector == 0, plug = i == Engines.SPARK_PLUG && !te.plug;
            if (inj || plug) {
                if (w.isRemote) return true;
                if (inj) te.injector = i == Engines.PRECISION_INJECTOR ? 2 : 1; else te.plug = true;
                if (!p.capabilities.isCreativeMode) held.shrink(1);
                te.changed();
                return true;
            }
            return !held.isEmpty() && FluidUtil.interactWithFluidHandler(p, hand, te.tank);
        }
        /** a wrench steps the Fuel Metering (the original's value panel): 25% to 200% of the usual shot */
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            TileEntity t = w.getTileEntity(pos);
            if (w.isRemote || !(t instanceof EngTiles.HeadTE)) return true;
            EngTiles.HeadTE te = (EngTiles.HeadTE) t;
            te.metering = te.metering >= 2 ? 0.25 : te.metering + 0.25;
            te.changed();
            EntityPlayer p = w.getClosestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 8, false);
            if (p != null) say(p, "Fuel metering: " + Math.round(te.metering * 100) + "%");
            return true;
        }
        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof EngTiles.HeadTE) {
                EngTiles.HeadTE te = (EngTiles.HeadTE) t;
                if (te.plug) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(Engines.SPARK_PLUG));
                if (te.injector > 0) InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), new ItemStack(te.injector == 2 ? Engines.PRECISION_INJECTOR : LocoExtras.FUEL_INJECTOR));
            }
            super.breakBlock(w, pos, s);
        }
        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity t = w.getTileEntity(pos);
            if (t instanceof EngTiles.HeadTE) {
                EngTiles.HeadTE te = (EngTiles.HeadTE) t;
                l.add(TextFormatting.GRAY + "Injector: " + TextFormatting.WHITE + (te.injector == 0 ? "none" : te.injector == 2 ? "Precision Injector" : "Fuel Injector")
                        + TextFormatting.GRAY + "  Spark plug: " + TextFormatting.WHITE + (te.plug ? "fitted" : "none"));
                l.add(TextFormatting.GRAY + "Fuel metering: " + TextFormatting.WHITE + Math.round(te.metering * 100) + "%");
            }
            l.addAll(partLines(pos));
            return l;
        }
    }

    /** intake / exhaust pipes: join the heads, pipes, openings, turbochargers (and intercoolers) beside them */
    public static class Manifold extends Plain {
        public static final PropertyBool[] SIDES = {PropertyBool.create("down"), PropertyBool.create("up"), PropertyBool.create("north"),
                PropertyBool.create("south"), PropertyBool.create("west"), PropertyBool.create("east")};
        public final boolean exhaust;
        Manifold(boolean exhaust) { super(Material.IRON); this.exhaust = exhaust; }
        @Override protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SIDES); }
        @Override public int getMetaFromState(IBlockState s) { return 0; }
        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            for (EnumFacing d : EnumFacing.VALUES) s = s.withProperty(SIDES[d.getIndex()], connects(w, pos, d, this.exhaust));
            return s;
        }
        /** whether a pipe of this kind at {@code pos} joins the block on its {@code d} side */
        public static boolean connects(IBlockAccess w, BlockPos pos, EnumFacing d, boolean exhaust) {
            IBlockState n = w.getBlockState(pos.offset(d));
            Block b = n.getBlock();
            if (b instanceof Manifold) return ((Manifold) b).exhaust == exhaust;
            if (b instanceof Head) return n.getValue(FACING).getAxis() != d.getAxis();
            if (b instanceof Opening) return ((Opening) b).exhaust == exhaust && n.getValue(FACING) == d;
            if (b instanceof Turbo) return exhaust ? d.getOpposite() != n.getValue(FACING) : d != n.getValue(FACING);
            return b instanceof Intercooler && !exhaust;
        }
    }

    /** Air Intake / Exhaust Outlet: its back is against the pipe or head, its mouth needs room */
    public static class Opening extends Faced {
        public final boolean exhaust;
        Opening(boolean exhaust) { this.exhaust = exhaust; }
        public static boolean clear(World w, BlockPos pos, IBlockState s) {
            BlockPos m = pos.offset(s.getValue(FACING));
            IBlockState f = w.getBlockState(m);
            return !f.isFullCube() && !f.getMaterial().isLiquid();
        }
    }

    /** FACING points along the shaft to the compressor (intake) end; the turbine (exhaust) is the other end */
    public static class Turbo extends Faced implements IWrenchable {
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(pos, placer));
        }
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float hx, float hy, float hz) {
            if (!w.isRemote) w.setBlockState(pos, s.withProperty(FACING, EnumFacing.getFront((s.getValue(FACING).getIndex() + 1) % 6)), 3);
            return true;
        }
    }

    public static class Intercooler extends BlockRotatedPillar implements IGoggleInfo {
        Intercooler() { super(Material.IRON); this.setSoundType(SoundType.METAL); this.setHardness(3F); }
        @Override public boolean isOpaqueCube(IBlockState s) { return false; }
        @Override public boolean isFullCube(IBlockState s) { return false; }
        @Override public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return partLines(pos); }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) { tip(this, tip); }
    }

    /** sets every throw and cam lobe of the engine for the most even firing its layout allows (the original's FiringPlanner) */
    public static class TimingTool extends Item {
        TimingTool() { this.setMaxStackSize(1); }
        @Override
        public EnumActionResult onItemUse(EntityPlayer p, World w, BlockPos pos, EnumHand hand, EnumFacing f, float hx, float hy, float hz) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof EngTiles.CrankTE)) return EnumActionResult.PASS;
            if (w.isRemote) return EnumActionResult.SUCCESS;
            EngTiles.CrankTE pr = ((EngTiles.CrankTE) te).primary();
            say(p, pr == null || pr.ctl == null ? "No engine here" : pr.ctl.autoTime(p.isSneaking()));
            return EnumActionResult.SUCCESS;
        }
        @Override public void addInformation(ItemStack st, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + "Right-click a crankshaft: sets the throws and cam lobes");
            tip.add(TextFormatting.GRAY + "for even firing. Sneak: cam lobes only");
        }
    }
}
