package org.valkyrienskies.mod.common.util;

import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.block_relocation.BlockFinder;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

import java.util.Optional;

public final class ValkyrienUtils {
    public static Optional<PhysicsObject> getPhysoManagingBlock(World world, BlockPos pos) { return null; }
    public static Iterable<PhysicsObject> getPhysosLoadedInWorld(World world) { return null; }
    public static void fixEntityToShip(Entity e, Vector3dc posInLocal, PhysicsObject ship) { }
    public static org.valkyrienskies.mod.common.ships.ShipData createNewShip(World world, BlockPos physInfuserPos) { return null; }
    public static org.valkyrienskies.mod.common.ships.ship_world.IPhysObjectWorld getPhysObjWorld(World world) { return null; }
    public static void assembleShipAsOrderedByPlayer(World w, EntityPlayerMP creator, BlockPos pos, BlockFinder.BlockFinderType type) { }
}
