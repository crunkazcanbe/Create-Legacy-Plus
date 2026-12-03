package org.valkyrienskies.mod.common.block;

import net.minecraft.util.math.BlockPos;
import org.joml.Vector3dc;
import org.valkyrienskies.mod.common.physics.PhysicsCalculations;

public interface IBlockTorqueProvider extends Comparable<IBlockTorqueProvider> {
    Vector3dc getTorqueInGlobal(PhysicsCalculations calculations, BlockPos pos);
    default int compareTo(IBlockTorqueProvider o) { return 0; }
    default int getBlockSortingIndex() { return 0; }
}
