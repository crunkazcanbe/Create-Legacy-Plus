package com.createengines.engine.sim;

/**
 * How fast parts wear on this server, on top of {@link Wear}'s figures: the {@code wear.wearRate} setting, and the
 * engine's speed measured against the fastest it may turn. Pure arithmetic, so it is unit tested.
 */
public final class WearPace {

	private WearPace() {
	}

	/**
	 * The speed a part wears at. {@link Wear}'s figures are for engines limited to {@value OutputGearing#KEPT_RPM} RPM,
	 * Create's default; where Create's {@code maxRotationSpeed} and {@code power.rpmScale} give the engine another limit,
	 * a given share of that limit wears as the same share of {@value OutputGearing#KEPT_RPM} does.
	 *
	 * @param rpm   how fast the engine (not its geared shaft) is turning
	 * @param limit the fastest the engine may turn, RPM ({@link OutputGearing#engineLimit})
	 */
	public static double rpm(double rpm, double limit) {
		return limit > 0 && Double.isFinite(limit) ? rpm * (OutputGearing.KEPT_RPM / limit) : rpm;
	}

	/** The span of wear that {@code seconds} of running count for, with {@code wear.wearRate} applied. */
	public static double seconds(double seconds) {
		return seconds * Tuning.wearRate;
	}
}
