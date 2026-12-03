package org.valkyrienskies.mod.common.ships.physics_data;

import org.joml.Matrix3dc;
import org.joml.Vector3dc;

public class ShipInertiaData {
    public double getGameTickMass() { return 0; }
    public Matrix3dc getGameMoITensor() { return null; }
    public Vector3dc getGameTickCenterOfMass() { return null; }
}
