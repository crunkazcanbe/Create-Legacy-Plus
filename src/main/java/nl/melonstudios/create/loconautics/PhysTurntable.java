package nl.melonstudios.create.loconautics;

import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import nl.melonstudios.create.block.train.BlockTrack;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Turntable (Loconautics' turntable_bearing / turntable_plate, rebuilt without sub-levels): goes in the ground under
 * the middle track block of a straight stretch. Right-click (or a redstone pulse) turns the deck - the straight track
 * reaching out from the centre (up to `turntableRadius` blocks each way) and every stopped physics car standing wholly
 * on it - by 90 degrees (sneak = the other way) over two seconds. Two turns = the loco faces the other way. The cars are
 * carried as a pose (no rail forces while it turns) and put back on the rotated track at the end.
 */
public final class PhysTurntable {
    private PhysTurntable() { }

    public static final PropertyBool POWERED = PropertyBool.create("powered");
    static final int TICKS = 40;

    public static class Block extends net.minecraft.block.Block {
        public Block() {
            super(Material.IRON, MapColor.IRON);
            this.setSoundType(SoundType.METAL);
            this.setHardness(3.0F);
            this.setResistance(10.0F);
            this.setDefaultState(this.blockState.getBaseState().withProperty(POWERED, false));
        }

        @Override
        protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, POWERED); }

        @Override
        public IBlockState getStateFromMeta(int meta) { return this.getDefaultState().withProperty(POWERED, meta == 1); }

        @Override
        public int getMetaFromState(IBlockState s) { return s.getValue(POWERED) ? 1 : 0; }

        @Override
        public boolean onBlockActivated(World w, BlockPos pos, IBlockState s, EntityPlayer p, EnumHand hand, EnumFacing f, float x, float y, float z) {
            if (hand != EnumHand.MAIN_HAND) return false;
            if (!w.isRemote) start(w, pos, p.isSneaking() ? -1 : 1, p);
            return true;
        }

        @Override
        @SuppressWarnings("deprecation")
        public void neighborChanged(IBlockState s, World w, BlockPos pos, net.minecraft.block.Block b, BlockPos from) {
            if (w.isRemote) return;
            boolean on = w.isBlockPowered(pos);
            if (on == s.getValue(POWERED)) return;
            w.setBlockState(pos, s.withProperty(POWERED, on), 2);
            if (on) start(w, pos, 1, null);
        }

        @Override
        public void addInformation(ItemStack stack, @Nullable World w, List<String> tip, ITooltipFlag flag) {
            tip.add(TextFormatting.GRAY + "Under the middle block of a straight track: right-click or");
            tip.add(TextFormatting.GRAY + "a redstone pulse turns the track and the stopped train cars");
            tip.add(TextFormatting.GRAY + "on it 90 degrees (sneak = other way)");
        }
    }

    // ------------------------------------------------------------------ the turn
    static final class Turn {
        final World world;
        final BlockPos table;
        final int dir;
        final Vector3d centre;
        final EnumFacing.Axis from, to;
        final List<BlockPos> cells;
        final List<PhysTrain> cars = new ArrayList<>();
        final Map<PhysTrain, double[]> start = new HashMap<>();   // pos x,y,z
        final Map<PhysTrain, Quaterniondc> rot = new HashMap<>();
        final Map<PhysTrain, Vector3dc> cc = new HashMap<>();
        int tick;

        Turn(World world, BlockPos table, int dir, EnumFacing.Axis from, List<BlockPos> cells) {
            this.world = world; this.table = table; this.dir = dir; this.from = from; this.cells = cells;
            this.to = from == EnumFacing.Axis.X ? EnumFacing.Axis.Z : EnumFacing.Axis.X;
            this.centre = new Vector3d(table.getX() + 0.5, table.getY() + 1, table.getZ() + 0.5);
        }

        ShipTransform pose(PhysTrain car, double angle) {
            double[] p = this.start.get(car);
            Vector3d off = new Vector3d(p[0], p[1], p[2]).sub(this.centre);
            Quaterniond q = new Quaterniond().rotateY(angle);
            q.transform(off);
            Quaterniond r = new Quaterniond(q).mul(this.rot.get(car));
            return LocoPhys.newTransform(this.centre.x + off.x, p[1], this.centre.z + off.z, r, this.cc.get(car));
        }
    }

    private static final List<Turn> ACTIVE = new ArrayList<>();
    private static boolean listening;

    static void start(World w, BlockPos table, int dir, @Nullable EntityPlayer by) {
        for (Turn t : ACTIVE) if (t.table.equals(table)) return;
        BlockPos c = table.up();
        IBlockState cs = w.getBlockState(c);
        if (!(cs.getBlock() instanceof BlockTrack)) { say(by, TextFormatting.RED + "Put a straight track block on top of the turntable"); return; }
        EnumFacing.Axis ax = cs.getValue(BlockTrack.AXIS);
        EnumFacing pos = EnumFacing.getFacingFromAxis(EnumFacing.AxisDirection.POSITIVE, ax);
        int r = Math.max(1, LocoPhys.Cfg.turntableRadius);
        List<BlockPos> cells = new ArrayList<>();
        cells.add(c);
        for (int s = -1; s <= 1; s += 2)
            for (int k = 1; k <= r; k++) {
                BlockPos p = c.offset(pos, s * k);
                IBlockState ps = w.getBlockState(p);
                if (!(ps.getBlock() instanceof BlockTrack) || ps.getValue(BlockTrack.AXIS) != ax) break;
                cells.add(p);
            }
        Turn t = new Turn(w, table, dir, ax, cells);
        // the rotated deck must be free
        for (BlockPos p : cells) {
            BlockPos q = rotated(t, p);
            if (q.equals(p)) continue;
            IBlockState qs = w.getBlockState(q);
            if (!qs.getBlock().isReplaceable(w, q) && !(qs.getBlock() instanceof BlockTrack)) {
                say(by, TextFormatting.RED + "The deck would hit a block at " + q.getX() + " " + q.getY() + " " + q.getZ());
                return;
            }
        }
        // cars: all their bogeys on the deck, stopped, not coupled to anything off it
        java.util.Set<BlockPos> deck = new java.util.HashSet<>(cells);
        for (PhysTrain car : LocoPhys.TRAINS.values()) {
            if (car.world != w || car.ship == null || car.bogeys.length == 0) continue;
            ShipTransform st = car.ship.getShipTransformationManager().getCurrentTickTransform();
            if (st == null) continue;
            int inside = 0;
            for (PhysTrain.Bogey b : car.bogeys) {
                Vector3d p = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
                st.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
                if (deck.contains(new BlockPos(MathHelper.floor(p.x), MathHelper.floor(p.y + 0.05) - 1, MathHelper.floor(p.z)))) inside++;
            }
            if (inside == 0) continue;
            if (inside < car.bogeys.length) { say(by, TextFormatting.RED + "A car hangs over the edge of the turntable"); return; }
            if (Math.abs(car.speed) > 0.3) { say(by, TextFormatting.RED + "Stop the train on the turntable first"); return; }
            t.cars.add(car);
        }
        for (PhysTrain car : t.cars)
            for (PhysTrain.Link l : car.links)
                if (!t.cars.contains(l.other)) { say(by, TextFormatting.RED + "Uncouple the cars that stay off the turntable first"); return; }
        for (PhysTrain car : t.cars) {
            ShipTransform st = car.ship.getShipTransformationManager().getCurrentTickTransform();
            t.start.put(car, new double[]{st.getPosX(), st.getPosY(), st.getPosZ()});
            t.rot.put(car, new Quaterniond(LocoPhys.rotation(st)));
            t.cc.put(car, new Vector3d(LocoPhys.centerCoord(st)));
        }
        ACTIVE.add(t);
        if (!listening) { MinecraftForge.EVENT_BUS.register(PhysTurntable.class); listening = true; }
        w.playSound(null, table, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.8F, 0.5F);
        say(by, TextFormatting.GOLD + "Turning " + (dir > 0 ? "right" : "left") + (t.cars.isEmpty() ? "" : " with " + t.cars.size() + " car(s)"));
    }

    /** a deck cell after the full quarter turn */
    static BlockPos rotated(Turn t, BlockPos p) {
        int dx = p.getX() - t.table.getX(), dz = p.getZ() - t.table.getZ();
        // +90 degrees about +Y (JOML rotateY, right-handed): (x, z) -> (z, -x)
        int nx = t.dir > 0 ? dz : -dz, nz = t.dir > 0 ? -dx : dx;
        return new BlockPos(t.table.getX() + nx, p.getY(), t.table.getZ() + nz);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) return;
        for (Iterator<Turn> it = ACTIVE.iterator(); it.hasNext(); ) {
            Turn t = it.next();
            t.tick++;
            double u = Math.min(1, t.tick / (double) TICKS);
            double ease = u * u * (3 - 2 * u);
            double angle = t.dir * Math.PI / 2 * ease;
            for (PhysTrain car : t.cars) if (car.ship != null) car.holdPose = t.pose(car, angle);
            if (t.tick % 10 == 0) t.world.playSound(null, t.table, SoundEvents.BLOCK_IRON_TRAPDOOR_CLOSE, SoundCategory.BLOCKS, 0.5F, 0.4F);
            if (u < 1) continue;
            it.remove();
            finish(t);
        }
    }

    private static void finish(Turn t) {
        World w = t.world;
        Map<BlockPos, IBlockState> put = new HashMap<>();
        for (BlockPos p : t.cells) put.put(rotated(t, p), w.getBlockState(p).withProperty(BlockTrack.AXIS, t.to));
        for (BlockPos p : t.cells) if (!put.containsKey(p)) w.setBlockState(p, net.minecraft.init.Blocks.AIR.getDefaultState(), 2);
        for (Map.Entry<BlockPos, IBlockState> en : put.entrySet()) w.setBlockState(en.getKey(), en.getValue(), 3);
        for (PhysTrain car : t.cars) {
            if (car.ship == null) continue;
            ShipTransform pose = t.pose(car, t.dir * Math.PI / 2);
            Map<BlockPos, BlockPos> anchors = new HashMap<>();
            for (PhysTrain.Bogey b : car.bogeys) {
                Vector3d p = new Vector3d(b.pos.getX() + 0.5, b.pos.getY(), b.pos.getZ() + 0.5);
                pose.transformPosition(p, TransformType.SUBSPACE_TO_GLOBAL);
                BlockPos under = new BlockPos(MathHelper.floor(p.x), MathHelper.floor(p.y + 0.05) - 1, MathHelper.floor(p.z));
                if (w.getBlockState(under).getBlock() instanceof BlockTrack) anchors.put(b.pos, under);
            }
            car.teleport(pose, anchors, t.to);   // first: the physics thread takes the pose before it lets go of the hold
            car.holdPose = null;
        }
        w.playSound(null, t.table, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.8F, 0.6F);
    }

    private static void say(@Nullable EntityPlayer p, String msg) { if (p != null) LocoPhys.say(p, msg); }
}
