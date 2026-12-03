package nl.melonstudios.create.tileentity.actor;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityMinecart;
import net.minecraft.entity.item.EntityMinecartFurnace;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.World;
import nl.melonstudios.create.block.actor.BlockCartAssembler;
import nl.melonstudios.create.block.actor.BlockCartAssembler.Action;
import nl.melonstudios.create.block.actor.BlockCartAssembler.RailType;
import nl.melonstudios.create.block.redstone.BlockControllerRail;
import nl.melonstudios.create.entity.EntityContraptionCart;
import nl.melonstudios.create.init.SoundInit;
import nl.melonstudios.create.kinetics.contraption.Contraption;
import nl.melonstudios.create.kinetics.contraption.ContraptionAssembly;
import nl.melonstudios.create.kinetics.contraption.ContraptionResult;
import nl.melonstudios.create.tileentity.marker.ITileEntityWithSubInteractions;
import nl.melonstudios.create.util.SubInteractionBox;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Cart Assembler, ported from Create's CartAssemblerBlockEntity (MIT, simibubi &amp; contributors): a cart passing
 * over is remembered and handled next tick (8 tick cooldown): assemble the structure on top of the assembler onto it,
 * take it back off, accelerate or brake, depending on rail type and redstone. The movement mode (Create's
 * ScrollOptionBehaviour on the side) is scrolled with a wrench on the side panels.
 */
public class TileEntityCartAssembler extends TileEntity implements ITickable, ITileEntityWithSubInteractions {
    private static final int ASSEMBLY_COOLDOWN = 8;
    public static final String[] MODE_NAMES = {"Always face toward motion", "Pause actors while rotating", "Lock rotation"};

    public RailType railType = RailType.POWERED_RAIL;
    public int mode = EntityContraptionCart.ROTATE;
    @Nullable
    public String lastError;
    private int ticksSinceMinecartUpdate = ASSEMBLY_COOLDOWN;
    @Nullable
    private EntityMinecart cartToAssemble;
    private Collection<SubInteractionBox> boxes;

    @Override
    public void update() {
        if (this.world.isRemote) return;
        if (this.ticksSinceMinecartUpdate < ASSEMBLY_COOLDOWN) this.ticksSinceMinecartUpdate++;
        this.tryAssemble(this.cartToAssemble);
        this.cartToAssemble = null;
    }

    public void assembleNextTick(EntityMinecart cart) {
        if (this.cartToAssemble == null) this.cartToAssemble = cart;
    }

    public void tryAssemble(@Nullable EntityMinecart cart) {
        if (cart == null || this.ticksSinceMinecartUpdate < ASSEMBLY_COOLDOWN) return;
        this.ticksSinceMinecartUpdate = 0;
        IBlockState state = this.world.getBlockState(this.pos);
        if (!(state.getBlock() instanceof BlockCartAssembler)) return;
        BlockCartAssembler block = (BlockCartAssembler) state.getBlock();
        Action action = BlockCartAssembler.getActionForCart(state, this.railType, cart);
        if (action.shouldAssemble()) this.assemble(cart);
        if (action.shouldDisassemble()) this.disassemble(cart);
        if (action == Action.ASSEMBLE_ACCELERATE) {
            if (Math.sqrt(cart.motionX * cart.motionX + cart.motionY * cart.motionY + cart.motionZ * cart.motionZ) > 1 / 128F) {
                EnumFacing facing = EnumFacing.getFacingFromVector((float) cart.motionX, 0, (float) cart.motionZ);
                EnumFacing.Axis axis = state.getValue(BlockCartAssembler.SHAPE) == BlockCartAssembler.EnumRailDirection.EAST_WEST ? EnumFacing.Axis.X : EnumFacing.Axis.Z;
                for (EnumFacing d : new EnumFacing[]{EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, axis), EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.NEGATIVE, axis)})
                    if (this.world.getBlockState(this.pos.offset(d)).isNormalCube()) facing = d.getOpposite();   // bounce off a wall
                float speed = block.getRailMaxSpeed(this.world, cart, this.pos);
                cart.motionX = facing.getFrontOffsetX() * speed;
                cart.motionY = facing.getFrontOffsetY() * speed;
                cart.motionZ = facing.getFrontOffsetZ() * speed;
            }
        }
        if (action == Action.ASSEMBLE_ACCELERATE_DIRECTIONAL) {
            Vec3i acc = BlockControllerRail.getAcceleration(state.getValue(BlockCartAssembler.SHAPE), state.getValue(BlockCartAssembler.BACKWARDS)).getDirectionVec();
            float speed = block.getRailMaxSpeed(this.world, cart, this.pos);
            cart.motionX = acc.getX() * speed;
            cart.motionY = acc.getY() * speed;
            cart.motionZ = acc.getZ() * speed;
        }
        if (action == Action.DISASSEMBLE_BRAKE) BlockControllerRail.decelerateCart(this.pos, cart);
    }

    protected void assemble(EntityMinecart cart) {
        if (!cart.getPassengers().isEmpty()) return;
        BlockPos anchor = this.pos.up();
        if (this.world.isAirBlock(anchor)) return;          // Create: nothing but the anchor -> nothing to mount
        EntityContraptionCart entity = new EntityContraptionCart(this.world);
        ContraptionResult r = Contraption.assemble(entity, anchor, this.pos::equals, ContraptionAssembly.NO_CHECKER);
        if (r.hasFailed()) {
            this.lastError = r.getError().error;
            this.sync();
            return;
        }
        this.lastError = null;
        cart.setPosition(this.pos.getX() + 0.5, cart.posY, this.pos.getZ() + 0.5);
        entity.init(r.getContraption(), this.mode, EntityContraptionCart.angleOf(BlockCartAssembler.getHorizontalDirection(this.world.getBlockState(this.pos))));
        entity.setPositionInternal(cart.posX, cart.posY + 1.5, cart.posZ);
        this.world.spawnEntity(entity);
        entity.startRiding(cart, true);
        if (cart instanceof EntityMinecartFurnace) ((EntityMinecartFurnace) cart).pushX = ((EntityMinecartFurnace) cart).pushZ = 0;
        this.world.playSound(null, this.pos, SoundInit.contraption_assemble, SoundCategory.BLOCKS, 1F, 1F);
    }

    protected void disassemble(EntityMinecart cart) {
        if (cart.getPassengers().isEmpty()) return;
        Entity e = cart.getPassengers().get(0);
        if (!(e instanceof EntityContraptionCart)) return;
        EntityContraptionCart contraption = (EntityContraptionCart) e;
        contraption.disassemble(this.pos.up(), EntityContraptionCart.angleOf(BlockCartAssembler.getHorizontalDirection(this.world.getBlockState(this.pos))));
        if (cart instanceof EntityMinecartFurnace) {     // Create: the furnace cart keeps its push
            ((EntityMinecartFurnace) cart).pushX = cart.motionX;
            ((EntityMinecartFurnace) cart).pushZ = cart.motionZ;
        }
    }

    public void setRailType(RailType type) {
        this.railType = type;
        this.sync();
    }

    private void sync() {
        this.markDirty();
        IBlockState s = this.world.getBlockState(this.pos);
        this.world.notifyBlockUpdate(this.pos, s, s, 3);
    }

    // ---- movement mode panel on the two sides along the rail (Create's CartAssemblerValueBoxTransform) ----
    @Override
    public Collection<SubInteractionBox> getSubInteractionBoxes() {
        if (this.boxes == null) {
            this.boxes = new ArrayList<>();
            IBlockState s = this.world.getBlockState(this.pos);
            boolean ns = !(s.getBlock() instanceof BlockCartAssembler) || s.getValue(BlockCartAssembler.SHAPE) == BlockCartAssembler.EnumRailDirection.NORTH_SOUTH;
            for (EnumFacing side : ns ? new EnumFacing[]{EnumFacing.EAST, EnumFacing.WEST} : new EnumFacing[]{EnumFacing.NORTH, EnumFacing.SOUTH}) {
                SubInteractionBox centred = SubInteractionBox.Helper.createCenteredSide(side, 0.375F, this::scrollMode);
                // Create: the value box sits at 7/16 high on the side wall, not the block centre
                this.boxes.add(new SubInteractionBox(centred.getMinX(), 7 / 16F - 0.1875F, centred.getMinZ(), 0.375F, centred.getInteraction()));
            }
        }
        return this.boxes;
    }

    @Override
    public void updateContainingBlockInfo() {
        super.updateContainingBlockInfo();
        this.boxes = null;
    }

    private boolean scrollMode(EntityPlayer player, boolean sneaking, ItemStack held, int direction) {
        if (!SubInteractionBox.Helper.basicScrollRequirements(held, sneaking)) return false;
        if (this.world.isRemote) return true;
        this.mode = Math.floorMod(this.mode + (direction > 0 ? 1 : -1), 3);
        this.sync();
        return true;
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        nbt.setByte("RailType", (byte) this.railType.ordinal());
        nbt.setByte("Mode", (byte) this.mode);
        if (this.lastError != null) nbt.setString("LastException", this.lastError);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        RailType old = this.railType;
        this.railType = RailType.values()[MathHelper.clamp(nbt.getByte("RailType"), 0, RailType.values().length - 1)];
        this.mode = MathHelper.clamp(nbt.getByte("Mode"), 0, 2);
        this.lastError = nbt.hasKey("LastException") ? nbt.getString("LastException") : null;
        if (this.world != null && this.world.isRemote && old != this.railType) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
