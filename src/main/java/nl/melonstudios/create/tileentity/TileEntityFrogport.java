package nl.melonstudios.create.tileentity;

import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntitySign;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import nl.melonstudios.create.item.ItemPackage;
import nl.melonstudios.create.tileentity.actor.TileEntityChainConveyor;

import javax.annotation.Nullable;

/** Frogport: the mailbox on a chain. Catching is driven by the conveyor (see TileEntityChainConveyor#tryCatch). */
public class TileEntityFrogport extends TileEntity implements ITickable {
    public static final int REACH = 4;
    @Nullable public BlockPos conveyor;

    @Nullable
    public static BlockPos findConveyor(World world, BlockPos pos) {
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.getAllInBoxMutable(pos.add(-REACH, -REACH, -REACH), pos.add(REACH, REACH, REACH))) {
            if (!(world.getTileEntity(p) instanceof TileEntityChainConveyor)) continue;
            double d = p.distanceSq(pos);
            if (d < bd) { bd = d; best = p.toImmutable(); }
        }
        return best;
    }

    public String address() {
        for (EnumFacing f : EnumFacing.VALUES) {
            TileEntity te = this.world.getTileEntity(this.pos.offset(f));
            if (!(te instanceof TileEntitySign)) continue;
            StringBuilder sb = new StringBuilder();
            for (ITextComponent line : ((TileEntitySign) te).signText) {
                String s = line == null ? "" : line.getUnformattedText().trim();
                if (!s.isEmpty()) sb.append(sb.length() > 0 ? " " : "").append(s);
            }
            if (sb.length() > 0) return sb.toString();
        }
        return "";
    }

    public boolean wants(ItemStack box) { return ItemPackage.matches(ItemPackage.address(box), this.address()); }

    @Nullable
    private IItemHandler below() {
        TileEntity te = this.world.getTileEntity(this.pos.down());
        return te != null && te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP)
                ? te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, EnumFacing.UP) : null;
    }

    /** the frog's tongue grabs a package off the chain: into the block below, if it fits */
    public boolean take(ItemStack box) {
        IItemHandler inv = this.below();
        if (inv == null) return false;
        for (int i = 0; i < inv.getSlots(); i++) {
            if (!inv.insertItem(i, box, true).isEmpty()) continue;
            inv.insertItem(i, box, false);
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_SLIME_ATTACK, SoundCategory.BLOCKS, 0.6F, 1.6F);
            return true;
        }
        return false;
    }

    @Nullable
    private TileEntityChainConveyor chain() {
        if (this.conveyor == null) return null;
        TileEntity te = this.world.getTileEntity(this.conveyor);
        return te instanceof TileEntityChainConveyor ? (TileEntityChainConveyor) te : null;
    }

    @Override
    public void update() {
        if (this.world.isRemote || this.world.getTotalWorldTime() % 20 != this.pos.toLong() % 20) return;
        TileEntityChainConveyor c = this.chain();
        if (c == null) {
            this.conveyor = findConveyor(this.world, this.pos);
            if ((c = this.chain()) == null) return;
        }
        c.addPort(this.pos);
        // send: one outgoing package per second from the block below (packages addressed to us stay put)
        IItemHandler inv = this.below();
        if (inv == null) return;
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack s = inv.getStackInSlot(i);
            if (!(s.getItem() instanceof ItemPackage) || this.wants(s)) continue;
            ItemStack one = inv.extractItem(i, 1, true);
            if (one.isEmpty() || !c.hangPackage(one)) continue;
            inv.extractItem(i, 1, false);
            this.world.playSound(null, this.pos, SoundEvents.ENTITY_SLIME_JUMP, SoundCategory.BLOCKS, 0.5F, 1.4F);
            break;
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        if (this.conveyor != null) nbt.setLong("Conveyor", this.conveyor.toLong());
        return nbt;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        this.conveyor = nbt.hasKey("Conveyor") ? BlockPos.fromLong(nbt.getLong("Conveyor")) : null;
    }
}
