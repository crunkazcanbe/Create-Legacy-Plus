package com.createengines.engine.sim;

/**
 * How much exhaust heat a pipe takes before it is stressed, and when its flanges and wrapping glow (2.8). Only a look and a
 * goggle line: a stressed pipe changes nothing the engine makes or does (author, 2026-12-04).
 *
 * <p>Judged per head the run serves, since a run that serves more heads is that much more pipe: about 3 heat a second
 * for a naturally aspirated cylinder at speed ({@link HeatRecovery}), so a standard pipe glows only on an engine pushed
 * well past that (boost, nitrous, a hot fuel), and a Hi-flow exhaust pipe takes half as much again.
 */
public final class ManifoldHeat {

	/** Heat a second per head a standard exhaust pipe takes before it glows. */
	public static final double LIMIT = 4;
	/** How much more a Hi-flow exhaust pipe takes. */
	public static final double WIDE_MARGIN = 1.5;
	/** A glow is held until the heat falls this share below the limit, so a pipe on the edge does not flicker. */
	static final double HOLD = 0.85;
	/** How fast the heat a run is judged on follows the heat it carries, per tick: a few seconds to warm or cool. */
	public static final double SMOOTHING = 0.03;

	private ManifoldHeat() {
	}

	/** Heat a second per head a pipe takes before it is stressed. */
	public static double limit(boolean wide) {
		return wide ? LIMIT * WIDE_MARGIN : LIMIT;
	}

	/** The run's heat a second per head against what the pipe takes: 1 is at the limit. */
	public static double load(double heatPerHead, boolean wide) {
		return Math.max(0, heatPerHead) / limit(wide);
	}

	/** Whether a pipe should glow at {@code heatPerHead}, given whether it glows now. */
	public static boolean hot(double heatPerHead, boolean wide, boolean glowing) {
		return glows(load(heatPerHead, wide), glowing);
	}

	/** Whether a pipe at {@code load} (1 is at its limit) should glow, given whether it glows now. */
	static boolean glows(double load, boolean glowing) {
		return glowing ? load >= HOLD : load > 1;
	}
}
