package org.valkyrienskies.mod.common.ships.ship_transform;

import org.joml.Matrix3dc;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import valkyrienwarfare.api.TransformType;

public class ShipTransform {
    public ShipTransform(double posX, double posY, double posZ, Quaterniondc rotation, Vector3dc centerCoord) { }
    public void transformPosition(Vector3d v, TransformType t) { }
    public void transformDirection(Vector3d v, TransformType t) { }
    public Matrix3dc createRotationMatrix(TransformType t) { return null; }
    public Quaterniond rotationQuaternion(TransformType t) { return null; }
    public Vector3dc getCenterCoord() { return null; }
    public double getPosX() { return 0; }
    public double getPosY() { return 0; }
    public double getPosZ() { return 0; }
}
