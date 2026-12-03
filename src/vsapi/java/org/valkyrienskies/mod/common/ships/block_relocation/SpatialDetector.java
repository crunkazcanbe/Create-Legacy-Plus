package org.valkyrienskies.mod.common.ships.block_relocation;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public abstract class SpatialDetector {
    public final BlockPos firstBlock = null;
    public final World worldObj = null;
    public abstract boolean isValidExpansion(int x, int y, int z);
}
