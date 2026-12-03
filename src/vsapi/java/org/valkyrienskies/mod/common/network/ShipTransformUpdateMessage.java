package org.valkyrienskies.mod.common.network;

import net.minecraft.util.Tuple;
import net.minecraft.util.math.AxisAlignedBB;
import org.valkyrienskies.mod.common.ships.ship_transform.ShipTransform;

import java.util.Map;
import java.util.UUID;

/** the real field is package-private: only the mixin merged INTO this package's handler reads it */
public class ShipTransformUpdateMessage {
    public final Map<UUID, Tuple<ShipTransform, AxisAlignedBB>> shipTransforms = null;
}
