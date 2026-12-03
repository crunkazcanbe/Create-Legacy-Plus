package org.valkyrienskies.mod.common.ships;

import org.valkyrienskies.mod.common.ships.physics_data.ShipInertiaData;
import org.valkyrienskies.mod.common.ships.physics_data.ShipPhysicsData;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;

import java.util.UUID;

public class ShipData {
    public UUID getUuid() { return null; }
    public String getName() { return null; }
    public ShipTransform getShipTransform() { return null; }
    public void setShipTransform(ShipTransform t) { }
    public void setPrevTickShipTransform(ShipTransform t) { }
    public ShipInertiaData getInertiaData() { return null; }
    public ShipPhysicsData getPhysicsData() { return null; }
}
