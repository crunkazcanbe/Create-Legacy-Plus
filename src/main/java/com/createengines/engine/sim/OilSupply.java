package com.createengines.engine.sim;

/** Where an engine's oil comes from. Implemented by the oil tanks of its cylinder heads. */
public interface OilSupply {

	OilSupply NONE = mb -> 0;

	/** Removes up to {@code mb} of oil and returns how much was actually delivered. */
	double draw(double mb);

	/** How well the oil last delivered lubricates, from 0 to 1: 1 for proper engine oil, less for a makeshift one. */
	default double lubricity() {
		return 1;
	}

	/**
	 * Whether all the oil last delivered is a makeshift one that burns away as it is used (plant oil). An engine fed it is
	 * always running on new oil, with no pan needed to change it.
	 */
	default boolean burnsOff() {
		return false;
	}
}
