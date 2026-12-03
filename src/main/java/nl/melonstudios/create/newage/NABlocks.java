package nl.melonstudios.create.newage;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockFalling;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumBlockRenderType;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.Mirror;
import net.minecraft.util.NonNullList;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.bitsnbobs.BnbPackets;
import nl.melonstudios.create.bitsnbobs.Throttle;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.block.BlockKineticHorizontalBase;
import nl.melonstudios.create.block.BlockKineticRotatedPillarBase;
import nl.melonstudios.create.util.BlockProperties;
import nl.melonstudios.create.util.interfaces.IGoggleInfo;
import nl.melonstudios.create.util.interfaces.IHeatProvider;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Create: New Age blocks. Ported from CNABlocks and the content.* block classes (generator coil, magnets, carbon
 * brushes, motors + extensions, energisers, electrical connector, street light, lamp post, heat pipes / pump / heater,
 * solar heating plates, stirling engine, reactor parts, corium). Models are drawn as in the original (north / up).
 * Based on Create: New Age by Antarctic Gardens (BSD-3-Clause).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
@SuppressWarnings("deprecation")
public final class NABlocks {
    private NABlocks() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyBool UP = PropertyBool.create("up"), DOWN = PropertyBool.create("down"),
            NORTH = PropertyBool.create("north"), SOUTH = PropertyBool.create("south"),
            EAST = PropertyBool.create("east"), WEST = PropertyBool.create("west");

    public static PropertyBool side(EnumFacing f) {
        switch (f) {
            case UP: return UP;
            case DOWN: return DOWN;
            case NORTH: return NORTH;
            case SOUTH: return SOUTH;
            case EAST: return EAST;
            default: return WEST;
        }
    }

    static AxisAlignedBB px(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new AxisAlignedBB(x0 / 16, y0 / 16, z0 / 16, x1 / 16, y1 / 16, z1 / 16);
    }

    /** box drawn for FACING = up, turned to f */
    static AxisAlignedBB turnUp(EnumFacing f, double x0, double y0, double z0, double x1, double y1, double z1) {
        switch (f) {
            case DOWN: return px(x0, 16 - y1, z0, x1, 16 - y0, z1);
            case NORTH: return px(x0, z0, 16 - y1, x1, z1, 16 - y0);
            case SOUTH: return px(x0, z0, y0, x1, z1, y1);
            case WEST: return px(16 - y1, x0, z0, 16 - y0, x1, z1);
            case EAST: return px(y0, x0, z0, y1, x1, z1);
            default: return px(x0, y0, z0, x1, y1, z1);
        }
    }

    @SideOnly(Side.CLIENT)
    static void drag(BlockPos pos, int value, int min, int max) {
        Minecraft.getMinecraft().displayGuiScreen(new Throttle.DragScreen(pos, value, min, max));
    }

    static String fmt(long v) { return String.format(Locale.ROOT, "%,d", v); }

    // ------------------------------------------------------------------------------------------------ simple
    /** no-TE block with a non-full model */
    public static class Shaped extends Block {
        private final AxisAlignedBB box;
        private final BlockRenderLayer layer;

        public Shaped(Material m, MapColor c, SoundType s, float hardness, AxisAlignedBB box, BlockRenderLayer layer) {
            super(m, c);
            this.setSoundType(s);
            this.setHardness(hardness);
            this.setResistance(hardness * 3);
            this.box = box;
            this.layer = layer;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return this.box; }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return this.box == FULL_BLOCK_AABB && this.layer == BlockRenderLayer.SOLID; }

        @Override
        public boolean isFullCube(IBlockState s) { return this.box == FULL_BLOCK_AABB; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return this.layer; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return this.box == FULL_BLOCK_AABB ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }
    }

    /** generator coil ring blocks: magnetite, redstone / layered / fluxuated / netherite magnet */
    public static class Magnet extends Block {
        public final int strength;

        public Magnet(int strength) {
            super(Material.IRON, MapColor.GRAY);
            this.strength = strength;
            this.setSoundType(SoundType.METAL);
            this.setHardness(5.0F);
            this.setResistance(7.0F);
            this.setHarvestLevel("pickaxe", 1);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.magnetic_force"));
            tip.add(" " + TextFormatting.AQUA + this.strength);
        }
    }

    public static class ThoriumOre extends Block {
        public ThoriumOre() {
            super(Material.ROCK);
            this.setHardness(3.5F);
            this.setResistance(3.5F);
            this.setHarvestLevel("pickaxe", 2);
        }

        @Override
        public Item getItemDropped(IBlockState s, Random r, int fortune) { return NAInit.THORIUM; }

        @Override
        public int quantityDroppedWithBonus(int fortune, Random r) {
            int bonus = fortune > 0 ? Math.max(0, r.nextInt(fortune + 2) - 1) : 0;
            return 1 + bonus;
        }

        @Override
        protected boolean canSilkHarvest() { return true; }
    }

    // ------------------------------------------------------------------------------------------------ generation
    public static class GeneratorCoil extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
        public GeneratorCoil() {
            super(Material.IRON, MapColor.ADOBE);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
            this.setResistance(1.0F);
        }

        @Override
        public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(AXIS); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(AXIS); }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState s) { return EnumBlockRenderType.ENTITYBLOCK_ANIMATED; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new NATiles.CoilTE(); }

        /** MagnetPlacementHelper: a magnet in hand fills the next free ring spot of this coil (or the next coils) */
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            ItemStack held = p.getHeldItem(hand);
            if (p.isSneaking() || !(Block.getBlockFromItem(held.getItem()) instanceof Magnet)) return false;
            EnumFacing.Axis axis = s.getValue(AXIS);
            EnumFacing dir = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis);
            for (int i = 0; i < Math.max(1, NAConfig.maxCoils); i++) {
                for (int sign = 1; sign >= -1; sign -= 2) {
                    BlockPos c = pos.offset(dir, i * sign);
                    if (!(w.getBlockState(c).getBlock() instanceof GeneratorCoil) || w.getBlockState(c).getValue(AXIS) != axis) continue;
                    for (BlockPos m : NATiles.CoilTE.ring(c, axis)) {
                        if (w.getBlockState(m).getBlock().isReplaceable(w, m)) {
                            if (!w.isRemote) {
                                Block b = Block.getBlockFromItem(held.getItem());
                                w.setBlockState(m, b.getStateFromMeta(held.getMetadata()), 3);
                                w.playSound(null, m, b.getSoundType().getPlaceSound(), net.minecraft.util.SoundCategory.BLOCKS, 1F, 0.8F);
                                if (!p.capabilities.isCreativeMode) held.shrink(1);
                            }
                            return true;
                        }
                    }
                    if (i == 0) break;
                }
            }
            return false;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(super.getGoggleInfo(w, pos, s));
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof NATiles.CoilTE) {
                NATiles.CoilTE c = (NATiles.CoilTE) te;
                float total = c.lastStressApplied;
                l.add(" " + TextFormatting.GRAY + NAInit.tr("create.newage.efficiency"));
                l.add("  " + TextFormatting.AQUA + NAInit.tr("create.newage.percent", String.format(Locale.ROOT, "%.1f", total <= 0 ? 0 : c.magnets / total * 100)));
            }
            return l;
        }
    }

    public static class CarbonBrushes extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public CarbonBrushes() {
            super(Material.IRON, MapColor.BLACK);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.5F);
            this.setResistance(1.0F);
        }

        @Override
        public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(FACING).getAxis(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new NATiles.BrushesTE(); }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            List<String> l = new ArrayList<>();
            l.add(NAInit.tr("create.newage.energy_stats"));
            l.add(" " + TextFormatting.GRAY + NAInit.tr("create.newage.energy_output"));
            l.add("  " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_per_tick", fmt(te instanceof NATiles.BrushesTE ? ((NATiles.BrushesTE) te).shownOutput : 0)));
            return l;
        }
    }

    // ------------------------------------------------------------------------------------------------ motors
    public static class Motor extends BlockKineticDirectionalBase implements ITileEntityProvider, BnbPackets.IIntValueBlock {
        public final int tier;

        public Motor(int tier) {
            super(Material.IRON, MapColor.GRAY);
            this.tier = tier;
            this.setSoundType(SoundType.METAL);
            this.setHardness(tier == 1 ? 3.0F : tier == 2 ? 3.5F : 4.0F);
            this.setHarvestLevel("pickaxe", 0);
        }

        public double stress() { return this.tier == 1 ? NAConfig.basicMotorStress : this.tier == 2 ? NAConfig.advancedMotorStress : NAConfig.reinforcedMotorStress; }

        public int maxSpeed() { return (int) (this.tier == 1 ? NAConfig.basicMotorSpeed : this.tier == 2 ? NAConfig.advancedMotorSpeed : NAConfig.reinforcedMotorSpeed); }

        public int capacity() { return this.tier == 1 ? NAConfig.basicMotorCapacity : this.tier == 2 ? NAConfig.advancedMotorCapacity : NAConfig.reinforcedMotorCapacity; }

        @Override
        public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side == s.getValue(FACING); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public EnumFacing getPreferredFacing(World world, BlockPos pos) {
            EnumFacing f = super.getPreferredFacing(world, pos);
            return f == null ? null : f.getOpposite();
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(FACING).getAxis()) {
                case X: return px(0, 2, 2, 16, 14, 14);
                case Z: return px(2, 2, 0, 14, 14, 16);
                default: return px(2, 0, 2, 14, 16, 14);
            }
        }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new NATiles.MotorTE(); }

        /** CNA: the wrench flips "needs redstone power" instead of turning the motor */
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float x, float y, float z) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof NATiles.MotorTE)) return false;
            if (!w.isRemote) {
                NATiles.MotorTE m = (NATiles.MotorTE) te;
                m.needsPower = !m.needsPower;
                m.sync();
            }
            return true;
        }

        /** hold right-click and drag: speed, -max .. max RPM (CNA: the wrench scroll value) */
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (w.isRemote && te instanceof NATiles.MotorTE) drag(pos, ((NATiles.MotorTE) te).setting, -this.maxSpeed(), this.maxSpeed());
            return true;
        }

        @Override
        public void setValue(World w, BlockPos pos, int value) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof NATiles.MotorTE)) return;
            int v = Math.max(-this.maxSpeed(), Math.min(this.maxSpeed(), value));
            if (v == 0) v = ((NATiles.MotorTE) te).setting < 0 ? -1 : 1;
            ((NATiles.MotorTE) te).setting = v;
            ((NATiles.MotorTE) te).sync();
        }

        @Override
        public void neighborChanged(IBlockState s, World w, BlockPos pos, Block b, BlockPos from) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof NATiles.MotorTE) ((NATiles.MotorTE) te).powered = w.isBlockPowered(pos);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.generates"));
            tip.add(" " + TextFormatting.AQUA + fmt((long) (this.stress() * NAConfig.motorSuMultiplier)) + " su");
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.stores"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy", fmt(this.capacity())));
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.max_speed"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.rpm", this.maxSpeed()));
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof NATiles.MotorTE) {
                NATiles.MotorTE m = (NATiles.MotorTE) te;
                l.add(TextFormatting.GRAY + NAInit.tr("create.newage.energy_stored"));
                l.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_storage", fmt(m.storage.energy), fmt(m.storage.capacity)));
                l.add(TextFormatting.GRAY + NAInit.tr("create.newage.using"));
                l.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_per_tick", fmt(m.use)));
                l.add(TextFormatting.GRAY + NAInit.tr("create.newage.speed_setting", m.setting));
                l.add(TextFormatting.DARK_GRAY + NAInit.tr(m.needsPower ? "create.newage.motor.needs_power" : "create.newage.motor.needs_no_power"));
            }
            List<String> k = super.getGoggleInfo(w, pos, s);
            if (!k.isEmpty()) { l.add(""); l.addAll(k); }
            return l;
        }
    }

    public static class MotorExtension extends Block implements ITileEntityProvider, BnbPackets.IIntValueBlock, IGoggleInfo {
        public final int tier;

        public MotorExtension(int tier) {
            super(Material.IRON, MapColor.GRAY);
            this.tier = tier;
            this.setSoundType(SoundType.METAL);
            this.setHardness(4.0F);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        public double multiplier() { return this.tier == 1 ? NAConfig.basicMotorExtensionMultiplier : NAConfig.advancedMotorExtensionMultiplier; }

        public int extraCapacity() { return this.tier == 1 ? NAConfig.basicMotorExtensionExtraCapacity : NAConfig.advancedMotorExtensionExtraCapacity; }

        public int step() { return this.tier == 1 ? NAConfig.basicMotorExtensionScrollStep : NAConfig.advancedMotorExtensionScrollStep; }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        /** faces the motor it is placed behind (sneak: the clicked face) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing dir = side.getOpposite();
            if (placer.isSneaking()) dir = side;
            else if (!(w.getBlockState(pos.offset(dir)).getBlock() instanceof Motor))
                for (EnumFacing d : EnumFacing.VALUES) if (w.getBlockState(pos.offset(d)).getBlock() instanceof Motor) { dir = d; break; }
            return this.getDefaultState().withProperty(FACING, dir);
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Override
        public IBlockState withMirror(IBlockState s, Mirror m) { return s.withProperty(FACING, m.mirror(s.getValue(FACING))); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(FACING)) {
                case DOWN: return px(2, 0, 2, 14, 12, 14);
                case UP: return px(2, 4, 2, 14, 16, 14);
                case NORTH: return px(2, 2, 0, 14, 14, 12);
                case SOUTH: return px(2, 2, 4, 14, 14, 16);
                case WEST: return px(0, 2, 2, 12, 14, 14);
                default: return px(4, 2, 2, 16, 14, 14);
            }
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new NATiles.ExtensionTE(); }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            int step = this.step();
            if (w.isRemote && te instanceof NATiles.ExtensionTE) drag(pos, ((NATiles.ExtensionTE) te).percent / step, 1, (int) (100 * this.multiplier()) / step);
            return true;
        }

        @Override
        public void setValue(World w, BlockPos pos, int value) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof NATiles.ExtensionTE)) return;
            ((NATiles.ExtensionTE) te).percent = Math.max(1, Math.min((int) (100 * this.multiplier()), value * this.step()));
            ((NATiles.ExtensionTE) te).sync();
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.DARK_GRAY + NAInit.tr("create.newage.motor_extension"));
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.stress_limit_multiplier"));
            tip.add(" " + TextFormatting.AQUA + (int) (this.multiplier() * 100) + "%");
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.additional_capacity"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy", fmt(this.extraCapacity())));
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            return te instanceof NATiles.ExtensionTE
                    ? Collections.singletonList(NAInit.tr("create.newage.multiplier_setting", ((NATiles.ExtensionTE) te).percent))
                    : Collections.emptyList();
        }
    }

    // ------------------------------------------------------------------------------------------------ energiser
    public static class Energiser extends BlockKineticHorizontalBase implements ITileEntityProvider {
        public final int tier;

        public Energiser(int tier) {
            super(Material.IRON, MapColor.GRAY);
            this.tier = tier;
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.5F);
            this.setResistance(1.0F);
        }

        public static int strength(int tier) { return (int) (Math.pow(4, tier) * NAConfig.energiserSpeedMultiplier); }

        public static int capacity(int tier) { return (int) (Math.pow(10, tier) * 1000); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing f, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing pref = this.getPreferredHorizontalFacing(w, pos, null);
            return this.getDefaultState().withProperty(FACING, pref != null ? pref : placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getHorizontal(meta & 3)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getHorizontalIndex(); }

        @Override
        public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(FACING).getAxis(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(FACING).getAxis(); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BlockProperties.CASING_14PX_DOWN; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new NATiles.EnergiserTE(); }

        @Override
        public boolean isToolEffective(String type, IBlockState state) { return "pickaxe".equals(type) || "axe".equals(type); }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.speed"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_per_tick", fmt(strength(this.tier)))
                    + " " + TextFormatting.GRAY + NAInit.tr("create.newage.per_rpm", 10));
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.stores"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy", fmt(capacity(this.tier))));
            super.addInformation(stack, w, tip, f);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof NATiles.EnergiserTE) {
                NATiles.EnergiserTE e = (NATiles.EnergiserTE) te;
                l.add(NAInit.tr("create.newage.energy_stats"));
                l.add(" " + TextFormatting.GRAY + NAInit.tr("create.newage.energy_stored"));
                l.add("  " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_storage", fmt(e.storage.energy), fmt(e.storage.capacity)));
                if (e.needed > 0) {
                    l.add(" " + TextFormatting.GRAY + NAInit.tr(e.charging ? "create.newage.charging" : "create.newage.energising"));
                    l.add("  " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_storage", fmt(e.charged), fmt(e.needed)));
                }
            }
            List<String> k = super.getGoggleInfo(w, pos, s);
            if (!k.isEmpty()) { l.add(""); l.addAll(k); }
            return l;
        }
    }

    // ------------------------------------------------------------------------------------------------ wiring
    public static class Connector extends Block implements ITileEntityProvider, IGoggleInfo, nl.melonstudios.create.kinetics.contraption.IWrenchable {
        public enum Mode implements IStringSerializable {
            INERT, PULL;

            @Override
            public String getName() { return this.name().toLowerCase(Locale.ROOT); }
        }

        public static final PropertyEnum<Mode> MODE = PropertyEnum.create("mode", Mode.class);

        public Connector() {
            super(Material.IRON, MapColor.STONE);
            this.setSoundType(SoundType.METAL);
            this.setHardness(0.4F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(MODE, Mode.INERT));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, MODE); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.getFront((meta & 7) % 6)).withProperty(MODE, (meta & 8) != 0 ? Mode.PULL : Mode.INERT);
        }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(MODE) == Mode.PULL ? 8 : 0); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Override
        public IBlockState withMirror(IBlockState s, Mirror m) { return s.withProperty(FACING, m.mirror(s.getValue(FACING))); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return turnUp(s.getValue(FACING), 4, 0, 4, 12, 10, 12); }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new Electric.ConnectorTE(); }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Electric.ConnectorTE && !w.isRemote) ((Electric.ConnectorTE) te).removeAll();
            super.breakBlock(w, pos, s);
        }

        @Override
        public void neighborChanged(IBlockState s, World w, BlockPos pos, Block b, BlockPos from) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Electric.ConnectorTE) ((Electric.ConnectorTE) te).neighborChanged();
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float x, float y, float z) {
            if (!w.isRemote) {
                w.setBlockState(pos, s.cycleProperty(MODE), 3);
                TileEntity te = w.getTileEntity(pos);
                if (te instanceof Electric.ConnectorTE) ((Electric.ConnectorTE) te).neighborChanged();
            }
            return true;
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>();
            l.add(NAInit.tr("create.newage.connector_info"));
            l.add(" " + TextFormatting.GRAY + NAInit.tr("create.newage.mode"));
            l.add("  " + TextFormatting.AQUA + NAInit.tr("create.newage.connector_mode." + s.getValue(MODE).getName()));
            l.add(" " + TextFormatting.DARK_GRAY + NAInit.tr("create.newage.connector_mode.wrench"));
            return l;
        }
    }

    public static class StreetLight extends Block implements ITileEntityProvider, IGoggleInfo, BnbPackets.IIntValueBlock {
        public static final PropertyInteger LIGHT = PropertyInteger.create("light_level", 0, 15);

        public StreetLight() {
            super(Material.IRON, MapColor.GRAY);
            this.setSoundType(SoundType.METAL);
            this.setHardness(0.3F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(LIGHT, 0));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, LIGHT); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(LIGHT, meta & 15); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(LIGHT); }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(LIGHT); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return px(2.5, 0, 2.5, 13.5, 16, 13.5); }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new Electric.StreetLightTE(); }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Electric.ConnectorTE && !w.isRemote) ((Electric.ConnectorTE) te).removeAll();
            super.breakBlock(w, pos, s);
        }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND || !p.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = w.getTileEntity(pos);
            if (w.isRemote && te instanceof Electric.StreetLightTE) drag(pos, ((Electric.StreetLightTE) te).level, 0, 15);
            return true;
        }

        @Override
        public void setValue(World w, BlockPos pos, int value) {
            TileEntity te = w.getTileEntity(pos);
            if (!(te instanceof Electric.StreetLightTE)) return;
            ((Electric.StreetLightTE) te).level = Math.max(0, Math.min(15, value));
            ((Electric.StreetLightTE) te).sync();
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.speed"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_per_tick", NAConfig.streetLightLevelExtraction)
                    + " " + TextFormatting.GRAY + NAInit.tr("create.newage.per_light_level"));
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.stores"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy", fmt(NAConfig.streetLightCapacity)));
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            List<String> l = new ArrayList<>();
            if (te instanceof Electric.StreetLightTE) {
                Electric.StreetLightTE t = (Electric.StreetLightTE) te;
                l.add(TextFormatting.GRAY + NAInit.tr("create.newage.energy_stored"));
                l.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.energy_storage", fmt(t.storage.energy), fmt(t.storage.capacity)));
                l.add(TextFormatting.GRAY + NAInit.tr("create.newage.light_setting", t.level));
            }
            return l;
        }
    }

    /** decorative pole: connects up / down to poles, sideways to poles next to it (wrench toggles a side) */
    public static class LampPost extends Block {
        public static final PropertyBool TOP = PropertyBool.create("top"), BOTTOM = PropertyBool.create("bottom");

        public LampPost() {
            super(Material.IRON, MapColor.GRAY);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
            this.setResistance(6.0F);
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, TOP, BOTTOM, NORTH, EAST, SOUTH, WEST); }

        @Override
        public int getMetaFromState(IBlockState s) { return 0; }

        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            s = s.withProperty(TOP, !(w.getBlockState(pos.up()).getBlock() instanceof LampPost))
                    .withProperty(BOTTOM, !(w.getBlockState(pos.down()).getBlock() instanceof LampPost));
            for (EnumFacing f : EnumFacing.HORIZONTALS) s = s.withProperty(side(f), w.getBlockState(pos.offset(f)).getBlock() instanceof LampPost);
            return s;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return px(5, 0, 5, 11, 16, 11); }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f.getAxis() == EnumFacing.Axis.Y ? BlockFaceShape.CENTER_BIG : BlockFaceShape.UNDEFINED;
        }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    // ------------------------------------------------------------------------------------------------ heat
    /** heat pipe: 6-way, joins every heat block that accepts it; casings turn it into an encased pipe */
    public static class HeatPipe extends Block implements ITileEntityProvider, IGoggleInfo, nl.melonstudios.create.kinetics.contraption.IWrenchable {
        @Nullable private final Block casing;

        public HeatPipe(Material m, MapColor c, SoundType s, float hardness, @Nullable Block casing) {
            super(m, c);
            this.setSoundType(s);
            this.setHardness(hardness);
            this.setResistance(hardness * 3);
            this.setHarvestLevel("pickaxe", 0);
            this.casing = casing;
        }

        public boolean encased() { return this.casing != null; }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, UP, DOWN, NORTH, SOUTH, EAST, WEST); }

        @Override
        public int getMetaFromState(IBlockState s) { return 0; }

        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            for (EnumFacing f : EnumFacing.VALUES) {
                TileEntity te = w.getTileEntity(pos.offset(f));
                s = s.withProperty(side(f), te instanceof Heat.HeatTE && ((Heat.HeatTE) te).canConnect(f));
            }
            return s;
        }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            if (this.encased()) return FULL_BLOCK_AABB;
            s = s.getActualState(w, p);
            return px(s.getValue(WEST) ? 0 : 4, s.getValue(DOWN) ? 0 : 4, s.getValue(NORTH) ? 0 : 4,
                    s.getValue(EAST) ? 16 : 12, s.getValue(UP) ? 16 : 12, s.getValue(SOUTH) ? 16 : 12);
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return this.encased(); }

        @Override
        public boolean isFullCube(IBlockState s) { return this.encased(); }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return this.encased() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new Heat.PipeTE(); }

        /** a casing in hand encases the pipe (heat casing / reactor casing) */
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (this.encased()) return false;
            Block held = Block.getBlockFromItem(p.getHeldItem(hand).getItem());
            Block target = held == NAInit.HEAT_CASING ? NAInit.ENCASED_HEAT_PIPE : held == NAInit.REACTOR_CASING ? NAInit.REACTOR_ENCASED_HEAT_PIPE : null;
            if (target == null) return false;
            if (!w.isRemote) Heat.swap(w, pos, target.getDefaultState());
            return true;
        }

        /** wrench an encased pipe: back to a bare pipe (the casing is consumed, like CNA) */
        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float x, float y, float z) {
            if (!this.encased()) return false;
            if (!w.isRemote) Heat.swap(w, pos, NAInit.HEAT_PIPE.getDefaultState());
            return true;
        }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess w, BlockPos pos, IBlockState s, int fortune) {
            drops.add(new ItemStack(NAInit.HEAT_PIPE));
        }

        @Override
        public ItemStack getPickBlock(IBlockState s, net.minecraft.util.math.RayTraceResult t, World w, BlockPos p, EntityPlayer pl) { return new ItemStack(NAInit.HEAT_PIPE); }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return Heat.goggles(w.getTileEntity(pos)); }
    }

    public static class HeatPump extends Block implements ITileEntityProvider, IGoggleInfo {
        public HeatPump() {
            super(Material.IRON, MapColor.ADOBE);
            this.setSoundType(SoundType.METAL);
            this.setHardness(1.6F);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, UP, DOWN, NORTH, SOUTH, EAST, WEST); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        /** pumps away from the clicked face (sneak: into it) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.isSneaking() ? side : side.getOpposite());
        }

        @Override
        public IBlockState getActualState(IBlockState s, IBlockAccess w, BlockPos pos) {
            for (EnumFacing f : EnumFacing.VALUES) {
                TileEntity te = w.getTileEntity(pos.offset(f));
                s = s.withProperty(side(f), f != s.getValue(FACING) && te instanceof Heat.HeatTE && ((Heat.HeatTE) te).canConnect(f));
            }
            return s;
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return px(3, 3, 3, 13, 13, 13); }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new Heat.PumpTE(); }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return Heat.goggles(w.getTileEntity(pos)); }
    }

    /** boiler heater: a blaze burner that runs on heat (none / smouldering / fading / kindled / seething) */
    public static class Heater extends Block implements ITileEntityProvider, IGoggleInfo, IHeatProvider {
        public enum Level implements IStringSerializable {
            NONE, SMOULDERING, FADING, KINDLED, SEETHING;

            @Override
            public String getName() { return this.name().toLowerCase(Locale.ROOT); }
        }

        public static final PropertyEnum<Level> BLAZE = PropertyEnum.create("blaze", Level.class);

        public Heater() {
            super(Material.IRON, MapColor.GRAY);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
            this.setHarvestLevel("pickaxe", 0);
            this.setDefaultState(this.blockState.getBaseState().withProperty(BLAZE, Level.NONE));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, BLAZE); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(BLAZE, Level.values()[Math.min(4, meta)]); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(BLAZE).ordinal(); }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(BLAZE).ordinal(); }

        /** basins / mixers: Create's "heated" from fading up, "superheated" when seething */
        @Override
        public int getHeat(World w, BlockPos p, IBlockState s) {
            Level l = s.getValue(BLAZE);
            return l == Level.SEETHING ? 2 : l.ordinal() >= Level.FADING.ordinal() ? 1 : 0;
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new Heat.HeaterTE(); }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return Heat.goggles(w.getTileEntity(pos)); }
    }

    /** heat level for the steam engine's boiler (TileEntitySteamEngine#heatAt): -1 = not a New Age heater */
    public static int boilerHeat(IBlockState s) {
        if (!(s.getBlock() instanceof Heater)) return -1;
        switch (s.getValue(Heater.BLAZE)) {
            case SEETHING: return 8;
            case KINDLED: case FADING: return 4;
            case SMOULDERING: return 1;
            default: return 0;
        }
    }

    public static class SolarPlate extends Block implements ITileEntityProvider, IGoggleInfo {
        public final int perSecond;

        public SolarPlate(int perSecond) {
            super(Material.IRON, MapColor.BLUE);
            this.perSecond = perSecond;
            this.setSoundType(SoundType.METAL);
            this.setHardness(4.0F);
            this.setHarvestLevel("pickaxe", 0);
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new Heat.SolarTE(this.perSecond); }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag f) {
            tip.add(TextFormatting.GRAY + NAInit.tr("create.newage.generates"));
            tip.add(" " + TextFormatting.AQUA + NAInit.tr("create.newage.temperature.ps", String.valueOf(this.perSecond * NAConfig.solarPanelHeatMultiplier)));
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return Heat.goggles(w.getTileEntity(pos)); }
    }

    public static class Stirling extends BlockKineticRotatedPillarBase implements ITileEntityProvider {
        public Stirling() {
            super(Material.IRON, MapColor.ADOBE);
            this.setSoundType(SoundType.METAL);
            this.setHardness(2.0F);
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing f, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            EnumFacing.Axis a = getPreferredAxis(w, pos);
            if (a == null || a == EnumFacing.Axis.Y) a = placer.getHorizontalFacing().getAxis();
            return this.getDefaultState().withProperty(AXIS, a);
        }

        @Override
        public boolean onWrenched(World w, BlockPos pos, IBlockState s, EnumFacing side, float x, float y, float z) {
            nl.melonstudios.create.util.Utils.setBlockKineticTESafe(w, pos, s.withProperty(AXIS, s.getValue(AXIS) == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X), 3);
            return true;
        }

        @Override
        public boolean hasShaftTowards(World w, BlockPos p, IBlockState s, EnumFacing side) { return side.getAxis() == s.getValue(AXIS); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState s) { return s.getValue(AXIS); }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.getValue(AXIS) == EnumFacing.Axis.X ? px(0, 0, 2, 16, 14, 14) : px(2, 0, 0, 14, 14, 16);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new NATiles.StirlingTE(); }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) {
            List<String> l = new ArrayList<>(Heat.goggles(w.getTileEntity(pos)));
            List<String> k = super.getGoggleInfo(w, pos, s);
            if (!k.isEmpty()) { l.add(""); l.addAll(k); }
            return l;
        }
    }

    // ------------------------------------------------------------------------------------------------ reactor
    /** reactor casing / glass: radiation stops here; glass is see-through */
    public static class ReactorShell extends Block {
        private final boolean glass;

        public ReactorShell(boolean glass) {
            super(glass ? Material.GLASS : Material.IRON, MapColor.GRAY);
            this.glass = glass;
            this.setSoundType(glass ? SoundType.GLASS : SoundType.METAL);
            this.setHardness(6.0F);
            this.setResistance(18.0F);
            this.setHarvestLevel("pickaxe", 1);
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return !this.glass; }

        @Override
        public boolean isFullCube(IBlockState s) { return true; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return this.glass ? BlockRenderLayer.CUTOUT : BlockRenderLayer.SOLID; }

        @SideOnly(Side.CLIENT)
        @Override
        public boolean shouldSideBeRendered(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing f) {
            return !(this.glass && w.getBlockState(pos.offset(f)).getBlock() == this) && super.shouldSideBeRendered(s, w, pos, f);
        }
    }

    public static class ReactorRod extends Block implements ITileEntityProvider, IGoggleInfo {
        public static final PropertyEnum<EnumFacing.Axis> AXIS = PropertyEnum.create("axis", EnumFacing.Axis.class);
        public static final PropertyBool LIT = PropertyBool.create("lit");

        public ReactorRod() {
            super(Material.IRON, MapColor.GRAY);
            this.setSoundType(SoundType.METAL);
            this.setHardness(6.0F);
            this.setResistance(18.0F);
            this.setHarvestLevel("pickaxe", 1);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AXIS, EnumFacing.Axis.Y).withProperty(LIT, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AXIS, LIT); }

        @Override
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(AXIS, EnumFacing.Axis.values()[Math.min(2, meta & 3)]).withProperty(LIT, (meta & 4) != 0);
        }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AXIS).ordinal() | (s.getValue(LIT) ? 4 : 0); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(AXIS, side.getAxis());
        }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(LIT) ? 12 : 0; }

        @Override
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            switch (s.getValue(AXIS)) {
                case X: return px(0, 4.5, 4.5, 16, 11.5, 11.5);
                case Z: return px(4.5, 4.5, 0, 11.5, 11.5, 16);
                default: return px(4.5, 0, 4.5, 11.5, 16, 11.5);
            }
        }

        @Override
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @SideOnly(Side.CLIENT)
        @Override
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return new Heat.RodTE(); }

        /** a charged rod blows up when broken and leaves corium (no drop) */
        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            super.breakBlock(w, pos, s);
            if (s.getValue(LIT) && w instanceof WorldServer)   // after the break finishes
                ((WorldServer) w).addScheduledTask(() -> explode(w, pos, (float) NAConfig.radiationDamageExplosionScale, NAConfig.radiationDamageExplosionFire));
        }

        @Override
        public void getDrops(NonNullList<ItemStack> drops, IBlockAccess w, BlockPos pos, IBlockState s, int fortune) {
            if (!s.getValue(LIT)) super.getDrops(drops, w, pos, s, fortune);
        }

        public static void explode(World w, BlockPos pos, float radius, boolean fire) {
            if (radius > 0 && w instanceof WorldServer) {
                IBlockState s = w.getBlockState(pos);
                if (s.getBlock() instanceof ReactorRod) {   // unlit first, or breakBlock would blow it up a second time
                    w.setBlockState(pos, s.withProperty(LIT, false), 4);
                    w.setBlockToAir(pos);
                }
                w.newExplosion(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, radius, fire, true);
            }
            w.setBlockState(pos, NAInit.CORIUM.getDefaultState(), 3);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return Heat.goggles(w.getTileEntity(pos)); }
    }

    /** fuel acceptor (1-slot nuclear fuel inventory, hoppers / funnels welcome) and heat vent; face out of the click */
    public static class ReactorPort extends Block implements ITileEntityProvider, IGoggleInfo {
        private final boolean vent;

        public ReactorPort(boolean vent) {
            super(Material.IRON, MapColor.GRAY);
            this.vent = vent;
            this.setSoundType(SoundType.METAL);
            this.setHardness(6.0F);
            this.setResistance(18.0F);
            this.setHarvestLevel("pickaxe", 1);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.getFront(meta & 7)); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos pos, EnumFacing side, float x, float y, float z, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, side);
        }

        @Override
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World w, int meta) { return this.vent ? new Heat.VentTE() : new Heat.AcceptorTE(); }

        /** right-click with fuel: put it in (CNA lets funnels do this; so do we, and hands) */
        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            TileEntity te = w.getTileEntity(pos);
            if (this.vent || !(te instanceof Heat.AcceptorTE)) return false;
            ItemStack held = p.getHeldItem(hand);
            if (held.isEmpty() || !Heat.isFuel(held)) return false;
            if (!w.isRemote) p.setHeldItem(hand, ((Heat.AcceptorTE) te).inv.insertItem(0, held, false));
            return true;
        }

        @Override
        public void breakBlock(World w, BlockPos pos, IBlockState s) {
            TileEntity te = w.getTileEntity(pos);
            if (te instanceof Heat.AcceptorTE)
                net.minecraft.inventory.InventoryHelper.spawnItemStack(w, pos.getX(), pos.getY(), pos.getZ(), ((Heat.AcceptorTE) te).inv.getStackInSlot(0));
            super.breakBlock(w, pos, s);
        }

        @Override
        public List<String> getGoggleInfo(World w, BlockPos pos, IBlockState s) { return this.vent ? Heat.goggles(w.getTileEntity(pos)) : Collections.emptyList(); }
    }

    /** molten reactor core: falls, irradiates, cooks heat blocks around it, eats the floor, slowly solidifies */
    public static class Corium extends BlockFalling {
        public Corium() {
            super(Material.ROCK);
            this.setHardness(70.0F);
            this.setResistance(70.0F);
            this.setTickRandomly(true);
            this.setLightLevel(0.8F);
            this.setHarvestLevel("pickaxe", 2);
        }

        @Override
        public void randomTick(World w, BlockPos pos, IBlockState s, Random r) {
            if (w.isRemote) return;
            Heat.radiate(20, w, pos);
            Heat.heatAround(w, pos, r.nextFloat() * 3000F);
            if (r.nextFloat() < 0.05F) { w.setBlockState(pos, NAInit.SOLID_CORIUM.getDefaultState(), 3); return; }
            IBlockState below = w.getBlockState(pos.down());
            if (below.getBlock() != Blocks.BEDROCK && below.getBlock().getExplosionResistance(w, pos.down(), null, null) * 5 < 2 + r.nextInt(10))
                w.setBlockToAir(pos.down());
        }

        @Override
        public void updateTick(World w, BlockPos pos, IBlockState s, Random r) {
            super.updateTick(w, pos, s, r);
        }
    }

    public static class SolidCorium extends Block {
        public SolidCorium() {
            super(Material.ROCK);
            this.setHardness(50.0F);
            this.setResistance(50.0F);
            this.setTickRandomly(true);
            this.setLightLevel(0.4F);
            this.setHarvestLevel("pickaxe", 2);
        }

        @Override
        public void randomTick(World w, BlockPos pos, IBlockState s, Random r) {
            if (w.isRemote) return;
            Heat.radiate(8, w, pos);
            Heat.heatAround(w, pos, r.nextFloat() * 100F);
        }
    }

    // ------------------------------------------------------------------------------------------------ render-only
    public static class Render extends Block {
        public enum Part implements IStringSerializable {
            BRUSH_COIL, WIRE;

            @Override
            public String getName() { return this.name().toLowerCase(Locale.ROOT); }
        }

        public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);

        public Render() { super(Material.BARRIER); }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(PART).ordinal(); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(PART, Part.values()[meta % Part.values().length]); }

        @Override
        public EnumBlockRenderType getRenderType(IBlockState s) { return EnumBlockRenderType.INVISIBLE; }
    }
}
