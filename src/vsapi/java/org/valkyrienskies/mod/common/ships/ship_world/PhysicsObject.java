package org.valkyrienskies.mod.common.ships.ship_world;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;
import org.valkyrienskies.mod.common.ships.physics_data.ShipInertiaData;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransformationManager;

import java.util.UUID;
import org.valkyrienskies.mod.common.ships.chunk_claims.ClaimedChunkCacheController;

public class PhysicsObject {
    public World getWorld() { return null; }
    public UUID getUuid() { return null; }
    public String getName() { return null; }
    public BlockPos getReferenceBlockPos() { return null; }
    public ShipTransformationManager getShipTransformationManager() { return null; }
    public ShipTransform getShipTransform() { return null; }
    public PhysicsCalculations getPhysicsCalculations() { return null; }
    public ShipInertiaData getInertiaData() { return null; }
    public ClaimedChunkCacheController getClaimedChunkCache() { return null; }
    public java.util.List<net.minecraft.entity.player.EntityPlayerMP> getWatchingPlayers() { return null; }
    public boolean isPhysicsEnabled() { return false; }
    public void setPhysicsEnabled(boolean b) { }
    public boolean isShipAligningToGrid() { return false; }
    public void setShipAligningToGrid(boolean b) { }
    public DeconstructState getDeconstructState() { return null; }
    public void setDeconstructState(DeconstructState s) { }

    public org.valkyrienskies.mod.client.render.PhysObjectRenderManager getShipRenderer() { return null; }
    public org.valkyrienskies.mod.common.ships.interpolation.ITransformInterpolator getTransformInterpolator() { return null; }
    public org.valkyrienskies.mod.common.ships.ShipData getShipData() { return null; }
    public org.joml.Vector3dc getCenterCoord() { return null; }

    public enum DeconstructState { NOT_DECONSTRUCTING, DECONSTRUCT_NORMAL, DECONSTRUCT_IMMEDIATE_NO_COPY }
}
