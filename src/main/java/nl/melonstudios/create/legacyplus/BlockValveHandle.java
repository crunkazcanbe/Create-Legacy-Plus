package nl.melonstudios.create.legacyplus;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import nl.melonstudios.create.block.generator.BlockHandCrank;
import nl.melonstudios.create.tileentity.generator.TileEntityHandCrank;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Create's ValveHandleBlock / ValveHandleBlockEntity (MIT): a hand crank that turns its shaft by a set angle per
 * click (45 degrees by default, -180..180, the sign picks the direction). Set the angle by scrolling on it with a
 * wrench (sneak = 1 degree steps). Copper plus the 16 dyed handles, dye one in a crafting grid to recolour it.
 */
public class BlockValveHandle extends BlockHandCrank {
    @Nullable public final EnumDyeColor color;

    public BlockValveHandle(@Nullable EnumDyeColor color) {
        super(MapColor.ADOBE, SoundType.METAL, (color == null ? "copper" : color.getName()) + "_valve_handle");
        this.color = color;
        this.setHardness(1.5F);
    }

    @Override
    public int getRotationSpeed() { return 32; }

    @Nullable
    @Override
    public TileEntity createNewTileEntity(World worldIn, int meta) { return new TE(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing facing, float hx, float hy, float hz) {
        if (player.isSpectator() || hand != EnumHand.MAIN_HAND) return false;
        if (player.getHeldItemMainhand().getItem() instanceof nl.melonstudios.create.item.ItemWrench) return false;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof TE) ((TE) te).activate(player.isSneaking());
        return true;
    }

    public static class TE extends TileEntityHandCrank implements ITileEntityWithSubInteractions {
        /** degrees per click; negative = the other way (Create's ⟳ row) */
        public int angle = 45;
        public int cooldown, startAngle, targetAngle, totalUseTicks;
        private final List<SubInteractionBox> boxes = new ArrayList<>();

        public TE() {
            SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
                if (!(held.getItem() instanceof nl.melonstudios.create.item.ItemWrench) || this.inUse > 0) return false;
                int step = sneaking ? 1 : 15, v = this.angle + Integer.signum(direction) * step;
                if (v == 0) v = Integer.signum(direction);
                this.angle = Math.max(-180, Math.min(180, v));
                if (player != null && !this.world.isRemote)
                    player.sendStatusMessage(new TextComponentString(TextFormatting.GOLD + "Rotated angle: " + Math.abs(this.angle) + "° "
                            + (this.angle < 0 ? "⟳" : "⟲")), true);
                this.markDirty();
                return true;
            };
            for (EnumFacing side : EnumFacing.VALUES) this.boxes.add(SubInteractionBox.Helper.createCenteredSide(side, 0.5F, scroll));
        }

        @Override
        public Collection<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

        /** Create: only while nothing else drives the shaft, one turn at a time */
        public void activate(boolean sneak) {
            if (this.getTheoreticalSpeed() != 0 && this.getGeneratedSpeed() == 0) return;
            if (this.inUse > 0 || this.cooldown > 0) return;
            if (this.world.isRemote) return;
            int target = Math.abs(this.angle);
            double degreesPerTick = this.getRotationSpeedBlock() * 360.0 / 60.0 / 20.0;
            // ponytail: no sequence context in our kinetics - the turn is timed, so it can be ~1 tick off the exact angle
            this.inUse = Math.max(1, (int) Math.round(target / degreesPerTick));
            this.startAngle = this.targetAngle;
            this.targetAngle = this.startAngle + target * Integer.signum(this.angle);
            this.totalUseTicks = this.inUse;
            this.backwards = sneak ^ (this.angle < 0);
            this.updateGeneratedRotation();
            this.cooldown = 4;
            this.sync();
        }

        private int getRotationSpeedBlock() {
            return this.getBlockType() instanceof BlockHandCrank ? ((BlockHandCrank) this.getBlockType()).getRotationSpeed() : 32;
        }

        @Override
        public void tick() {
            super.tick();
            if (this.inUse == 0 && this.cooldown > 0) this.cooldown--;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound c) {
            super.writeToNBT(c);
            c.setInteger("Angle", this.angle);
            c.setInteger("TotalUseTicks", this.totalUseTicks);
            c.setInteger("StartAngle", this.startAngle);
            c.setInteger("TargetAngle", this.targetAngle);
            return c;
        }

        @Override
        public void readFromNBT(NBTTagCompound c) {
            super.readFromNBT(c);
            this.angle = c.hasKey("Angle") ? c.getInteger("Angle") : 45;
            this.totalUseTicks = c.getInteger("TotalUseTicks");
            this.startAngle = c.getInteger("StartAngle");
            this.targetAngle = c.getInteger("TargetAngle");
        }

        @Override
        public void writePacket(TrackedByteBuf buf) throws IOException {
            super.writePacket(buf);
            buf.writeShort(this.angle);
            buf.writeByte(this.inUse);
            buf.writeBoolean(this.backwards);
        }

        @Override
        public void readPacket(ByteBuf buf) throws IOException {
            super.readPacket(buf);
            this.angle = buf.readShort();
            this.inUse = buf.readByte();
            this.backwards = buf.readBoolean();
        }
    }
}
