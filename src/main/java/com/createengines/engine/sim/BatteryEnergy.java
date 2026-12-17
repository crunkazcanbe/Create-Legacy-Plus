package com.createengines.engine.sim;

/**
 * Converts between sparks of battery charge and the Forge Energy other mods' cables carry. One spark is worth
 * {@link #FE_PER_SPARK}: what an alternator at its default setting makes (2 FE per RPM a tick against 0.01 sparks per RPM a tick),
 * so charging a battery and drawing it back through a wire is break-even rather than a way to make energy. Energy goes in
 * through a wire at the same rate.
 */
public final class BatteryEnergy {

	public static final int FE_PER_SPARK = 200;

	private BatteryEnergy() {
	}

	/** Whole FE that {@code sparks} of charge are worth, never negative and never more than an int holds. */
	public static int toEnergy(double sparks) {
		// Max with 0 drops a negative; a NaN stays NaN and casts to 0
		return (int) Math.min(Integer.MAX_VALUE, Math.floor(Math.max(0, sparks) * FE_PER_SPARK));
	}

	/**
	 * Whole FE it takes to fill {@code sparks} of room, rounded up so that the last part of a unit can be filled too (the part over
	 * is lost, never gained). Never negative and never more than an int holds.
	 */
	public static int toEnergyNeeded(double sparks) {
		return (int) Math.min(Integer.MAX_VALUE, Math.ceil(Math.max(0, sparks) * FE_PER_SPARK));
	}

	/**
	 * {@code sparks} of charge, or of charge a tick, as the FE figure a player reads: the nearest whole number, its thousands
	 * grouped. Charge is counted in sparks inside the mod and shown in FE everywhere.
	 */
	public static String shown(double sparks) {
		return String.format(java.util.Locale.ROOT, "%,d", Math.round(Math.max(0, sparks) * FE_PER_SPARK));
	}

	/** The sparks that {@code energy} FE is worth. */
	public static double toSparks(int energy) {
		return Math.max(0, energy) / (double) FE_PER_SPARK;
	}
}
