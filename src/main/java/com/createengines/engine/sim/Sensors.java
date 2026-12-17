package com.createengines.engine.sim;

/**
 * What the engine-management blocks read off the simulation. Pure functions of figures the simulation already keeps, so
 * they can be tested without a world.
 */
public final class Sensors {

	private Sensors() {
	}

	/**
	 * The air a cylinder drew in as a share of what its bore holds at bottom dead centre. Above 1 only if something
	 * is pushing it in.
	 */
	public static double airCharge(CylinderSpec spec, double freshAir) {
		return Math.max(0, freshAir) / spec.volumeAt(180);
	}
}
