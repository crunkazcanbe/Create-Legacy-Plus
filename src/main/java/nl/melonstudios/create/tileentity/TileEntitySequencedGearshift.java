package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import nl.melonstudios.create.kinetics.KineticPropagator;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Create's SequencedGearshiftBlockEntity: run / tick / rising flank, with Create's instruction timings */
public class TileEntitySequencedGearshift extends TileEntitySplitShaftBase {
    public enum Type { TURN_ANGLE, TURN_DISTANCE, DELAY, AWAIT, END }
    public static final int[] MODIFIERS = {2, 1, -1, -2};   // >> -> <- <<
    public static final int[] MAX = {360, 128, 600, 0, 0}, STEP = {45, 5, 20, 0, 0}, DEFAULT = {90, 5, 10, 0, 0};

    public static class Instruction {
        public Type type; public int value; public int modifier;   // modifier = index into MODIFIERS
        public Instruction(Type t, int v, int m) { this.type = t; this.value = v; this.modifier = m; }
        public int speedModifier() { return this.type == Type.TURN_ANGLE || this.type == Type.TURN_DISTANCE ? MODIFIERS[this.modifier] : 0; }
        /** Create's getDuration: always overshoot by 2, progress stops it exactly */
        int duration(float progress, float speed) {
            speed = Math.abs(speed * MODIFIERS[this.modifier]);
            double target = this.value - progress;
            switch (this.type) {
                case TURN_ANGLE: return speed == 0 ? -1 : (int) Math.ceil(target / (speed * 3 / 10F)) + 2;
                case TURN_DISTANCE: return speed == 0 ? -1 : (int) Math.ceil(target / (speed / 512F)) + 2;
                case DELAY: return (int) target;
                default: return -1;
            }
        }
        float tickProgress(float speed) {
            switch (this.type) {
                case TURN_ANGLE: return Math.abs(speed * MODIFIERS[this.modifier]) * 3 / 10F;
                case TURN_DISTANCE: return Math.abs(speed * MODIFIERS[this.modifier]) / 512F;
                case DELAY: return 1;
                default: return 0;
            }
        }
        NBTTagCompound save() { NBTTagCompound c = new NBTTagCompound(); c.setInteger("T", this.type.ordinal()); c.setInteger("V", this.value); c.setInteger("M", this.modifier); return c; }
        static Instruction load(NBTTagCompound c) { return new Instruction(Type.values()[Math.min(4, c.getInteger("T"))], c.getInteger("V"), c.getInteger("M") & 3); }
    }

    public final List<Instruction> instructions = new ArrayList<>();
    public int current = -1, duration = -1, timer;
    private float progress;
    private boolean poweredBefore, reattach;

    public TileEntitySequencedGearshift() {
        this.instructions.add(new Instruction(Type.TURN_ANGLE, 90, 1));
        this.instructions.add(new Instruction(Type.END, 0, 1));
    }

    private Instruction at(int i) { return i >= 0 && i < this.instructions.size() ? this.instructions.get(i) : null; }

    @Override
    public float getRotationSpeedModifier(EnumFacing side) {
        if (this.hasSource() && side == this.getSourceFacing()) return 1F;
        Instruction in = this.at(this.current);
        return in == null ? 0F : in.speedModifier();
    }

    /** re-link the network so the output side picks up the new ratio (like the gearshift: out now, back in next tick) */
    private void relink() {
        KineticPropagator.handleRemoved(this.world, this.pos, this);
        this.reattach = true;
    }

    public void run(int i) {
        Instruction in = this.at(i);
        boolean wasTurning = this.at(this.current) != null && this.at(this.current).speedModifier() != 0;
        if (in == null || in.type == Type.END) {
            this.current = -1; this.duration = -1; this.progress = 0; this.timer = 0;
            if (wasTurning) this.relink();
            this.sync();
            this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
            return;
        }
        this.current = i;
        this.duration = in.duration(0, this.getSpeed());
        this.progress = 0; this.timer = 0;
        this.relink();
        this.sync();
    }

    public void onRedstone(boolean powered) {
        if (powered && !this.poweredBefore) {
            Instruction in = this.at(this.current);
            if (in != null && in.type == Type.AWAIT) this.run(this.current + 1);   // a pulse continues an Await
            else if (this.current == -1 && this.getSpeed() != 0) this.run(0);       // a pulse starts the sequence
        }
        this.poweredBefore = powered;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.world.isRemote) return;
        if (this.reattach) { this.reattach = false; KineticPropagator.handleAdded(this.world, this.pos, this); }
        if (this.current == -1 || this.duration < 0) return;
        if (this.timer < this.duration) {
            this.timer++;
            this.progress += this.at(this.current).tickProgress(this.getSpeed());
            Instruction in = this.at(this.current);
            if ((in.type == Type.TURN_ANGLE || in.type == Type.TURN_DISTANCE) && this.progress < in.value) return;
            if (in.type == Type.DELAY && this.timer < this.duration) return;
        }
        this.run(this.current + 1);
    }

    public void setInstructions(List<Instruction> list) {
        this.instructions.clear();
        for (int i = 0; i < Math.min(5, list.size()); i++) this.instructions.add(list.get(i));
        if (this.instructions.isEmpty()) this.instructions.add(new Instruction(Type.END, 0, 1));
        if (this.current != -1) this.run(-1);
        this.sync();
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagList l = new NBTTagList();
        for (Instruction in : this.instructions) l.appendTag(in.save());
        nbt.setTag("Instructions", l);
        nbt.setInteger("Current", this.current);
        nbt.setInteger("Duration", this.duration);
        nbt.setInteger("Timer", this.timer);
        nbt.setFloat("Progress", this.progress);
        nbt.setBoolean("Powered", this.poweredBefore);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        if (nbt.hasKey("Instructions")) {
            this.instructions.clear();
            NBTTagList l = nbt.getTagList("Instructions", 10);
            for (int i = 0; i < l.tagCount(); i++) this.instructions.add(Instruction.load(l.getCompoundTagAt(i)));
        }
        this.current = nbt.hasKey("Current") ? nbt.getInteger("Current") : -1;
        this.duration = nbt.getInteger("Duration");
        this.timer = nbt.getInteger("Timer");
        this.progress = nbt.getFloat("Progress");
        this.poweredBefore = nbt.getBoolean("Powered");
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);
        buf.writeInt(this.current);
        buf.writeInt(this.instructions.size());
        for (Instruction in : this.instructions) { buf.writeInt(in.type.ordinal()); buf.writeInt(in.value); buf.writeInt(in.modifier); }
    }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);
        int was = this.current;
        this.current = buf.readInt();
        int n = buf.readInt();
        this.instructions.clear();
        for (int i = 0; i < n; i++) this.instructions.add(new Instruction(Type.values()[Math.min(4, buf.readInt())], buf.readInt(), buf.readInt() & 3));
        if (was != this.current && this.world != null) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }
}
