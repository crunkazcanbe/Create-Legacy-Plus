package nl.melonstudios.create.aeronautics;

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
import net.minecraft.init.SoundEvents;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArmor;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.EnumHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.block.BlockEncasedShaftBase;
import nl.melonstudios.create.equipment.EntityPotatoProjectile;
import nl.melonstudios.create.equipment.PotatoTypes;
import nl.melonstudios.create.kinetics.KineticPropagator;
import nl.melonstudios.create.legacyplus.LPTileBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.tileentity.TileEntityShaft;
import nl.melonstudios.create.tileentity.TileEntitySplitShaftBase;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.util.Random;

/**
 * Aeronautics port, phase 3b: the rest of Simulated / Aeronautics' smaller parts (code MIT, Simulated Team): Analog
 * Transmission, Directional Gearshift, Redstone Accumulator / Inductor, Absorber, Handles, Envelope Encased Shaft,
 * Pearlescent Levitite, Mounted Potato Cannon, Aviator's Goggles, crafting parts.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class AeroMore {
    private AeroMore() { }

    // ================================================================== Analog Transmission + Directional Gearshift
    /**
     * Shaft-through boxes (Create's gearshift family). Analog Transmission: the far side turns at
     * 1 - (signal + 1) / 16 of the near side (no signal = 1:1, 15 = stopped). Directional Gearshift: a signal on the
     * positive side (east / south) passes the rotation on, on the negative side reverses it, none or both = stopped -
     * wire two Pilot Links to it and A / D (or W / S) drive it both ways.
     */
    public static class Transmission extends BlockEncasedShaftBase implements ITileEntityProvider {
        final boolean directional;

        public Transmission(boolean directional) {
            super(directional ? MapColor.YELLOW : MapColor.STONE, SoundType.WOOD);
            this.directional = directional;
            this.setHardness(2.0F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TransmissionTE(); }

        @Override
        public void neighborChanged(IBlockState state, World world, BlockPos pos, Block blockIn, BlockPos fromPos) {
            if (world.isRemote) return;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof TransmissionTE)) return;
            TransmissionTE t = (TransmissionTE) te;
            int now = this.directional ? directionalSignal(world, pos, state.getValue(AXIS)) : world.isBlockIndirectlyGettingPowered(pos);
            if (now == t.signal) return;
            KineticPropagator.handleRemoved(world, pos, t);                  // re-link the far side at the new ratio next tick
            t.signal = now;
            t.markDirty();
            world.scheduleUpdate(pos, this, 1);
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random rand) {
            TileEntity te = world.getTileEntity(pos);
            if (te instanceof TileEntityKinetic) KineticPropagator.handleAdded(world, pos, (TileEntityKinetic) te);
        }

        /** +1 = positive side powered only, -1 = negative side only, 0 = neither / both */
        static int directionalSignal(World w, BlockPos pos, EnumFacing.Axis axis) {
            EnumFacing plus = axis == EnumFacing.Axis.X ? EnumFacing.SOUTH : EnumFacing.EAST;
            boolean p = w.getRedstonePower(pos.offset(plus), plus) > 0, n = w.getRedstonePower(pos.offset(plus.getOpposite()), plus.getOpposite()) > 0;
            return p == n ? 0 : p ? 1 : -1;
        }
    }

    public static class TransmissionTE extends TileEntitySplitShaftBase {
        int signal;

        boolean directional() {
            Block b = this.getState().getBlock();
            return b instanceof Transmission && ((Transmission) b).directional;
        }

        @Override
        public float getRotationSpeedModifier(EnumFacing side) {
            if (!this.hasSource() || side == this.getSourceFacing()) return 1.0F;
            if (this.directional()) return this.signal;
            return 1.0F - (this.signal + 1) / 16.0F * (this.signal > 0 ? 1 : 0);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("Signal", this.signal);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.signal = tag.getInteger("Signal");
        }
    }

    // ================================================================== Redstone Accumulator / Inductor
    public static final PropertyDirection HFACING = BlockHorizontal.FACING;

    /**
     * Diode-shaped analog redstone parts (facing = the output side). Accumulator: a signal behind it counts the output
     * up one level every `delay` ticks, a signal on a side counts it down - a memory / integrator (hold a throttle,
     * trim a smart propeller). Inductor: the output follows the signal behind it one level every `delay` ticks - a
     * smoothing ramp. Right-click: delay 2 / 4 / 8 / 16 ticks.
     */
    public static class RedstoneLogic extends Block implements ITileEntityProvider {
        final boolean accumulator;
        private static final AxisAlignedBB BOX = new AxisAlignedBB(0, 0, 0, 1, 2 / 16.0, 1);

        public RedstoneLogic(boolean accumulator) {
            super(Material.CIRCUITS, MapColor.RED);
            this.accumulator = accumulator;
            this.setHardness(0.2F);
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
            return this.getDefaultState().withProperty(HFACING, placer.getHorizontalFacing());     // output away from you
        }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState withRotation(IBlockState s, Rotation r) { return s.withProperty(HFACING, r.rotate(s.getValue(HFACING))); }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Override
        public boolean isOpaqueCube(IBlockState state) { return false; }

        @Override
        public boolean isFullCube(IBlockState state) { return false; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return f == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean canProvidePower(IBlockState state) { return true; }

        @Override
        @SuppressWarnings("deprecation")
        public int getWeakPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) {
            if (side != s.getValue(HFACING).getOpposite()) return 0;
            TileEntity te = w.getTileEntity(pos);
            return te instanceof LogicTE ? ((LogicTE) te).out : 0;
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getStrongPower(IBlockState s, IBlockAccess w, BlockPos pos, EnumFacing side) { return this.getWeakPower(s, w, pos, side); }

        @Override
        public boolean canConnectRedstone(IBlockState state, IBlockAccess world, BlockPos pos, @Nullable EnumFacing side) { return side != null && side.getAxis() != EnumFacing.Axis.Y; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new LogicTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || !player.getHeldItem(hand).isEmpty()) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && te instanceof LogicTE) {
                LogicTE t = (LogicTE) te;
                t.delay = t.delay >= 16 ? 2 : t.delay * 2;
                t.sync();
                AeroBlocks.say(player, "create.aeronautics.logic_status", t.out, t.delay);
            }
            return true;
        }
    }

    public static class LogicTE extends LPTileBase implements ITickable {
        int out, delay = 4, wait;

        @Override
        public void update() {
            if (this.world.isRemote) return;
            IBlockState s = this.world.getBlockState(this.pos);
            if (!(s.getBlock() instanceof RedstoneLogic)) return;
            EnumFacing f = s.getValue(HFACING);
            EnumFacing back = f.getOpposite();
            int in = this.world.getRedstonePower(this.pos.offset(back), back);
            int target = this.out;
            if (((RedstoneLogic) s.getBlock()).accumulator) {
                boolean side = this.world.getRedstonePower(this.pos.offset(f.rotateY()), f.rotateY()) > 0
                        || this.world.getRedstonePower(this.pos.offset(f.rotateYCCW()), f.rotateYCCW()) > 0;
                if (in > 0 && !side) target = this.out + 1;
                else if (side && in == 0) target = this.out - 1;
            } else target = this.out + Integer.signum(in - this.out);
            target = Math.max(0, Math.min(15, target));
            if (target == this.out) { this.wait = 0; return; }
            if (++this.wait < this.delay) return;
            this.wait = 0;
            this.out = target;
            this.sync();
            this.world.notifyNeighborsOfStateChange(this.pos, s.getBlock(), false);
            this.world.notifyNeighborsOfStateChange(this.pos.offset(f), s.getBlock(), false);
        }

        @Override
        protected void save(NBTTagCompound tag) { tag.setInteger("Out", this.out); tag.setInteger("Delay", this.delay); }

        @Override
        protected void load(NBTTagCompound tag) { this.out = tag.getInteger("Out"); this.delay = Math.max(2, tag.getInteger("Delay")); }
    }

    // ================================================================== Absorber
    /** soaks up water touching it (up to Cfg-free 256 blocks, 8 blocks out) every second - keeps hulls and decks dry */
    public static class Absorber extends Block implements ITileEntityProvider {
        public Absorber() {
            super(Material.SPONGE, MapColor.YELLOW);
            this.setHardness(0.6F);
            this.setSoundType(SoundType.PLANT);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new AbsorberTE(); }
    }

    public static class AbsorberTE extends TileEntity implements ITickable {
        @Override
        public void update() {
            if (this.world.isRemote || this.world.getTotalWorldTime() % 20 != 0) return;
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            java.util.Set<BlockPos> seen = new java.util.HashSet<>();
            for (EnumFacing f : EnumFacing.VALUES) { todo.add(this.pos.offset(f)); seen.add(this.pos.offset(f)); }
            int n = 0;
            while (!todo.isEmpty() && n < 256) {
                BlockPos p = todo.poll();
                if (!this.world.getBlockState(p).getMaterial().isLiquid() || p.distanceSq(this.pos) > 64) continue;
                this.world.setBlockState(p, net.minecraft.init.Blocks.AIR.getDefaultState(), 2);
                n++;
                for (EnumFacing f : EnumFacing.VALUES) if (seen.add(p.offset(f))) todo.add(p.offset(f));
            }
            if (n > 0) this.world.playSound(null, this.pos, SoundEvents.BLOCK_SAND_STEP, SoundCategory.BLOCKS, 0.6F, 0.8F);
        }
    }

    // ================================================================== Handles
    /** a grab bar: right-click to hold on (you ride the ship like a seat, standing), sneak to let go */
    public static class Handle extends AeroJoints.DirHubBlock {
        private static final AxisAlignedBB BOX = new AxisAlignedBB(3 / 16.0, 3 / 16.0, 3 / 16.0, 13 / 16.0, 13 / 16.0, 13 / 16.0);

        public Handle(boolean copper) {
            super(Material.IRON, copper ? MapColor.ADOBE : MapColor.IRON);
            this.setHardness(1.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return BOX; }

        @Nullable
        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getCollisionBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) { return NULL_AABB; }

        @Override
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return null; }

        @Override
        public boolean hasTileEntity(IBlockState state) { return false; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND || player.isRiding()) return false;
            if (world.isRemote) return true;
            PhysicsObject ship = AeroContent.ship(world, pos);
            if (ship == null) { AeroBlocks.say(player, "create.aeronautics.handle_ground"); return true; }
            EnumFacing f = state.getValue(nl.melonstudios.create.block.BlockKineticDirectionalBase.FACING);
            // stand just out from the bar, feet below it
            Vector3d at = new Vector3d(pos.getX() + 0.5 + f.getFrontOffsetX() * 0.7, pos.getY() - (f.getAxis() == EnumFacing.Axis.Y ? 0 : 1.1) + f.getFrontOffsetY() * 0.7,
                    pos.getZ() + 0.5 + f.getFrontOffsetZ() * 0.7);
            Vector3d p = new Vector3d(player.posX, player.posY, player.posZ);
            ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
            player.posX = p.x; player.posY = p.y; player.posZ = p.z;
            ValkyrienUtils.fixEntityToShip(player, at, ship);
            AeroBlocks.say(player, "create.aeronautics.handle_hold");
            return true;
        }
    }

    // ================================================================== Envelope Encased Shaft
    /** a shaft passing through balloon cloth: turns like a shaft, counts as envelope for the balloon above a burner */
    public static class EnvelopeShaft extends BlockEncasedShaftBase implements ITileEntityProvider {
        public EnvelopeShaft() {
            super(MapColor.CLOTH, SoundType.CLOTH);
            this.setHardness(0.8F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World worldIn, int meta) { return new TileEntityShaft(); }
    }

    // ================================================================== Pearlescent Levitite
    /** refined levitite: Cfg.pearlescentLift per block (and glows a little more) */
    public static class Pearlescent extends AeroBlocks.Levitite {
        public Pearlescent() {
            this.setLightLevel(0.6F);
        }

        @Override
        public org.joml.Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            return new Vector3d(0, AeroContent.Cfg.pearlescentLift, 0);
        }
    }

    // ================================================================== Mounted Potato Cannon
    /**
     * A potato cannon on a mount (facing = barrel): load ammo by hand, hopper or funnel (anything the Potato Cannon
     * fires), a rising redstone edge fires one shot out of the barrel - with the ship's turn applied.
     */
    public static class MountedCannon extends AeroJoints.DirHubBlock {
        public MountedCannon() {
            super(Material.IRON, MapColor.IRON);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CannonTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof CannonTE)) return false;
            ItemStack held = player.getHeldItem(hand);
            if (world.isRemote) return true;
            CannonTE c = (CannonTE) te;
            if (!held.isEmpty()) {
                ItemStack left = c.insertItem(0, held, false);
                if (!player.capabilities.isCreativeMode) player.setHeldItem(hand, left);
            }
            AeroBlocks.say(player, "create.aeronautics.cannon_status", c.ammo.isEmpty() ? "-" : c.ammo.getCount() + " " + c.ammo.getDisplayName());
            return true;
        }
    }

    public static class CannonTE extends AeroJoints.HubTE implements IItemHandler {
        ItemStack ammo = ItemStack.EMPTY;
        private boolean wasPowered;

        @Override
        void serverTick() {
            boolean p = this.world.isBlockIndirectlyGettingPowered(this.pos) > 0;
            if (p && !this.wasPowered) this.fire();
            this.wasPowered = p;
        }

        void fire() {
            if (this.ammo.isEmpty()) return;
            PotatoTypes.Type type = PotatoTypes.of(this.ammo);
            if (type == null) return;
            EnumFacing f = this.facing();
            Vector3d at = AeroJoints.face(this.pos, f).add(AeroJoints.vec(f).mul(0.3)), dir = AeroJoints.vec(f);
            PhysicsObject ship = this.ship;
            if (ship != null) {
                ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(at, TransformType.SUBSPACE_TO_GLOBAL);
                ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(dir, TransformType.SUBSPACE_TO_GLOBAL);
            }
            EntityPotatoProjectile p = new EntityPotatoProjectile(this.world);
            ItemStack one = this.ammo.copy();
            one.setCount(1);
            p.setItem(one);
            p.setPosition(at.x, at.y, at.z);
            double v = 2.5 * type.velocity();
            p.motionX = dir.x * v; p.motionY = dir.y * v; p.motionZ = dir.z * v;
            this.world.spawnEntity(p);
            this.ammo.shrink(1);
            this.markDirty();
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 0.4F, 1.6F);
        }

        @Override
        public void physics(AeroForces.Phys p) { }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing f) { return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, f); }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing f) { return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this : super.getCapability(cap, f); }

        @Override
        public int getSlots() { return 1; }

        @Override
        public ItemStack getStackInSlot(int slot) { return this.ammo; }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || PotatoTypes.of(stack) == null) return stack;
            if (!this.ammo.isEmpty() && !ItemStack.areItemsEqual(this.ammo, stack)) return stack;
            int room = 64 - this.ammo.getCount(), n = Math.min(room, stack.getCount());
            if (n <= 0) return stack;
            if (!simulate) {
                if (this.ammo.isEmpty()) { this.ammo = stack.copy(); this.ammo.setCount(n); } else this.ammo.grow(n);
                this.markDirty();
            }
            ItemStack r = stack.copy();
            r.shrink(n);
            return r;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @Override
        public int getSlotLimit(int slot) { return 64; }

        @Override
        protected void save(NBTTagCompound tag) { tag.setTag("Ammo", this.ammo.writeToNBT(new NBTTagCompound())); tag.setBoolean("Was", this.wasPowered); }

        @Override
        protected void load(NBTTagCompound tag) { this.ammo = new ItemStack(tag.getCompoundTag("Ammo")); this.wasPowered = tag.getBoolean("Was"); }
    }

    // ================================================================== Aviator's Goggles
    static final ItemArmor.ArmorMaterial AVIATOR = EnumHelper.addArmorMaterial("CREATE_AVIATOR", "create:aviator", 6, new int[]{1, 1, 1, 1}, 12,
            SoundEvents.ITEM_ARMOR_EQUIP_LEATHER, 0.0F);

    /** worn: a flight panel in the corner (altitude, speed, climb, heading, the ship's tilt) */
    public static class Goggles extends ItemArmor {
        public Goggles() { super(AVIATOR, 0, EntityEquipmentSlot.HEAD); }
    }

    /** a symmetric sail cloth for propeller bearings (counts as a sail) */
    public static class Sail extends Block {
        public Sail() {
            super(Material.CLOTH, MapColor.SNOW);
            this.setHardness(0.8F);
            this.setSoundType(SoundType.CLOTH);
        }
    }

    /** sequenced-assembly style crafting parts (here: crafted) */
    public static class Part extends Item { }
}
