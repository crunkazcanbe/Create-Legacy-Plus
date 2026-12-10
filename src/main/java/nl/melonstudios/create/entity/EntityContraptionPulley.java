package nl.melonstudios.create.entity;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.GluedSurface;
import nl.melonstudios.create.kinetics.contraption.TrackedPouf;
import nl.melonstudios.create.tileentity.actor.TileEntityRopePulley;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

/** the load hanging from a running Rope Pulley; it follows the pulley's rope length every tick (both sides) */
public class EntityContraptionPulley extends EntityContraptionBase {
    public Contraption contraption;
    public BlockPos pulleyPos = BlockPos.ORIGIN, start = BlockPos.ORIGIN;   // start = where the load's origin block was
    public int startOffset;                                                // pulley rope length when it was picked up
    private int minX, minY, minZ, maxX, maxY, maxZ;

    public EntityContraptionPulley(World world) { super(world); this.setSize(1, 1); }

    public void init(Contraption c, BlockPos pulley, BlockPos start, int startOffset) {
        this.contraption = c;
        this.pulleyPos = pulley;
        this.start = start;
        this.startOffset = startOffset;
        this.bounds();
        this.follow(startOffset);
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
    }

    private void bounds() {
        this.minX = this.minY = this.minZ = Integer.MAX_VALUE;
        this.maxX = this.maxY = this.maxZ = Integer.MIN_VALUE;
        if (this.contraption == null) return;
        for (BlockPos p : this.contraption.blocks.keySet()) {
            this.minX = Math.min(this.minX, p.getX()); this.maxX = Math.max(this.maxX, p.getX());
            this.minY = Math.min(this.minY, p.getY()); this.maxY = Math.max(this.maxY, p.getY());
            this.minZ = Math.min(this.minZ, p.getZ()); this.maxZ = Math.max(this.maxZ, p.getZ());
        }
    }

    /** how far below where it was picked up the load hangs now */
    public double drop(float offset) { return offset - this.startOffset; }

    public void follow(float offset) {
        this.setPositionInternal(this.start.getX() + 0.5, this.start.getY() + 0.5 - this.drop(offset), this.start.getZ() + 0.5);
    }

    @Override
    public AxisAlignedBB getEntityBoundingBox() {
        if (this.contraption == null || this.minX == Integer.MAX_VALUE) return super.getEntityBoundingBox();
        double x = this.posX - 0.5, y = this.posY - 0.5, z = this.posZ - 0.5;
        return new AxisAlignedBB(x + this.minX, y + this.minY, z + this.minZ, x + this.maxX + 1, y + this.maxY + 1, z + this.maxZ + 1);
    }

    @Nullable
    @Override
    public Contraption attachedContraption() { return this.contraption; }

    @Override
    public void onUpdate() {
        super.onUpdate();
        this.setFire(0);
        if (this.contraption == null) { if (!this.world.isRemote) this.setDead(); return; }
        TileEntity te = this.world.getTileEntity(this.pulleyPos);
        if (te instanceof TileEntityRopePulley) {
            ((TileEntityRopePulley) te).bind(this);
            this.follow(((TileEntityRopePulley) te).offset);
        } else if (!this.world.isRemote && this.world.isBlockLoaded(this.pulleyPos)) {
            this.placeBlocks(MathHelper.floor(this.posY - this.start.getY()));   // pulley broken: drop the load where it is
            this.setDead();
        }
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void applyRenderTransforms(float pt) {
        GlStateManager.translate(
                MathHelper.clampedLerp(this.prevPosX, this.posX, pt),
                MathHelper.clampedLerp(this.prevPosY, this.posY, pt),
                MathHelper.clampedLerp(this.prevPosZ, this.posZ, pt));
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
    }

    /** all contraption cells, shifted dy blocks (negative = down), are free? */
    public boolean fits(double dy) {
        for (BlockPos b : this.contraption.blocks.keySet()) {
            double y0 = this.start.getY() + b.getY() + dy;
            for (int cy : new int[]{MathHelper.floor(y0), MathHelper.floor(y0 + 0.999)}) {
                BlockPos c = new BlockPos(this.start.getX() + b.getX(), cy, this.start.getZ() + b.getZ());
                IBlockState s = this.world.getBlockState(c);
                if (!s.getBlock().isAir(s, this.world, c) && !s.getBlock().isReplaceable(this.world, c)) return false;
            }
        }
        return true;
    }

    @Override
    public void placeBlocks() { this.placeBlocks(MathHelper.floor(this.posY - this.start.getY())); }

    /** set the load down shifted dy whole blocks from where it was picked up */
    public void placeBlocks(int dy) {
        if (this.contraption == null) return;
        BlockPos self = this.start.up(dy);
        for (Map.Entry<BlockPos, IBlockState> e : this.contraption.blocks.entrySet()) {
            BlockPos pos = self.add(e.getKey());
            this.world.setBlockState(pos, e.getValue());
            this.world.removeTileEntity(pos);
            TileEntity te = this.contraption.tileEntities.get(e.getKey());
            if (te != null) {
                te.setPos(pos);
                TileEntity copy = TileEntity.create(this.world, te.writeToNBT(new NBTTagCompound()));
                if (copy != null) { copy.validate(); this.world.setTileEntity(pos, copy); copy.markDirty(); }
            }
        }
        nl.melonstudios.create.entity.EntityGlueBox.respawn(this.world, this.contraption.glueBoxes, self::add);
        for (GluedSurface s : this.contraption.gluedSurfaces) {
            EntityGlue glue = new EntityGlue(this.world, new GluedSurface(self.add(s.pos), s.side));
            glue.wasCovered = true;
            this.world.spawnEntity(glue);
        }
        for (TrackedPouf p : this.contraption.poufs) if (p.entity != null) this.world.removeEntity(p.entity);
        this.contraption = null;
        this.setDead();
    }

    private NBTTagCompound state() {
        NBTTagCompound t = new NBTTagCompound();
        t.setLong("Pulley", this.pulleyPos.toLong());
        t.setLong("Start", this.start.toLong());
        t.setInteger("StartOffset", this.startOffset);
        return t;
    }

    private void loadState(NBTTagCompound t) {
        this.pulleyPos = BlockPos.fromLong(t.getLong("Pulley"));
        this.start = BlockPos.fromLong(t.getLong("Start"));
        this.startOffset = t.getInteger("StartOffset");
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound c) {
        if (!c.hasKey("Contraption")) { this.contraption = null; return; }
        this.contraption = new Contraption(this);
        this.contraption.loadNBT(c.getCompoundTag("Contraption"));
        this.loadState(c.getCompoundTag("Pulley"));
        this.bounds();
        super.readEntityFromNBT(c);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound c) {
        if (this.contraption != null) c.setTag("Contraption", this.contraption.saveNBT(new NBTTagCompound()));
        c.setTag("Pulley", this.state());
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        PacketBuffer pb = new PacketBuffer(buf);
        // a load that was just set down has no contraption left: send an empty one, the client drops it
        pb.writeCompoundTag(this.contraption == null ? new NBTTagCompound() : this.contraption.saveNBT(new NBTTagCompound()));
        pb.writeCompoundTag(this.state());
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        try {
            PacketBuffer pb = new PacketBuffer(buf);
            NBTTagCompound ct = Objects.requireNonNull(pb.readCompoundTag());
            this.loadState(Objects.requireNonNull(pb.readCompoundTag()));
            if (ct.hasNoTags()) { this.contraption = null; return; }
            this.contraption = new Contraption(this);
            this.contraption.loadNBT(ct);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read pulley spawn data", e);
        }
        this.bounds();
        super.readSpawnData(buf);
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
    }

    @Override
    public World getWorld() { return this.world; }

    @Override
    public int getCombinedLight(BlockPos contraptionPos, int min) { return this.world.getCombinedLight(this.getPosition(), min); }
}
