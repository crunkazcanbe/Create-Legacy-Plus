package nl.melonstudios.create.util;

import net.minecraft.util.EnumFacing;
import nl.melonstudios.create.savedata.WorldRedstoneSignals;

import javax.annotation.Nullable;

/**
 * Pride: a tile with Redstone Link frequency slots (Clockwork's Smart Flap Bearing / Gimbal Bearing) that a Linked
 * Controller can bind to like a Redstone Link: click the slot with the controller, then press the key to bind.
 */
public interface LinkBindTarget {
    /** the frequency of the slot under the cursor (side + hit inside the block), or null when there is none */
    @Nullable
    WorldRedstoneSignals.LinkFrequency bindFrequency(EnumFacing side, float hx, float hy, float hz);
}
