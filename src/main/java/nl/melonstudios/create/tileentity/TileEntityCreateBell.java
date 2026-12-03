package nl.melonstudios.create.tileentity;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.block.BlockCreateBell;
import nl.melonstudios.create.init.SoundInit;

/** Create's AbstractBellBlockEntity / HauntedBellBlockEntity: swing timer, recharge, and the soul pulse (client side) */
public class TileEntityCreateBell extends TileEntityOptimizedBase {
    public static final int DISTANCE = 10, RECHARGE_TICKS = 65, TICKS_PER_LAYER = 6;
    public int ringingTicks = -1;
    public EnumFacing ringDirection = EnumFacing.NORTH;
    private boolean poweredBefore, sendRing;

    private boolean haunted() { return this.getBlockType() instanceof BlockCreateBell && ((BlockCreateBell) this.getBlockType()).haunted; }

    public void ring(EnumFacing dir) {
        if (this.haunted() && this.ringingTicks >= 0 && this.ringingTicks < RECHARGE_TICKS) return;
        this.ringingTicks = 0;
        this.ringDirection = dir.getAxis().isHorizontal() ? dir : this.world.getBlockState(this.pos).getValue(BlockCreateBell.FACING);
        if (this.haunted()) this.world.playSound(null, this.pos, SoundInit.haunted_bell_use, SoundCategory.BLOCKS, 1F, 1F);
        else this.world.playSound(null, this.pos, SoundEvents.BLOCK_NOTE_BELL, SoundCategory.BLOCKS, 2F, 0.5F);
        this.sendRing = true;
        this.sync();
    }

    public void redstone(boolean powered) {
        if (powered && !this.poweredBefore) this.ring(this.world.getBlockState(this.pos).getValue(BlockCreateBell.FACING));
        this.poweredBefore = powered;
    }

    @Override
    public void tick() {
        if (this.ringingTicks < 0) return;
        this.ringingTicks++;
        if (this.world.isRemote && this.haunted() && this.ringingTicks % TICKS_PER_LAYER == 0 && this.ringingTicks / TICKS_PER_LAYER <= DISTANCE)
            this.pulseLayer(this.ringingTicks / TICKS_PER_LAYER);
        if (this.ringingTicks > Math.max(50, this.haunted() ? RECHARGE_TICKS : 0)) this.ringingTicks = -1;
    }

    /** one shell of the soul pulse: a soul flame over every spot in it where a monster could spawn */
    private void pulseLayer(int r) {
        for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < r - 1 || d >= r) continue;
            BlockPos p = this.pos.add(dx, dy, dz);
            if (!canSpawnAt(p)) continue;
            nl.melonstudios.create.CreateLegacy.proxy.spawnSoul(this.world, p.getX() + 0.5, p.getY() + 0.05, p.getZ() + 0.5);
        }
    }

    private boolean canSpawnAt(BlockPos p) {
        IBlockState at = this.world.getBlockState(p), below = this.world.getBlockState(p.down());
        if (at.getMaterial().blocksMovement() || at.getMaterial().isLiquid()) return false;
        if (!below.isTopSolid()) return false;
        int sky = this.world.getLightFor(net.minecraft.world.EnumSkyBlock.SKY, p) - this.world.calculateSkylightSubtracted(1.0F);
        return Math.max(this.world.getLightFor(net.minecraft.world.EnumSkyBlock.BLOCK, p), sky) <= 7;   // light at this time of day
    }

    @Override
    public void tickLazy() {}

    @Override
    public void writePacket(TrackedByteBuf buf) { buf.writeBoolean(this.sendRing); buf.writeByte(this.ringDirection.getIndex()); this.sendRing = false; }

    @Override
    public void readPacket(ByteBuf buf) {
        if (buf.readBoolean()) this.ringingTicks = 0;
        this.ringDirection = EnumFacing.getFront(buf.readByte());
    }
}
