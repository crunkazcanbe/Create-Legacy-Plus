package org.valkyrienskies.mod.common.ships.ship_world;

import net.minecraft.util.math.BlockPos;
import org.valkyrienskies.mod.common.ships.ShipData;
import org.valkyrienskies.mod.common.ships.block_relocation.BlockFinder;

import java.util.UUID;

public class WorldServerShipManager implements IPhysObjectWorld {
    public PhysicsObject getPhysObjectFromUUID(UUID id) { return null; }
    public Iterable<PhysicsObject> getAllLoadedPhysObj() { return null; }
    public void queueShipSpawn(ShipData data, BlockPos spawnPos, BlockFinder.BlockFinderType type) { }
}
