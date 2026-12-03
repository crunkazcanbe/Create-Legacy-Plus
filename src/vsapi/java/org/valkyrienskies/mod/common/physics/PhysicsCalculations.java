package org.valkyrienskies.mod.common.physics;

import org.joml.Matrix3d;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.ships.ship_world.PhysicsObject;

public class PhysicsCalculations {
    public boolean actAsArchimedes;
    public PhysicsObject getParent() { return null; }
    public void addForceAtPoint(Vector3dc posRelToShipCenter, Vector3dc force, Vector3d cross) { }
    public void addForce(Vector3dc force) { }
    public void addTorque(Vector3dc torque) { }
    public Vector3d getVelocityAtPoint(Vector3dc posRelToShipCenter) { return null; }
    public Vector3d getLinearVelocity() { return null; }
    public Vector3d getAngularVelocity() { return null; }
    public Vector3d getPhysCenterOfMass() { return null; }
    public Matrix3d getPhysMOITensor() { return null; }
    public double getInvMass() { return 0; }
    public double getPhysicsTimeDeltaPerPhysTick() { return 0; }
}
