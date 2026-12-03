package nl.melonstudios.create.schematics;

import net.minecraft.block.BlockBed;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockDoublePlant;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;

/**
 * Create's LaunchedItem.ForBlockState (MIT, simibubi/Create): a block in flight from the Schematicannon. The cannon's
 * renderer draws it along the arc; when the ticks run out it is placed (Create's BlockHelper.placeSchematicBlock).
 * The other half of doors / beds / tall plants rides along (Create skips those halves and places both at once).
 */
public class LaunchedItem {
    public int totalTicks, ticksRemaining;
    public BlockPos target;
    public ItemStack stack;
    public IBlockState state;
    @Nullable public NBTTagCompound data;
    /** second half of a two-block block, placed together with this one */
    @Nullable public BlockPos otherPos;
    @Nullable public IBlockState otherState;

    LaunchedItem() { }

    public LaunchedItem(BlockPos start, BlockPos target, ItemStack stack, IBlockState state, @Nullable NBTTagCompound data) {
        this.target = target;
        this.stack = stack;
        this.state = state;
        this.data = data;
        this.totalTicks = this.ticksRemaining = ticksForDistance(start, target);
    }

    private static int ticksForDistance(BlockPos start, BlockPos target) {
        return (int) Math.max(10, Math.sqrt(Math.sqrt(target.distanceSq(start))) * 4F);
    }

    /** @return true once placed (remove it) */
    public boolean update(World world) {
        if (ticksRemaining > 0) {
            ticksRemaining--;
            return false;
        }
        if (world.isRemote) return false;
        place(world);
        return true;
    }

    void place(World world) {
        if (otherPos != null && otherState != null) {
            // both halves first without block updates, else the door / bed half breaks itself before its partner lands
            world.setBlockState(target, state, 2);
            world.setBlockState(otherPos, otherState, 2);
            world.notifyNeighborsRespectDebug(target, state.getBlock(), true);
            world.notifyNeighborsRespectDebug(otherPos, otherState.getBlock(), true);
        } else world.setBlockState(target, state, 3);
        if (data != null) {
            TileEntity te = world.getTileEntity(target);
            if (te != null) {
                NBTTagCompound d = data.copy();
                d.setInteger("x", target.getX()); d.setInteger("y", target.getY()); d.setInteger("z", target.getZ());
                te.readFromNBT(d);
                te.markDirty();
            }
        }
    }

    public static boolean isSecondHalf(IBlockState s) {
        if (s.getBlock() instanceof BlockDoor) return s.getValue(BlockDoor.HALF) == BlockDoor.EnumDoorHalf.UPPER;
        if (s.getBlock() instanceof BlockDoublePlant) return s.getValue(BlockDoublePlant.HALF) == BlockDoublePlant.EnumBlockHalf.UPPER;
        if (s.getBlock() instanceof BlockBed) return s.getValue(BlockBed.PART) == BlockBed.EnumPartType.HEAD;
        return s.getBlock() == Blocks.PISTON_HEAD;
    }

    /** where the other half of a door / tall plant / bed sits, or null */
    @Nullable
    public static BlockPos otherHalf(IBlockState s, BlockPos pos) {
        if (s.getBlock() instanceof BlockDoor || s.getBlock() instanceof BlockDoublePlant) return pos.up();
        if (s.getBlock() instanceof BlockBed) return pos.offset(s.getValue(BlockBed.FACING));
        return null;
    }

    public NBTTagCompound write() {
        NBTTagCompound c = new NBTTagCompound();
        c.setInteger("TotalTicks", totalTicks);
        c.setInteger("TicksLeft", ticksRemaining);
        c.setTag("Stack", stack.writeToNBT(new NBTTagCompound()));
        c.setTag("Target", NBTUtil.createPosTag(target));
        c.setTag("BlockState", NBTUtil.writeBlockState(new NBTTagCompound(), state));
        if (data != null) c.setTag("Data", data);
        if (otherPos != null && otherState != null) {
            c.setTag("OtherPos", NBTUtil.createPosTag(otherPos));
            c.setTag("OtherState", NBTUtil.writeBlockState(new NBTTagCompound(), otherState));
        }
        return c;
    }

    public static LaunchedItem read(NBTTagCompound c) {
        LaunchedItem l = new LaunchedItem();
        l.totalTicks = c.getInteger("TotalTicks");
        l.ticksRemaining = c.getInteger("TicksLeft");
        l.stack = new ItemStack(c.getCompoundTag("Stack"));
        l.target = NBTUtil.getPosFromTag(c.getCompoundTag("Target"));
        l.state = NBTUtil.readBlockState(c.getCompoundTag("BlockState"));
        if (c.hasKey("Data", 10)) l.data = c.getCompoundTag("Data");
        if (c.hasKey("OtherPos")) {
            l.otherPos = NBTUtil.getPosFromTag(c.getCompoundTag("OtherPos"));
            l.otherState = NBTUtil.readBlockState(c.getCompoundTag("OtherState"));
        }
        return l;
    }
}
