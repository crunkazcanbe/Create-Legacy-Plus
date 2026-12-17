package com.createengines.engine.sim;

/**
 * A butterfly valve in an exhaust line that shuts on a redstone signal, for the engines a {@link CompressionBrake}
 * cannot brake: a Wankel has no exhaust valve to open. Any signal cuts the fuel of the rotors it serves, and the further
 * the valve shuts the harder each has to push its gas out past it.
 */
public final class ExhaustBrake {

	/** How far above ambient a fully shut valve backs the exhaust up: about what a real exhaust brake holds. */
	static final double PRESSURE = 4;

	private ExhaustBrake() {
	}

	/** How far shut a signal holds the valve, 0 (open) to 1 (shut): its share of 15. */
	public static double strength(int signal) {
		return Math.max(0, Math.min(signal, Throttle.FULL_SIGNAL)) / (double) Throttle.FULL_SIGNAL;
	}

	/** How far above ambient the gas backs up behind the valve. */
	public static double backPressure(double strength) {
		return PRESSURE * Math.max(0, Math.min(1, strength));
	}
}
