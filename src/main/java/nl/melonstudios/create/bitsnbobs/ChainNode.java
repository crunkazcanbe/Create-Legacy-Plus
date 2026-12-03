package nl.melonstudios.create.bitsnbobs;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.Objects;

/**
 * One cogwheel in a chain drive. Based on Create: Bits 'n' Bobs by Industrialists of Create (MIT) - their
 * PlacingCogwheelNode (side == 0, world position) and PathedCogwheelNode (side = +-1, position relative to the
 * chain's controller) folded into one immutable class.
 */
public final class ChainNode {
    public final BlockPos pos;
    public final EnumFacing.Axis axis;
    public final boolean large;
    /** base Create small cogs: the chain sits on the teeth, 1/8 block further out than a flanged groove */
    public final boolean smallOffset;
    /** which way round the cog the chain wraps (+1 / -1); 0 while placing */
    public final int side;

    public ChainNode(BlockPos pos, EnumFacing.Axis axis, boolean large, boolean smallOffset, int side) {
        this.pos = pos.toImmutable();
        this.axis = axis;
        this.large = large;
        this.smallOffset = smallOffset;
        this.side = side;
    }

    public ChainNode withSide(int side) { return new ChainNode(this.pos, this.axis, this.large, this.smallOffset, side); }

    public ChainNode at(BlockPos pos) { return new ChainNode(pos, this.axis, this.large, this.smallOffset, this.side); }

    public Vec3d center() { return new Vec3d(this.pos.getX() + 0.5, this.pos.getY() + 0.5, this.pos.getZ() + 0.5); }

    public Vec3d axisVec() { return ChainGeometry.axisVec(this.axis); }

    public double radius() { return this.large ? 1.0 : 0.5; }

    /** rotation ratio factor: speed along the chain = cog speed * sideFactor */
    public float sideFactor() { return this.side * (this.large ? 1.0F : 0.5F); }

    public double dist(ChainNode o) { return this.center().distanceTo(o.center()); }

    /** same cog shape (the chain still fits if the block at this spot is swapped for an equal one) */
    public boolean sameShape(ChainNode o) {
        return o != null && o.large == this.large && o.axis == this.axis && o.smallOffset == this.smallOffset;
    }

    public NBTTagCompound write() {
        NBTTagCompound t = new NBTTagCompound();
        t.setBoolean("Side", this.side == 1);
        t.setBoolean("IsLarge", this.large);
        t.setBoolean("OffsetForSmallCogwheel", this.smallOffset);
        t.setInteger("OffsetX", this.pos.getX());
        t.setInteger("OffsetY", this.pos.getY());
        t.setInteger("OffsetZ", this.pos.getZ());
        t.setInteger("RotationAxis", this.axis.ordinal());
        return t;
    }

    public static ChainNode read(NBTTagCompound t) {
        int a = t.getInteger("RotationAxis");
        EnumFacing.Axis axis = a >= 0 && a < 3 ? EnumFacing.Axis.values()[a] : EnumFacing.Axis.Y;
        boolean large = t.getBoolean("IsLarge");
        boolean offset = t.hasKey("OffsetForSmallCogwheel") ? t.getBoolean("OffsetForSmallCogwheel") : !large;
        return new ChainNode(new BlockPos(t.getInteger("OffsetX"), t.getInteger("OffsetY"), t.getInteger("OffsetZ")),
                axis, large, offset, t.getBoolean("Side") ? 1 : -1);
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof ChainNode)) return false;
        ChainNode n = (ChainNode) o;
        return n.side == this.side && n.large == this.large && n.smallOffset == this.smallOffset && n.axis == this.axis && n.pos.equals(this.pos);
    }

    @Override
    public int hashCode() { return Objects.hash(this.pos, this.axis, this.large, this.smallOffset, this.side); }

    @Override
    public String toString() { return "ChainNode" + this.pos + this.axis + (this.large ? "L" : "S") + this.side; }
}
