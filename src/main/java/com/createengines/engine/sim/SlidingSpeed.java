package com.createengines.engine.sim;

/**
 * The mean speed over the last whole firing cycle, up to date at every tick: what the shaft is told just after the throttle has
 * been asked to move, so that it answers at once. {@link MeanSpeed} lags up to two cycles, which is steadier (it smooths
 * a governor's hunting and a slow settling) and is what is shown the rest of the time.
 * <p>
 * The cycle is kept as the time each small slice of it last took, so the window slides: it is always a whole number of the
 * crank's own ripple long (the firing ripple cancels) and lags about half of it. That is a whole cycle at first, and on a
 * one-cylinder engine or one whose cylinders do not fire evenly. Once a cycle has run steady, the shortest share of it whose
 * mean holds as level as the whole cycle's is used instead: a quarter of the cycle on an evenly firing four, a sixth on a
 * six, so the window there lags four and six times less. A cycle that is not steady (the throttle just moved) keeps the
 * window it had. A steady one may only shorten it: it takes two quiet cycles in a row to lengthen it, or to put it back to
 * the whole cycle when no shorter window is level any more. With no whole cycle to go by it is the instant speed. It is only read from outside; nothing in the
 * simulation runs on it.
 */
public final class SlidingSpeed {

	/** Crank degrees in one slice, a whole share of the cycle. */
	private static final double SLICE = 10;
	private static final int SLICES = (int) (SimMath.CYCLE / SLICE);
	/**
	 * Shorter windows tried, in slices, shortest first: the shares of a cycle that one ripple of an evenly firing engine of
	 * 12, 9, 8, 6, 4, 3 and 2 cylinders takes.
	 */
	private static final int[] SHORTER = {6, 8, 9, 12, 18, 24, 36};
	/** The figures below are in tenths of a percent, a share rounded to the nearest. */
	private static final double PER_MILLE = 1000;
	/**
	 * A cycle is steady enough to judge the ripple by when it took no more than this longer or shorter than the one before
	 * (1%). An engine still settling drifts by about half that; the drift is taken out before the ripple is judged.
	 */
	static final long STEADY = 10;
	/**
	 * Only a second cycle in a row this steady (0.2%), with no shorter window holding level, puts the window back to the
	 * whole cycle (a cylinder that stopped firing). One less steady, or the first quiet one, may be the start of a climb,
	 * whose bend is no ripple.
	 */
	static final long QUIET = 2;
	/**
	 * A shorter window is used when, over a steady cycle, its mean moved by no more than this (0.4%) wherever it lay: well
	 * inside the least change ever sent to a shaft (1%), so what is left of the ripple sends nothing.
	 */
	static final long LEVEL = 4;

	/** Seconds each of the last slices took, a ring whose oldest entry is at {@code next}. */
	private final double[] seconds = new double[SLICES];
	private int next;
	private int count;
	/** The slice being turned through now: how far into it the crank is, and how long that has taken. */
	private double degreesIn;
	private double secondsIn;
	private double value;
	/** Slices the figure is the mean over. */
	private int window = SLICES;
	/** Seconds the last whole cycle took, to tell a steady one; 0 with none yet. */
	private double lastCycle;
	/** Whether the last whole cycle was quiet. */
	private boolean quiet;

	/** Takes in a step of the crank. One that cannot be read forgets the window. */
	void turn(double degrees, double dt) {
		if (!(degrees > 0 && degrees <= SimMath.CYCLE && dt > 0) || !Double.isFinite(dt)) {
			forget();
			return;
		}
		double perDegree = dt / degrees;
		while (degreesIn + degrees >= SLICE) {
			double part = SLICE - degreesIn;
			seconds[next] = secondsIn + part * perDegree;
			next = (next + 1) % SLICES;
			count = Math.min(SLICES, count + 1);
			if (next == 0 && count == SLICES)
				cycleDone();
			degrees -= part;
			degreesIn = 0;
			secondsIn = 0;
		}
		degreesIn += degrees;
		secondsIn += degrees * perDegree;
	}

	/**
	 * Works out the figure at the end of a tick.
	 *
	 * @param instant the crank's speed now, RPM
	 * @param own     whether the engine turned itself through the tick; false for a crank that is stopped, held by a clutch or
	 *                placed by a restore, which forgets the window
	 */
	void update(double instant, boolean own) {
		double now = Double.isFinite(instant) ? instant : 0;
		if (!own || !(now > 0)) {
			forget();
			value = now;
			return;
		}
		if (count < SLICES) {
			value = now;
			return;
		}
		double span = 0;
		for (int k = 1; k <= window; k++)
			span += seconds[(next - k + SLICES) % SLICES];
		double mean = window * SLICE / 360 * 60 / span;
		value = Double.isFinite(mean) ? mean : now;
	}

	/**
	 * A whole cycle has just been turned, its slices in time order from index 0. The best window is the shortest one whose
	 * mean held level over it, or the whole cycle. If this cycle and the one before ran quiet, that is the window; if it ran
	 * steady, the window only shortens to it.
	 */
	private void cycleDone() {
		double cycle = 0;
		for (int i = 0; i < SLICES; i++)
			cycle += seconds[i];
		if (!(cycle > 0) || !Double.isFinite(cycle))
			return;
		double previous = lastCycle;
		lastCycle = cycle;
		// With no cycle before, the change is infinite and never steady
		long change = Math.round(Math.abs(cycle - previous) / previous * PER_MILLE);
		boolean quietBefore = quiet;
		quiet = change <= QUIET;
		if (change > STEADY)
			return;
		// A steady drift lengthens every slice by the same time per slice turned, which adds a whole cycle's worth to each
		// slice from one cycle to the next
		double drift = (cycle - previous) / ((double) SLICES * SLICES);
		int best = SLICES;
		for (int slices : SHORTER)
			if (level(slices, cycle, drift)) {
				best = slices;
				break;
			}
		// A cycle in a slow climb can be steady, and its bend can pass for level in a longer window: only quiet ones lengthen
		window = quiet && quietBefore ? best : Math.min(window, best);
	}

	/**
	 * Whether the mean over {@code slices}, with the drift taken out, kept within {@link #LEVEL} of itself wherever it lay in
	 * the cycle just turned.
	 *
	 * @param drift seconds each slice took longer than the one before it, on average over the cycle
	 */
	private boolean level(int slices, double cycle, double drift) {
		// How much longer than the first window each later one took, and how much of that the drift accounts for: each slice
		// later, each of its slices is longer by the drift
		double longer = 0, drifted = 0, shortest = 0, longest = 0;
		for (int i = slices; i < SLICES; i++) {
			longer += seconds[i] - seconds[i - slices];
			drifted += drift * slices;
			shortest = Math.min(shortest, longer - drifted);
			longest = Math.max(longest, longer - drifted);
		}
		// Times over the same angle: the speeds are their inverses, as level as the times are
		return Math.round((longest - shortest) / (cycle * slices / SLICES) * PER_MILLE) <= LEVEL;
	}

	/** Slices the figure is now the mean over, for tests. */
	int window() {
		return window;
	}

	private void forget() {
		next = 0;
		count = 0;
		degreesIn = 0;
		secondsIn = 0;
		window = SLICES;
		lastCycle = 0;
		quiet = false;
	}

	/** Carries on from where {@code other} is, window and all. */
	void copyFrom(SlidingSpeed other) {
		System.arraycopy(other.seconds, 0, seconds, 0, SLICES);
		next = other.next;
		count = other.count;
		degreesIn = other.degreesIn;
		secondsIn = other.secondsIn;
		value = other.value;
		window = other.window;
		lastCycle = other.lastCycle;
		quiet = other.quiet;
	}

	/** RPM. */
	double rpm() {
		return value;
	}
}
