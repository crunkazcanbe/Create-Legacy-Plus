package nl.melonstudios.create.clockwork;

import mcp.MethodsReturnNonnullByDefault;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.aeronautics.AeroBlocks;
import nl.melonstudios.create.aeronautics.AeroContent;
import nl.melonstudios.create.aeronautics.AeroJoints;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import javax.annotation.ParametersAreNonnullByDefault;

/**
 * Clockwork's Copter Bearing (CopterBearingBlockEntity) and Jury-rigged Propeller Bearing (PropellerBearingBlock with
 * brass = false) - Apache-2.0. Both are our Brass Propeller Bearing (CwProp: blade-element thrust from a Blade
 * Controller's blades) with a twist:
 * Jury-rigged - the cheap one: blades only (no sail thrust without a Blade Controller) and no redstone blade pitch.
 * Copter - the rotor disc tilts (up to 24 deg, 120 deg/s) to keep its thrust pointing the way the bearing would face
 * if the ship were level: a ship hanging under one levels itself. Redstone into its sides tilts the target toward the
 * powered side (power / 16 per side, Clockwork applyPowerEffect) - steering, instead of blade pitch.
 */
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class CwBearings {
    private CwBearings() { }

    public static class JuryBearing extends CwProp.PropBearing {
        public JuryBearing() {
            this.setHardness(2.0F);
            this.setSoundType(SoundType.WOOD);
        }

        @Override
        public boolean brass() { return false; }

        @Override
        public Block topPart() { return CwContent.JURY_BEARING_TOP; }
    }

    public static class CopterBearing extends CwProp.PropBearing {
        @Nullable
        @Override
        public TileEntity createNewTileEntity(World world, int meta) { return new CopterTE(); }

        @Override
        public Block topPart() { return CwContent.COPTER_BEARING_TOP; }

        @Override
        public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
            boolean r = super.onBlockActivated(world, pos, state, player, hand, side, hx, hy, hz);
            TileEntity te = world.getTileEntity(pos);
            if (!world.isRemote && hand == EnumHand.MAIN_HAND && player.isSneaking() && player.getHeldItem(hand).isEmpty() && te instanceof CopterTE) {
                CopterTE c = (CopterTE) te;
                Vector3d n = AeroJoints.vec(c.getFacing());
                AeroBlocks.say(player, "create.clockwork.copter_status", Math.round(Math.toDegrees(n.angle(c.tilt))),
                        Math.round(Math.toDegrees(n.angle(c.target))), Math.round(c.offset.length() * 100));
            }
            return r;
        }
    }

    public static class CopterTE extends CwProp.PropTE {
        /** rotor axis now / wanted, ship space (unit); the physics thread reads them, so they are replaced, never changed */
        volatile Vector3d tilt = new Vector3d(0, 1, 0), target = new Vector3d(0, 1, 0);
        /** redstone offset of the target (ship space) */
        Vector3d offset = new Vector3d();
        private boolean init;

        @Override
        boolean redstonePitch() { return false; }

        @Override
        public void tick() {
            super.tick();
            if (this.world == null || this.world.isRemote || this.isVirtual()) return;
            EnumFacing f = this.getFacing();
            Vector3d n = AeroJoints.vec(f);
            if (!this.init) { this.tilt = new Vector3d(n); this.init = true; }
            // redstone on the two side pairs (Clockwork: + side minus - side, / 16)
            Vector3d off = new Vector3d();
            for (EnumFacing.Axis o : EnumFacing.Axis.values()) {
                if (o == f.getAxis()) continue;
                EnumFacing pos = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, o);
                int p = this.world.getRedstonePower(this.pos.offset(pos), pos) - this.world.getRedstonePower(this.pos.offset(pos.getOpposite()), pos.getOpposite());
                off.add(AeroJoints.vec(pos).mul(p / 16.0));
            }
            this.offset = off;
            // where the bearing would point if the ship were level, in ship space; + the offset; kept within the cone
            Vector3d want = new Vector3d(n);
            PhysicsObject ship = AeroContent.ship(this.world, this.pos);
            if (ship != null) ship.getShipTransformationManager().getCurrentTickTransform().transformDirection(want, TransformType.GLOBAL_TO_SUBSPACE);
            if (!this.isAssembled()) want.set(n);
            want.add(off);
            if (want.lengthSquared() < 1e-9) want.set(n);
            want.normalize();
            double max = Math.toRadians(CwPhys.Cfg.copterMaxTilt);
            double a = n.angle(want);
            if (a > max) want = toward(n, want, max);
            this.target = want;
            double step = Math.toRadians(CwPhys.Cfg.copterTiltRate);
            Vector3d cur = this.tilt;
            double d = cur.angle(want);
            this.tilt = d <= step || d < 1e-6 ? new Vector3d(want) : toward(cur, want, step);
        }

        /** turn `from` toward `to` by `rad` (both unit) */
        static Vector3d toward(Vector3d from, Vector3d to, double rad) {
            Vector3d axis = new Vector3d(from).cross(to);
            if (axis.lengthSquared() < 1e-12) return new Vector3d(from);
            axis.normalize();
            return new Quaterniond().rotationAxis(rad, axis.x, axis.y, axis.z).transform(new Vector3d(from));
        }

        /** the blades' thrust (CwProp), turned with the tilted rotor disc */
        @Nullable
        @Override
        Vector3d aero(PhysicsObject ship) {
            Vector3d force = super.aero(ship);
            if (force == null) return null;
            Vector3d n = AeroJoints.vec(this.getFacing()), t = this.tilt;
            if (n.angle(t) < 1e-4) return force;
            Quaterniond q = new Quaterniond().rotationTo(n, t);
            ship.getShipTransformationManager().getCurrentPhysicsTransform().transformDirection(force, TransformType.GLOBAL_TO_SUBSPACE);
            q.transform(force);
            ship.getShipTransformationManager().getCurrentPhysicsTransform().transformDirection(force, TransformType.SUBSPACE_TO_GLOBAL);
            return force.isFinite() ? force : null;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            Vector3d t = this.tilt;
            tag.setDouble("TiltX", t.x); tag.setDouble("TiltY", t.y); tag.setDouble("TiltZ", t.z);
            return tag;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            if (tag.hasKey("TiltX")) {
                Vector3d t = new Vector3d(tag.getDouble("TiltX"), tag.getDouble("TiltY"), tag.getDouble("TiltZ"));
                if (t.lengthSquared() > 0.5) { this.tilt = t.normalize(); this.init = true; }
            }
        }
    }
}
