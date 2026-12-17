package com.createengines.engine.sim;

/**
 * A compression release brake: with the fuel cut, it cracks the exhaust valve open as the piston reaches the top of its
 * compression stroke. The air the piston has squeezed escapes down the exhaust instead of pushing the piston back down,
 * so the work of squeezing it is taken out of the crank and not given back.
 * <p>
 * Nothing here says how hard it brakes. That comes from the cylinders' own gas: a bigger engine, a higher compression
 * ratio or a boosted intake has more air to squeeze and throw away.
 */
public final class CompressionBrake {

	/** When a fully-on brake starts to open the exhaust valve, in cam-cycle degrees (360 is firing TDC). */
	static final double OPEN = 345;
	/** How much later a brake starts when it is barely on: it then lets the squeezed air push back before venting it. */
	static final double LATEST = 90;
	/** How long the release lasts, in cam-cycle degrees. */
	static final double DURATION = 45;
	/** How far a fully-on brake opens the valve, against the exhaust cam's own full lift: it has to empty the cylinder fast. */
	static final double LIFT = 3;

	private CompressionBrake() {
	}

	/**
	 * How far on a brake is, 0 (off) to 1 (full): the redstone signal's share of 15, and nothing at all unless the fuel
	 * is cut, so that a brake can never fight a firing cylinder.
	 */
	public static double strength(int signal, boolean fuelCut) {
		if (!fuelCut)
			return 0;
		return Math.max(0, Math.min(signal, Throttle.FULL_SIGNAL)) / (double) Throttle.FULL_SIGNAL;
	}

	/**
	 * The lift a brake adds to the exhaust valve at a cam-cycle angle: a half sine, later and smaller the less the brake
	 * is on, so that how hard it brakes follows the signal at any speed and not only how fast the air can get out.
	 *
	 * @param strength how far on the brake is, above 0 to 1
	 */
	static double lift(double camCycleDegrees, double strength) {
		double open = OPEN + (1 - strength) * LATEST;
		return strength * LIFT * CamProfile.lift(camCycleDegrees, open, open + DURATION);
	}
}
