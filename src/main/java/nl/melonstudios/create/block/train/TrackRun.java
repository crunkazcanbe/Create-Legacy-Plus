package nl.melonstudios.create.block.train;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.Vec3d;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurve;
import nl.melonstudios.create.tileentity.train.TileEntityTrackCurveEnd;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.init.BlockInit;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Create's track laying (TrackPlacement): right-click a track end with track in hand, then right-click further along
 * that line - the whole straight run is laid at once (1 track per block). Sneak-click clears the selection.
 * Aim off to the side and it lays Create 6 style curve placement: the straight part, then a quarter curve whose radius is the
 * sideways distance (2..24), ending on the clicked cell; a curve's end can be selected to carry on from it.
 */
@Mod.EventBusSubscriber(modid = "create")
public final class TrackRun {
    private TrackRun() { }

    public static final int MAX = 32;
    public static final String TAG = "TrackFrom";

    public static final int MIN_RADIUS = 2, MAX_RADIUS = 24;

    public static final class Plan {
        public final BlockPos start;
        public final List<BlockPos> cells = new ArrayList<>();
        public EnumFacing.Axis axis;
        /** curve placement (Create 6): straight cells, then a quarter curve of 'radius' at 'curve' ending at 'end' */
        @Nullable public BlockPos curve, end;
        public EnumFacing heading, turn;
        public int radius, cost;
        public final List<Vec3d> arc = new ArrayList<>();
        @Nullable public String error;
        Plan(BlockPos start) { this.start = start; }
    }

    public static boolean isTrackItem(ItemStack s) { return !s.isEmpty() && s.getItem() == Item.getItemFromBlock(BlockInit.TRACK); }

    @Nullable
    public static BlockPos start(World w, ItemStack s) {
        if (!isTrackItem(s) || !s.hasTagCompound() || !s.getTagCompound().hasKey(TAG)) return null;
        BlockPos p = BlockPos.fromLong(s.getTagCompound().getLong(TAG));
        Block b = w.getBlockState(p).getBlock();
        return b instanceof BlockTrack || b instanceof BlockTrackCurveEnd ? p : null;
    }

    /** the only way out of a curve's end cell (null for plain track: both ways) */
    @Nullable
    private static EnumFacing endHeading(World w, BlockPos p) {
        TileEntity te = w.getTileEntity(p);
        BlockPos c = te instanceof TileEntityTrackCurveEnd ? ((TileEntityTrackCurveEnd) te).curve : null;
        if (c == null) return null;
        IBlockState cs = w.getBlockState(c);
        return cs.getBlock() instanceof BlockTrackCurve ? TrackPath.turnOf(cs) : null;
    }

    private static boolean free(World w, BlockPos c) {
        IBlockState cs = w.getBlockState(c);
        return cs.getBlock().isReplaceable(w, c);
    }

    /** where a click on (pos, face) would end the run; straight when in line, a curve (radius = sideways distance) when not */
    public static Plan plan(World w, EntityPlayer p, BlockPos start, BlockPos pos, EnumFacing face) {
        Plan plan = new Plan(start);
        if (!w.getBlockState(pos).getBlock().isReplaceable(w, pos)) pos = pos.offset(face);
        IBlockState st = w.getBlockState(start);
        EnumFacing fixed = st.getBlock() instanceof BlockTrack ? null : endHeading(w, start);
        if (!(st.getBlock() instanceof BlockTrack) && fixed == null) { plan.error = ""; return plan; }
        EnumFacing.Axis axis = fixed != null ? fixed.getAxis() : st.getValue(BlockTrack.AXIS);
        plan.axis = axis;
        int dx = pos.getX() - start.getX(), dz = pos.getZ() - start.getZ();
        int along = axis == EnumFacing.Axis.X ? dx : dz, across = axis == EnumFacing.Axis.X ? dz : dx;
        if (pos.getY() != start.getY()) { plan.error = "Tracks must stay level (use slopes for hills)"; return plan; }
        if (along == 0 && across == 0) { plan.error = ""; return plan; }
        if (along == 0) { plan.error = "Not in line with the track"; return plan; }
        EnumFacing dir = EnumFacing.getFacingFromAxis(along > 0 ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE, axis);
        if (fixed != null && dir != fixed) { plan.error = "Track ends here - build away from the curve"; return plan; }
        plan.heading = dir;
        int len = Math.abs(along), r = Math.abs(across);
        int straight = across == 0 ? len : len - r - 1;   // straight cells before the curve block
        if (across != 0) {
            if (r < MIN_RADIUS) { plan.error = "Turn too sharp - aim further to the side"; }
            else if (r > MAX_RADIUS) { plan.error = "Turn too wide (max radius " + MAX_RADIUS + ")"; }
            else if (straight < 0) { plan.error = "Turn too sharp - aim further ahead"; }
        }
        if (plan.error == null && straight > MAX) plan.error = "Too long (max " + MAX + " blocks)";
        for (int i = 1; i <= Math.max(0, Math.min(straight, MAX)); i++) {
            BlockPos c = start.offset(dir, i);
            IBlockState cs = w.getBlockState(c);
            if (cs.getBlock() instanceof BlockTrack && cs.getValue(BlockTrack.AXIS) == axis) continue;   // already laid
            if (!free(w, c) && plan.error == null) plan.error = "Obstructed at " + c.getX() + " " + c.getY() + " " + c.getZ();
            plan.cells.add(c);
        }
        plan.cost = plan.cells.size();
        if (across != 0 && straight >= 0 && r >= 1) {
            EnumFacing turn = EnumFacing.getFacingFromAxis(across > 0 ? EnumFacing.AxisDirection.POSITIVE : EnumFacing.AxisDirection.NEGATIVE,
                    axis == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X);
            plan.turn = turn; plan.radius = r;
            plan.curve = start.offset(dir, straight + 1);
            plan.end = plan.curve.offset(dir, r).offset(turn, r);
            plan.arc.add(TrackPath.centre(plan.curve));
            plan.arc.addAll(TrackPath.arc(TrackPath.centre(plan.curve), dir, turn, r));
            plan.cost += (int) Math.ceil(Math.PI * r / 2);
            if (plan.error == null) {
                if (!free(w, plan.curve)) plan.error = "Obstructed at " + plan.curve.getX() + " " + plan.curve.getY() + " " + plan.curve.getZ();
                else if (!free(w, plan.end)) plan.error = "Curve end blocked at " + plan.end.getX() + " " + plan.end.getY() + " " + plan.end.getZ();
                else for (Vec3d v : plan.arc) {
                    BlockPos c = new BlockPos(v);
                    if (!c.equals(plan.curve) && !c.equals(plan.end) && !free(w, c) && !TrackPath.isTrackCell(w, c)) {
                        plan.error = "Curve runs into a block at " + c.getX() + " " + c.getY() + " " + c.getZ(); break;
                    }
                }
            }
        }
        if (plan.error == null && !p.capabilities.isCreativeMode && count(p) < plan.cost)
            plan.error = "Needs " + plan.cost + " tracks";
        return plan;
    }

    private static int count(EntityPlayer p) {
        int n = 0;
        for (ItemStack s : p.inventory.mainInventory) if (isTrackItem(s)) n += s.getCount();
        return n;
    }

    private static void take(EntityPlayer p, int n) {
        for (ItemStack s : p.inventory.mainInventory) {
            if (n <= 0) return;
            if (!isTrackItem(s)) continue;
            int t = Math.min(n, s.getCount());
            s.shrink(t);
            n -= t;
        }
    }

    private static void clear(ItemStack s) {
        if (!s.hasTagCompound()) return;
        s.getTagCompound().removeTag(TAG);
        if (s.getTagCompound().hasNoTags()) s.setTagCompound(null);
    }

    @SubscribeEvent
    public static void onClick(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!isTrackItem(held) || event.getFace() == null) return;
        World w = event.getWorld();
        EntityPlayer p = event.getEntityPlayer();
        BlockPos pos = event.getPos();
        BlockPos start = start(w, held);
        if (p.isSneaking()) {
            if (start == null) return;   // plain sneak-placing
            clear(held);
            if (!w.isRemote) p.sendStatusMessage(new TextComponentString("Track selection cleared"), true);
            cancel(event);
            return;
        }
        if (start == null || start.equals(pos)) {
            if (!(w.getBlockState(pos).getBlock() instanceof BlockTrack) && endHeading(w, pos) == null) {
                if (start != null) clear(held);
                return;   // ordinary placing
            }
            if (!held.hasTagCompound()) held.setTagCompound(new NBTTagCompound());
            held.getTagCompound().setLong(TAG, pos.toLong());
            if (!w.isRemote) p.sendStatusMessage(new TextComponentString("§aTrack selected - right-click where the line should end"), true);
            cancel(event);
            return;
        }
        Plan plan = plan(w, p, start, pos, event.getFace());
        cancel(event);
        if (plan.error != null) {
            if (!w.isRemote && !plan.error.isEmpty()) p.sendStatusMessage(new TextComponentString("§c" + plan.error), true);
            return;
        }
        if (w.isRemote) { clear(held); return; }
        IBlockState rail = BlockInit.TRACK.getDefaultState().withProperty(BlockTrack.AXIS, plan.axis);
        for (BlockPos c : plan.cells) w.setBlockState(c, rail, 3);
        if (plan.curve != null) {
            IBlockState cs = BlockInit.TRACK_CURVE.getDefaultState().withProperty(BlockTrackCurve.FACING, plan.heading)
                    .withProperty(BlockTrackCurve.TURN, plan.turn == plan.heading.rotateY() ? BlockTrackCurve.Turn.RIGHT : BlockTrackCurve.Turn.LEFT);
            w.setBlockState(plan.curve, cs, 3);
            TileEntity te = w.getTileEntity(plan.curve);
            if (te instanceof TileEntityTrackCurve) { ((TileEntityTrackCurve) te).radius = plan.radius; te.markDirty(); }
            w.setBlockState(plan.end, BlockInit.TRACK_CURVE_END.getDefaultState(), 3);
            TileEntity et = w.getTileEntity(plan.end);
            if (et instanceof TileEntityTrackCurveEnd) { ((TileEntityTrackCurveEnd) et).curve = plan.curve; et.markDirty(); }
            w.notifyBlockUpdate(plan.curve, cs, cs, 3);
        }
        if (!p.capabilities.isCreativeMode) take(p, plan.cost);
        clear(held);
        BlockPos last = plan.end != null ? plan.end : plan.cells.isEmpty() ? pos : plan.cells.get(plan.cells.size() - 1);
        w.playSound(null, last, SoundEvents.BLOCK_METAL_PLACE, SoundCategory.BLOCKS, 1F, 0.9F);
        p.sendStatusMessage(new TextComponentString("§aLaid " + plan.cost + " track" + (plan.curve != null ? " (curve radius " + plan.radius + ")" : "")), true);
    }

    private static void cancel(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(EnumActionResult.SUCCESS);
    }
}
