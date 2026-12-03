package nl.melonstudios.create.tileentity.redstone;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import nl.melonstudios.create.block.redstone.BlockLectern;

import javax.annotation.Nullable;
import java.util.UUID;

/** Create's LecternControllerBlockEntity (MIT, simibubi/Create): holds a Linked Controller and who is using it */
public class TileEntityLecternController extends TileEntity implements ITickable {
    private static final String USING = "IsUsingLecternController";
    private ItemStack controller = ItemStack.EMPTY;
    private UUID user;
    private UUID prevUser;               // client only
    private boolean deactivatedThisTick; // server only
    /** the user's held buttons (Linked Controller bits), synced so everyone sees them pressed on the lectern */
    private int pressed;

    public int pressed() { return this.user == null ? -1 : this.pressed; }

    /** server: the user's input packet */
    public void setPressed(int mask) {
        if (mask == this.pressed) return;
        this.pressed = mask;
        this.sendData();
    }

    public boolean hasController() { return !this.controller.isEmpty(); }

    public ItemStack getController() { return this.controller; }

    public boolean isUsedBy(EntityPlayer player) { return this.user != null && this.user.equals(player.getUniqueID()); }

    public void tryStartUsing(EntityPlayer player) {
        if (!this.deactivatedThisTick && this.user == null && !player.getEntityData().getBoolean(USING) && playerInRange(player, this.pos))
            this.startUsing(player);
    }

    public void tryStopUsing(EntityPlayer player) { if (this.isUsedBy(player)) this.stopUsing(player); }

    private void startUsing(EntityPlayer player) {
        this.user = player.getUniqueID();
        player.getEntityData().setBoolean(USING, true);
        this.sendData();
    }

    private void stopUsing(@Nullable EntityPlayer player) {
        this.user = null;
        this.pressed = 0;
        if (player != null) player.getEntityData().removeTag(USING);
        this.deactivatedThisTick = true;
        this.sendData();
    }

    @Override
    public void update() {
        if (this.world.isRemote) {
            this.tryToggleActive();
            this.prevUser = this.user;
            return;
        }
        this.deactivatedThisTick = false;
        if (this.user == null) return;
        Entity e = ((WorldServer) this.world).getEntityFromUuid(this.user);
        if (!(e instanceof EntityPlayer)) { this.stopUsing(null); return; }
        EntityPlayer p = (EntityPlayer) e;
        if (!playerInRange(p, this.pos) || !p.getEntityData().getBoolean(USING) || !this.hasController()) this.stopUsing(p);
    }

    /** Create's tryToggleActive: the client starts/stops lectern mode when it becomes/stops being the user */
    private void tryToggleActive() {
        nl.melonstudios.create.event.LinkedControllerClient.lecternUserChanged(this.pos, this.prevUser, this.user);
    }

    public void setController(ItemStack stack) {
        this.controller = stack;
        this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_ADD_ITEM, SoundCategory.BLOCKS, 1F, 1F);
        this.sendData();
        this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
    }

    /** Create's swapControllers: sneak-click the lectern with another controller */
    public void swapControllers(ItemStack stack, EntityPlayer player, EnumHand hand) {
        ItemStack newController = stack.copy();
        stack.setCount(0);
        if (player.getHeldItem(hand).isEmpty()) {
            if (this.user != null) this.stopUsing(this.userPlayer());
            player.setHeldItem(hand, this.controller);
            this.controller = ItemStack.EMPTY;
        } else this.dropController();
        this.setController(newController);
    }

    /** Create's replaceWithLectern: sneak-click takes the controller off (it pops out) */
    public void takeController(EntityPlayer player, EnumHand hand) {
        this.world.playSound(null, this.pos, SoundEvents.ENTITY_ITEMFRAME_REMOVE_ITEM, SoundCategory.BLOCKS, 1F, 1F);
        this.dropController();
    }

    @Nullable
    private EntityPlayer userPlayer() {
        if (this.user == null || !(this.world instanceof WorldServer)) return null;
        Entity e = ((WorldServer) this.world).getEntityFromUuid(this.user);
        return e instanceof EntityPlayer ? (EntityPlayer) e : null;
    }

    public void dropController() {
        if (this.controller.isEmpty()) return;
        if (this.user != null) this.stopUsing(this.userPlayer());
        IBlockState state = this.world.getBlockState(this.pos);
        EnumFacing dir = state.getBlock() instanceof BlockLectern ? state.getValue(BlockLectern.FACING) : EnumFacing.NORTH;
        EntityItem item = new EntityItem(this.world, this.pos.getX() + .5 + .25 * dir.getFrontOffsetX(), this.pos.getY() + 1,
                this.pos.getZ() + .5 + .25 * dir.getFrontOffsetZ(), this.controller);
        item.setDefaultPickupDelay();
        this.world.spawnEntity(item);
        this.controller = ItemStack.EMPTY;
        this.sendData();
        this.world.updateComparatorOutputLevel(this.pos, this.getBlockType());
    }

    /** Create: within 0.4 x reach of the lectern's centre */
    public static boolean playerInRange(EntityPlayer player, BlockPos pos) {
        double reach = 0.4 * player.getEntityAttribute(EntityPlayer.REACH_DISTANCE).getAttributeValue();
        return player.getPositionEyes(1F).squareDistanceTo(nl.melonstudios.create.util.ShipSpace.center(player.world, pos)) < reach * reach;
    }

    private void sendData() {
        this.markDirty();
        if (this.world != null) {
            IBlockState s = this.world.getBlockState(this.pos);
            this.world.notifyBlockUpdate(this.pos, s, s, 3);
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        if (!this.controller.isEmpty()) nbt.setTag("Controller", this.controller.writeToNBT(new NBTTagCompound()));
        if (this.user != null) nbt.setUniqueId("User", this.user);
        if (this.pressed != 0) nbt.setByte("Pressed", (byte) this.pressed);
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.controller = nbt.hasKey("Controller", 10) ? new ItemStack(nbt.getCompoundTag("Controller")) : ItemStack.EMPTY;
        this.user = nbt.hasUniqueId("User") ? nbt.getUniqueId("User") : null;
        this.pressed = nbt.getByte("Pressed") & 63;
    }

    @Override
    public NBTTagCompound getUpdateTag() { return this.writeToNBT(new NBTTagCompound()); }

    @Nullable
    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, this.getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { this.readFromNBT(pkt.getNbtCompound()); }

    @Override
    public net.minecraft.util.math.AxisAlignedBB getRenderBoundingBox() { return new net.minecraft.util.math.AxisAlignedBB(this.pos, this.pos.add(1, 2, 1)); }
}
