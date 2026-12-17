package com.createengines.engine.sim;

/**
 * How a summing differential joins two engines onto one load. Each engine keeps its own network, simulation and governor;
 * the differential is a source on a third network, its output. It is the carrier of a real differential: it turns at the
 * <b>mean</b> of the two input speeds, and the load on it is shared as <b>equal torque</b>, so each engine carries half of
 * the output's torque at its own speed. Power in is then the power out: torque/2 times each speed, summed, is the torque
 * times the mean.
 * <p>
 * Everything is per RPM, as Create's stress is (a block's stress is its impact times its speed, and so is its capacity
 * as the crankshaft publishes it), so a torque here is a stress per RPM.
 */
public final class DifferentialSum {

	private DifferentialSum() {
	}

	/** The output's speed, RPM, for two input speeds: the mean of their sizes (it turns one way, whichever way an input does). */
	public static double outputRpm(double a, double b) {
		return (size(a) + size(b)) / 2;
	}

	/**
	 * The most torque, per RPM of the output, the two engines can carry between them: each carries half, so the weaker
	 * engine sets it, doubled.
	 */
	public static double outputCapacity(double capacityA, double capacityB) {
		return 2 * Math.min(clean(capacityA), clean(capacityB));
	}

	/**
	 * What each engine is asked to carry: half the output's torque, never more than the engine offers, so a weak engine
	 * is not asked past what it has and stops dead.
	 */
	public static double engineLoad(double outputImpact, double engineCapacity) {
		return Math.min(clean(outputImpact) / 2, clean(engineCapacity));
	}

	/** The output's torque per RPM, from the stress its network asks and the speed it turns at (0 with nothing turning). */
	public static double outputImpact(double networkStress, double outputRpm) {
		double rpm = size(outputRpm);
		return rpm > 0 ? clean(networkStress) / rpm : 0;
	}

	private static double size(double value) {
		return Double.isFinite(value) ? Math.abs(value) : 0;
	}

	private static double clean(double value) {
		return Double.isFinite(value) ? Math.max(0, value) : 0;
	}
}
