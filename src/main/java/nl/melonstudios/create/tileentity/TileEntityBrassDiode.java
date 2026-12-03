package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.text.TextComponentString;
import nl.melonstudios.create.block.BlockBrassDiode;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import java.util.Collections;
import java.util.List;

/** Create's BrassDiodeBlockEntity + PulseRepeater/PulseExtender/PulseTimer state machines */
public class TileEntityBrassDiode extends TileEntityOptimizedBase implements ITileEntityWithSubInteractions {
    public static final int MIN = 2, MAX = 60 * 20 * 60;
    public int state, maxState = -1;
    public boolean inverted;
    private final List<SubInteractionBox> boxes;

    public TileEntityBrassDiode() {
        SubInteractionBox.ScrollInteraction scroll = (player, sneaking, held, direction) -> {
            if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneaking)) return false;
            int v = this.max();
            int step = v >= 20 * 60 ? 20 * 60 : v >= 60 ? 20 : 1;               // ticks, then seconds, then minutes
            this.maxState = Math.max(MIN, Math.min(MAX, v + (int) Math.signum(direction) * step));
            this.state = Math.min(this.state, this.maxState);
            if (player != null && !this.world.isRemote) player.sendStatusMessage(new TextComponentString("Interval: " + format(this.maxState)), true);
            this.sync();
            return true;
        };
        this.boxes = Collections.singletonList(SubInteractionBox.Helper.createDefaultAt(0.5F, 2.6F / 16F, 0.5F, scroll));
    }

    public static String format(int v) { return v < 60 ? v + "t" : v < 20 * 60 ? (v / 20) + "s" : (v / 20 / 60) + "m"; }

    private BlockBrassDiode.Kind kind() {
        return this.getBlockType() instanceof BlockBrassDiode ? ((BlockBrassDiode) this.getBlockType()).kind : BlockBrassDiode.Kind.REPEATER;
    }

    public int max() {
        if (this.maxState < 0) this.maxState = this.kind() == BlockBrassDiode.Kind.TIMER ? 20 : 2;   // Create's defaults
        return this.maxState;
    }

    @Override
    public List<SubInteractionBox> getSubInteractionBoxes() { return this.boxes; }

    private void set(IBlockState s, boolean powering) {
        if (s.getValue(BlockBrassDiode.POWERING) == powering) return;
        IBlockState n = s.withProperty(BlockBrassDiode.POWERING, powering);
        this.world.setBlockState(this.pos, n, 3);
        BlockBrassDiode.notifyFront(this.world, this.pos, n);
    }

    @Override
    public void tick() {
        if (this.world.isRemote) return;
        IBlockState s = this.world.getBlockState(this.pos);
        if (!(s.getBlock() instanceof BlockBrassDiode)) return;
        boolean powered = BlockBrassDiode.input(this.world, this.pos, s) > 0;
        if (powered != s.getValue(BlockBrassDiode.POWERED)) {
            s = s.withProperty(BlockBrassDiode.POWERED, powered);
            this.world.setBlockState(this.pos, s, 2);
        }
        boolean powering = s.getValue(BlockBrassDiode.POWERING);
        int max = this.max();
        boolean atMin = this.state <= 0;
        switch (this.kind()) {
            case REPEATER:
                if (atMin && !powered) return;
                if (this.state > max + 1) { if (!powered && !powering) this.state = 0; return; }
                this.state++;
                if (this.state == max - 1 && !powering) this.set(s, true);
                if (this.state == max + 1 && powering) this.set(s, false);
                return;
            case EXTENDER:
                if (atMin && !powered) return;
                if (atMin || powered) { this.set(s, true); this.state = max; return; }
                if (this.state == 1) { if (powering) this.set(s, false); if (!powered) this.state = 0; return; }
                if (!powered) this.state--;
                return;
            default:   // TIMER
                if (powered || this.state >= max - 1) this.state = 0; else this.state++;
                this.set(s, !powered && (max == 2 ? this.state == 0 : this.state <= 1));
        }
    }

    @Override
    public void tickLazy() {}

    /** Forge recreates modded tile entities on every state change by default; we must keep our counter */
    @Override
    public boolean shouldRefresh(net.minecraft.world.World world, net.minecraft.util.math.BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    @Override
    public void readFromNBT(NBTTagCompound c) {
        super.readFromNBT(c);
        this.state = c.getInteger("State");
        this.maxState = c.hasKey("Max") ? c.getInteger("Max") : -1;
        this.inverted = c.getBoolean("Inverted");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound c) {
        super.writeToNBT(c);
        c.setInteger("State", this.state);
        c.setInteger("Max", this.max());
        c.setBoolean("Inverted", this.inverted);
        return c;
    }

    @Override
    public void writePacket(TrackedByteBuf buf) { buf.writeInt(this.max()); buf.writeBoolean(this.inverted); }

    @Override
    public void readPacket(ByteBuf buf) {
        this.maxState = buf.readInt();
        boolean was = this.inverted;
        this.inverted = buf.readBoolean();
        if (was != this.inverted && this.world != null) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }
}
