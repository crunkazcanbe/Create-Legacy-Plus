package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.SoundCategory;

import java.io.IOException;

/** Hands follow the world time while the shaft turns; at the top of every hour the doors open and the pig comes out. */
public class TileEntityCuckooClock extends TileEntityKinetic {
    public static final int SHOW = 80;
    public float hourAngle, minuteAngle, prevHour, prevMinute;
    public int show = -1, prevShow = -1;          // animation ticks, -1 = doors shut
    private int lastHour = -1;

    public static int hours(long t) { return (int) (((t % 24000) / 1000 + 6) % 24); }

    public static int minutes(long t) { return (int) ((t % 1000) * 60 / 1000); }

    @Override
    public void tick() {
        super.tick();
        this.prevHour = this.hourAngle; this.prevMinute = this.minuteAngle; this.prevShow = this.show;
        if (this.show >= 0) this.show = this.show + 1 > SHOW ? -1 : this.show + 1;
        if (this.getSpeed() == 0 || this.world == null) return;
        long t = this.world.getWorldTime();
        int h = hours(t), m = minutes(t);
        this.hourAngle = (h % 12) * 30F + m * 0.5F;
        this.minuteAngle = m * 6F;
        if (!this.world.isRemote && h != this.lastHour) {
            if (this.lastHour != -1 && m < 5) { this.show = 0; this.sync(); }
            this.lastHour = h;
        }
        if (this.world.isRemote && (this.show == 30 || this.show == 45)) {   // "cuck-oo"
            this.world.playSound(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, SoundEvents.BLOCK_NOTE_FLUTE, SoundCategory.BLOCKS, 0.7F, 1.26F, false);
            this.world.playSound(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5, SoundEvents.BLOCK_NOTE_FLUTE, SoundCategory.BLOCKS, 0.7F, 1.0F, false);
        }
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); buf.writeByte(this.show); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); int s = buf.readByte(); if (s == 0) this.show = 0; }
}
