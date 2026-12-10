/*
 * Create Propulsion port for Create: Aerodyne Propulsion (1.12.2, Valkyrien Skies 1).
 * Ported from Create Propulsion (MIT, (c) 2025 Sergey Feduk / Propulsion Team) and Create Propulsion: Simulated
 * (Propulsion Team; code GPL-3.0-or-later, art CC BY-NC-SA 4.0). This file is GPL-3.0-or-later where it derives from
 * the Simulated code (vector / RCS / solid fuel thrusters). Licences + credits: META-INF/propulsion/.
 */
package nl.melonstudios.create.aerodyne;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroMore;
import nl.melonstudios.create.aeronautics.PropHotAirPumpTE;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.clockwork.CwAero;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.block.IBlockTorqueProvider;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.List;

/** the Create Propulsion blocks; behaviour lives in PropTiles */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class PropBlocks {
    private PropBlocks() { }

    public static final PropertyBool POWERED = PropertyBool.create("powered");

    /** tooltip key per block (createaerodyne.prop.tip.*) */
    static String tip(Block b) {
        String n = b.getRegistryName() == null ? "" : b.getRegistryName().getResourcePath();
        switch (n) {
            case "prop_thruster": return "thruster";
            case "prop_creative_thruster": return "creative";
            case "prop_ion_thruster": return "ion";
            case "prop_vector_thruster": return "vector";
            case "prop_solid_fuel_thruster": return "solid";
            case "prop_single_rcs_thruster": case "prop_rcs_thruster": return "rcs";
            case "prop_redstone_magnet": return "magnet";
            case "prop_optical_sensor": return "optical";
            case "prop_inline_optical_sensor": return "inline";
            case "prop_hot_air_burner": return "burner";
            case "prop_hot_air_pump": return "pump";
            case "prop_tilt_adapter": return "tilt";
            case "prop_wing": case "prop_tempered_wing": return "wing";
            case "prop_liquid_burner": return "lburner";
            case "prop_solid_burner": return "sburner";
            case "prop_stirling_engine": return "stirling";
            case "prop_reaction_wheel": return "wheel";
            case "prop_lodestone_tracker": return "lodestone";
            default: return null;
        }
    }

    /** ItemBlock with the usage tip + the Create Propulsion credit */
    public static class CreditItem extends ItemBlock {
        public CreditItem(Block b) { super(b); }

        @Override
        @SideOnly(Side.CLIENT)
        @SuppressWarnings("deprecation")
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag flag) {
            super.addInformation(stack, w, tip, flag);
            String k = PropBlocks.tip(this.block);
            if (k != null) {
                String s = I18n.translateToLocalFormatted("createaerodyne.prop.tip." + k, PropContent.Cfg.inlineRange);
                for (String line : net.minecraft.client.Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(s, 220))
                    tip.add(TextFormatting.GRAY + line);
            }
            tip.add(TextFormatting.DARK_GRAY + I18n.translateToLocal("createaerodyne.prop.credit"));
        }
    }

    // ================================================================== thrusters (EngineTE kinds, exhaust = FACING)
    public static class Thruster extends AdBlocks.Engine {
        public Thruster(EngineTE.Kind kind) { super(kind); }

        /** RCS: FACING = away from the face it is mounted on; the others: exhaust toward the player (like the Aerodyne engines) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            if (this.kind == EngineTE.Kind.RCS_THRUSTER) return this.getDefaultState().withProperty(AdBlocks.FACING, f);
            return super.getStateForPlacement(w, p, f, hx, hy, hz, meta, placer, hand);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.ThrusterTE(this.kind); }

        boolean fullRcs() { return this == PropContent.RCS; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PropTiles.ThrusterTE)) return false;
            PropTiles.ThrusterTE t = (PropTiles.ThrusterTE) te;
            ItemStack held = player.getHeldItem(hand);
            if (this.kind == EngineTE.Kind.CREATIVE_THRUSTER && held.isEmpty()) {
                if (!world.isRemote) t.cycleCreative(player.isSneaking() ? -1 : 1, player);
                return true;
            }
            if (this.kind == EngineTE.Kind.SOLID_THRUSTER && !held.isEmpty() && t.acceptsSolid(held)) {
                if (!world.isRemote) {
                    ItemStack left = t.solid.insertItem(0, held.copy(), false);
                    if (!player.capabilities.isCreativeMode) player.setHeldItem(hand, left);
                    t.sync();
                }
                return true;
            }
            if (!held.isEmpty() && FluidUtil.getFluidHandler(held) != null && this.kind != EngineTE.Kind.THRUSTER && this.kind != EngineTE.Kind.VECTOR_THRUSTER)
                return false;
            return AdBlocks.fluidOrStatus(world, pos, player, hand, side);
        }
    }

    // ================================================================== Redstone Magnet
    public static class Magnet extends AdBlocks.Dir implements ITileEntityProvider, IBlockForceProvider {
        public Magnet() {
            super(Material.IRON, MapColor.IRON);
            this.setDefaultState(this.getDefaultState().withProperty(POWERED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AdBlocks.FACING, POWERED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AdBlocks.FACING).getIndex() | (s.getValue(POWERED) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return super.getStateFromMeta(meta).withProperty(POWERED, (meta & 8) != 0); }

        /** the magnet face points away from the block it was placed on */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(AdBlocks.FACING, f);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.MagnetTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PropTiles.MagnetTE)) return false;
            if (!world.isRemote) {
                PropTiles.MagnetTE m = (PropTiles.MagnetTE) te;
                if (player.isSneaking()) { m.south = !m.south; m.sync(); }
                AdBlocks.say(player, "createaerodyne.prop.magnet", m.south ? "S" : "N", m.redstone);
            }
            return true;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            Vector3d f = te instanceof PropTiles.MagnetTE ? ((PropTiles.MagnetTE) te).force : null;
            return f == null ? null : new Vector3d(f);
        }

        /** a full metal block: levers, torches and buttons stay on it (they popped off a non-solid face, unpowering it) */
        @Override
        public net.minecraft.block.state.BlockFaceShape getBlockFaceShape(net.minecraft.world.IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return net.minecraft.block.state.BlockFaceShape.SOLID;
        }

        @Override
        public boolean isSideSolid(IBlockState s, net.minecraft.world.IBlockAccess w, BlockPos p, EnumFacing f) { return true; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return true; }

        @Override
        public boolean isFullCube(IBlockState state) { return true; }

        /** the force is worked out in world space */
        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }
    }

    // ================================================================== Optical sensors
    public static class Optical extends AdBlocks.Dir implements ITileEntityProvider {
        final boolean inline;

        public Optical(boolean inline) {
            super(Material.IRON, MapColor.GOLD);
            this.inline = inline;
            this.setDefaultState(this.getDefaultState().withProperty(POWERED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AdBlocks.FACING, POWERED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(AdBlocks.FACING).getIndex() | (s.getValue(POWERED) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return super.getStateFromMeta(meta).withProperty(POWERED, (meta & 8) != 0); }

        /** the lens looks away from the block it was placed on (sneak: toward it) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(AdBlocks.FACING, placer.isSneaking() ? f.getOpposite() : f);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.OpticalTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || this.inline) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PropTiles.OpticalTE)) return false;
            ItemStack held = player.getHeldItem(hand);
            if (!held.isEmpty() && !(held.getItem() instanceof ItemBlock)) return false;
            if (!world.isRemote) ((PropTiles.OpticalTE) te).configure(player, held);
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof PropTiles.OpticalTE ? ((PropTiles.OpticalTE) te).signal : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) {
            return side == s.getValue(AdBlocks.FACING) ? this.getWeakPower(s, w, p, side) : 0;   // into the block behind it
        }
    }

    // ================================================================== balloons (the Aeronautics balloon system)
    /** Propulsion's Hot Air Burner: the Aeronautics burner (same fuel / level / shared-balloon lift), Propulsion's art + facing */
    public static class HotAirBurner extends AeroBlocks.HotAirBurner {
        public HotAirBurner() {
            this.setDefaultState(this.getDefaultState().withProperty(AdBlocks.HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AeroBlocks.LIT, AdBlocks.HFACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return (s.getValue(AeroBlocks.LIT) ? 1 : 0) | s.getValue(AdBlocks.HFACING).getHorizontalIndex() << 1; }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(AeroBlocks.LIT, (meta & 1) != 0).withProperty(AdBlocks.HFACING, EnumFacing.getHorizontal((meta >> 1) & 3));
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(AdBlocks.HFACING, placer.getHorizontalFacing().getOpposite());
        }
    }

    /** blows hot air up: needs heat below and rotation from a neighbour (see PropHotAirPumpTE) */
    public static class HotAirPump extends AeroBlocks.HotAirBurner {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropHotAirPumpTE(); }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return 0; }
    }

    /** Propulsion's envelopes: the Aeronautics envelope (any burner's balloon scan sees it), 16 colours by meta */
    public static class Envelope extends AeroBlocks.Envelope { }

    public static class EnvelopedShaft extends AeroMore.EnvelopeShaft { }

    // ================================================================== Tilt Adapter
    public static class TiltAdapter extends BlockEncasedShaftBase implements ITileEntityProvider {
        public TiltAdapter() {
            super(MapColor.GOLD, SoundType.METAL);
            this.setHardness(2.0F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.TiltTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof PropTiles.TiltTE)
                AdBlocks.say(player, "createaerodyne.prop.tilt", Math.round(((PropTiles.TiltTE) te).angle), Math.round(((PropTiles.TiltTE) te).target()));
            return true;
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }

    // ================================================================== wings (Clockwork's aerodynamics)
    public static class Wing extends CwAero.Wing {
        public Wing(boolean tempered) {
            super(false);
            if (tempered) this.setHardness(4.0F).setResistance(30.0F);
            this.setSoundType(tempered ? SoundType.METAL : SoundType.WOOD);
        }
    }

    // ================================================================== burners + Stirling engine
    public static class Burner extends Block implements ITileEntityProvider {
        final boolean liquid;

        public Burner(boolean liquid) {
            super(Material.IRON, MapColor.IRON);
            this.liquid = liquid;
            this.setHardness(3.0F).setResistance(8.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(AeroBlocks.LIT, false).withProperty(AdBlocks.HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, AeroBlocks.LIT, AdBlocks.HFACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return (s.getValue(AeroBlocks.LIT) ? 1 : 0) | s.getValue(AdBlocks.HFACING).getHorizontalIndex() << 1; }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(AeroBlocks.LIT, (meta & 1) != 0).withProperty(AdBlocks.HFACING, EnumFacing.getHorizontal((meta >> 1) & 3));
        }

        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(AdBlocks.HFACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public int getLightValue(IBlockState s, IBlockAccess w, BlockPos p) { return s.getValue(AeroBlocks.LIT) ? 13 : 0; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return !this.liquid; }

        @Override
        public boolean isFullCube(IBlockState state) { return !this.liquid; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.BurnerTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PropTiles.BurnerTE)) return false;
            PropTiles.BurnerTE b = (PropTiles.BurnerTE) te;
            ItemStack held = player.getHeldItem(hand);
            if (this.liquid) {
                if (!held.isEmpty() && FluidUtil.getFluidHandler(held) != null) {
                    if (!world.isRemote) FluidUtil.interactWithFluidHandler(player, hand, world, pos, side);
                    return true;
                }
            } else if (!held.isEmpty() && net.minecraft.tileentity.TileEntityFurnace.getItemBurnTime(held) > 0) {
                if (!world.isRemote) {
                    ItemStack left = b.items.insertItem(0, held.copy(), false);
                    if (!player.capabilities.isCreativeMode) player.setHeldItem(hand, left);
                }
                return true;
            }
            if (!held.isEmpty()) return false;
            if (!world.isRemote) player.sendStatusMessage(b.status(), true);
            return true;
        }

        /** true when the block below this pos is a lit burner / other strong heat source (fire, lava, magma, lit furnace, blaze burner) */
        public static boolean heatBelow(World w, BlockPos pos) {
            BlockPos b = pos.down();
            IBlockState s = w.getBlockState(b);
            if (s.getBlock() instanceof Burner) return s.getValue(AeroBlocks.LIT);
            Material m = s.getMaterial();
            if (m == Material.LAVA || m == Material.FIRE || s.getBlock() == net.minecraft.init.Blocks.MAGMA || s.getBlock() == net.minecraft.init.Blocks.LIT_FURNACE)
                return true;
            String n = s.getBlock().getRegistryName() == null ? "" : s.getBlock().getRegistryName().getResourcePath();
            return n.contains("blaze_burner") && s.getLightValue(w, b) > 0;
        }
    }

    /** FACING = the shaft side; sits on a burner */
    public static class Stirling extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public Stirling() {
            super(Material.IRON, MapColor.ADOBE);
            this.setHardness(3.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING); }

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

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.StirlingTE(); }
    }

    // ================================================================== Reaction Wheel (gyro damping on the VS physics thread)
    public static class ReactionWheel extends BlockEncasedShaftBase implements ITileEntityProvider, IBlockTorqueProvider {
        public ReactionWheel() {
            super(MapColor.IRON, SoundType.METAL);
            this.setHardness(3.0F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.WheelTE(); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        /** opposes the ship's spin about the wheel's axis, in proportion to the wheel's RPM */
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            PhysicsObject ship = calc.getParent();
            if (ship == null) return new Vector3d();
            TileEntity te = ship.getWorld().getTileEntity(pos);
            if (!(te instanceof TileEntityKinetic)) return new Vector3d();
            float rpm = Math.abs(((TileEntityKinetic) te).getSpeed());
            Vector3d w = calc.getAngularVelocity();
            if (rpm < 1 || w == null) return new Vector3d();
            EnumFacing.Axis a = ship.getWorld().getBlockState(pos).getValue(AXIS);
            Vector3d axis = new Vector3d(a == EnumFacing.Axis.X ? 1 : 0, a == EnumFacing.Axis.Y ? 1 : 0, a == EnumFacing.Axis.Z ? 1 : 0);
            try { ShipLink.dirToWorld(ship, axis, false); } catch (Throwable t) { return new Vector3d(); }
            double spin = w.dot(axis);
            return axis.mul(-spin * PropContent.Cfg.reactionWheelTorque * Math.min(1, rpm / 256.0));
        }
    }

    // ================================================================== Lodestone Tracker
    public static class Lodestone extends Block implements ITileEntityProvider {
        public Lodestone() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PropTiles.LodestoneTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof PropTiles.LodestoneTE)) return false;
            if (!world.isRemote) ((PropTiles.LodestoneTE) te).use(player, hand);
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof PropTiles.LodestoneTE && !((PropTiles.LodestoneTE) te).compass.isEmpty())
                spawnAsEntity(world, pos, ((PropTiles.LodestoneTE) te).compass);
            super.breakBlock(world, pos, state);
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState s) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos p, EnumFacing side) {
            TileEntity te = w.getTileEntity(p);
            return te instanceof PropTiles.LodestoneTE ? ((PropTiles.LodestoneTE) te).power(side.getOpposite()) : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return FULL_BLOCK_AABB; }
    }
}
