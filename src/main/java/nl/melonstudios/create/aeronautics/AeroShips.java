package nl.melonstudios.create.aeronautics;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import nl.melonstudios.create.entity.EntityContraptionBase;
import nl.melonstudios.create.tileentity.actor.TileEntityBearingBase;
import nl.melonstudios.create.tileentity.actor.TileEntityMechanicalPiston;
import nl.melonstudios.create.util.ShipSpace;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ShipData;
import org.valkyrienskies.mod.common.ships.block_relocation.BlockFinder;
import org.valkyrienskies.mod.common.ships.chunk_claims.ShipChunkAllocator;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_world.IPhysObjectWorld;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;
import org.valkyrienskies.mod.common.ships.ship_world.WorldServerShipManager;
import org.valkyrienskies.mod.common.util.ValkyrienUtils;
import valkyrienwarfare.api.TransformType;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plumbing between Create and Valkyrien Skies ships (VS present only):
 * - {@link ShipSpace.Hooks}: Create's contraption entities (a bearing's rotor, a piston's pole...) spawned on a ship sit
 *   in its far-away shipyard: tracked from the ship's real place, drawn through the ship's render transform, and
 *   allowed to tick there (the shipyard around them is not "loaded" the vanilla way).
 * - contraptions are put back as blocks before a ship is built or landed (VS copies blocks, not entities), and their
 *   bearings start again on the new side by themselves (speed 0 -> RPM = assemble).
 * - sub-ships: VS can only build a ship from world blocks; a swivel bearing's rotor on a flying ship is built from the
 *   ship's own blocks, and {@link #placeSubShip} puts it where those blocks were (see the WorldServerShipManager mixin).
 */
public final class AeroShips implements ShipSpace.Hooks {
    private AeroShips() { }

    static void install() {
        ShipSpace.hooks = new AeroShips();
    }

    // ------------------------------------------------------------------ ShipSpace hooks
    @Nullable
    @Override
    public Vec3d toWorld(World world, double x, double y, double z) {
        PhysicsObject ship = AeroContent.ship(world, new BlockPos(x, y, z));
        if (ship == null) return null;
        Vector3d v = new Vector3d(x, y, z);
        ship.getShipTransformationManager().getCurrentTickTransform().transformPosition(v, TransformType.SUBSPACE_TO_GLOBAL);
        return new Vec3d(v.x, v.y, v.z);
    }

    @Override
    public boolean watching(Entity e, net.minecraft.entity.player.EntityPlayerMP player) {
        PhysicsObject ship = AeroContent.ship(e.world, new BlockPos(e.posX, e.posY, e.posZ));
        if (ship == null) return true;
        java.util.List<net.minecraft.entity.player.EntityPlayerMP> w = ship.getWatchingPlayers();
        return w == null || w.contains(player);
    }

    @Override
    public boolean beginRender(Entity e, float pt) { return AeroClient.ShipRender.begin(e, pt); }

    @Override
    public void endRender(Entity e) { AeroClient.ShipRender.end(e); }

    /** a contraption entity in a shipyard: the chunks around it are not loaded the vanilla way, let it tick anyway */
    @SubscribeEvent
    public static void canUpdate(EntityEvent.CanUpdate event) {
        Entity e = event.getEntity();
        if (e instanceof EntityContraptionBase && ShipChunkAllocator.isBlockInShipyard(new BlockPos(e.posX, e.posY, e.posZ)))
            event.setCanUpdate(true);
    }

    // ------------------------------------------------------------------ contraptions across ship moves
    /** before VS copies these tiles: every assembled bearing / piston puts its contraption back as blocks */
    static int landContraptions(Iterable<TileEntity> tiles) {
        int n = 0;
        for (TileEntity te : tiles) {
            if (te.isInvalid()) continue;
            if (te instanceof TileEntityBearingBase) {
                TileEntityBearingBase b = (TileEntityBearingBase) te;
                b.assemblyHold = 40;                                       // and stay blocks until VS has copied them
                if (!b.isAssembled()) continue;
                b.assemblyChanged = false;
                if (b.disassemble()) n++;
            } else if (te instanceof TileEntityMechanicalPiston && ((TileEntityMechanicalPiston) te).isAssembled()) {
                if (((TileEntityMechanicalPiston) te).disassemble()) n++;
            }
        }
        return n;
    }

    /** the tiles of a ship (its claimed chunks) */
    public static List<TileEntity> shipTiles(PhysicsObject ship) {
        List<TileEntity> out = new ArrayList<>();
        for (Chunk c : ship.getClaimedChunkCache()) if (c != null) out.addAll(c.getTileEntityMap().values());
        return out;
    }

    /**
     * The tiles VS will most likely take with it when it builds a ship from `start`: a flood fill over connected
     * blocks, skipping what VS never takes (air, liquids, natural ground). Generous on purpose: putting a bearing's
     * rotor down early costs nothing, a rotor left behind would vanish.
     */
    static List<TileEntity> tilesAround(World world, BlockPos start, int max) {
        List<TileEntity> out = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(start);
        seen.add(start);
        while (!todo.isEmpty() && seen.size() < max) {
            BlockPos p = todo.poll();
            TileEntity te = world.getTileEntity(p);
            if (te != null) out.add(te);
            for (EnumFacing f : EnumFacing.VALUES) {
                BlockPos o = p.offset(f);
                if (!seen.add(o)) continue;
                if (takenByVs(world.getBlockState(o))) todo.add(o);
            }
        }
        return out;
    }

    static boolean takenByVs(IBlockState s) {
        Material m = s.getMaterial();
        if (m == Material.AIR || m.isLiquid()) return false;
        return s.getBlock() != Blocks.STONE && s.getBlock() != Blocks.DIRT && s.getBlock() != Blocks.GRASS && s.getBlock() != Blocks.BEDROCK
                && s.getBlock() != Blocks.SAND && s.getBlock() != Blocks.GRAVEL;
    }

    // ------------------------------------------------------------------ sub-ships (built from a flying ship's blocks)
    /** new ship id -> (parent ship, the start block in the parent's block space) */
    static final Map<UUID, Object[]> SUB_SHIPS = new ConcurrentHashMap<>();

    /**
     * Build a ship from the blocks connected to `start`: in the world like the assembler, or - when `start` is on a
     * ship - out of that ship's own blocks, placed exactly where they were. Returns the new ship's data (it spawns on
     * VS's next tick), or null.
     */
    @Nullable
    public static ShipData buildShipData(World world, BlockPos start) {
        IPhysObjectWorld pw = ValkyrienUtils.getPhysObjWorld(world);
        if (!(pw instanceof WorldServerShipManager)) return null;
        ShipData data = ValkyrienUtils.createNewShip(world, start);
        PhysicsObject parent = AeroContent.ship(world, start);
        if (parent != null) SUB_SHIPS.put(data.getUuid(), new Object[]{parent, start});
        ((WorldServerShipManager) pw).queueShipSpawn(data, start, BlockFinder.BlockFinderType.FIND_ALLOWED_BLOCKS);
        return data;
    }

    /**
     * Called by VS (mixin) once a new ship's blocks are copied and its centre of mass is known. For a sub-ship the
     * normal "keep the infuser where it was" step assumes world coordinates; place it from the parent's pose instead:
     * new-ship point x sits where the parent's point start + (x - claimCentre) is.
     * @return true = handled (VS skips its own step)
     */
    public static boolean placeSubShip(ShipData data) {
        Object[] sub = SUB_SHIPS.remove(data.getUuid());
        if (sub == null) return false;
        PhysicsObject parent = (PhysicsObject) sub[0];
        BlockPos start = (BlockPos) sub[1];
        ShipTransform pt = parent.getShipTransformationManager().getCurrentTickTransform();
        Vector3dc claimCentre = data.getShipTransform().getCenterCoord();
        Vector3dc com = data.getInertiaData().getGameTickCenterOfMass();
        Vector3d at = new Vector3d(start.getX(), start.getY(), start.getZ()).add(com).sub(claimCentre);
        pt.transformPosition(at, TransformType.SUBSPACE_TO_GLOBAL);
        Quaterniond rot = pt.rotationQuaternion(TransformType.SUBSPACE_TO_GLOBAL);
        ShipTransform placed = new ShipTransform(at.x, at.y, at.z, rot, new Vector3d(com));
        data.setShipTransform(placed);
        data.setPrevTickShipTransform(placed);
        data.getPhysicsData().markCollisionShapeDirty();
        // the parent lost those blocks: rebuild its collision shape too, or the new ship sits stuck in the old one
        if (parent.getShipData() != null) parent.getShipData().getPhysicsData().markCollisionShapeDirty();
        return true;
    }

    private static boolean toldSkip;

    /** the transform-packet fix in action: VS would have stopped updating every ship after this one */
    public static void skippedUnknownShip(UUID id) {
        if (toldSkip) return;
        toldSkip = true;
        org.apache.logging.log4j.LogManager.getLogger("create").info("Create Aeronautics: ship {} is not loaded here - skipped it and kept updating the others (VS alone would freeze them)", id);
    }

    @Nullable
    public static PhysicsObject byId(World world, @Nullable UUID id) {
        if (id == null) return null;
        IPhysObjectWorld pw = ValkyrienUtils.getPhysObjWorld(world);
        return pw == null ? null : pw.getPhysObjectFromUUID(id);
    }
}
