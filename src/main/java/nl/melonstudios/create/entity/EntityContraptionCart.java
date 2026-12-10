package nl.melonstudios.create.entity;

import io.netty.buffer.ByteBuf;
import net.minecraft.block.BlockRailBase;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.datasync.DataParameter;
import net.minecraft.network.datasync.DataSerializers;
import net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.GluedSurface;
import nl.melonstudios.create.kinetics.contraption.IContraptionActor;
import nl.melonstudios.create.kinetics.contraption.TrackedPouf;
import nl.melonstudios.create.kinetics.contraption.accessor.CAccessorYaw;
import nl.melonstudios.create.tileentity.TileEntityKinetic;
import nl.melonstudios.create.util.BlockRotationHelper;
import org.joml.Matrix4d;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;

/**
 * Minecart contraption: the blocks a Cart Assembler picked up, riding a minecart as its passenger. Port of Create's
 * OrientedContraptionEntity + MountedContraption (MIT, simibubi &amp; contributors) onto our contraption entity system.
 * Local (0,0,0) is the block that stood on top of the assembler; it rides one block above the cart.
 * <p>Yaw ("travel angle") is the direction of motion in the XZ plane (atan2(z, x), degrees); the blocks are drawn
 * turned by {@code initialYaw - yaw} with the bearing convention, so the side that faced the assembler's direction
 * keeps leading. Modes (Create's CartMovementMode): 0 rotate, 1 rotate + pause actors while turning, 2 rotation locked.
 */
public class EntityContraptionCart extends EntityContraptionBase {
    private static final DataParameter<Float> YAW = EntityDataManager.createKey(EntityContraptionCart.class, DataSerializers.FLOAT);
    public static final int ROTATE = 0, ROTATE_PAUSED = 1, ROTATION_LOCKED = 2;

    public Contraption contraption;
    public float initialYaw, yaw, prevYaw, targetYaw;
    public int mode = ROTATE;
    private CAccessorYaw accessor;
    private boolean everRode;
    private int stallTicks;

    public EntityContraptionCart(World world) {
        super(world);
        this.setSize(1F, 1F);
    }

    @Override
    protected void entityInit() {
        super.entityInit();
        this.dataManager.register(YAW, 0F);
    }

    @Override
    protected RotationPossibility getRotationPossibility() { return RotationPossibility.Y; }

    public void init(Contraption c, int mode, float initialYaw) {
        this.contraption = c;
        this.mode = mode;
        this.initialYaw = this.yaw = this.prevYaw = this.targetYaw = initialYaw;
        this.dataManager.set(YAW, this.yaw);
    }

    /** the travel angle of a horizontal direction (atan2(z, x)) */
    public static float angleOf(EnumFacing f) { return (float) Math.toDegrees(Math.atan2(f.getFrontOffsetZ(), f.getFrontOffsetX())); }

    @Nullable
    @Override
    public Contraption attachedContraption() { return this.contraption; }

    /** angle the blocks are turned by (bearing convention) */
    public float turn(float pt) {
        float y = pt >= 1F ? this.yaw : this.prevYaw + MathHelper.wrapDegrees(this.yaw - this.prevYaw) * pt;
        return this.initialYaw - y;
    }

    @Nullable
    private EntityMinecart cart() {
        Entity e = this.getRidingEntity();
        return e instanceof EntityMinecart ? (EntityMinecart) e : null;
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        this.setFire(0);
        this.prevYaw = this.yaw;
        if (this.contraption == null) { if (!this.world.isRemote) this.setDead(); return; }
        EntityMinecart cart = this.cart();
        if (cart == null) {
            // Create: a mounted contraption that lost its vehicle (cart broken, activator rail) turns back into blocks
            if (!this.world.isRemote && (this.everRode || this.ticksExisted > 5)) this.disassemble(new BlockPos(this.posX, this.posY, this.posZ), this.yaw);
            return;
        }
        this.everRode = true;
        this.setPositionInternal(cart.posX, cart.posY + 1.5, cart.posZ);
        if (this.world.isRemote) {
            this.yaw = this.dataManager.get(YAW);
            return;
        }

        boolean rotating = this.mode != ROTATION_LOCKED && this.updateOrientation(cart);
        this.dataManager.set(YAW, this.yaw);

        if (this.accessor == null) this.accessor = new CAccessorYaw(this.contraption, () -> this.stallTicks = 2);
        this.accessor.at(this.posX, this.posY, this.posZ, this.turn(1F));
        if (!rotating || this.mode != ROTATE_PAUSED) this.accessor.tickActors(this.world);
        if (this.stallTicks > 0) {      // Create: actors (drills, ...) stall the cart while they work
            this.stallTicks--;
            cart.motionX = cart.motionZ = 0;
        }
        if (!this.contraption.poufs.isEmpty()) {
            Matrix4d mat = new Matrix4d().rotateY(Math.toRadians(this.turn(1F)));
            this.contraption.updatePoufs(this.world, this.posX, this.posY, this.posZ, mat);
        }
    }

    /** Create's OrientedContraptionEntity.updateOrientation: approach the motion direction, faster for small builds */
    private boolean updateOrientation(EntityMinecart cart) {
        double mx = cart.motionX, mz = cart.motionZ;
        BlockPos railPos = new BlockPos(MathHelper.floor(cart.posX), MathHelper.floor(cart.posY), MathHelper.floor(cart.posZ));
        if (!BlockRailBase.isRailBlock(this.world, railPos)) railPos = railPos.down();
        IBlockState rail = this.world.getBlockState(railPos);
        if (rail.getBlock() instanceof BlockRailBase) {       // project the motion on the rail (MinecartSim2020.getRailVec)
            BlockRailBase.EnumRailDirection dir = ((BlockRailBase) rail.getBlock()).getRailDirection(this.world, railPos, rail, cart);
            double rx = 0, rz = 0;
            switch (dir) {
                case NORTH_SOUTH: case ASCENDING_NORTH: case ASCENDING_SOUTH: rz = 1; break;
                case EAST_WEST: case ASCENDING_EAST: case ASCENDING_WEST: rx = 1; break;
                case SOUTH_EAST: case NORTH_WEST: rx = 1; rz = -1; break;
                default: rx = 1; rz = 1; break;
            }
            double len = Math.sqrt(rx * rx + rz * rz), dot = (mx * rx + mz * rz) / (len * len);
            mx = rx * dot; mz = rz * dot;
        }
        double speed = Math.sqrt(mx * mx + mz * mz);
        if (speed > 1e-4) this.targetYaw = (float) Math.toDegrees(Math.atan2(mz, mx));
        float span = (float) Math.max(1, (this.contraptionBB != null ? this.contraptionBB.maxX - this.contraptionBB.minX : 1) / 6F);
        float maxApproach = (float) (Math.min(speed, 1) * 12F / span);
        float diff = MathHelper.wrapDegrees(this.targetYaw - this.yaw);
        float approach = MathHelper.clamp(diff, -maxApproach, maxApproach);
        this.yaw = MathHelper.wrapDegrees(this.yaw + approach);
        if (Math.abs(MathHelper.wrapDegrees(this.targetYaw - this.yaw)) < 1F) {
            this.yaw = this.targetYaw;
            return false;
        }
        return true;
    }

    /** Cart Assembler (unpowered) or lost cart: put the blocks back with their front towards {@code facingYaw} */
    public void disassemble(BlockPos anchor, float facingYaw) {
        if (this.contraption == null) { this.setDead(); return; }
        if (this.isRiding()) this.dismountRidingEntity();
        Rotation rotation = BlockRotationHelper.getRotationForAngle(this.initialYaw - facingYaw);
        for (Map.Entry<BlockPos, IBlockState> e : this.contraption.blocks.entrySet()) {
            BlockPos at = BlockRotationHelper.transform(anchor, EnumFacing.Axis.Y, rotation, e.getKey());
            IBlockState state = BlockRotationHelper.rotate(e.getValue(), EnumFacing.Axis.Y, rotation);
            IBlockState there = this.world.getBlockState(at);
            if (!there.getBlock().isReplaceable(this.world, at)) {   // Create: blocks that do not fit drop as items
                e.getValue().getBlock().dropBlockAsItem(this.world, at, e.getValue(), 0);
                continue;
            }
            this.world.setBlockState(at, state, 3);
            this.world.removeTileEntity(at);
            TileEntity te = this.contraption.tileEntities.get(e.getKey());
            if (te != null) {
                if (te instanceof IContraptionActor) ((IContraptionActor) te).setOnContraption(false);
                te.setPos(at);
                TileEntity copy = TileEntity.create(this.world, te.writeToNBT(new NBTTagCompound()));
                if (copy != null) {
                    copy.validate();
                    this.world.setTileEntity(at, copy);
                    if (copy instanceof TileEntityKinetic) { ((TileEntityKinetic) copy).speed = 0; ((TileEntityKinetic) copy).attachKinetics(); }
                    copy.markDirty();
                }
            }
        }
        nl.melonstudios.create.entity.EntityGlueBox.respawn(this.world, this.contraption.glueBoxes, q -> BlockRotationHelper.transform(anchor, EnumFacing.Axis.Y, rotation, q));
        for (GluedSurface g : this.contraption.gluedSurfaces) {
            EntityGlue glue = new EntityGlue(this.world, new GluedSurface(BlockRotationHelper.transform(anchor, EnumFacing.Axis.Y, rotation, g.pos),
                    BlockRotationHelper.rotate(g.side, EnumFacing.Axis.Y, rotation)));
            glue.wasCovered = true;
            this.world.spawnEntity(glue);
        }
        for (TrackedPouf pf : this.contraption.poufs) if (pf.entity != null) this.world.removeEntity(pf.entity);
        for (Map.Entry<BlockPos, IBlockState> e : this.contraption.blocks.entrySet()) {
            BlockPos at = BlockRotationHelper.transform(anchor, EnumFacing.Axis.Y, rotation, e.getKey());
            this.world.notifyNeighborsOfStateChange(at, e.getValue().getBlock(), false);
        }
        this.world.playSound(null, anchor, SoundInit.contraption_disassemble, SoundCategory.BLOCKS, 1F, 1F);
        this.contraption = null;
        this.setDead();
    }

    @Override
    public void placeBlocks() { this.disassemble(new BlockPos(this.posX, this.posY, this.posZ), this.yaw); }

    @Override
    public void applyEntityCollision(Entity entityIn) { }

    @SideOnly(Side.CLIENT)
    @Override
    public void applyRenderTransforms(float pt) {
        EntityMinecart cart = this.cart();
        double x, y, z;
        if (cart != null) {     // follow the cart's own interpolation so the load never lags its cart
            x = cart.lastTickPosX + (cart.posX - cart.lastTickPosX) * pt;
            y = cart.lastTickPosY + (cart.posY - cart.lastTickPosY) * pt + 1.5;
            z = cart.lastTickPosZ + (cart.posZ - cart.lastTickPosZ) * pt;
        } else {
            x = MathHelper.clampedLerp(this.prevPosX, this.posX, pt);
            y = MathHelper.clampedLerp(this.prevPosY, this.posY, pt);
            z = MathHelper.clampedLerp(this.prevPosZ, this.posZ, pt);
        }
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(this.turn(pt), 0F, 1F, 0F);
        GlStateManager.translate(-0.5F, -0.5F, -0.5F);
    }

    private NBTTagCompound state() {
        NBTTagCompound t = new NBTTagCompound();
        t.setFloat("InitialYaw", this.initialYaw);
        t.setFloat("Yaw", this.yaw);
        t.setByte("Mode", (byte) this.mode);
        return t;
    }

    private void loadState(NBTTagCompound t) {
        this.initialYaw = t.getFloat("InitialYaw");
        this.yaw = this.prevYaw = this.targetYaw = t.getFloat("Yaw");
        this.mode = MathHelper.clamp(t.getByte("Mode"), 0, 2);
    }

    @Override
    protected void readEntityFromNBT(NBTTagCompound c) {
        this.loadState(c.getCompoundTag("Cart"));
        this.everRode = true;
        if (!c.hasKey("Contraption")) { this.contraption = null; return; }
        this.contraption = new Contraption(this);
        this.contraption.loadNBT(c.getCompoundTag("Contraption"));
        this.dataManager.set(YAW, this.yaw);
        super.readEntityFromNBT(c);
    }

    @Override
    protected void writeEntityToNBT(NBTTagCompound c) {
        if (this.contraption != null) c.setTag("Contraption", this.contraption.saveNBT(new NBTTagCompound()));
        c.setTag("Cart", this.state());
    }

    @Override
    public void writeSpawnData(ByteBuf buf) {
        PacketBuffer pb = new PacketBuffer(buf);
        pb.writeCompoundTag(this.contraption == null ? new NBTTagCompound() : this.contraption.saveNBT(new NBTTagCompound()));
        pb.writeCompoundTag(this.state());
        pb.writeDouble(this.posX);
        pb.writeDouble(this.posY);
        pb.writeDouble(this.posZ);
    }

    @Override
    public void readSpawnData(ByteBuf buf) {
        try {
            PacketBuffer pb = new PacketBuffer(buf);
            NBTTagCompound ct = Objects.requireNonNull(pb.readCompoundTag());
            this.loadState(Objects.requireNonNull(pb.readCompoundTag()));
            this.setPositionInternal(pb.readDouble(), pb.readDouble(), pb.readDouble());
            this.prevPosX = this.posX; this.prevPosY = this.posY; this.prevPosZ = this.posZ;
            if (ct.hasNoTags()) { this.contraption = null; return; }
            this.contraption = new Contraption(this);
            this.contraption.loadNBT(ct);
        } catch (IOException e) {
            throw new RuntimeException("Failed to read cart contraption spawn data", e);
        }
        super.readSpawnData(buf);
    }

    @Override
    public World getWorld() { return this.world; }

    @Override
    public int getCombinedLight(BlockPos contraptionPos, int min) { return this.world.getCombinedLight(this.getPosition(), min); }
}
