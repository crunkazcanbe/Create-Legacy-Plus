package nl.melonstudios.create.entity;

import io.netty.buffer.ByteBuf;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MoverType;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.common.registry.IEntityAdditionalSpawnData;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/**
 * Create 6 super glue: one box of blocks (corner to corner) that all stick to each other when a contraption assembles.
 * Placed by right-clicking two corners with super glue, removed by left-clicking it with glue. Moving contraptions carry
 * their boxes (Contraption#glueBoxes) and put them back on disassembly.
 */
public class EntityGlueBox extends Entity implements IEntityAdditionalSpawnData {
    public static final int MAX_SIZE = 24;
    private BlockPos min = BlockPos.ORIGIN, max = BlockPos.ORIGIN;

    public EntityGlueBox(World world) { super(world); this.setSize(1F, 1F); this.noClip = true; }

    public EntityGlueBox(World world, BlockPos a, BlockPos b) {
        this(world);
        this.setCorners(a, b);
    }

    private void setCorners(BlockPos a, BlockPos b) {
        this.min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
        this.max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
        this.setPosition((this.min.getX() + this.max.getX() + 1) / 2.0, this.min.getY(), (this.min.getZ() + this.max.getZ() + 1) / 2.0);
    }

    /** block-space box (max exclusive) */
    public AxisAlignedBB box() { return new AxisAlignedBB(this.min, this.max.add(1, 1, 1)); }
    public BlockPos min() { return this.min; }
    public BlockPos max() { return this.max; }

    public boolean contains(BlockPos p) {
        return p.getX() >= this.min.getX() && p.getX() <= this.max.getX() && p.getY() >= this.min.getY() && p.getY() <= this.max.getY()
                && p.getZ() >= this.min.getZ() && p.getZ() <= this.max.getZ();
    }

    @Override
    public void setPosition(double x, double y, double z) {
        this.posX = x; this.posY = y; this.posZ = z;
        if (this.min != null && this.max != null) this.setEntityBoundingBox(this.box());
    }

    @Override public void move(MoverType type, double x, double y, double z) { }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean canBePushed() { return false; }
    @Override public boolean isInRangeToRenderDist(double d) { return false; }   // drawn by CreateOverlays while glue is held
    @Override public void onUpdate() { this.setFire(0); }
    @Override protected void entityInit() { }

    @Override
    protected void readEntityFromNBT(NBTTagCompound c) { this.setCorners(BlockPos.fromLong(c.getLong("Min")), BlockPos.fromLong(c.getLong("Max"))); }

    @Override
    protected void writeEntityToNBT(NBTTagCompound c) { c.setLong("Min", this.min.toLong()); c.setLong("Max", this.max.toLong()); }

    @Override
    public void writeSpawnData(ByteBuf b) { b.writeLong(this.min.toLong()); b.writeLong(this.max.toLong()); }

    @Override
    public void readSpawnData(ByteBuf b) { this.setCorners(BlockPos.fromLong(b.readLong()), BlockPos.fromLong(b.readLong())); }

    // ---- lookups (boxes are few; the world list is scanned, entity chunks do not hold big boxes reliably) ----
    private static World cacheWorld; private static long cacheTime = -1; private static List<EntityGlueBox> cache = new ArrayList<>();

    public static List<EntityGlueBox> all(World w) {
        if (cacheWorld != w || cacheTime != w.getTotalWorldTime()) {
            List<EntityGlueBox> out = new ArrayList<>();
            for (Entity e : w.loadedEntityList) if (e instanceof EntityGlueBox && !e.isDead) out.add((EntityGlueBox) e);
            cache = out; cacheWorld = w; cacheTime = w.getTotalWorldTime();
        }
        return cache;
    }

    public static void invalidate() { cacheTime = -1; }

    /** do two neighbouring blocks share a glue box? */
    public static boolean glued(World w, BlockPos a, BlockPos b) {
        for (EntityGlueBox g : all(w)) if (g.contains(a) && g.contains(b)) return true;
        return false;
    }

    public static List<EntityGlueBox> at(World w, BlockPos p) {
        List<EntityGlueBox> out = new ArrayList<>();
        for (EntityGlueBox g : all(w)) if (g.contains(p)) out.add(g);
        return out;
    }

    // ---- contraptions: boxes stored relative to the anchor as [min, max] pairs ----
    public static void respawn(World w, List<BlockPos[]> boxes, UnaryOperator<BlockPos> transform) {
        for (BlockPos[] b : boxes) w.spawnEntity(new EntityGlueBox(w, transform.apply(b[0]), transform.apply(b[1])));
        invalidate();
    }
}
