package nl.melonstudios.create.loconautics;

import com.melonstudios.melonlib.blockdict.BlockDictionary;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.common.config.Config;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import nl.melonstudios.create.block.train.BlockBogey;
import nl.melonstudios.create.block.train.BlockTrack;
import nl.melonstudios.create.block.train.BlockTrackCurve;
import nl.melonstudios.create.block.train.BlockTrackCurveEnd;
import nl.melonstudios.create.block.train.BlockTrackSignal;
import nl.melonstudios.create.block.train.BlockTrackSlope;
import nl.melonstudios.create.block.train.BlockTrainObserver;
import nl.melonstudios.create.block.train.BlockTrainStation;
import nl.melonstudios.create.init.ItemInit;
import org.apache.logging.log4j.LogManager;
import org.joml.Quaterniondc;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.block_relocation.BlockFinder;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Loconautics part 2 content: registry, config, the per-ship train registry, assembly / disassembly, and a few
 * reflective calls into Valkyrien Skies that our compile stubs (src/vsapi, shared with Aeronautics) do not carry - kept
 * here so the shared stubs stay untouched. Only loaded when VS is present (see LocoPhysInit).
 */
public final class LocoPhys {
    private LocoPhys() { }

    /** config/create_loconautics_physics.cfg. VS works in blocks = metres, kg, newtons. */
    @Config(modid = "create", name = "create_loconautics_physics")
    public static final class Cfg {
        @Config.Comment("Suspension natural frequency (Hz). Higher = stiffer bogeys, less body roll")
        public static double suspensionHz = 2.5;
        @Config.Comment("Suspension damping ratio (0.5 = settles after one bounce)")
        public static double suspensionDamping = 0.55;
        @Config.Comment("Half the distance between the two rails, in blocks (roll stability)")
        public static double halfGauge = 0.6;
        @Config.Comment("Wheel-rail adhesion: traction and brake force per newton of wheel load. Real steel is ~0.3; Create's slopes are 45 degrees, so the default can climb them (all motor bogeys of a train pull)")
        public static double adhesion = 1.25;
        @Config.Comment("Brake shoe friction against the wheel load at full brake cylinder pressure")
        public static double brakeFriction = 1.1;
        @Config.Comment("Tractive effort of one Motor Bogey at full notch (newtons)")
        public static double motorTractiveEffort = 120000;
        @Config.Comment("Power of one Motor Bogey at full notch (watts); above ~5 m/s the pull falls off as power / speed")
        public static double motorPower = 900000;
        @Config.Comment("Rolling resistance: newtons per newton of wheel load")
        public static double rollingResistance = 0.002;
        @Config.Comment("Derail limit: lateral flange force / wheel load (Nadal L/V), after the cant below. The curve's own pull is v^2 / (g R), so the limit scales with the real radius: radius 3 (our curves) ~ 26-30 km/h, radius 12 ~ 52 km/h, radius 25 ~ 75 km/h")
        public static double flangeLimit = 1.6;
        @Config.Comment("Virtual cant (superelevation) of curves as tan(angle): this much of the wheel load already pushes the car inward, so it is taken off the flange force. 0.15 = 8.5 degrees (real tracks: up to ~0.1-0.15). Fades out on curves wider than 100 blocks")
        public static double cant = 0.15;
        @Config.Comment("Crest hold-down: how much the rails can pull a wheel down (x the wheel load) before it lifts. Real rails: 0. Create's 45 degree slopes have crests no real line has; 1.0 lets a train go over one at ~28 km/h instead of ~20")
        public static double crestHoldDown = 2.0;
        @Config.Comment("Ignore sudden sideways / vertical knocks on a car on the rails (player boarding, a block placed into it) above this many m/s per physics step; along-track bumps (buffers, couplers) always count. 0 = off")
        public static double kickLimit = 0.5;
        @Config.Comment("Safe-speed advice in the driver's HUD = this fraction of the derail speed of the tightest curve / crest ahead")
        public static double adviceMargin = 0.8;
        @Config.Comment("Overspeed protection (like real ATP): brake the whole train automatically when it is faster than the advised speed of the curve / crest ahead. Off = drivers can over-speed and derail")
        public static boolean overspeedProtection = false;
        @Config.Comment("Bogey Drive: metres the train moves per shaft revolution at full gear (wheel 1 block across = 3.14). 256 rpm x 3.14 = 48 km/h")
        public static double driveMetresPerRev = 3.14;
        @Config.Comment("Bogey Drive: most tractive effort one drive gives (newtons); it holds the geared speed up to this (also brakes when the train runs faster than the shaft)")
        public static double driveTractiveEffort = 90000;
        @Config.Comment("Turntable: how far (blocks) from its centre the deck reaches")
        public static int turntableRadius = 6;
        @Config.Comment("A car leaning further than this (degrees) from the rails falls over")
        public static double overturnDegrees = 35;
        @Config.Comment("Coupler stiffness as a natural frequency (Hz) between two cars")
        public static double couplerHz = 4.0;
        @Config.Comment("A coupler snaps above this pull (newtons)")
        public static double couplerBreakForce = 2.5e6;
        @Config.Comment("Free play of a Knuckle Coupler (blocks) - the slack you hear run in and out")
        public static double knuckleSlack = 0.08;
        @Config.Comment("Free play of a Screw Link (blocks)")
        public static double screwLinkSlack = 0.02;
        @Config.Comment("Log rail contact numbers (flange L/V, loads) and every derailment to the game log")
        public static boolean debug = false;
    }

    public static final PhysBogey.Block PHYSICS_BOGEY = named(new PhysBogey.Block(false), "physics_bogey");
    public static final PhysBogey.Block MOTOR_BOGEY = named(new PhysBogey.Block(true), "motor_bogey");
    public static final PhysDrive.Block BOGEY_DRIVE = named(new PhysDrive.Block(), "bogey_drive");
    public static final PhysTurntable.Block TURNTABLE = named(new PhysTurntable.Block(), "train_turntable");
    public static final BoilerBogey.BogeyBlock BOILER_BOGEY = named(new BoilerBogey.BogeyBlock(false), "boiler_bogey");
    public static final BoilerBogey.BogeyBlock BEARING_AXLE = named(new BoilerBogey.BogeyBlock(true), "bearing_axle");
    public static final Item RELOCATOR = new PhysParts.Relocator().setRegistryName("create", "creative_train_relocator")
            .setUnlocalizedName("create.creative_train_relocator").setCreativeTab(ItemInit.TAB_CREATE);
    static final List<Item> ITEMS = new ArrayList<>();

    private static <T extends Block> T named(T b, String name) {
        b.setRegistryName("create", name);
        b.setUnlocalizedName("create." + name);
        b.setCreativeTab(ItemInit.TAB_CREATE);
        return b;
    }

    static void registerBlocks(RegistryEvent.Register<Block> event) {
        event.getRegistry().registerAll(PHYSICS_BOGEY, MOTOR_BOGEY, BOGEY_DRIVE, TURNTABLE, BOILER_BOGEY, BEARING_AXLE);
        GameRegistry.registerTileEntity(BoilerBogey.TE.class, new ResourceLocation("create", "loco_boiler_bogey"));
        GameRegistry.registerTileEntity(PhysBogey.TE.class, new ResourceLocation("create", "loco_physics_bogey"));
        GameRegistry.registerTileEntity(PhysDrive.TE.class, new ResourceLocation("create", "loco_bogey_drive"));
    }

    static void registerItems(RegistryEvent.Register<Item> event) {
        ITEMS.add(new ItemBlock(PHYSICS_BOGEY).setRegistryName(PHYSICS_BOGEY.getRegistryName()));
        ITEMS.add(new ItemBlock(MOTOR_BOGEY).setRegistryName(MOTOR_BOGEY.getRegistryName()));
        ITEMS.add(new ItemBlock(BOGEY_DRIVE).setRegistryName(BOGEY_DRIVE.getRegistryName()));
        ITEMS.add(new ItemBlock(TURNTABLE).setRegistryName(TURNTABLE.getRegistryName()));
        ITEMS.add(RELOCATOR);
        ITEMS.add(new ItemBlock(BOILER_BOGEY).setRegistryName(BOILER_BOGEY.getRegistryName()));
        ITEMS.add(new ItemBlock(BEARING_AXLE).setRegistryName(BEARING_AXLE.getRegistryName()));
        ITEMS.add(new BoilerBogey.GaugeItem(BOILER_BOGEY, 1, "boiler_bogey_narrow"));
        ITEMS.add(new BoilerBogey.GaugeItem(BOILER_BOGEY, 2, "boiler_bogey_wide"));
        for (Item i : ITEMS) event.getRegistry().register(i);
        BlockDictionary.registerOre("create:wrenchPickup", PHYSICS_BOGEY, true);
        BlockDictionary.registerOre("create:wrenchPickup", MOTOR_BOGEY, true);
        BlockDictionary.registerOre("create:wrenchPickup", BOGEY_DRIVE, true);
        BlockDictionary.registerOre("create:wrenchPickup", BEARING_AXLE, true);
    }

    static Class<? extends TileEntity> controllerClass() { return PhysParts.ControllerTE.class; }

    static TileEntity newController() { return new PhysParts.ControllerTE(); }

    // ------------------------------------------------------------------ VS mass table
    /** wheels and frames are heavy: bogeys weigh in at VS's HEAVY (8000 kg), which also keeps the centre of mass low */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static void masses() {
        try {
            Class<?> details = Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails");
            Field f = details.getDeclaredField("blockToMass");
            f.setAccessible(true);
            Map<Block, Object> map = (Map<Block, Object>) f.get(null);
            Class<? extends Enum> mass = (Class<? extends Enum>) Class.forName("org.valkyrienskies.mod.common.physics.BlockPhysicsDetails$Mass");
            Object heavy = Enum.valueOf(mass, "HEAVY");
            map.putIfAbsent(PHYSICS_BOGEY, heavy);
            map.putIfAbsent(MOTOR_BOGEY, heavy);
        } catch (Throwable t) {
            LogManager.getLogger("create").warn("Loconautics physics: could not set the VS bogey mass", t);
        }
    }

    // ------------------------------------------------------------------ ships
    @Nullable
    static PhysicsObject ship(World world, BlockPos pos) {
        Optional<PhysicsObject> o = ValkyrienUtils.getPhysoManagingBlock(world, pos);
        return o == null ? null : o.orElse(null);
    }

    /** world-space centre of a block that may sit on a ship (render = the client's interpolated transform) */
    static net.minecraft.util.math.Vec3d toWorld(World w, BlockPos p, boolean render) {
        PhysicsObject s = ship(w, p);
        if (s == null) return new net.minecraft.util.math.Vec3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
        org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform t = render ? s.getShipTransformationManager().getRenderTransform()
                : s.getShipTransformationManager().getCurrentTickTransform();
        org.joml.Vector3d v = new org.joml.Vector3d(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
        t.transformPosition(v, valkyrienwarfare.api.TransformType.SUBSPACE_TO_GLOBAL);
        return new net.minecraft.util.math.Vec3d(v.x, v.y, v.z);
    }

    /** a block of this kind on a physics car close to a world position (Gondola Swivel finding its swivel after the car assembled) */
    @Nullable
    static BlockPos shipBlockNear(World w, net.minecraft.util.math.Vec3d p, net.minecraft.block.Block kind) {
        for (PhysTrain t : TRAINS.values()) {
            if (t.world != w || t.ship == null) continue;
            org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform st = t.ship.getShipTransformationManager().getCurrentTickTransform();
            if (st == null) continue;
            org.joml.Vector3d v = new org.joml.Vector3d(p.x, p.y, p.z);
            st.transformPosition(v, valkyrienwarfare.api.TransformType.GLOBAL_TO_SUBSPACE);
            BlockPos c = new BlockPos(v.x, v.y, v.z);
            for (BlockPos q : BlockPos.getAllInBox(c.add(-1, -1, -1), c.add(1, 1, 1)))
                if (w.getBlockState(q).getBlock() == kind) return q.toImmutable();
        }
        return null;
    }

    /** server: one PhysTrain per ship (= per car) */
    static final Map<UUID, PhysTrain> TRAINS = new ConcurrentHashMap<>();
    /** client: the hub bogey of each car, which carries the synced gauge values */
    static final Map<UUID, WeakReference<PhysBogey.TE>> CLIENT_HUBS = new ConcurrentHashMap<>();

    static PhysTrain train(World w, PhysicsObject ship) {
        PhysTrain t = TRAINS.get(ship.getUuid());
        if (t == null || t.world != w) {
            t = new PhysTrain(ship.getUuid(), w);
            TRAINS.put(ship.getUuid(), t);
        }
        t.ship = ship;
        return t;
    }

    @Nullable
    static LocoPhysInit.PhysView view(World w, BlockPos pos) {
        PhysicsObject ship = ship(w, pos);
        if (ship == null) return null;
        if (w.isRemote) {
            WeakReference<PhysBogey.TE> r = CLIENT_HUBS.get(ship.getUuid());
            PhysBogey.TE hub = r == null ? null : r.get();
            return hub == null || hub.isInvalid() ? null : hub;
        }
        return TRAINS.get(ship.getUuid());
    }

    static boolean controllerClicked(World w, BlockPos pos, EntityPlayer p) {
        PhysicsObject ship = ship(w, pos);
        if (ship == null) return false;
        if (!w.isRemote) PhysParts.mount(w, pos, p, ship);
        return true;
    }

    static boolean couplerClicked(World w, BlockPos pos, EntityPlayer p) {
        PhysicsObject ship = ship(w, pos);
        if (ship == null) return false;
        if (!w.isRemote) {
            PhysTrain t = TRAINS.get(ship.getUuid());
            if (t == null || !t.uncoupleAt(pos, p))
                p.sendStatusMessage(new TextComponentString(TextFormatting.GRAY + "Not coupled - roll it gently into another car's coupler"), true);
        }
        return true;
    }

    static boolean inShipyard(BlockPos pos) {
        return org.valkyrienskies.mod.common.ships.chunk_claims.ShipChunkAllocator.isBlockInShipyard(pos);
    }

    static void say(EntityPlayer p, String msg) { p.sendStatusMessage(new TextComponentString(msg), true); }

    // ------------------------------------------------------------------ assembly
    /** blocks that are never part of a train car: the track itself and what stands beside it */
    static boolean isRailside(Block b) {
        return b instanceof BlockTrack || b instanceof BlockTrackCurve || b instanceof BlockTrackCurveEnd || b instanceof BlockTrackSlope
                || b instanceof BlockTrainStation || b instanceof BlockTrackSignal || b instanceof BlockTrainObserver;
    }

    /**
     * Sneak + right-click a physics bogey (empty hand): the car standing on it becomes one physics ship. Our own
     * flood fill first checks what VS is going to take (no track, at least two physics bogeys, all on straight track
     * along their axis), then track blocks go on VS's spawn blacklist so the line itself never comes along.
     */
    static void assemble(World w, BlockPos start, EntityPlayer p) {
        if (!(p instanceof EntityPlayerMP)) return;
        Set<Block> vsBlack = spawnBlacklist();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        List<BlockPos> bogeys = new ArrayList<>();
        todo.add(start);
        seen.add(start);
        while (!todo.isEmpty()) {
            BlockPos c = todo.poll();
            IBlockState s = w.getBlockState(c);
            if (s.getBlock() instanceof PhysBogey.Block) bogeys.add(c);
            if (seen.size() > 4096) { say(p, TextFormatting.RED + "Too big: this car touches more than 4096 blocks (is it joined to the ground?)"); return; }
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                BlockPos n = c.add(dx, dy, dz);
                if (seen.contains(n)) continue;
                IBlockState ns = w.getBlockState(n);
                Block b = ns.getBlock();
                if (ns.getMaterial() == Material.AIR || ns.getMaterial().isLiquid() || isRailside(b) || vsBlack != null && vsBlack.contains(b) || b == Blocks.BEDROCK) continue;
                seen.add(n);
                todo.add(n);
            }
        }
        if (bogeys.size() < 2) { say(p, TextFormatting.RED + "A physics car needs at least two physics / motor bogeys"); return; }
        for (BlockPos b : bogeys) {
            IBlockState s = w.getBlockState(b), t = w.getBlockState(b.down());
            if (!(t.getBlock() instanceof BlockTrack) || t.getValue(BlockTrack.AXIS) != s.getValue(BlockTrack.AXIS) || s.getValue(BlockBogey.UPSIDE_DOWN)) {
                say(p, TextFormatting.RED + "Every bogey has to stand on straight track, along it (" + b.getX() + " " + b.getY() + " " + b.getZ() + ")");
                return;
            }
        }
        if (vsBlack != null) for (Block b : net.minecraftforge.fml.common.registry.ForgeRegistries.BLOCKS) if (isRailside(b)) vsBlack.add(b);
        for (BlockPos b : bogeys) {
            TileEntity te = w.getTileEntity(b);
            if (te instanceof PhysBogey.TE) { ((PhysBogey.TE) te).wantPhysics = true; te.markDirty(); }
        }
        ValkyrienUtils.assembleShipAsOrderedByPlayer(w, (EntityPlayerMP) p, start, BlockFinder.BlockFinderType.FIND_ALLOWED_BLOCKS);
        w.playSound(null, start, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 0.8F, 0.7F);
        say(p, TextFormatting.GOLD + "Physics car assembled (" + seen.size() + " blocks, " + bogeys.size() + " bogeys)");
    }

    /** sneak + right-click a bogey of a standing car: put the blocks back down on the grid */
    static void disassemble(World w, BlockPos pos, EntityPlayer p, PhysicsObject ship) {
        PhysTrain t = TRAINS.get(ship.getUuid());
        if (t != null && Math.abs(t.speed) > 0.5) { say(p, TextFormatting.RED + "Stop the car first"); return; }
        if (t != null) t.dropAllLinks();
        ship.setPhysicsEnabled(true);
        ship.setShipAligningToGrid(true);
        ship.setDeconstructState(PhysicsObject.DeconstructState.DECONSTRUCT_NORMAL);
        TRAINS.remove(ship.getUuid());
        w.playSound(null, pos, SoundEvents.BLOCK_PISTON_CONTRACT, SoundCategory.BLOCKS, 0.8F, 0.7F);
        say(p, TextFormatting.GOLD + "Putting the car back down");
    }

    // ------------------------------------------------------------------ reflection into VS (not in the shared stubs)
    private static Field blacklistField;
    private static Method getShipData, getBlockPositions, setShipTransform, setForceGame, getCenterCoord, rotationQuaternion;
    private static Constructor<?> transformCtor;
    private static double gravity = Double.NaN;

    @Nullable
    @SuppressWarnings("unchecked")
    static Set<Block> spawnBlacklist() {
        try {
            if (blacklistField == null) {
                blacklistField = Class.forName("org.valkyrienskies.mod.common.ships.block_relocation.ShipSpawnDetector").getDeclaredField("blacklist");
                blacklistField.setAccessible(true);
            }
            return (Set<Block>) blacklistField.get(null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** every block position of a ship (ship space) */
    @SuppressWarnings("unchecked")
    static Iterable<BlockPos> blocks(PhysicsObject ship) {
        try {
            if (getBlockPositions == null) getBlockPositions = PhysicsObject.class.getMethod("getBlockPositions");
            Object o = getBlockPositions.invoke(ship);
            if (o instanceof Iterable) return (Iterable<BlockPos>) o;
        } catch (Throwable ignored) { }
        return Collections.emptyList();
    }

    static double gravity() {
        if (Double.isNaN(gravity)) {
            try {
                gravity = Math.abs(Class.forName("org.valkyrienskies.mod.common.config.VSConfig").getField("gravityVecY").getDouble(null));
            } catch (Throwable t) {
                gravity = 9.8;
            }
            if (gravity < 0.1) gravity = 9.8;
        }
        return gravity;
    }

    static Vector3dc centerCoord(ShipTransform t) {
        try {
            if (getCenterCoord == null) getCenterCoord = ShipTransform.class.getMethod("getCenterCoord");
            return (Vector3dc) getCenterCoord.invoke(t);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    static Quaterniondc rotation(ShipTransform t) {
        try {
            if (rotationQuaternion == null) rotationQuaternion = ShipTransform.class.getMethod("rotationQuaternion", valkyrienwarfare.api.TransformType.class);
            return (Quaterniondc) rotationQuaternion.invoke(t, valkyrienwarfare.api.TransformType.SUBSPACE_TO_GLOBAL);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** new ShipTransform(x, y, z, rotation, centre) - (x,y,z) is where the ship-space centre lands in the world */
    static ShipTransform newTransform(double x, double y, double z, Quaterniondc rot, Vector3dc centre) {
        try {
            if (transformCtor == null)
                transformCtor = ShipTransform.class.getConstructor(double.class, double.class, double.class, Quaterniondc.class, Vector3dc.class);
            return (ShipTransform) transformCtor.newInstance(x, y, z, rot, centre);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * physics thread, from inside a force callback: teleport the ship. VS reads its ShipData transform a few lines
     * later in the same step when the "use game transform" flag is set, and zeroes the velocities.
     */
    static void forcePose(PhysicsCalculations c, PhysicsObject ship, ShipTransform pose) {
        try {
            if (getShipData == null) getShipData = PhysicsObject.class.getMethod("getShipData");
            Object data = getShipData.invoke(ship);
            if (setShipTransform == null) setShipTransform = data.getClass().getMethod("setShipTransform", ShipTransform.class);
            setShipTransform.invoke(data, pose);
            if (setForceGame == null) setForceGame = PhysicsCalculations.class.getMethod("setForceToUseGameTransform", boolean.class);
            setForceGame.invoke(c, true);
            c.getLinearVelocity().zero();
            c.getAngularVelocity().zero();
        } catch (Throwable e) {
            LogManager.getLogger("create").warn("Loconautics physics: could not move a train car", e);
        }
    }

    /** a coupler block's world-facing unit vector in ship space */
    static EnumFacing facingOf(World w, BlockPos p) {
        IBlockState s = w.getBlockState(p);
        return s.getPropertyKeys().contains(LocoBlocks.FACING) ? s.getValue(LocoBlocks.FACING) : EnumFacing.NORTH;
    }
}
