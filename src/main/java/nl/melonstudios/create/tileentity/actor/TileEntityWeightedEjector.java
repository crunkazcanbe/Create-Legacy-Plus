package nl.melonstudios.create.tileentity.actor;

import com.melonstudios.melonlib.misc.AABB;
import com.melonstudios.melonlib.network.TrackedByteBuf;
import io.netty.buffer.ByteBuf;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.EntityLauncher;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Create's ejector cycle: lid = 1 is open (just fired), it winds down at a speed set by rpm; at 0 it is cocked and fires
 * as soon as something is on the plate. Items then fly the launcher's arc (rendered) and drop into the target's
 * inventory, or onto the ground there.
 */
public class TileEntityWeightedEjector extends TileEntityKinetic {
    public final EntityLauncher launcher = new EntityLauncher(4, 0);
    public ItemStack held = ItemStack.EMPTY;
    public float lid, prevLid;
    public final List<Flying> flying = new ArrayList<>();
    private final IItemHandler plate = new Plate();

    public static class Flying {
        public ItemStack stack; public float t;
        Flying(ItemStack s, float t) { this.stack = s; this.t = t; }
    }

    public EnumFacing facing() { return this.getState().getValue(BlockHorizontal.FACING); }

    public BlockPos target() {
        EnumFacing f = this.facing();
        return this.pos.offset(f, this.launcher.horizontal()).up(this.launcher.vertical());
    }

    public void setTarget(int h, int v) { this.launcher.set(Math.max(1, Math.min(32, h)), Math.max(-8, Math.min(16, v))); this.changed(); }

    public void changed() { this.markDirty(); if (this.world != null && !this.world.isRemote) this.sync(); }

    @Override
    public void tick() {
        super.tick();
        NBTTagCompound p = this.pending;
        if (p != null) { this.pending = null; this.load(p); }
        this.prevLid = this.lid;
        float rpm = Math.abs(this.getSpeed());
        for (Iterator<Flying> it = this.flying.iterator(); it.hasNext(); ) {
            Flying f = it.next();
            f.t += 1;
            if (f.t < this.launcher.flyingTicks()) continue;
            it.remove();
            if (!this.world.isRemote) this.land(f.stack);
        }
        if (rpm == 0) return;
        if (this.lid > 0) { this.lid = Math.max(0, this.lid - rpm / 2048F); return; }   // winding down
        if (this.world.isRemote) return;
        AxisAlignedBB top = new AxisAlignedBB(this.pos.up()).expand(0, -0.5, 0);
        List<Entity> riders = this.world.getEntitiesWithinAABB(Entity.class, top, e -> e instanceof EntityLivingBase || e instanceof EntityItem);
        for (Entity e : riders) if (e instanceof EntityItem && this.held.isEmpty()) { this.held = ((EntityItem) e).getItem().copy(); e.setDead(); }
        boolean living = riders.stream().anyMatch(e -> e instanceof EntityLivingBase && !e.isSneaking());
        if (this.held.isEmpty() && !living) return;
        for (Entity e : riders) if (e instanceof EntityLivingBase && !e.isSneaking()) {
            e.setPosition(this.pos.getX() + 0.5, this.pos.getY() + 13 / 16.0, this.pos.getZ() + 0.5);
            this.launcher.applyMotion(e, this.facing());
        }
        if (!this.held.isEmpty()) { this.flying.add(new Flying(this.held, 0)); this.held = ItemStack.EMPTY; }
        this.lid = 1;
        this.world.playSound(null, this.pos, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.4F, 1.6F);
        this.changed();
    }

    private void land(ItemStack s) {
        BlockPos t = this.target();
        TileEntity te = this.world.getTileEntity(t);
        if (te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP))
            s = ItemHandlerHelper.insertItemStacked(te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP), s, false);
        if (s.isEmpty()) return;
        Vec3d p = this.launcher.globalPos(this.launcher.flyingTicks(), this.facing(), this.pos);
        EntityItem e = new EntityItem(this.world, p.x, p.y, p.z, s);
        e.motionX = e.motionY = e.motionZ = 0;
        this.world.spawnEntity(e);
    }

    private class Plate implements IItemHandler {
        public int getSlots() { return 1; }
        public ItemStack getStackInSlot(int slot) { return held; }
        public int getSlotLimit(int slot) { return 64; }
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!held.isEmpty() || stack.isEmpty()) return stack;
            if (!simulate) { held = stack.copy(); changed(); }
            return ItemStack.EMPTY;
        }
        public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY || super.hasCapability(cap, side);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        return cap == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? (T) this.plate : super.getCapability(cap, side);
    }

    private NBTTagCompound state() {
        NBTTagCompound t = new NBTTagCompound();
        t.setInteger("H", this.launcher.horizontal()); t.setInteger("V", this.launcher.vertical());
        t.setFloat("Lid", this.lid);
        t.setTag("Held", this.held.writeToNBT(new NBTTagCompound()));
        NBTTagList fl = new NBTTagList();
        for (Flying f : this.flying) { NBTTagCompound c = f.stack.writeToNBT(new NBTTagCompound()); c.setFloat("T", f.t); fl.appendTag(c); }
        t.setTag("Flying", fl);
        return t;
    }

    private void load(NBTTagCompound t) {
        if (t.hasKey("H")) this.launcher.set(t.getInteger("H"), t.getInteger("V"));
        this.lid = t.getFloat("Lid");
        this.held = new ItemStack(t.getCompoundTag("Held"));
        this.flying.clear();
        NBTTagList fl = t.getTagList("Flying", 10);
        for (int i = 0; i < fl.tagCount(); i++) this.flying.add(new Flying(new ItemStack(fl.getCompoundTagAt(i)), fl.getCompoundTagAt(i).getFloat("T")));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) { super.writeToNBT(nbt); nbt.setTag("Ejector", this.state()); return nbt; }

    @Override
    public void readFromNBT(NBTTagCompound nbt) { super.readFromNBT(nbt); this.load(nbt.getCompoundTag("Ejector")); }

    private volatile NBTTagCompound pending;

    @Override
    public void writePacket(TrackedByteBuf buf) throws IOException { super.writePacket(buf); ByteBufUtils.writeTag(buf.internal(), this.state()); }

    @Override
    public void readPacket(ByteBuf buf) throws IOException { super.readPacket(buf); this.pending = ByteBufUtils.readTag(buf); }

    @Override
    protected AxisAlignedBB createRenderBoundingBox() { return AABB.wrap(this.pos, 34); }
}
