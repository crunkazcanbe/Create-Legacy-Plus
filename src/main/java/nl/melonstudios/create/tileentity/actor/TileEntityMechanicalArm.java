package nl.melonstudios.create.tileentity.actor;

import com.melonstudios.melonlib.misc.StackUtil;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.kinetics.arm.ArmAngles;
import nl.melonstudios.create.tileentity.TileEntityKinetic;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Mechanical Arm: loops over its input points, takes a stack an output can accept, carries it over and inserts it.
 * Movement time depends on speed. Phases: 0 idle, 1 going to input, 2 carrying to output, 3 returning.
 */
public class TileEntityMechanicalArm extends TileEntityKinetic {
    public static final int RANGE = 5;
    public final List<BlockPos> inputs = new ArrayList<>();
    public final List<BlockPos> outputs = new ArrayList<>();
    public ItemStack held = ItemStack.EMPTY;
    public int phase = 0;
    public float progress = 0, prevProgress = 0;
    @Nullable public BlockPos from, to;                 // what the arm is moving between (null = rest pose)
    private int inIdx, outIdx, cooldown;
    private BlockPos chosenOut;

    public void loadPoints(NBTTagList list, BlockPos armPos) {
        this.inputs.clear(); this.outputs.clear();
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            BlockPos p = BlockPos.fromLong(t.getLong("Pos"));
            if (p.distanceSq(armPos) > RANGE * RANGE + 1) continue;
            (t.getBoolean("Output") ? this.outputs : this.inputs).add(p);
        }
        this.sync();
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isVirtual() || this.world == null) return;
        this.prevProgress = this.progress;
        float speed = Math.abs(this.getSpeed());
        if (speed == 0) return;
        if (this.phase != 0) {
            this.progress = Math.min(1, this.progress + Math.max(0.01F, speed / 64F * 0.06F));
            if (this.world.isRemote || this.progress < 1) return;
            this.arrive();
            return;
        }
        if (this.world.isRemote || this.cooldown-- > 0) return;
        this.cooldown = 5;
        this.searchJob();
    }

    private void searchJob() {
        if (this.inputs.isEmpty() || this.outputs.isEmpty()) return;
        for (int i = 0; i < this.inputs.size(); i++) {
            BlockPos in = this.inputs.get((this.inIdx + i) % this.inputs.size());
            IItemHandler src = handler(in);
            if (src == null) continue;
            for (int s = 0; s < src.getSlots(); s++) {
                ItemStack peek = src.extractItem(s, 64, true);
                if (peek.isEmpty()) continue;
                BlockPos out = this.findOutput(peek);
                if (out == null) continue;
                this.inIdx = (this.inIdx + i + 1) % this.inputs.size();
                this.chosenOut = out;
                this.move(this.to, in, 1);
                return;
            }
        }
    }

    @Nullable
    private BlockPos findOutput(ItemStack stack) {
        for (int i = 0; i < this.outputs.size(); i++) {
            BlockPos out = this.outputs.get((this.outIdx + i) % this.outputs.size());
            IItemHandler dst = handler(out);
            if (dst == null) continue;
            ItemStack rest = stack.copy();
            for (int s = 0; s < dst.getSlots() && !rest.isEmpty(); s++) rest = dst.insertItem(s, rest, true);
            if (rest.getCount() < stack.getCount()) { this.outIdx = (this.outIdx + i + 1) % this.outputs.size(); return out; }
        }
        return null;
    }

    private void arrive() {
        if (this.phase == 1) {                                         // at the input: grab
            IItemHandler src = handler(this.to);
            if (src != null && this.chosenOut != null) {
                for (int s = 0; s < src.getSlots() && this.held.isEmpty(); s++) {
                    ItemStack peek = src.extractItem(s, 64, true);
                    if (peek.isEmpty()) continue;
                    int fits = this.fits(this.chosenOut, peek);
                    if (fits > 0) this.held = src.extractItem(s, fits, false);
                }
            }
            if (!this.held.isEmpty()) { this.move(this.to, this.chosenOut, 2); return; }
            this.move(this.to, null, 3);
        } else if (this.phase == 2) {                                  // at the output: drop
            IItemHandler dst = handler(this.to);
            ItemStack rest = this.held;
            if (dst != null) for (int s = 0; s < dst.getSlots() && !rest.isEmpty(); s++) rest = dst.insertItem(s, rest, false);
            this.held = rest;
            if (!this.held.isEmpty()) {                                // didn't all fit: try another output next time
                BlockPos other = this.findOutput(this.held);
                if (other != null) { this.move(this.to, other, 2); return; }
            }
            this.move(this.to, null, 3);
        } else {
            this.phase = 0; this.from = this.to = null; this.progress = this.prevProgress = 0;
            this.sync();
        }
    }

    private int fits(BlockPos out, ItemStack stack) {
        IItemHandler dst = handler(out);
        if (dst == null) return 0;
        ItemStack rest = stack.copy();
        for (int s = 0; s < dst.getSlots() && !rest.isEmpty(); s++) rest = dst.insertItem(s, rest, true);
        return stack.getCount() - rest.getCount();
    }

    private void move(@Nullable BlockPos from, @Nullable BlockPos to, int phase) {
        this.from = from; this.to = to; this.phase = phase; this.progress = this.prevProgress = 0;
        this.sync();
    }

    @Nullable
    private IItemHandler handler(@Nullable BlockPos p) {
        if (p == null || !this.world.isBlockLoaded(p)) return null;
        TileEntity te = this.world.getTileEntity(p);
        if (te == null) return null;
        if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP))
            return te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP);
        if (te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null))
            return te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, null);
        return null;
    }

    /** client: current joint angles */
    public ArmAngles angles(float pt) {
        ArmAngles a = this.from == null ? ArmAngles.REST : ArmAngles.towards(this.pos, this.from);
        ArmAngles b = this.to == null ? ArmAngles.REST : ArmAngles.towards(this.pos, this.to);
        if (this.phase == 0) return ArmAngles.REST;
        return a.lerp(b, this.prevProgress + (this.progress - this.prevProgress) * pt);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        NBTTagList pts = new NBTTagList();
        for (BlockPos p : this.inputs) { NBTTagCompound t = new NBTTagCompound(); t.setLong("Pos", p.toLong()); pts.appendTag(t); }
        for (BlockPos p : this.outputs) { NBTTagCompound t = new NBTTagCompound(); t.setLong("Pos", p.toLong()); t.setBoolean("Output", true); pts.appendTag(t); }
        nbt.setTag("ArmPoints", pts);
        if (!this.held.isEmpty()) nbt.setTag("Held", this.held.writeToNBT(new NBTTagCompound()));
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.inputs.clear(); this.outputs.clear();
        NBTTagList pts = nbt.getTagList("ArmPoints", 10);
        for (int i = 0; i < pts.tagCount(); i++) {
            NBTTagCompound t = pts.getCompoundTagAt(i);
            (t.getBoolean("Output") ? this.outputs : this.inputs).add(BlockPos.fromLong(t.getLong("Pos")));
        }
        this.held = nbt.hasKey("Held") ? new ItemStack(nbt.getCompoundTag("Held")) : ItemStack.EMPTY;
        this.phase = 0; this.from = this.to = null;
    }

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException {
        super.writePacket(buf);
        buf.writeByte(this.phase);
        buf.writeLong(this.from == null ? Long.MIN_VALUE : this.from.toLong());
        buf.writeLong(this.to == null ? Long.MIN_VALUE : this.to.toLong());
        if (this.held.isEmpty()) buf.writeBoolean(false);
        else { buf.writeBoolean(true); StackUtil.writeItemStack(this.held, buf, true, true); }
    }

    @Override
    public void readPacket(ByteBuf buf) throws IOException {
        super.readPacket(buf);
        int ph = buf.readByte();
        long f = buf.readLong(), t = buf.readLong();
        BlockPos nf = f == Long.MIN_VALUE ? null : BlockPos.fromLong(f), nt = t == Long.MIN_VALUE ? null : BlockPos.fromLong(t);
        if (ph != this.phase || !java.util.Objects.equals(nt, this.to)) { this.progress = this.prevProgress = 0; }
        this.phase = ph; this.from = nf; this.to = nt;
        this.held = buf.readBoolean() ? StackUtil.readItemStack(buf, true, true) : ItemStack.EMPTY;
    }

    @Override
    protected AxisAlignedBB createRenderBoundingBox() {
        return new AxisAlignedBB(this.pos).grow(3);
    }
}
