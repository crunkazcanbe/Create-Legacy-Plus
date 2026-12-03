package org.valkyrienskies.mod.common.ships.interpolation;

import net.minecraft.util.math.AxisAlignedBB;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;

public interface ITransformInterpolator {
    void onNewTransformPacket(ShipTransform transform, AxisAlignedBB aabb);
}
