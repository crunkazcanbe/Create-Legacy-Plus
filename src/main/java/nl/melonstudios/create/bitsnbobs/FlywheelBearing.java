package nl.melonstudios.create.bitsnbobs;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.text.translation.I18n;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockBearing;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.EnumMovementType;
import nl.melonstudios.create.tileentity.actor.TileEntityBearing;
import nl.melonstudios.create.util.interfaces.ICogwheel;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Flywheel Bearing: a bearing whose contraption has angular mass - it spins up slowly and coasts down when the shaft
 * stops, the heavier (and wider) the slower. Meshes like a cogwheel. Based on Create: Bits 'n' Bobs by Industrialists
 * of Create (MIT): FlywheelBearingBlock/BlockEntity + FlywheelMovementMechanics (inertia; the optional kinetic
 * storage is config flywheelBearingStorageCapability, off by default as in the original).
 */
public class FlywheelBearing extends BlockBearing implements ICogwheel {
    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }

    @Override
    public List<String> getGoggleInfo(World world, BlockPos pos, IBlockState state) {
        List<String> list = super.getGoggleInfo(world, pos, state);
        TileEntity t = world.getTileEntity(pos);
        if (t instanceof TE && ((TE) t).isAssembled()) {
            TE te = (TE) t;
            list.add(I18n.translateToLocal("create.bitsnbobs.flywheel.stats"));
            list.add(TextFormatting.GRAY + " " + I18n.translateToLocal("create.bitsnbobs.flywheel.angular_mass"));
            list.add("  " + TextFormatting.AQUA + te.formatMass() + " " + TextFormatting.DARK_GRAY + I18n.translateToLocal(te.massDescription()));
        }
        return list;
    }

    public static class TE extends TileEntityBearing {
        float angularMass = 1, angularVelocity;

        public TE() { this.movementType = EnumMovementType.NEVER_PLACE; }

        /** FlywheelMovementMechanics#tick: velocity eases towards the shaft speed, 1/mass of the way each tick */
        @Override
        protected float angularStep() {
            float target = this.getSpeed() * 360 / (20F * 60F);
            float reactivity = this.angularMass <= 0.01F ? 1 : Math.max(0.005F, Math.min(1, 1F / this.angularMass));
            this.angularVelocity = target * reactivity + this.angularVelocity * (1 - reactivity);
            if (Math.abs(this.angularVelocity) < 1e-4F) this.angularVelocity = 0;
            return this.angularVelocity;
        }

        /** FlywheelMovementMechanics#assemble: sum of mass x (distance from the axis + 1)^2 */
        @Override
        protected boolean assemble() {
            boolean r = super.assemble();
            if (this.attachedContraptionEntity != null && this.attachedContraptionEntity.contraption != null) {
                Contraption c = this.attachedContraptionEntity.contraption;
                net.minecraft.util.math.Vec3d axis = new net.minecraft.util.math.Vec3d(this.getFacing().getDirectionVec());
                float m = 0;
                for (Map.Entry<BlockPos, IBlockState> e : c.blocks.entrySet()) {
                    net.minecraft.util.math.Vec3d p = new net.minecraft.util.math.Vec3d(e.getKey());
                    float d = (float) p.crossProduct(axis).lengthVector() + 1;
                    m += mass(e.getValue()) * d * d;
                }
                this.angularMass = m;
                this.sync();
            }
            return r;
        }

        /** heavy: stone; super heavy: storage blocks (metal / gem blocks); light: wood, wool, glass, brittle bits */
        static float mass(IBlockState s) {
            Block b = s.getBlock();
            net.minecraft.block.material.Material m = s.getMaterial();
            if (m == net.minecraft.block.material.Material.IRON || b == net.minecraft.init.Blocks.DIAMOND_BLOCK || b == net.minecraft.init.Blocks.EMERALD_BLOCK
                    || b == net.minecraft.init.Blocks.GOLD_BLOCK || b == net.minecraft.init.Blocks.LAPIS_BLOCK || b == net.minecraft.init.Blocks.REDSTONE_BLOCK) return 4F;
            if (m == net.minecraft.block.material.Material.ROCK) return 2F;
            if (m == net.minecraft.block.material.Material.WOOD || m == net.minecraft.block.material.Material.CLOTH || m == net.minecraft.block.material.Material.GLASS
                    || m == net.minecraft.block.material.Material.CIRCUITS || m == net.minecraft.block.material.Material.CARPET) return 0.5F;
            return 1F;
        }

        String formatMass() {
            if (this.angularMass <= 0.01F) return "0 cg·m²";
            if (this.angularMass < 0.1F) return "<0.1 cg·m²";
            return String.format("%.1f cg·m²", this.angularMass);
        }

        String massDescription() {
            float m = this.angularMass;
            String k = m <= 0.01F ? "none" : m <= 1 ? "super_light" : m <= 10 ? "light" : m <= 100 ? "medium" : m <= 1000 ? "heavy" : m <= 10000 ? "super_heavy" : "absurdly_heavy";
            return "create.bitsnbobs.flywheel.mass." + k;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
            super.writeToNBT(nbt);
            nbt.setFloat("AngularMass", this.angularMass);
            nbt.setFloat("AngularVelocity", this.angularVelocity);
            return nbt;
        }

        @Override
        public void readFromNBT(NBTTagCompound nbt) {
            super.readFromNBT(nbt);
            if (nbt.hasKey("AngularMass")) this.angularMass = nbt.getFloat("AngularMass");
            this.angularVelocity = nbt.getFloat("AngularVelocity");
        }

        @Override
        public void writePacket(com.melonstudios.melonlib.network.TrackedByteBuf buf) throws java.io.IOException {
            super.writePacket(buf);
            buf.writeFloat(this.angularMass);
            buf.writeFloat(this.angularVelocity);
        }

        @Override
        public void readPacket(io.netty.buffer.ByteBuf buf) throws java.io.IOException {
            super.readPacket(buf);
            this.angularMass = buf.readFloat();
            this.angularVelocity = buf.readFloat();
        }
    }
}
