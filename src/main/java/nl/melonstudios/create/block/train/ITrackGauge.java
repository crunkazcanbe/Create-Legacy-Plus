package nl.melonstudios.create.block.train;

import net.minecraft.block.state.IBlockState;

/**
 * Create Legacy+ hook (MIT, for add-ons such as Steam 'n' Rails Legacy): a track block of another gauge.
 * Trains never roll from one gauge onto another (Create's own track is gauge 0 = standard).
 */
public interface ITrackGauge {
    int trackGauge(IBlockState state);
}
