package com.createengines.engine.sim;

/**
 * How a differential shares its input between its two sides. The differential is one block, like a gearbox with no
 * straight-through output: its two side faces turn the same way, each at its own share of the input speed. Everything on
 * both sides stays in the input's Create network, so the engine feels each side's load at that side's speed, as it does
 * through a gearbox, and what is left to decide here is only the two shares.
 * <p>
 * A side's load is its stress per RPM (Create charges a block its impact times its speed, so stress per RPM is torque). An
 * <b>open</b> differential gives both sides the same torque, so the lighter side spins up and the heavier one slows: with
 * one side unloaded it turns at twice the input and the other only creeps (the one wheel on ice). Here the sides share twice
 * the input in inverse proportion to their loads, which is that behaviour without the real one's knife edge. A
 * <b>limited-slip</b> one blends that towards a <b>locked</b> one, where both sides turn at the input speed like a plain
 * shaft. The blend is the bias: 0 open, 1 locked.
 * <p>
 * A side never stops dead: it creeps at {@link #CREEP} of the input at least. A side at no speed would leave the network,
 * and its load could no longer be read to speed it up again. Shares are whole steps of {@link #STEP}, so a load that wavers
 * a little does not re-propagate the network each time.
 */
public final class DifferentialSplit {

	/** Shares come in steps of this; a power of two, so every share is an exact float. */
	public static final double STEP = 1 / 32d;
	/** The least share a side turns at: one step. */
	public static final double CREEP = STEP;
	/** The most: an open differential's unloaded side turns at twice the input. */
	public static final double MOST = 2;

	private DifferentialSplit() {
	}

	/**
	 * One split: each side's speed over the input's, both positive (the sides turn the same way as each other).
	 */
	public static final class Split  {
		private final double left;
		private final double right;
		public Split(double left, double right) {
			this.left = left;
			this.right = right;
		}
		public double left() { return left; }
		public double right() { return right; }
		@Override public boolean equals(Object o) {
			if (!(o instanceof Split)) return false;
			Split that = (Split) o;
			return java.util.Objects.equals(left, that.left) && java.util.Objects.equals(right, that.right);
		}
		@Override public int hashCode() { return java.util.Arrays.deepHashCode(new Object[] {left, right}); }


		public static final Split EVEN = new Split(1, 1);

		/** How far the sides differ, as a share of the input speed: what the clutch pack slips by. */
		public double slip() {
			return Math.abs(left - right);
		}
	}

	/**
	 * @param leftLoad  the left side's stress per RPM of that side
	 * @param rightLoad the right side's stress per RPM of that side
	 * @param bias      0 open, 1 locked, between for a limited-slip
	 */
	public static Split split(double leftLoad, double rightLoad, double bias) {
		double l = clean(leftLoad);
		double r = clean(rightLoad);
		double b = Double.isFinite(bias) ? Math.max(0, Math.min(1, bias)) : 0;
		double total = l + r;
		if (!(total > 0) || !Double.isFinite(total))
			return Split.EVEN;
		// Open: the sides share twice the input, the lighter side taking more
		double openLeft = 2 * r / total;
		double openRight = 2 * l / total;
		return new Split(share((1 - b) * openLeft + b), share((1 - b) * openRight + b));
	}

	/**
	 * The most share a side may have at {@code inputRpm} so that it stays within {@code maxRpm} (Create breaks a block
	 * turned faster than its limit), never under {@link #CREEP} nor over {@link #MOST}.
	 */
	public static double ceiling(double inputRpm, double maxRpm) {
		double input = Math.abs(inputRpm);
		if (!(input > 0) || !Double.isFinite(input) || !Double.isFinite(maxRpm))
			return MOST;
		return Math.max(CREEP, Math.min(MOST, Math.floor(maxRpm / input / STEP) * STEP));
	}

	/** Comparator strength per unit of slip: full (15) at a slip of 1, one side at half the input again, the other at half. */
	public static final double SIGNAL_PER_SLIP = 15;

	/**
	 * The comparator's reading for a slip: 0 only while the sides turn together, at least 1 for any slip at all, so a
	 * build can tell slipping from not, and 15 from a slip of 1 up (see {@link #SIGNAL_PER_SLIP}).
	 */
	public static int signal(double slip) {
		if (!Double.isFinite(slip))
			return 0;
		return (int) Math.max(0, Math.min(15, Math.ceil(slip * SIGNAL_PER_SLIP)));
	}

	/**
	 * The split to turn at, given the one in use and the one the loads ask for. A load that sits on the edge between two
	 * steps would flip the shares back and forth, each flip re-propagating the network, so a side moves only when it is
	 * asked to move by more than one step. A locked split is always taken at once: a lock that waited a step would not
	 * lock.
	 */
	public static Split settle(Split current, Split wanted) {
		if (wanted.equals(Split.EVEN) || current == null)
			return wanted;
		return steps(current.left(), wanted.left()) <= 1 && steps(current.right(), wanted.right()) <= 1 ? current : wanted;
	}

	/** How many whole steps apart two shares are. */
	private static long steps(double a, double b) {
		return Math.round(Math.abs(a - b) / STEP);
	}

	/** Both shares held to {@code most}, from {@link #ceiling}. */
	public static Split capped(Split split, double most) {
		double cap = Double.isFinite(most) ? Math.max(CREEP, Math.min(MOST, most)) : MOST;
		return new Split(Math.min(cap, split.left()), Math.min(cap, split.right()));
	}

	/** Rounded to the nearest step, between {@link #CREEP} and {@link #MOST}. */
	public static double share(double share) {
		if (!Double.isFinite(share))
			return 1;
		return Math.max(CREEP, Math.min(MOST, Math.round(share / STEP) * STEP));
	}

	/**
	 * The torque (stress per RPM) a full redstone signal on a wheel mount's brake adds to its side: as much as a mechanical
	 * press asks, enough that a braked side creeps while the other spins up. Offroad's own brake only makes a wheel push less,
	 * and its shaft goes on turning and asking the same stress, so the differential would otherwise see two equal sides.
	 */
	public static final double BRAKE_TORQUE = 8;

	/**
	 * What a wheel hanging in the air counts as, times the torque its mount asks. A wheel mount's own torque (about twice
	 * {@link #BRAKE_TORQUE}) is the same in the air as on the ground, so a brake's few extra units could not tell the two apart;
	 * a wheel that pushes against nothing is held down hard instead, so it creeps and the side that grips takes the speed.
	 */
	public static final double AIRBORNE_FACTOR = 16;

	/**
	 * The least torque (stress per RPM) a hanging wheel counts as whatever its mount reports: a mount in the air can report
	 * as little as a grounded one, so a multiple of that is no more than the grounded wheel's own figure (seen in game as both sides
	 * at 16.00). Well above any one mount's torque, so the grounded side always reads lighter.
	 */
	public static final double AIRBORNE_TORQUE = 256;

	/** The stress a hanging wheel counts as, given what its mount reports and the speed it turns at. */
	public static double airborneStress(double reported, double rpm) {
		double speed = Double.isFinite(rpm) ? Math.abs(rpm) : 0;
		return Math.max(reported * AIRBORNE_FACTOR, AIRBORNE_TORQUE * speed);
	}

	/** The stress a brake at {@code signal} (0 to 15) adds on a mount turning at {@code rpm}. */
	public static double brakeStress(int signal, double rpm) {
		double speed = Double.isFinite(rpm) ? Math.abs(rpm) : 0;
		return BRAKE_TORQUE * Math.max(0, Math.min(15, signal)) / 15d * speed;
	}

	private static double clean(double load) {
		return Double.isFinite(load) ? Math.max(0, load) : 0;
	}
}
