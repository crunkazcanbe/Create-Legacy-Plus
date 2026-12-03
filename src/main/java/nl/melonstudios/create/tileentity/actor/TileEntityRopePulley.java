package nl.melonstudios.create.tileentity.actor;

import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.entity.EntityContraptionPulley;
import nl.melonstudios.create.init.BlockInit;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionAssembly;
import nl.melonstudios.create.kinetics.contraption.ContraptionResult;
import nl.melonstudios.create.kinetics.contraption.ITileEntityWithContraption;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.List;
import java.util.Map;

/**
 * Create's rope pulley: offset = rope length in blocks. While the shaft turns the rope and magnet are reeled up into
 * the pulley and the load hangs on an entity that follows the offset. Shaft stops -> load is set down as blocks again,
 * rope + magnet blocks hang down to it.
 */
public class TileEntityRopePulley extends TileEntityKinetic implements ITileEntityWithContraption {
    public static final int MAX_ROPE = 256;
    public float offset, prevOffset;
    public boolean running;
    @Nullable protected EntityContraptionPulley load;
    protected int syncTimer;
    protected int stalledDir;          // stopped at a limit while turning this way: wait for reverse or stop

    public void bind(EntityContraptionPulley e) { this.load = e; }

    @Nullable
    public EntityContraptionPulley load() {
        if (this.load != null && (this.load.isDead || this.load.world != this.world)) this.load = null;
        return this.load;
    }

    protected boolean isRope(IBlockState s) { return s.getBlock() == this.ropeBlock() || s.getBlock() == this.magnetBlock(); }

    /** Bits 'n' Bobs chain pulley hangs chain instead */
    protected net.minecraft.block.Block ropeBlock() { return BlockInit.ROPE; }

    protected net.minecraft.block.Block magnetBlock() { return BlockInit.PULLEY_MAGNET; }

    @Override
    public void tick() {
        super.tick();
        this.pulleyTick();
    }

    /** Create Legacy+: the elevator pulley swaps this part out */
    protected void pulleyTick() {
        this.prevOffset = this.offset;
        float speed = this.getSpeed();
        if (this.world.isRemote) {
            if (this.running && speed != 0) this.offset = Math.max(0, this.offset + Math.min(0.49F, Math.abs(speed) / 512F) * Math.signum(speed));
            this.carry();
            return;
        }
        if (!this.running) {
            if (speed == 0) this.stalledDir = 0;
            else if ((int) Math.signum(speed) != this.stalledDir) this.start();
            return;
        }
        if (speed == 0) { this.stop(); return; }
        float step = Math.min(0.49F, Math.abs(speed) / 512F);
        EntityContraptionPulley e = this.load();
        float next = speed > 0 ? this.offset + step : Math.max(0, this.offset - step);
        boolean ok;
        if (e != null) ok = e.contraption != null && e.fits(-e.drop(next));
        else {                                                   // only the magnet: stop when it would touch something
            BlockPos tip = this.pos.down((int) Math.ceil(next));
            ok = next <= 0 || this.world.isAirBlock(tip) || this.world.getBlockState(tip).getBlock().isReplaceable(this.world, tip);
        }
        if (next > MAX_ROPE) ok = false;
        if (!ok) { this.stalledDir = (int) Math.signum(speed); this.stop(); return; }
        this.offset = next;
        if (this.offset <= 0 && speed < 0) { this.offset = 0; this.stalledDir = -1; this.stop(); return; }
        this.carry();
        if (++this.syncTimer % 10 == 0) this.sync();
    }

    /** pick up rope, magnet and whatever is stuck to the block under the magnet */
    protected void start() {
        int n = 0;
        while (n < MAX_ROPE && isRope(this.world.getBlockState(this.pos.down(n + 1)))) n++;
        if (this.getSpeed() < 0 && n == 0) { this.stalledDir = -1; return; }   // nothing to reel in
        for (int i = 1; i <= n; i++) this.world.setBlockToAir(this.pos.down(i));
        this.offset = this.prevOffset = n;
        BlockPos startPos = this.pos.down(n + 1);
        IBlockState under = this.world.getBlockState(startPos);
        if (!under.getBlock().isAir(under, this.world, startPos)) {
            EntityContraptionPulley e = new EntityContraptionPulley(this.world);
            ContraptionResult r = Contraption.assemble(e, startPos, this.pos::equals, ContraptionAssembly.NO_CHECKER);
            if (!r.hasFailed()) {
                e.init(r.getContraption(), this.pos, startPos, n);
                this.world.spawnEntity(e);
                this.load = e;
                this.world.playSound(null, this.pos, SoundInit.contraption_assemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
            }
        }
        this.running = true;
        this.sync();
    }

    /** set the load down on a whole block and hang the rope */
    protected void stop() {
        EntityContraptionPulley e = this.load();
        int k = Math.round(this.offset);
        if (e != null && e.contraption != null) {
            if (!e.fits(-(k - e.startOffset))) k = (int) Math.floor(this.offset);
            if (!e.fits(-(k - e.startOffset))) k = (int) Math.ceil(this.offset);
            e.placeBlocks(-(k - e.startOffset));
            e.setDead();
            this.world.playSound(null, this.pos, SoundInit.contraption_disassemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
        }
        this.load = null;
        k = Math.max(0, k);
        for (int i = 1; i <= k; i++) {
            BlockPos p = this.pos.down(i);
            if (!this.world.isAirBlock(p) && !this.world.getBlockState(p).getBlock().isReplaceable(this.world, p)) { k = i - 1; break; }
            this.world.setBlockState(p, (i == k ? this.magnetBlock() : this.ropeBlock()).getDefaultState());
        }
        if (k > 0 && this.world.getBlockState(this.pos.down(k)).getBlock() == this.ropeBlock())
            this.world.setBlockState(this.pos.down(k), this.magnetBlock().getDefaultState());
        this.offset = this.prevOffset = k;
        this.running = false;
        this.world.playSound(null, this.pos, SoundEvents.BLOCK_WOOD_BUTTON_CLICK_OFF, SoundCategory.BLOCKS, 0.4F, 0.7F);
        this.sync();
    }

    /** whatever stands on the moving load rides along */
    protected void carry() {
        EntityContraptionPulley e = this.load();
        float dy = -(this.offset - this.prevOffset);
        if (e == null || dy == 0) return;
        AxisAlignedBB box = e.getEntityBoundingBox();
        for (Entity o : this.world.getEntitiesWithinAABBExcludingEntity(e, box.grow(0, 2, 0).offset(0, 1, 0))) {
            if (o instanceof EntityContraptionBase || o.noClip) continue;
            if (o.posY < box.maxY - 0.75 - Math.abs(dy)) continue;            // only things on top
            o.setPosition(o.posX, Math.max(o.posY + dy, box.maxY + dy), o.posZ);
            o.motionY = Math.max(0, o.motionY);
            o.fallDistance = 0;
            o.onGround = true;
        }
    }

    @Override
    public void collectCollisions(AxisAlignedBB aabb, List<AxisAlignedBB> collisions) {
        EntityContraptionPulley e = this.load();
        if (e == null || e.contraption == null || !aabb.intersects(e.getEntityBoundingBox())) return;
        double x = e.posX - 0.5, y = e.posY - 0.5, z = e.posZ - 0.5;
        for (Map.Entry<BlockPos, IBlockState> b : e.contraption.blocks.entrySet()) {
            AxisAlignedBB bb = b.getValue().getCollisionBoundingBox(e.contraption, b.getKey());
            if (bb == null) continue;
            bb = bb.offset(b.getKey().getX() + x, b.getKey().getY() + y, b.getKey().getZ() + z);
            if (bb.intersects(aabb)) collisions.add(bb);
        }
    }

    @Override
    public void destroy() {
        super.destroy();
        if (this.running && !this.world.isRemote) {
            EntityContraptionPulley e = this.load();
            if (e != null && e.contraption != null) { e.placeBlocks(-(Math.round(this.offset) - e.startOffset)); e.setDead(); }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setFloat("Offset", this.offset);
        nbt.setBoolean("Running", this.running);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.offset = this.prevOffset = nbt.getFloat("Offset");
        this.running = nbt.getBoolean("Running");
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);
        buf.writeFloat(this.offset);
        buf.writeBoolean(this.running);
    }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);
        this.offset = buf.readFloat();
        this.running = buf.readBoolean();
    }
}
