package com.createengines.engine.sim;

/**
 * What each wearing step adds to a build's wear total. The total itself moves for other reasons too (a repair, a part
 * swapped in or out, one that is no longer counted), so it is read just before the step and just after it, and only that
 * difference is counted. A battery wears as it is drawn on, between steps, and is counted from how much it says it has taken.
 * Pure arithmetic, so it is unit tested.
 */
public final class WearGain {

	private double batteriesBefore = Double.NaN;
	private float added = WearTotal.NONE;

	/** What the last step added to the total, 0 to 1, or {@link WearTotal#NONE} where that is not known. */
	public float added() {
		return added;
	}

	/**
	 * One wearing step.
	 *
	 * @param before    the total just before the step wore the parts, below 0 for none
	 * @param after     the total just after it, or below 0 for none (a step in which a part failed has none: a failure is not wear)
	 * @param batteries all the wear the build's batteries have taken from being drawn on, added up
	 * @param parts     how many parts the total is the mean of
	 */
	public void step(double before, double after, double batteries, int parts) {
		double drawn = batteries - batteriesBefore;
		batteriesBefore = batteries;
		if (!(before >= 0) || !(after >= 0)) {
			added = WearTotal.NONE;
			return;
		}
		// The first step has nothing to measure the batteries from, and one that has left takes its count with it
		double share = Double.isNaN(drawn) || parts <= 0 ? 0 : Math.max(0, drawn) / parts;
		added = (float) (Math.max(0, after - before) + share);
	}
}
