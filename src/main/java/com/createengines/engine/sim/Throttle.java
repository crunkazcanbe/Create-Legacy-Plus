package com.createengines.engine.sim;

/** How a throttle body's pedal maps to its valve. */
public final class Throttle {

	/** Strongest redstone signal. */
	public static final int FULL_SIGNAL = 15;

	/** How sharply air gain flattens off as the valve opens: a half-open valve already passes most of the air. */
	private static final double AIR_CURVE = 4;

	/**
	 * Furthest a throttle body's bore can be opened past the plain intake, as a multiple of it. Past 1 the valve passes
	 * more than the intake would on its own, which is what an engine that breathes badly at speed needs to turn faster.
	 */
	public static final double MAX_WIDE_OPEN = 1.5;

	/** How far over the leanest shot a plug can light a throttled one is raised, so rounding never leaves it short. */
	private static final double LIGHTING_MARGIN = 1.01;

	private Throttle() {
	}

	/**
	 * The share of the injector's shot a throttle body's linkage lets through. It follows the curve of air against
	 * opening, not the air the cylinder actually breathes, which also falls with engine speed: closing the throttle
	 * no longer floods the engine, but the mixture still drifts with speed, so metering stays the player's to tune.
	 * Past full opening it gives no more: the shot stays the injector's, and a bigger bore only lets a fast engine, which
	 * runs rich because it cannot fill, breathe enough to burn it. A plug-lit cylinder is given more where this share
	 * would leave it too lean to light; see {@link #keptLightable}.
	 */
	public static double fuelTrim(double opening) {
		double clamped = Math.max(0, Math.min(1, opening));
		return (1 - Math.exp(-AIR_CURVE * clamped)) / (1 - Math.exp(-AIR_CURVE));
	}

	/**
	 * The shot a plug-lit cylinder behind a part-closed throttle takes. A slow cylinder fills nearly full through the valve
	 * while the linkage has cut its fuel all the same, which left it too lean to light, slower still, and then stopped. So
	 * a shot the trim alone made too lean is raised just far enough to light. One that lights as it is, or that would be
	 * too lean with no throttle too, is left exactly as it was.
	 *
	 * @param shot     the shot with the linkage's trim applied
	 * @param fuelTrim the share the linkage let through, from {@link #fuelTrim}
	 * @param leanest  the smallest shot the plug can light in the air the cylinder holds
	 */
	static double keptLightable(double shot, double fuelTrim, double leanest) {
		double raised = leanest * LIGHTING_MARGIN;
		// With no trim the shot divided by it is the shot, which is under the leanest here and so under what it would be raised to
		if (!(fuelTrim > 0) || shot >= leanest || shot / fuelTrim < raised)
			return shot;
		return raised;
	}

	/**
	 * How far open an intake is with these throttle bodies in series: the most closed one governs, and with none (or none
	 * loaded) it is the plain intake, 1. A bore opened past the intake gives more than 1 only when every body in the line does.
	 */
	public static double inSeries(java.util.Collection<Double> openings) {
		return openings.stream()
			.mapToDouble(Double::doubleValue)
			.min()
			.orElse(1);
	}

	/** How open the valve is: its idle stop with no signal, rising evenly to wide open at full signal strength. */
	public static double opening(double idle, int signal) {
		return opening(idle, 1, signal);
	}

	/**
	 * How open the valve is with a bore that opens to {@code wideOpen} (1 for the plain intake, up to
	 * {@link #MAX_WIDE_OPEN}) at full signal strength.
	 */
	public static double opening(double idle, double wideOpen, int signal) {
		double wide = Math.max(idle, Math.min(MAX_WIDE_OPEN, wideOpen));
		return idle + (wide - idle) * Math.max(0, Math.min(FULL_SIGNAL, signal)) / FULL_SIGNAL;
	}
}
