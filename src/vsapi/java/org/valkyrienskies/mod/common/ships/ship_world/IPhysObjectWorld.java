package org.valkyrienskies.mod.common.ships.ship_world;

import java.util.UUID;

public interface IPhysObjectWorld {
    PhysicsObject getPhysObjectFromUUID(UUID id);
    Iterable<PhysicsObject> getAllLoadedPhysObj();
}
