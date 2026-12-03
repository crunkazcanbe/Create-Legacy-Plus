package nl.melonstudios.create.aerodyne;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Locale;

/** every Aerodyne block. Behaviour lives in the tile entities (EngineTE, AdTiles). */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AdBlocks {
    private AdBlocks() { }

    public static final PropertyDirection FACING = PropertyDirection.create("facing");
    public static final PropertyDirection HFACING = BlockHorizontal.FACING;

    static void say(EntityPlayer p, String key, Object... args) {
        p.sendStatusMessage(new TextComponentTranslation(key, args), true);
    }

    /** a 6-way block whose FACING is the side its exhaust / business end points to */
    public abstract static class Dir extends Block {
        Dir(Material m, MapColor c) {
            super(m, c);
            this.setHardness(3.0F).setResistance(8.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]); }

        /** exhaust toward the player: the engine pushes the ship the way you looked when you placed it */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            if (placer.isSneaking()) return this.getDefaultState().withProperty(FACING, f.getOpposite());
            return this.getDefaultState().withProperty(FACING, EnumFacing.getDirectionFromEntityLiving(p, placer));
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withMirror(IBlockState s, Mirror m) { return s.withRotation(m.toRotation(s.getValue(FACING))); }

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
        public boolean rotateBlock(World world, BlockPos pos, EnumFacing axis) {
            IBlockState s = world.getBlockState(pos);
            EnumFacing f = s.getValue(FACING);
            EnumFacing next = EnumFacing.VALUES[(f.getIndex() + 1) % 6];
            world.setBlockState(pos, s.withProperty(FACING, next), 3);
            return true;
        }
    }

    /** right-click: fluid containers fill the engine/tank, empty hand prints its status */
    static boolean fluidOrStatus(World world, BlockPos pos, EntityPlayer player, EnumHand hand, EnumFacing side) {
        if (hand != EnumHand.MAIN_HAND) return false;
        ItemStack held = player.getHeldItem(hand);
        if (!held.isEmpty() && FluidUtil.getFluidHandler(held) != null) {
            if (!world.isRemote) FluidUtil.interactWithFluidHandler(player, hand, world, pos, side);
            return true;
        }
        if (!held.isEmpty()) return false;
        if (world.isRemote) return true;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof AdTiles.Status) player.sendStatusMessage(((AdTiles.Status) te).status(), true);
        return true;
    }

    // ================================================================== engines with an EngineTE
    public static class Engine extends Dir implements ITileEntityProvider, IBlockForceProvider {
        final EngineTE.Kind kind;

        public Engine(EngineTE.Kind kind) {
            super(Material.IRON, kind == EngineTE.Kind.BEAM ? MapColor.CYAN : MapColor.ADOBE);
            this.kind = kind;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new EngineTE(this.kind); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return fluidOrStatus(world, pos, player, hand, side);
        }

        /** the rocket bell hangs one block out of the exhaust face: say so right away when that block is taken */
        @Override
        public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, net.minecraft.entity.EntityLivingBase placer, net.minecraft.item.ItemStack stack) {
            super.onBlockPlacedBy(world, pos, state, placer, stack);
            if (world.isRemote || this.kind != EngineTE.Kind.ROCKET || !(placer instanceof EntityPlayer)) return;
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof EngineTE && ((EngineTE) te).bellBlocked()) say((EntityPlayer) placer, "createaerodyne.rocket.bell_blocked");
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof EngineTE)) return null;
            Vector3d f = ((EngineTE) te).force;
            return f == null ? null : new Vector3d(f);
        }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return true; }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof EngineTE) ((EngineTE) te).force = null;
            super.breakBlock(world, pos, state);
        }
    }

    // ================================================================== turbofan intake / core
    public static class FanPart extends Dir implements ITileEntityProvider {
        final boolean intake;

        public FanPart(boolean intake) {
            super(Material.IRON, MapColor.ADOBE);
            this.intake = intake;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AdTiles.FanPartTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return fluidOrStatus(world, pos, player, hand, side);
        }
    }

    // ================================================================== solid booster stack
    public static class BoosterPart extends Dir implements ITileEntityProvider, IBlockForceProvider {
        /** 0 nose cone, 1 casing, 2 nozzle */
        final int role;

        public BoosterPart(int role) {
            super(Material.IRON, MapColor.SNOW);
            this.role = role;
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return this.role == 0 ? null : new AdTiles.BoosterTE(); }

        @Override
        public boolean hasTileEntity(IBlockState state) { return this.role != 0; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || this.role == 0) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof AdTiles.BoosterTE)) return false;
            ItemStack held = player.getHeldItem(hand);
            if (world.isRemote) return true;
            AdTiles.BoosterTE b = (AdTiles.BoosterTE) te;
            if (this.role == 1 && held.getItem() == AdContent.PROPELLANT) {
                int n = Math.min(held.getCount(), AdTiles.BoosterTE.CAPACITY - b.grains);
                if (n > 0) {
                    b.grains += n;
                    if (!player.isCreative()) held.shrink(n);
                    b.sync();
                }
            }
            player.sendStatusMessage(b.status(), true);
            return true;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            if (this.role != 2) return null;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof AdTiles.BoosterTE)) return null;
            Vector3d f = ((AdTiles.BoosterTE) te).force;
            return f == null ? null : new Vector3d(f);
        }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return true; }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof AdTiles.BoosterTE && ((AdTiles.BoosterTE) te).grains > 0)
                Block.spawnAsEntity(world, pos, AdContent.grain(((AdTiles.BoosterTE) te).grains));
            super.breakBlock(world, pos, state);
        }
    }

    // ================================================================== RCS pod (Create kinetic: shaft into its base)
    public static class Rcs extends BlockKineticDirectionalBase implements ITileEntityProvider, IBlockForceProvider {
        public Rcs() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(3.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AdTiles.RcsTE(); }

        /** FACING = away from the surface it is mounted on; the shaft goes into the base */
        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, facing);
        }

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
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return f == s.getValue(FACING).getOpposite() ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
        }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return player.getHeldItem(hand).isEmpty() && fluidOrStatus(world, pos, player, hand, side);
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof AdTiles.RcsTE)) return null;
            Vector3d f = ((AdTiles.RcsTE) te).force;
            return f == null ? null : new Vector3d(f);
        }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return true; }
    }

    // ================================================================== Air Liquefier (Create kinetic)
    public static class Liquefier extends BlockKineticDirectionalBase implements ITileEntityProvider {
        public Liquefier() {
            super(Material.IRON, MapColor.LIGHT_BLUE);
            this.setHardness(3.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AdTiles.LiquefierTE(); }

        @Override
        public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing facing, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(FACING, facing);
        }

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
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return fluidOrStatus(world, pos, player, hand, side);
        }
    }

    // ================================================================== Pressurized Fuel Tank
    public static class FuelTank extends Block implements ITileEntityProvider {
        public FuelTank() {
            super(Material.IRON, MapColor.ADOBE);
            this.setHardness(3.0F).setResistance(8.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AdTiles.FuelTankTE(); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            return fluidOrStatus(world, pos, player, hand, side);
        }

        @Override
        public boolean hasComparatorInputOverride(IBlockState state) { return true; }

        @Override
        public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof AdTiles.FuelTankTE)) return 0;
            AdTiles.FuelTankTE t = (AdTiles.FuelTankTE) te;
            return t.tank.getFluidAmount() == 0 ? 0 : 1 + t.tank.getFluidAmount() * 14 / t.tank.getCapacity();
        }
    }

    // ================================================================== Flight Controller (pilot seat)
    public static class Controller extends Block implements ITileEntityProvider {
        public Controller() {
            super(Material.IRON, MapColor.GRAY);
            this.setHardness(2.5F).setResistance(8.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(HFACING, EnumFacing.NORTH));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, HFACING); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(HFACING).getHorizontalIndex(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(HFACING, EnumFacing.getHorizontal(meta & 3)); }

        /** HFACING = "forward": the way the pilot looks (the nose of the ship) */
        @Override
        public IBlockState getStateForPlacement(World w, BlockPos p, EnumFacing f, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
            return this.getDefaultState().withProperty(HFACING, placer.getHorizontalFacing());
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
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 0.6, 1);

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AdTiles.ControllerTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            if (world.isRemote) return true;
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof AdTiles.ControllerTE) ((AdTiles.ControllerTE) te).use(player, state);
            return true;
        }

        @Override
        public void breakBlock(World world, BlockPos pos, IBlockState state) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof AdTiles.ControllerTE) ((AdTiles.ControllerTE) te).onBlockBroken();
            super.breakBlock(world, pos, state);
        }
    }

    // ================================================================== render-only parts
    public enum Part implements IStringSerializable {
        JET_ROTOR("turbojet_rotor"), FAN_ROTOR("turbofan_intake_rotor"), VECTOR_GIMBAL("vector_nozzle_gimbal"),
        AB_PETALS("afterburner_petals"), ROCKET_GIMBAL("rocket_engine_gimbal"), PLUME_JET("plume_jet"),
        PLUME_FAN("plume_fan"), PLUME_ROCKET("plume_rocket"), PLUME_BEAM("plume_beam"), PLUME_RCS("plume_rcs"),
        CONTROLLER_LEVER("controller_lever"), CONTROLLER_STICK("controller_stick"), CONTROLLER_BUTTON("controller_button");

        public final String model;

        Part(String model) { this.model = model; }

        @Override
        public String getName() { return this.name().toLowerCase(Locale.ROOT); }
    }

    public static final PropertyEnum<Part> PART = PropertyEnum.create("part", Part.class);

    public static class RenderPart extends Block {
        public RenderPart() {
            super(Material.IRON);
            this.setDefaultState(this.blockState.getBaseState().withProperty(PART, Part.JET_ROTOR));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, PART); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(PART).ordinal(); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(PART, Part.values()[meta % Part.values().length]); }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }
    }
}
