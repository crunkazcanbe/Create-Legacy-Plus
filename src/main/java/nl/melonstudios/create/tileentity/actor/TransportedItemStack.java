package nl.melonstudios.create.tileentity.actor;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;

import java.util.Random;

/**
 * One item stack riding a belt (Create's TransportedItemStack, MIT, commit 6cd9c9be).
 * Positions are block-local: beltPosition runs 0..1 along the belt's +axis (0.5 = segment centre),
 * sideOffset is the world offset across the belt (along the other horizontal axis).
 */
public class TransportedItemStack {
    private static final Random R = new Random();

    public ItemStack stack;
    public float beltPosition, prevBeltPosition;
    public float sideOffset, prevSideOffset;
    public int angle;
    /** the belt block it was put on (BlockPos#toLong) and the direction it was moving in, for Create's insertion spacing */
    public long insertedAt;
    public EnumFacing insertedFrom = EnumFacing.UP;
    /** held by a processor (press/deployer/spout) or a tunnel at the segment centre; synced so clients don't move it */
    public boolean locked;

    public TransportedItemStack(ItemStack stack) {
        this.stack = stack;
        this.angle = R.nextInt(360);
        this.sideOffset = this.prevSideOffset = this.getTargetSideOffset();
    }

    public float getTargetSideOffset() {
        return (this.angle - 180) / (360 * 3f);
    }

    public NBTTagCompound write() {
        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("Item", this.stack.writeToNBT(new NBTTagCompound()));
        nbt.setFloat("Pos", this.beltPosition);
        nbt.setFloat("PrevPos", this.prevBeltPosition);
        nbt.setFloat("Offset", this.sideOffset);
        nbt.setFloat("PrevOffset", this.prevSideOffset);
        nbt.setInteger("Angle", this.angle);
        nbt.setLong("InAt", this.insertedAt);
        nbt.setByte("InDirection", (byte) this.insertedFrom.getIndex());
        if (this.locked) nbt.setBoolean("Locked", true);
        return nbt;
    }

    public static TransportedItemStack read(NBTTagCompound nbt) {
        TransportedItemStack t = new TransportedItemStack(new ItemStack(nbt.getCompoundTag("Item")));
        t.beltPosition = nbt.getFloat("Pos");
        t.prevBeltPosition = nbt.getFloat("PrevPos");
        t.sideOffset = nbt.getFloat("Offset");
        t.prevSideOffset = nbt.getFloat("PrevOffset");
        t.angle = nbt.getInteger("Angle");
        t.insertedAt = nbt.getLong("InAt");
        t.insertedFrom = EnumFacing.getFront(nbt.getByte("InDirection"));
        t.locked = nbt.getBoolean("Locked");
        return t;
    }
}
