package nl.melonstudios.create.entity;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.block.actor.BlockGantryShaft;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.GluedSurface;
import nl.melonstudios.create.kinetics.contraption.TrackedPouf;
import nl.melonstudios.create.tileentity.actor.TileEntityGantryShaft;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

/** a gantry carriage and its load riding a line of gantry shafts (Create's GantryContraptionEntity.checkPinionShaft) */
public class EntityContraptionGantry extends EntityContraptionBase {
    private static final DataParameter<Float> TRAVEL = EntityDataManager.createKey(EntityContraptionGantry.class, DataSerializers.FLOAT);
    public Contraption contraption;
    public BlockPos start = BlockPos.ORIGIN;
    public EnumFacing facing = EnumFacing.UP;          // carriage facing: away from the shaft
    public EnumFacing.Axis line = EnumFacing.Axis.X;   // the shaft line
    private double travel;

    public EntityContraptionGantry(World world) { super(world); this.setSize(1, 1); }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(TRAVEL, 0F);
    }

    public void init(Contraption c, BlockPos start, EnumFacing facing, EnumFacing.Axis line) {
        this.contraption = c; this.start = start; this.facing = facing; this.line = line;
        this.follow();
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
    }

    private EnumFacing pos() { return EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, this.line); }

    private void follow() {
        EnumFacing p = this.pos();
        this.setPositionInternal(this.start.getX() + 0.5 + p.getFrontOffsetX() * this.travel,
                this.start.getY() + 0.5 + p.getFrontOffsetY() * this.travel, this.start.getZ() + 0.5 + p.getFrontOffsetZ() * this.travel);
    }

    @Nullable
    @Override
    public Contraption attachedContraption() { return this.contraption; }

    private double coord(double x, double y, double z) { return this.line == EnumFacing.Axis.X ? x : this.line == EnumFacing.Axis.Y ? y : z; }

    @Override
    public void onUpdate() {
        super.onUpdate();
        this.setFire(0);
        if (this.contraption == null) { if (!this.world.isRemote) this.setDead(); return; }
        if (this.world.isRemote) { this.travel = this.dataManager.get(TRAVEL); this.follow(); return; }
        BlockPos shaftPos = new BlockPos(this.posX, this.posY, this.posZ).offset(this.facing.getOpposite());
        TileEntity te = this.world.getTileEntity(shaftPos);
        IBlockState s = this.world.getBlockState(shaftPos);
        if (!(te instanceof TileEntityGantryShaft) || !(s.getBlock() instanceof BlockGantryShaft)) { this.disassemble(); return; }
        TileEntityGantryShaft shaft = (TileEntityGantryShaft) te;
        EnumFacing dir = s.getValue(BlockGantryShaft.FACING);
        float pin = shaft.pinionSpeed();
        if (s.getValue(BlockGantryShaft.POWERED) || pin == 0) { this.disassemble(); return; }
        int step = dir.getAxisDirection().getOffset();
        double delta = pin * step;                       // along the positive line axis
        double cur = this.coord(this.posX, this.posY, this.posZ), next = cur + delta;
        if ((MathHelper.floor(cur) + 0.5 < next) != (pin * step < 0))
            if (!shaft.canAssembleOn()) { this.disassemble(); return; }
        if (!this.fits(this.travel + delta)) { this.disassemble(); return; }
        this.travel += delta;
        this.dataManager.set(TRAVEL, (float) this.travel);
        this.follow();
        // Redstone Contacts ride gantries (Create's ContactMovementBehaviour); ponytail: other actors need stalling first
        if (!this.contraption.actors.isEmpty()) {
            if (this.contactAccessor == null) this.contactAccessor = new nl.melonstudios.create.kinetics.contraption.accessor.CAccessorYaw(this.contraption, () -> { });
            this.contactAccessor.at(this.posX, this.posY, this.posZ, 0F).tickActors(this.world, a -> a instanceof nl.melonstudios.create.tileentity.redstone.TileEntityRedstoneContact);
        }
    }

    private nl.melonstudios.create.kinetics.contraption.accessor.CAccessorYaw contactAccessor;

    /** every cell the load would touch at this travel is free? */
    private boolean fits(double t) {
        EnumFacing p = this.pos();
        for (BlockPos b : this.contraption.blocks.keySet()) {
            BlockPos base = this.start.add(b);
            double c = this.coord(base.getX(), base.getY(), base.getZ()) + t;
            for (int v : new int[]{MathHelper.floor(c), MathHelper.floor(c + 0.999)}) {
                int d = v - (int) this.coord(base.getX(), base.getY(), base.getZ());
                BlockPos cell = base.add(p.getFrontOffsetX() * d, p.getFrontOffsetY() * d, p.getFrontOffsetZ() * d);
                IBlockState st = this.world.getBlockState(cell);
                if (!st.getBlock().isAir(st, this.world, cell) && !st.getBlock().isReplaceable(this.world, cell)) return false;
            }
        }
        return true;
    }

    private void disassemble() {
        int k = (int) Math.round(this.travel);
        if (!this.fits(k)) k = (int) Math.floor(this.travel);
        if (!this.fits(k)) k = (int) Math.ceil(this.travel);
        this.placeAt(k);
        this.world.playSound(null, this.start, SoundInit.contraption_disassemble, SoundCategory.BLOCKS, 1.0F, 1.0F);
    }

    @Override
    public void placeBlocks() { this.placeAt((int) Math.round(this.travel)); }

    private void placeAt(int k) {
        if (this.contraption == null) { this.setDead(); return; }
        EnumFacing p = this.pos();
        BlockPos self = this.start.add(p.getFrontOffsetX() * k, p.getFrontOffsetY() * k, p.getFrontOffsetZ() * k);
        for (Map.Entry<BlockPos, IBlockState> e : this.contraption.blocks.entrySet()) {
            BlockPos at = self.add(e.getKey());
            this.world.setBlockState(at, e.getValue());
            this.world.removeTileEntity(at);
            TileEntity te = this.contraption.tileEntities.get(e.getKey());
            if (te != null) {
                te.setPos(at);
                TileEntity copy = TileEntity.create(this.world, te.writeToNBT(new NBTTagCompound()));
                if (copy != null) { copy.validate(); this.world.setTileEntity(at, copy); copy.markDirty(); }
            }
        }
        nl.melonstudios.create.entity.EntityGlueBox.respawn(this.world, this.contraption.glueBoxes, self::add);
        for (GluedSurface g : this.contraption.gluedSurfaces) {
            EntityGlue glue = new EntityGlue(this.world, new GluedSurface(self.add(g.pos), g.side));
            glue.wasCovered = true;
            this.world.spawnEntity(glue);
        }
        for (TrackedPouf pf : this.contraption.poufs) if (pf.entity != null) this.world.removeEntity(pf.entity);
        this.contraption = null;
        this.setDead();
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void applyRenderTransforms(float pt) {
        GlStateManager.translate(MathHelper.clampedLerp(this.prevPosX, this.posX, pt),
                MathHelper.clampedLerp(this.prevPosY, this.posY, pt), MathHelper.clampedLerp(this.prevPosZ, this.posZ, pt));
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
    }

    private NBTTagCompound state() {
        NBTTagCompound t = new NBTTagCompound();
        t.setLong("Start", this.start.toLong());
        t.setInteger("Facing", this.facing.getIndex());
        t.setInteger("Line", this.line.ordinal());
        t.setDouble("Travel", this.travel);
        return t;
    }

    private void loadState(NBTTagCompound t) {
        this.start = BlockPos.fromLong(t.getLong("Start"));
        this.facing = EnumFacing.getFront(t.getInteger("Facing"));
        this.line = EnumFacing.Axis.values()[t.getInteger("Line")];
        this.travel = t.getDouble("Travel");
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound c) {
        this.loadState(c.getCompoundTag("Gantry"));
        if (!c.hasKey("Contraption")) { this.contraption = null; return; }
        this.contraption = new Contraption(this);
        this.contraption.loadNBT(c.getCompoundTag("Contraption"));
        this.dataManager.set(TRAVEL, (float) this.travel);
        super.readEntityFromNBT(c);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound c) {
        if (this.contraption != null) c.setTag("Contraption", this.contraption.saveNBT(new NBTTagCompound()));
        c.setTag("Gantry", this.state());
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        PacketBuffer pb = new PacketBuffer(buf);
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
            throw new RuntimeException("Failed to read gantry spawn data", e);
        }
        super.readSpawnData(buf);
        this.follow();
        this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
    }

    @Override
    public World getWorld() { return this.world; }

    @Override
    public int getCombinedLight(BlockPos contraptionPos, int min) { return this.world.getCombinedLight(this.getPosition(), min); }
}
