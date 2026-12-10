package nl.melonstudios.create.tileentity.generator;

import com.melonstudios.melonlib.misc.BlockStateProperties;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.TextComponentString;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.tileentity.TileEntityKineticGeneratorBase;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import javax.annotation.OverridingMethodsMustInvokeSuper;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

/** Create's creative motor: -256..256 RPM, set by scrolling a wrench over the value box on its back (or right-click steps). */
public class TileEntityCreativeMotor extends TileEntityKineticGeneratorBase implements ITileEntityWithSubInteractions {
    public static final int MAX = 256;
    private static final float[] OLD_SPEEDS = {-256, -128, -64, -32, -16, -8, -4, -2, -1, 1, 2, 4, 8, 16, 32, 64, 128, 256};
    public int speed = 16;
    @Nullable private EnumFacing boxSide;
    private List<SubInteractionBox> boxes = Collections.emptyList();

    private final SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
        if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneaking)) return false;
        this.change(player, (int) Math.signum(direction));
        return true;
    };

    /** Create's CreativeMotorBlockEntity#step: 1 near zero, 4 past 4, 16 past 32, 64 past 128 */
    public static int step(int current, boolean forward) {
        int magnitude = Math.abs(current) - (forward == current > 0 ? 0 : 1);
        int step = 1;
        if (magnitude >= 4) step *= 4;
        if (magnitude >= 32) step *= 4;
        if (magnitude >= 128) step *= 4;
        return step;
    }

    public void change(@Nullable EntityPlayer player, int dir) {
        if (dir == 0) return;
        this.speed = Math.max(-MAX, Math.min(MAX, this.speed + dir * step(this.speed, dir > 0)));
        if (this.world.isRemote) return;
        this.updateGeneratedRotation();
        this.sync();
        if (player != null) player.sendStatusMessage(new TextComponentString("Rotation speed: " + this.speed + " RPM"), true);
    }

    @Override
    public float getGeneratedSpeed() { return this.speed; }

    @Override
    public List<SubInteractionBox> getSubInteractionBoxes() {
        if (this.world == null) return Collections.emptyList();
        EnumFacing back = this.getState().getValue(BlockStateProperties.FACING).getOpposite();
        if (back != this.boxSide) {
            this.boxSide = back;
            this.boxes = Collections.singletonList(SubInteractionBox.Helper.createCenteredSide(back, 0.375F, this.scroll));
        }
        return this.boxes;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setInteger("Speed", this.speed);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        if (nbt.hasKey("Speed")) this.speed = Math.max(-MAX, Math.min(MAX, nbt.getInteger("Speed")));
        else if (nbt.hasKey("speedIndex")) this.speed = (int) OLD_SPEEDS[Math.max(0, Math.min(OLD_SPEEDS.length - 1, nbt.getInteger("speedIndex")))];   // pre-scroll worlds
    }

    @OverridingMethodsMustInvokeSuper
    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);
        buf.writeShort(this.speed);
    }

    @OverridingMethodsMustInvokeSuper
    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);
        this.speed = buf.readShort();
    }

    @SideOnly(Side.CLIENT)
    public EnumFacing getRenderFacing() {
        return this.getState().getValue(BlockStateProperties.FACING);
    }
}
