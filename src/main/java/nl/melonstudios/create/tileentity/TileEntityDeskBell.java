package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import nl.melonstudios.create.block.BlockDeskBell;

/** Create's DeskBellBlockEntity: 20 ticks pressed; the client plays the wobble (value 1 -> 0 at 0.05/tick) */
public class TileEntityDeskBell extends TileEntityOptimizedBase {
    public float anim, prevAnim, offset;
    private int timer;
    private boolean ding;

    public void ding() {
        this.timer = 20;
        this.ding = true;
        this.sync();
    }

    @Override
    public void tick() {
        this.prevAnim = this.anim;
        this.anim = Math.max(0, this.anim - 0.05F);
        if (this.world.isRemote || this.timer == 0 || --this.timer > 0) return;
        IBlockState s = this.world.getBlockState(this.pos);
        if (s.getBlock() instanceof BlockDeskBell && s.getValue(BlockDeskBell.POWERED)) {
            this.world.setBlockState(this.pos, s.withProperty(BlockDeskBell.POWERED, false), 3);
            BlockDeskBell.notify(this.world, this.pos, s);
        }
    }

    @Override
    public void tickLazy() {}

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    @Override
    public void writePacket(TrackedByteBuf buf) { buf.writeBoolean(this.ding); this.ding = false; }

    @Override
    public void readPacket(ByteBuf buf) {
        if (buf.readBoolean() && this.world != null) {
            this.offset = this.world.rand.nextFloat() * 2 * (float) Math.PI;
            this.anim = this.prevAnim = 1;
        }
    }
}
