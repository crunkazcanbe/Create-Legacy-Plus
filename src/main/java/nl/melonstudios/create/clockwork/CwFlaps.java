package nl.melonstudios.create.clockwork;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import nl.melonstudios.create.aerodyne.AdBlocks;
import nl.melonstudios.create.aerodyne.ShipLink;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroShips;
import nl.melonstudios.create.block.actor.BlockBearingBase;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionResult;
import nl.melonstudios.create.kinetics.contraption.IContraptionHolder;
import nl.melonstudios.create.savedata.WorldRedstoneSignals;
import nl.melonstudios.create.tileentity.actor.TileEntityBearingBase;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.block.IBlockForceProvider;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Clockwork's Flap Bearing + Smart Flap Bearing (FlapBearingBlockEntity / SmartFlapBearingBlockEntity, Apache-2.0):
 * a bearing that does not spin but TILTS the blocks on its face to an angle, up to +-22.5 deg - ailerons, elevators,
 * rudders. Its shaft only sets how fast it moves (0.3 x RPM deg a tick, like Clockwork); no rotation = no movement.
 * Angle (Clockwork rules): redstone on its "+" side minus redstone on its "-" side (15 = full); the Smart one also
 * listens to two Redstone Link frequencies (+ and -), e.g. buttons of a Linked Controller, which win while either is on.
 * Our addition (Clockwork has VS2 + ComputerCraft for this): with a pilot at a Physics Helm or Aerodyne Flight
 * Controller on the same ship, every flap bearing works out by itself what it is - aileron, elevator or rudder -
 * from where it sits against the centre of mass and which way its surface faces, and deflects so the plane pitches
 * (Space / X), rolls and yaws (A / D, a banked turn). Wings / flaps on its contraption make lift on the ship.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwFlaps {
    private CwFlaps() { }

    /** the "+" redstone side of a bearing (Clockwork getPowerDirection); the "-" side is its opposite */
    static EnumFacing plusSide(EnumFacing facing) {
        if (facing.getAxis() == EnumFacing.Axis.Y) return EnumFacing.WEST;
        return facing.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? facing.rotateY() : facing.rotateYCCW();
    }

    // ================================================================== block
    public static class FlapBearing extends BlockBearingBase implements IBlockForceProvider {
        public final boolean smart;

        public FlapBearing(boolean smart) {
            this.smart = smart;
            this.setHardness(2.0F);
        }

        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new FlapTE(); }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side,
                                        float hx, float hy, float hz) {
            if (hand != EnumHand.MAIN_HAND) return false;
            TileEntity te = world.getTileEntity(pos);
            if (!(te instanceof FlapTE)) return false;
            FlapTE f = (FlapTE) te;
            ItemStack held = player.getHeldItem(hand);
            EnumFacing facing = state.getValue(FACING);
            EnumFacing plus = plusSide(facing);
            boolean powerFace = side == plus || side == plus.getOpposite();
            if (this.smart && powerFace && !held.isEmpty() && held.getItem() != nl.melonstudios.create.init.ItemInit.WRENCH) {
                // a frequency slot: the half of that face nearer the front = first item, the back half = second item
                double along = facing.getAxis() == EnumFacing.Axis.X ? hx : facing.getAxis() == EnumFacing.Axis.Y ? hy : hz;
                boolean front = facing.getAxisDirection() == EnumFacing.AxisDirection.POSITIVE ? along > 0.5 : along < 0.5;
                if (!world.isRemote) f.setFrequencyItem(side == plus, front, held);
                return true;
            }
            if (!held.isEmpty()) return false;
            if (player.isSneaking()) {
                if (world.isRemote) return true;
                if (this.smart && powerFace) { f.clearFrequency(side == plus); return true; }
                AeroBlocks.say(player, "create.clockwork.flap_status", Math.round(f.angle * 10) / 10.0, Math.round(f.target * 10) / 10.0,
                        f.lastPower, f.role.isEmpty() ? "-" : f.role, f.wingCount());
                return true;
            }
            if (facing == side) return false;
            return f.tryAssemble();
        }

        // ---------------- lift of the surfaces on its contraption (VS physics thread)
        @Nullable
        @Override
        public Vector3dc getBlockForceInWorldSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof FlapTE ? ((FlapTE) te).aero(ship) : null;
        }

        @Nullable
        @Override
        public Vector3dc getCustomBlockForcePosition(World world, BlockPos pos, IBlockState state, PhysicsObject ship) {
            TileEntity te = world.getTileEntity(pos);
            return te instanceof FlapTE ? ((FlapTE) te).pressureCentre : null;
        }

        @Nullable
        @Override
        public Vector3dc getBlockForceInShipSpace(World world, BlockPos pos, IBlockState state, PhysicsObject ship) { return null; }

        @Override
        public boolean shouldLocalForceBeRotated(World world, BlockPos pos, IBlockState state) { return false; }
    }

    // ================================================================== tile
    public static class FlapTE extends TileEntityBearingBase implements nl.melonstudios.create.util.LinkBindTarget {
        /** degrees the contraption should sit at (server decides, synced) */
        public float target;
        int lastPower;
        String role = "";
        /** Smart Flap Bearing: frequency "+" and "-" (two items each, like a Redstone Link) */
        final ItemStack[] freq = {ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY};
        int linkPlus, linkMinus;
        private float sentTarget = Float.NaN;
        private int sentAge;

        /** surfaces on the contraption (physics thread reads): {x, y, z, axis} per wing, relative to the anchor block */
        volatile double[][] wings = new double[0][];
        @Nullable
        private Contraption cachedFor;
        /** where the summed lift acts (ship space), written on the physics thread just before VS asks for it */
        @Nullable
        volatile Vector3d pressureCentre;

        int wingCount() { return this.wings.length; }

        boolean smart() {
            IBlockState s = this.getState();
            return s.getBlock() instanceof FlapBearing && ((FlapBearing) s.getBlock()).smart;
        }

        @Override
        public boolean tryAssemble() {
            if (this.isAssembled()) { this.enableDisassembly(); return true; }
            if (this.getSpeed() != 0.0F) { this.enableAssembly(); return true; }
            return false;
        }

        /** assemble by itself as soon as it turns (Clockwork: onSpeedChanged -> assembleNextTick) */
        @Override
        public void onSpeedChanged(float lastSpeed) {
            super.onSpeedChanged(lastSpeed);
            if (this.world != null && !this.world.isRemote && lastSpeed == 0.0F && this.getSpeed() != 0.0F && !this.isAssembled())
                this.mightAssemble = true;
        }

        @Override
        protected ContraptionResult assembleContraption(IContraptionHolder holder) {
            ContraptionResult r = super.assembleContraption(holder);
            if (!r.hasFailed() && r.getContraption().blocks.size() > CwContent.Cfg.flapBearingMaxSize)
                return new ContraptionResult("create.clockwork.flap_too_big");
            return r;
        }

        /** chase the target at the shaft's pace; no turning without rotation */
        @Override
        protected float angularStep() {
            float max = Math.abs(this.getSpeed()) * 0.3F;
            if (max == 0) return 0;
            return MathHelper.clamp(this.target - this.angle, -max, max);
        }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.isVirtual()) return;
            this.refreshWings();
            if (this.world.isRemote) return;
            float t = this.computeTarget();
            if (t != this.target) this.target = t;
            this.sentAge++;
            if (Float.isNaN(this.sentTarget) || (Math.abs(this.target - this.sentTarget) > 0.4F && this.sentAge >= 2) || (this.target != this.sentTarget && this.sentAge >= 10)) {
                this.sentTarget = this.target;
                this.sentAge = 0;
                this.sync();
            }
        }

        // ---------------- what angle
        private float computeTarget() {
            float max = (float) CwContent.Cfg.flapMaxAngle;
            EnumFacing facing = this.getFacing();
            EnumFacing plus = plusSide(facing);
            int power = this.world.getRedstonePower(this.pos.offset(plus), plus) - this.world.getRedstonePower(this.pos.offset(plus.getOpposite()), plus.getOpposite());
            if (this.smart() && (this.world.getTotalWorldTime() & 1) == 0) this.readLinks();
            if (this.linkPlus != 0 || this.linkMinus != 0) power = this.linkPlus - this.linkMinus;
            this.lastPower = power;
            float rs = power * max / 15.0F;
            float pilot = 0;
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship != null && this.isAssembled()) pilot = (float) (this.pilotDeflection(ship) * max);
            return MathHelper.clamp(rs + pilot, -max, max);
        }

        private void readLinks() {
            WorldRedstoneSignals sig = WorldRedstoneSignals.get(this.world);
            BlockPos at = this.worldPos();
            this.linkPlus = this.freq[0].isEmpty() && this.freq[1].isEmpty() ? 0 : sig.getSignal(WorldRedstoneSignals.LinkFrequency.get(this.freq[0], this.freq[1]), at);
            this.linkMinus = this.freq[2].isEmpty() && this.freq[3].isEmpty() ? 0 : sig.getSignal(WorldRedstoneSignals.LinkFrequency.get(this.freq[2], this.freq[3]), at);
        }

        /** our real place (a ship's blocks sit far away in its shipyard; links measure range from where it really is) */
        BlockPos worldPos() {
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship == null) return this.pos;
            Vector3d v = new Vector3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5);
            ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
            return new BlockPos(v.x, v.y, v.z);
        }

        /** a Linked Controller clicked on a power face: that face's frequency (+ or -), if it has one */
        @Nullable
        @Override
        public WorldRedstoneSignals.LinkFrequency bindFrequency(EnumFacing side, float hx, float hy, float hz) {
            if (!this.smart()) return null;
            EnumFacing plus = plusSide(this.getFacing());
            if (side != plus && side != plus.getOpposite()) return null;
            int i = side == plus ? 0 : 2;
            if (this.freq[i].isEmpty() && this.freq[i + 1].isEmpty()) return null;
            return WorldRedstoneSignals.LinkFrequency.get(this.freq[i], this.freq[i + 1]);
        }

        void setFrequencyItem(boolean plus, boolean first, ItemStack held) {
            ItemStack one = held.copy();
            one.setCount(1);
            this.freq[(plus ? 0 : 2) + (first ? 0 : 1)] = one;
            this.sync();
        }

        void clearFrequency(boolean plus) {
            this.freq[plus ? 0 : 2] = ItemStack.EMPTY;
            this.freq[plus ? 1 : 3] = ItemStack.EMPTY;
            this.sync();
        }

        /**
         * -1..1 of full deflection from the pilot. The surface's control power is the torque a positive deflection
         * makes about the centre of mass in level forward flight: dF ~ -(fwd . (a x n)) n at the pressure centre.
         */
        private double pilotDeflection(PhysicsObject ship) {
            this.role = "";
            double[][] ws = this.wings;
            if (ws.length == 0) return 0;
            long[] cmd = CwContent.commandPilot(ship.getUuid(), this.world.getTotalWorldTime());
            ShipLink.Command c = ShipLink.command(ship, this.world.getTotalWorldTime());
            int keys = cmd != null ? (int) cmd[1] : c == null ? -1 : c.keys;
            EnumFacing nose = Nose.of(this.world, ship);
            if (nose == null) return 0;
            Vector3d fwd = AeroJointsBridge.vec(nose), up = new Vector3d(0, 1, 0), right = new Vector3d(fwd).cross(up);
            if (keys < 0) return 0;                                       // nobody at the controls: redstone / links only
            int k = keys;
            double pitch = ((k & ShipLink.UP) != 0 ? 1 : 0) - ((k & ShipLink.DOWN) != 0 ? 1 : 0);
            double turn = ((k & ShipLink.LEFT) != 0 ? 1 : 0) - ((k & ShipLink.RIGHT) != 0 ? 1 : 0);
            if (cmd != null && cmd.length > 4) { pitch = cmd[3] / 1000.0; turn = cmd[4] / 1000.0; }   // analog stick (command pilot)
            if (cmd != null && cmd.length > 6) {                          // attitude hold (command pilot): PD on pitch / bank
                double[] att = attitude(ship, fwd);
                if (att != null) {
                    pitch = MathHelper.clamp(CwContent.Cfg.holdGain * ((cmd[5] / 10.0 - att[0]) - 0.6 * att[2]), -1, 1);
                    turn = MathHelper.clamp(CwContent.Cfg.holdGain * 0.6 * ((cmd[6] / 10.0 - att[1]) - 0.6 * att[3]), -1, 1);
                }
            }
            Vector3d e = this.controlTorque(ship, fwd);
            if (e == null) return 0;
            // each surface answers the one axis it works best on (a rudder high on the tail also rolls a little:
            // mixing everything made it fight its own yaw), so it acts as a clean elevator, aileron or rudder
            double p = e.dot(right), r = e.dot(fwd), y = e.dot(up);
            double out;
            if (Math.abs(p) >= Math.abs(r) && Math.abs(p) >= Math.abs(y)) { this.role = "elevator"; out = pitch * Math.signum(p); }
            else if (Math.abs(r) >= Math.abs(y)) { this.role = "aileron"; out = -turn * CwContent.Cfg.rollMix * Math.signum(r); }
            else { this.role = "rudder"; out = turn * CwContent.Cfg.yawMix * Math.signum(y); }
            return MathHelper.clamp(out * CwContent.Cfg.pilotGain, -1, 1);
        }

        /** {pitch deg, bank deg (+ = right wing up), pitch rate deg/s, bank rate deg/s} of the ship, or null */
        @Nullable
        static double[] attitude(PhysicsObject ship, Vector3dc fwdShip) {
            try {
                Vector3d fw = new Vector3d(fwdShip), rt = new Vector3d(fwdShip).cross(0, 1, 0);
                ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(fw, TransformType.SUBSPACE_TO_GLOBAL);
                ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(rt, TransformType.SUBSPACE_TO_GLOBAL);
                Vector3dc w = ship.getPhysicsCalculations().getAngularVelocity();
                double p = Math.toDegrees(Math.asin(MathHelper.clamp(fw.y, -1, 1))), b = Math.toDegrees(Math.asin(MathHelper.clamp(rt.y, -1, 1)));
                double pr = w == null ? 0 : Math.toDegrees(w.dot(rt)), br = w == null ? 0 : -Math.toDegrees(w.dot(fw));
                return new double[]{p, b, pr, br};
            } catch (Throwable t) {
                return null;
            }
        }

        /** unit torque direction (ship space) a positive deflection makes in forward flight, or null if none */
        @Nullable
        private Vector3d controlTorque(PhysicsObject ship, Vector3dc fwd) {
            Vector3dc com = ship.getInertiaData() == null ? null : ship.getInertiaData().getGameTickCenterOfMass();
            if (com == null) return null;
            EnumFacing f = this.getFacing();
            Vector3d a = CwAero.unit(f.getAxis());
            Vector3d centre = new Vector3d(), n0 = new Vector3d();
            double[][] ws = this.wings;
            for (double[] w : ws) { centre.add(w[0], w[1], w[2]); n0.add(CwAero.unit(EnumFacing.Axis.values()[(int) w[3]])); }
            centre.div(ws.length);
            n0.normalize();
            BlockPos anchor = this.pos.offset(f);
            centre.add(anchor.getX() + 0.5, anchor.getY() + 0.5, anchor.getZ() + 0.5);
            double s = -fwd.dot(new Vector3d(a).cross(n0));
            if (Math.abs(s) < 0.2) return null;                       // hinge along the airflow: it can't steer
            Vector3d dF = new Vector3d(n0).mul(s);
            Vector3d tau = new Vector3d(centre).sub(com).cross(dF);
            return tau.lengthSquared() < 1e-6 ? null : tau.normalize();
        }

        // ---------------- surfaces on the contraption
        private void refreshWings() {
            Contraption c = this.attachedContraptionEntity == null ? null : this.attachedContraptionEntity.contraption;
            if (!this.isAssembled()) c = null;
            if (c == this.cachedFor) return;
            this.cachedFor = c;
            List<double[]> out = new ArrayList<>();
            if (c != null) for (Map.Entry<BlockPos, IBlockState> e : c.blocks.entrySet()) {
                IBlockState s = e.getValue();
                if (!(s.getBlock() instanceof CwAero.Wing)) continue;
                BlockPos p = e.getKey();
                out.add(new double[]{p.getX(), p.getY(), p.getZ(), s.getValue(CwAero.AXIS).ordinal(), ((CwAero.Wing) s.getBlock()).flap ? 0 : 1});
            }
            this.wings = out.toArray(new double[0][]);
        }

        /** physics thread: summed lift/drag of the turned surfaces (world space); also sets {@link #pressureCentre} */
        @Nullable
        Vector3d aero(PhysicsObject ship) {
            double[][] ws = this.wings;
            if (ws.length == 0 || !this.isAssembled()) return null;
            CwAero.Air air = CwAero.Air.of(ship);
            if (air == null) return null;
            EnumFacing f = this.getFacing();
            Vector3d axis = CwAero.unit(f.getAxis());
            double rad = Math.toRadians(this.angle);
            BlockPos anchor = this.pos.offset(f);
            Vector3d base = new Vector3d(anchor.getX() + 0.5, anchor.getY() + 0.5, anchor.getZ() + 0.5);
            Vector3d sum = new Vector3d(), centre = new Vector3d();
            double weight = 0;
            for (double[] w : ws) {
                Vector3d at = CwAero.turn(new Vector3d(w[0], w[1], w[2]), axis, rad).add(base);
                Vector3d n = CwAero.turn(CwAero.unit(EnumFacing.Axis.values()[(int) w[3]]), axis, rad);
                Vector3d force = air.surface(at, n, 1.0, w[4] > 0);
                double m = force.length() + 1e-3;
                sum.add(force);
                centre.add(new Vector3d(at).mul(m));
                weight += m;
            }
            this.pressureCentre = centre.div(weight);
            return sum;
        }

        // ---------------- save / sync
        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setFloat("FlapTarget", this.target);
            for (int i = 0; i < 4; i++) if (!this.freq[i].isEmpty()) nbt.setTag("Freq" + i, this.freq[i].writeToNBT(new NBTTagCompound()));
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            this.target = nbt.getFloat("FlapTarget");
            for (int i = 0; i < 4; i++) this.freq[i] = nbt.hasKey("Freq" + i) ? new ItemStack(nbt.getCompoundTag("Freq" + i)) : ItemStack.EMPTY;
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeFloat(this.target);
            for (int i = 0; i < 4; i++) {
                ItemStack s = this.freq[i];
                buf.writeInt(s.isEmpty() ? -1 : net.minecraft.item.Item.getIdFromItem(s.getItem()));
                buf.writeShort(s.isEmpty() ? 0 : s.getMetadata());
            }
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.target = buf.readFloat();
            for (int i = 0; i < 4; i++) {
                int id = buf.readInt();
                int meta = buf.readShort();
                net.minecraft.item.Item it = id < 0 ? null : net.minecraft.item.Item.getItemById(id);
                this.freq[i] = it == null ? ItemStack.EMPTY : new ItemStack(it, 1, meta);
            }
        }
    }

    // ================================================================== which way is "forward" on a ship
    /** nose direction (ship space) from the ship's Flight Controller or Physics Helm, rescanned every 2 s */
    static final class Nose {
        private static final Map<UUID, Object[]> CACHE = new ConcurrentHashMap<>();

        @Nullable
        static EnumFacing of(World world, PhysicsObject ship) {
            long t = world.getTotalWorldTime();
            Object[] c = CACHE.get(ship.getUuid());
            if (c != null && t - (Long) c[0] < 40) return (EnumFacing) c[1];
            EnumFacing found = null;
            for (TileEntity te : AeroShips.shipTiles(ship)) {
                IBlockState s = world.getBlockState(te.getPos());
                if (s.getBlock() instanceof AdBlocks.Controller) { found = s.getValue(AdBlocks.HFACING); break; }
                if (s.getBlock() instanceof AeroBlocks.Helm && found == null) found = s.getValue(AeroBlocks.HFACING);
            }
            CACHE.put(ship.getUuid(), new Object[]{t, found});
            return found;
        }
    }

    /** a few AeroJoints helpers without importing the whole class here */
    static final class AeroJointsBridge {
        static Vector3d vec(EnumFacing f) { return new Vector3d(f.getFrontOffsetX(), f.getFrontOffsetY(), f.getFrontOffsetZ()); }
    }

}
