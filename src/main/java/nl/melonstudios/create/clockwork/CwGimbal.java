package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.ITileEntityProvider;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroForces;
import nl.melonstudios.create.aeronautics.AeroJoints;
import nl.melonstudios.create.aeronautics.AeroShips;
import nl.melonstudios.create.block.BlockKineticDirectionalBase;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockTorqueProvider;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.ShipData;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clockwork's Gimbal Bearing (GimbalBearingBlockEntity, Apache-2.0): right-click turns what stands on its face into
 * its own ship on a ball joint (like our Aeronautics Swivel Bearing, which it reuses: the rotor ship gets a gimbal
 * plate in the bearing's top). A shaft drives it (no rotation = it swings freely); redstone on its four sides tilts
 * the rotor toward the powered side, up to the max angle (45 deg). Modes (wrench-scroll on a side):
 * LOCKED - the rotor holds the bearing's own orientation (+ the redstone tilt); GYROSCOPIC - it holds the orientation
 * it had in the WORLD when assembled (stays level while the ship under it rolls: a stabilised gun / thrust mount);
 * UNLOCKED - a free ball joint, redstone pushes the rotor sideways instead. VS1 has no joints: forces in pairs on both
 * ships' physics threads (AeroJoints.link / hinge).
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwGimbal {
    private CwGimbal() { }

    public enum Mode { LOCKED, GYROSCOPIC, UNLOCKED }

    static final Map<UUID, GimbalTE> GIMBALS = new ConcurrentHashMap<>();

    public static class GimbalBearing extends BlockKineticDirectionalBase implements ITileEntityProvider, IBlockTorqueProvider {
        public static final net.minecraft.block.properties.PropertyBool ASSEMBLED = net.minecraft.block.properties.PropertyBool.create("assembled");
        private static final AxisAlignedBB[] BODY = new AxisAlignedBB[6];

        static {
            for (EnumFacing f : EnumFacing.VALUES) {
                double q = 4 / 16.0;
                BODY[f.getIndex()] = new AxisAlignedBB(f == EnumFacing.WEST ? q : 0, f == EnumFacing.DOWN ? q : 0, f == EnumFacing.NORTH ? q : 0,
                        f == EnumFacing.EAST ? 1 - q : 1, f == EnumFacing.UP ? 1 - q : 1, f == EnumFacing.SOUTH ? 1 - q : 1);
            }
        }

        public GimbalBearing() {
            super(Material.IRON, MapColor.GOLD);
            this.setHardness(2.0F);
            this.setSoundType(SoundType.METAL);
            this.setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.UP).withProperty(ASSEMBLED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, ASSEMBLED); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(FACING).getIndex() | (s.getValue(ASSEMBLED) ? 8 : 0); }

        @Override
        @SuppressWarnings("deprecation")
        public IBlockState getStateFromMeta(int meta) {
            return this.getDefaultState().withProperty(FACING, EnumFacing.VALUES[(meta & 7) % 6]).withProperty(ASSEMBLED, (meta & 8) != 0);
        }

        @Override
        @SuppressWarnings("deprecation")
        public AxisAlignedBB getBoundingBox(IBlockState s, IBlockAccess w, BlockPos p) {
            return s.getValue(ASSEMBLED) ? BODY[s.getValue(FACING).getIndex()] : FULL_BLOCK_AABB;
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isFullCube(IBlockState s) { return false; }

        @Override
        @SuppressWarnings("deprecation")
        public boolean isOpaqueCube(IBlockState s) { return false; }

        @Override
        @SideOnly(Side.CLIENT)
        public BlockRenderLayer getBlockLayer() { return BlockRenderLayer.CUTOUT; }

        @Override
        @SuppressWarnings("deprecation")
        public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) {
            return s.getValue(ASSEMBLED) && f == s.getValue(FACING) ? BlockFaceShape.UNDEFINED : BlockFaceShape.SOLID;
        }

        @Override
        public boolean hasShaftTowards(World world, BlockPos pos, IBlockState state, EnumFacing side) { return side == state.getValue(FACING).getOpposite(); }

        @Override
        public EnumFacing.Axis getRotationAxis(IBlockState state) { return state.getValue(FACING).getAxis(); }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new GimbalTE(); }

        @Nullable
        @Override
        public Vector3dc getTorqueInGlobal(PhysicsCalculations calc, BlockPos pos) {
            AeroForces.physics(calc, pos);
            return null;
        }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof GimbalTE)) return false;
            GimbalTE g = (GimbalTE) te;
            boolean wrench = player.getHeldItem(hand).getItem() == nl.melonstudios.create.init.ItemInit.WRENCH;
            if (wrench && !player.isSneaking() && side.getAxis() != state.getValue(FACING).getAxis()) {
                if (!world.isRemote) {
                    g.mode = Mode.values()[(g.mode.ordinal() + 1) % Mode.values().length];
                    g.gyroAxis = null;
                    g.sync();
                    AeroBlocks.say(player, "create.clockwork.gimbal_mode." + g.mode.name().toLowerCase(java.util.Locale.ROOT));
                }
                return true;
            }
            ItemStack held = player.getHeldItem(hand);
            EnumFacing axis = state.getValue(FACING);
            if (!held.isEmpty() && !wrench && side.getAxis() != axis.getAxis()
                    && !(held.getItem() instanceof nl.melonstudios.create.item.ItemLinkedController)) {
                // a link slot on each tilt side (Clockwork's quad link): the half nearer the front = first item, the back half = second
                double along = axis.getAxis() == EnumFacing.Axis.X ? hx : axis.getAxis() == EnumFacing.Axis.Y ? hy : hz;
                boolean front = axis.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? along > 0.5 : along < 0.5;
                if (!world.isRemote) {
                    ItemStack one = held.copy();
                    one.setCount(1);
                    g.freq[side.getIndex() * 2 + (front ? 0 : 1)] = one;
                    g.sync();
                    AeroBlocks.say(player, "create.clockwork.gimbal_link", side.getName(), one.getDisplayName());
                }
                return true;
            }
            if (!held.isEmpty()) return false;
            if (world.isRemote) return true;
            if (player.isSneaking() && side.getAxis() != axis.getAxis() && !(g.freq[side.getIndex() * 2].isEmpty() && g.freq[side.getIndex() * 2 + 1].isEmpty())) {
                g.freq[side.getIndex() * 2] = ItemStack.EMPTY;
                g.freq[side.getIndex() * 2 + 1] = ItemStack.EMPTY;
                g.sync();
                AeroBlocks.say(player, "create.clockwork.gimbal_link_cleared", side.getName());
                return true;
            }
            if (player.isSneaking()) {
                AeroBlocks.say(player, "create.clockwork.gimbal_status", g.mode.name().toLowerCase(java.util.Locale.ROOT), Math.round(g.getSpeed()),
                        g.rotorShip != null ? "yes" : g.rotor != null ? "not loaded" : "no", Math.round(Math.toDegrees(g.tiltRad)));
                return true;
            }
            g.toggle(player);
            return true;
        }
    }

    public static class GimbalTE extends TileEntityKinetic implements AeroForces.Source, nl.melonstudios.create.util.LinkBindTarget {
        /** link slots: two items per side face (index face * 2), read like Redstone Links from where the gimbal really is */
        final ItemStack[] freq = new ItemStack[12];
        final int[] linkSig = new int[6];

        {
            java.util.Arrays.fill(this.freq, ItemStack.EMPTY);
        }

        @Nullable
        @Override
        public nl.melonstudios.create.savedata.WorldRedstoneSignals.LinkFrequency bindFrequency(EnumFacing side, float hx, float hy, float hz) {
            if (side.getAxis() == this.facing().getAxis()) return null;
            int i = side.getIndex() * 2;
            return this.freq[i].isEmpty() && this.freq[i + 1].isEmpty() ? null : nl.melonstudios.create.savedata.WorldRedstoneSignals.LinkFrequency.get(this.freq[i], this.freq[i + 1]);
        }

        void readLinks() {
            nl.melonstudios.create.savedata.WorldRedstoneSignals sig = nl.melonstudios.create.savedata.WorldRedstoneSignals.get(this.world);
            BlockPos at = this.pos;
            PhysicsObject host = this.ship;
            if (host != null) {
                Vector3d v = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
                host.getShipTransformationManager().getCurrentTickTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
                at = new BlockPos(v.x, v.y, v.z);
            }
            for (int f = 0; f < 6; f++) {
                ItemStack a = this.freq[f * 2], b = this.freq[f * 2 + 1];
                this.linkSig[f] = a.isEmpty() && b.isEmpty() ? 0 : sig.getSignal(nl.melonstudios.create.savedata.WorldRedstoneSignals.LinkFrequency.get(a, b), at);
            }
        }

        @Nullable
        UUID link, rotor;
        Vector3d rotorAnchor = new Vector3d();
        @Nullable
        BlockPos plateAt;
        @Nullable
        UUID landing;
        Mode mode = Mode.LOCKED;
        /** GYROSCOPIC: the rotor's axis + reference in the world, taken on the first driven tick */
        @Nullable
        volatile Vector3d gyroAxis, gyroRef;
        @Nullable
        volatile PhysicsObject ship, rotorShip;
        /** redstone tilt (host space): axis to turn about, angle; or the push direction when unlocked */
        volatile Vector3d tiltAxis = new Vector3d(1, 0, 0), push = new Vector3d();
        volatile double tiltRad, drive;

        EnumFacing facing() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof GimbalBearing ? s.getValue(BlockKineticDirectionalBase.FACING) : EnumFacing.UP;
        }

        Vector3d anchor() { return AeroJoints.face(this.pos, this.facing()); }


        void toggle(EntityPlayer player) {
            if (this.rotor != null) { this.disassemble(player); return; }
            EnumFacing f = this.facing();
            BlockPos front = this.pos.offset(f);
            IBlockState fs = this.world.getBlockState(front);
            if (this.world.isAirBlock(front) || fs.getMaterial().isLiquid() || fs.getBlock() == Blocks.BEDROCK) {
                AeroBlocks.say(player, "create.aeronautics.swivel_blocked"); return;
            }
            if (this.link == null) this.link = UUID.randomUUID();
            AeroJoints.ROTOR_STARTS.put(front, f);
            ShipData made = AeroShips.buildShipData(this.world, front);
            if (made == null) { AeroJoints.ROTOR_STARTS.remove(front); AeroBlocks.say(player, "create.aeronautics.swivel_failed"); return; }
            this.rotor = made.getUuid();
            Vector3dc c = made.getShipTransform().getCenterCoord();
            this.rotorAnchor = new Vector3d(this.anchor()).sub(front.getX(), front.getY(), front.getZ()).add(c);
            this.plateAt = new BlockPos(Math.round(c.x()), Math.round(c.y()), Math.round(c.z())).offset(f.getOpposite());
            this.gyroAxis = null;
            this.setAssembled(true);
            this.sync();
            this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.7F, 1.0F);
            AeroBlocks.say(player, "create.clockwork.gimbal_assembled");
        }

        void disassemble(EntityPlayer player) {
            PhysicsObject r = this.rotorShip;
            if (r == null) { this.rotor = null; this.plateAt = null; this.sync(); return; }
            String err = AeroJoints.Merge.into(this.world, AeroContent.ship(this.world, this.pos), r, this.anchor(), this.rotorAnchor, this.facing());
            if (err != null) { AeroBlocks.say(player, err); return; }
            this.rotor = null;
            this.rotorShip = null;
            this.plateAt = null;
            this.landing = r.getUuid();
            this.sync();
            AeroBlocks.say(player, "create.clockwork.gimbal_disassembled");
        }

        void setAssembled(boolean on) {
            IBlockState s = this.world.getBlockState(this.pos);
            if (s.getBlock() instanceof GimbalBearing && s.getValue(GimbalBearing.ASSEMBLED) != on)
                nl.melonstudios.create.util.Utils.setBlockKineticTESafe(this.world, this.pos, s.withProperty(GimbalBearing.ASSEMBLED, on), 3);
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            if (this.link != null) GIMBALS.put(this.link, this);
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            this.ship = s;
            if (s != null) AeroForces.serverTick(this.world, this.pos, s);
            this.rotorShip = AeroShips.byId(this.world, this.rotor);
            IBlockState me = this.world.getBlockState(this.pos);
            if (this.rotor == null && me.getBlock() instanceof GimbalBearing && me.getValue(GimbalBearing.ASSEMBLED)
                    && (this.landing == null || AeroShips.byId(this.world, this.landing) == null)) {
                this.landing = null;
                this.setAssembled(false);
            }
            if (this.rotorShip == null) return;
            if (this.plateAt != null && !(this.world.getBlockState(this.plateAt).getBlock() instanceof GimbalPlate)) {
                AeroJoints.ROTOR_STARTS.remove(this.pos.offset(this.facing()));
                this.world.setBlockState(this.plateAt, CwContent.GIMBAL_PLATE.getDefaultState().withProperty(BlockKineticDirectionalBase.FACING, this.facing()), 3);
                TileEntity pt = this.world.getTileEntity(this.plateAt);
                if (pt instanceof PlateTE) { ((PlateTE) pt).link = this.link; pt.markDirty(); }
            }
            if (!this.rotorShip.isPhysicsEnabled() && this.rotorShip.getDeconstructState() == PhysicsObject.DeconstructState.NOT_DECONSTRUCTING)
                this.rotorShip.setPhysicsEnabled(true);
            // redstone (or a link slot) on the four sides -> a tilt toward the strongest side (vector sum, 15 = max angle)
            EnumFacing f = this.facing();
            if ((this.world.getTotalWorldTime() & 1) == 0) this.readLinks();
            Vector3d rs = new Vector3d();
            for (EnumFacing d : EnumFacing.VALUES) {
                if (d.getAxis() == f.getAxis()) continue;
                int sig = Math.max(this.world.getRedstonePower(this.pos.offset(d), d), this.linkSig[d.getIndex()]);
                rs.add(AeroJoints.vec(d).mul(sig / 15.0));
            }
            double len = Math.min(1, rs.length());
            Vector3d axis = AeroJoints.vec(f);
            if (len > 1e-3) {
                this.tiltAxis = new Vector3d(axis).cross(rs).normalize();
                this.push = new Vector3d(rs).normalize().mul(len);
            } else this.push = new Vector3d();
            this.tiltRad = len * Math.toRadians(CwContent.Cfg.gimbalMaxAngle);
            this.drive = Math.min(1, Math.abs(this.getSpeed()) / 64.0);
            if (this.mode == Mode.GYROSCOPIC && this.gyroAxis == null && this.drive > 0) {
                PhysicsObject r = this.rotorShip;
                Vector3d ga = AeroJoints.vec(f), gr = AeroJoints.ref(f);
                r.getShipTransformationManager().getCurrentTickTransform().transformDirection(ga, TransformType.SUBSPACE_TO_GLOBAL);
                r.getShipTransformationManager().getCurrentTickTransform().transformDirection(gr, TransformType.SUBSPACE_TO_GLOBAL);
                this.gyroAxis = ga;
                this.gyroRef = gr;
            }
        }

        /** base side of the joint (physics thread) */
        @Override
        public void physics(AeroForces.Phys p) {
            PhysicsObject r = this.rotorShip;
            if (r == null) return;
            AeroJoints.link(p, this.anchor(), r, this.rotorAnchor, 0, AeroContent.Cfg.jointHz, 1.0, false);
            this.orient(p, r, false);
        }

        /**
         * Orientation servo, as a hinge with a twist target of 0: LOCKED aims the rotor's axis at the bearing's (tilted)
         * axis in the host's space; GYROSCOPIC at the world axis it had; UNLOCKED leaves it free and pushes it.
         * @param rotorSide true = applied on the rotor (the other end is the host / world)
         */
        void orient(AeroForces.Phys p, @Nullable PhysicsObject other, boolean rotorSide) {
            double d = this.drive;
            if (d <= 0) return;
            EnumFacing f = this.facing();
            Vector3d axis = AeroJoints.vec(f), ref = AeroJoints.ref(f);
            Vector3d tAxis = this.tiltRad > 0 ? CwAero.turn(axis, this.tiltAxis, this.tiltRad) : axis;
            Vector3d tRef = this.tiltRad > 0 ? CwAero.turn(ref, this.tiltAxis, this.tiltRad) : ref;
            double hz = AeroContent.Cfg.jointHz * d;
            if (this.mode == Mode.UNLOCKED) {
                if (!rotorSide || this.push.lengthSquared() < 1e-6) return;
                // a push on the rotor toward the powered side (in the host's frame), its reaction on the host
                Vector3d dir = AeroJoints.dirOf(this.ship, this.push);
                double force = CwContent.Cfg.gimbalPushPerKg * p.mass() * d;
                p.push(this.rotorAnchor, dir.mul(force));
                return;
            }
            if (this.mode == Mode.GYROSCOPIC) {
                Vector3d ga = this.gyroAxis, gr = this.gyroRef;
                if (ga == null || gr == null) return;
                if (this.tiltRad > 0) {                                     // tilt in the world, about the host-space tilt axis
                    Vector3d wAxis = AeroJoints.dirOf(this.ship, this.tiltAxis);
                    ga = CwAero.turn(ga, wAxis, this.tiltRad);
                    gr = CwAero.turn(gr, wAxis, this.tiltRad);
                }
                if (rotorSide) AeroJoints.hinge(p, axis, ref, null, ga, gr, 0, hz, 0);
                return;                                                     // the world holds it: no reaction on the host
            }
            if (rotorSide) AeroJoints.hinge(p, axis, ref, other, tAxis, tRef, 0, hz, 0);
            else AeroJoints.hinge(p, tAxis, tRef, other, axis, ref, 0, hz, 0);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.link != null) tag.setUniqueId("Link", this.link);
            if (this.rotor != null) tag.setUniqueId("Rotor", this.rotor);
            tag.setDouble("AX", this.rotorAnchor.x); tag.setDouble("AY", this.rotorAnchor.y); tag.setDouble("AZ", this.rotorAnchor.z);
            if (this.plateAt != null) tag.setLong("PlateAt", this.plateAt.toLong());
            if (this.landing != null) tag.setUniqueId("Landing", this.landing);
            tag.setInteger("Mode", this.mode.ordinal());
            for (int i = 0; i < 12; i++) if (!this.freq[i].isEmpty()) tag.setTag("Freq" + i, this.freq[i].writeToNBT(new NBTTagCompound()));
            Vector3d ga = this.gyroAxis, gr = this.gyroRef;
            if (ga != null && gr != null) {
                tag.setDouble("GAX", ga.x); tag.setDouble("GAY", ga.y); tag.setDouble("GAZ", ga.z);
                tag.setDouble("GRX", gr.x); tag.setDouble("GRY", gr.y); tag.setDouble("GRZ", gr.z);
            }
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null;
            this.rotor = tag.hasUniqueId("Rotor") ? tag.getUniqueId("Rotor") : null;
            this.rotorAnchor = new Vector3d(tag.getDouble("AX"), tag.getDouble("AY"), tag.getDouble("AZ"));
            this.plateAt = tag.hasKey("PlateAt") ? BlockPos.fromLong(tag.getLong("PlateAt")) : null;
            this.landing = tag.hasUniqueId("Landing") ? tag.getUniqueId("Landing") : null;
            this.mode = Mode.values()[Math.max(0, Math.min(2, tag.getInteger("Mode")))];
            for (int i = 0; i < 12; i++) this.freq[i] = tag.hasKey("Freq" + i) ? new ItemStack(tag.getCompoundTag("Freq" + i)) : ItemStack.EMPTY;
            if (tag.hasKey("GAX")) {
                this.gyroAxis = new Vector3d(tag.getDouble("GAX"), tag.getDouble("GAY"), tag.getDouble("GAZ"));
                this.gyroRef = new Vector3d(tag.getDouble("GRX"), tag.getDouble("GRY"), tag.getDouble("GRZ"));
            }
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeByte(this.mode.ordinal());
            for (ItemStack st : this.freq) {
                buf.writeInt(st.isEmpty() ? -1 : net.minecraft.item.Item.getIdFromItem(st.getItem()));
                buf.writeShort(st.isEmpty() ? 0 : st.getMetadata());
            }
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.mode = Mode.values()[buf.readByte() % 3];
            for (int i = 0; i < 12; i++) {
                int id = buf.readInt();
                int meta = buf.readShort();
                net.minecraft.item.Item it = id < 0 ? null : net.minecraft.item.Item.getItemById(id);
                this.freq[i] = it == null ? ItemStack.EMPTY : new ItemStack(it, 1, meta);
            }
        }
    }

    /**
     * The rotor's plate (in the bearing's top quarter, on the rotor ship): it is a Swivel Plate to the ship builder
     * (VS never spreads a new ship through it, and landing skips it), but runs the gimbal's rotor side.
     */
    public static class GimbalPlate extends AeroJoints.SwivelPlate {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new PlateTE(); }
    }

    public static class PlateTE extends TileEntity implements ITickable, AeroForces.Source {
        @Nullable
        UUID link;

        @Override
        public void update() {
            if (this.world.isRemote) return;
            PhysicsObject s = AeroContent.ship(this.world, this.pos);
            if (s != null) AeroForces.serverTick(this.world, this.pos, s);
        }

        @Override
        public void physics(AeroForces.Phys p) {
            GimbalTE g = this.link == null ? null : GIMBALS.get(this.link);
            if (g == null || g.isInvalid() || g.rotor == null || !g.rotor.equals(p.ship.getUuid())) return;
            AeroJoints.link(p, g.rotorAnchor, g.ship, g.anchor(), 0, AeroContent.Cfg.jointHz, 1.0, false);
            g.orient(p, g.ship, true);
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            if (this.link != null) tag.setUniqueId("Link", this.link);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            this.link = tag.hasUniqueId("Link") ? tag.getUniqueId("Link") : null;
        }
    }
}
