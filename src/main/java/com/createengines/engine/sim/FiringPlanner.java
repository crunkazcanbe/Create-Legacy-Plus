package com.createengines.engine.sim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Works out a firing order for an engine that is already built: which angle each crank throw should be set to and which
 * angle each cam lobe should be set to, so that the cylinders fire as evenly as the layout allows.
 * <p>
 * A cylinder fires at one point in the two crank revolutions of its cycle. Its piston reaches top dead centre at
 * {@code bore - throwAngle} (mod 360), where {@code bore} says which side of the throw it is bored on, and its cam lobe
 * picks which of the two revolutions it fires on: the lobe angle is half of the rotor angle it fires at. So the firing
 * time of a cylinder is set by exactly two things the player can change, its throw angle and its lobe angle, and the
 * planner searches those for the best spacing around the 720 degree cycle.
 * <p>
 * A lobe that works several cylinders (a cam in the valley of a vee) times the first of them by its angle and the others
 * at the same offset from their own top dead centres, on whichever turn puts them within one turn after the first. They
 * have no revolution of their own to choose: where they fire follows from where the first does.
 * <p>
 * Pure Java, so it can be unit tested without a world.
 */
public final class FiringPlanner {

	/** Two crank revolutions. */
	public static final double CYCLE = 720;
	/** Throw angles are set in steps of this many degrees. */
	public static final double THROW_STEP = 15;
	/** Lobe angles are set in steps of this many cam degrees. */
	public static final double LOBE_STEP = 7.5;
	/** Split angles, how far a throw's second pin is set round from its first, are set in steps of this many degrees. */
	public static final double SPLIT_STEP = 5;

	private static final int RESTARTS = 40;
	private static final int STEPS = 6000;
	/** A split angle is a 72 way choice on top of the rest, so a plan with one searches longer. */
	private static final int SPLIT_STEPS = 30000;
	/** Weight of the preference for neighbouring cylinders not to fire one straight after the other. */
	private static final double NEIGHBOUR_WEIGHT = 0.001;
	private static final int EXHAUSTIVE_LIMIT = 16;

	/** Which throw angles the planner may choose. */
	public enum Style {
		/** Any angle in 15 degree steps: the most even firing the layout allows. */
		SMOOTH(1),
		/** Throws a quarter turn apart, as in a cross-plane V8. */
		CROSS_PLANE(6),
		/** Throws a half turn apart only, as in a flat-plane four or a boxer. */
		FLAT_PLANE(12),
		/** Leave the throws where they are and only choose the cam lobes. */
		CAMS_ONLY(0);

		private final int stride;

		Style(int stride) {
			this.stride = stride;
		}

		/** Number of 15 degree steps between the angles this style may choose, or 0 if it chooses none. */
		public int stride() {
			return stride;
		}
	}

	/**
	 * One cylinder that works.
	 *
	 * @param crank index of the crank throw it sits on
	 * @param bore  crank angle, degrees, its top dead centre has with the throw at zero: TDC is {@code bore - throwAngle}
	 * @param lobe  index of the cam lobe that works it, shared by every cylinder with the same index
	 * @param share the part of the throw's split angle its rod's pin is set round from the throw angle: +0.5 or -0.5 for a rod
	 *              on one of a split pin's two pins, whose top dead centre is set back by that part of it, and 0 for any other
	 */
	public static final class Cylinder  {
		private final int crank;
		private final double bore;
		private final int lobe;
		private final double share;
		public Cylinder(int crank, double bore, int lobe, double share) {
			this.crank = crank;
			this.bore = bore;
			this.lobe = lobe;
			this.share = share;
		}
		public int crank() { return crank; }
		public double bore() { return bore; }
		public int lobe() { return lobe; }
		public double share() { return share; }
		@Override public boolean equals(Object o) {
			if (!(o instanceof Cylinder)) return false;
			Cylinder that = (Cylinder) o;
			return java.util.Objects.equals(crank, that.crank) && java.util.Objects.equals(bore, that.bore) && java.util.Objects.equals(lobe, that.lobe) && java.util.Objects.equals(share, that.share);
		}
		@Override public int hashCode() { return java.util.Arrays.deepHashCode(new Object[] {crank, bore, lobe, share}); }

		public Cylinder(int crank, double bore, int lobe) {
			this(crank, bore, lobe, 0);
		}

		/** Whether its rod rides one of a split pin's two pins. */
		public boolean split() {
			return share != 0;
		}
	}

	/**
	 * @param throwAngles each throw's angle, degrees
	 * @param fireAngles  the rotor angle, 0 to 720, each cylinder fires at
	 * @param lobeAngles  each lobe's angle, cam degrees; lobes that no cylinder uses keep their entry
	 * @param order       cylinder indices in firing order, starting from the first to fire after top dead centre zero
	 * @param deviation   the largest amount, degrees, any gap between firings is from an even spacing
	 * @param splitAngles each throw's split angle, degrees; a throw with no split cylinder keeps its entry
	 */
	public static final class Plan  {
		private final double[] throwAngles;
		private final double[] fireAngles;
		private final double[] lobeAngles;
		private final int[] order;
		private final double deviation;
		private final double[] splitAngles;
		public Plan(double[] throwAngles, double[] fireAngles, double[] lobeAngles, int[] order, double deviation, double[] splitAngles) {
			this.throwAngles = throwAngles;
			this.fireAngles = fireAngles;
			this.lobeAngles = lobeAngles;
			this.order = order;
			this.deviation = deviation;
			this.splitAngles = splitAngles;
		}
		public double[] throwAngles() { return throwAngles; }
		public double[] fireAngles() { return fireAngles; }
		public double[] lobeAngles() { return lobeAngles; }
		public int[] order() { return order; }
		public double deviation() { return deviation; }
		public double[] splitAngles() { return splitAngles; }
		@Override public boolean equals(Object o) {
			if (!(o instanceof Plan)) return false;
			Plan that = (Plan) o;
			return java.util.Arrays.equals(throwAngles, that.throwAngles) && java.util.Arrays.equals(fireAngles, that.fireAngles) && java.util.Arrays.equals(lobeAngles, that.lobeAngles) && java.util.Arrays.equals(order, that.order) && java.util.Objects.equals(deviation, that.deviation) && java.util.Arrays.equals(splitAngles, that.splitAngles);
		}
		@Override public int hashCode() { return java.util.Arrays.deepHashCode(new Object[] {throwAngles, fireAngles, lobeAngles, order, deviation, splitAngles}); }

		public Plan(double[] throwAngles, double[] fireAngles, double[] lobeAngles, int[] order, double deviation) {
			this(throwAngles, fireAngles, lobeAngles, order, deviation, new double[throwAngles.length]);
		}
		public boolean even() {
			return deviation < 0.5;
		}
	}

	private FiringPlanner() {
	}

	/**
	 * @param direction  +1 or -1, the way the crank turns
	 * @param currentThrows each throw's current angle, degrees
	 * @param lobes      each lobe's current angle, cam degrees
	 */
	public static Plan solve(Style style, int direction, double[] currentThrows, double[] lobes, List<Cylinder> cylinders) {
		return solve(style, direction, currentThrows, new double[currentThrows.length], lobes, cylinders);
	}

	/**
	 * As above, with each throw's current split angle. A throw that has a split cylinder gets its split angle chosen too, in
	 * the smooth style only (a cross-plane or flat-plane crank is one without split pins, and cams-only moves no throw); the
	 * others keep what they have.
	 */
	public static Plan solve(Style style, int direction, double[] currentThrows, double[] currentSplits, double[] lobes,
							 List<Cylinder> cylinders) {
		int n = cylinders.size();
		int t = currentThrows.length;
		if (n == 0)
			return new Plan(currentThrows.clone(), new double[0], lobes.clone(), new int[0], 0, currentSplits.clone());
		int[] splitThrows = style == Style.SMOOTH ? splitThrows(cylinders, t) : new int[0];
		int[] startSplits = new int[t];
		for (int i = 0; i < t; i++)
			startSplits[i] = splitStep(currentSplits[i]);

		int[] leaders = leaders(cylinders);
		int[] free = freeCylinders(leaders);
		int[] options = optionsFor(style);
		State best = null;
		if (style == Style.CAMS_ONLY && n <= EXHAUSTIVE_LIMIT) {
			int[] steps = new int[t];
			for (int i = 0; i < t; i++)
				steps[i] = angleStep(currentThrows[i]);
			boolean[] revolutions = new boolean[n];
			for (long mask = 0; mask < 1L << free.length; mask++) {
				for (int k = 0; k < free.length; k++)
					revolutions[free[k]] = (mask >> k & 1) == 1;
				double cost = cost(cylinders, leaders, direction, steps, startSplits, revolutions);
				if (best == null || cost < best.cost) {
					best = new State(steps.clone(), startSplits.clone(), revolutions.clone(), cost);
					if (cost < 1e-12)
						break;
				}
			}
		} else {
			Random random = new Random(31L * n + 7L * t + style.ordinal());
			for (int restart = 0; restart < RESTARTS && (best == null || best.cost > 1e-9); restart++) {
				State candidate = anneal(style, options, direction, currentThrows, startSplits, splitThrows, cylinders, leaders,
					free, random);
				if (best == null || candidate.cost < best.cost)
					best = candidate;
			}
		}

		double[] throwAngles = new double[t];
		for (int i = 0; i < t; i++)
			throwAngles[i] = best.steps[i] * THROW_STEP;
		double[] splitAngles = new double[t];
		for (int i = 0; i < t; i++)
			splitAngles[i] = best.splits[i] * SPLIT_STEP;
		double[] fire = fires(cylinders, leaders, direction, best.steps, best.splits, best.revolution);

		double[] lobeAngles = lobes.clone();
		for (int i : free) {
			int lobe = cylinders.get(i)
				.lobe();
			if (lobe >= 0 && lobe < lobes.length)
				lobeAngles[lobe] = fire[i] / 2;
		}

		Integer[] order = new Integer[n];
		for (int i = 0; i < n; i++)
			order[i] = i;
		Arrays.sort(order, Comparator.comparingDouble(i -> fire[i]));
		int[] firingOrder = new int[n];
		for (int i = 0; i < n; i++)
			firingOrder[i] = order[i];
		return new Plan(throwAngles, fire, lobeAngles, firingOrder, deviation(fire), splitAngles);
	}

	/** The gaps, degrees, between one firing and the next around the cycle, in firing order. */
	public static double[] intervals(double[] fireAngles) {
		int n = fireAngles.length;
		double[] sorted = fireAngles.clone();
		Arrays.sort(sorted);
		double[] gaps = new double[n];
		for (int i = 0; i < n; i++)
			gaps[i] = i + 1 < n ? sorted[i + 1] - sorted[i] : sorted[0] + CYCLE - sorted[n - 1];
		return gaps;
	}

	private static double deviation(double[] fire) {
		if (fire.length < 2)
			return 0;
		double ideal = CYCLE / fire.length;
		double worst = 0;
		for (double gap : intervals(fire))
			worst = Math.max(worst, Math.abs(gap - ideal));
		return worst;
	}

	// The search

	private static final class State  {

		private final int[] steps;

		private final int[] splits;

		private final boolean[] revolution;

		private final double cost;

		public State(int[] steps, int[] splits, boolean[] revolution, double cost) {

			this.steps = steps;

			this.splits = splits;

			this.revolution = revolution;

			this.cost = cost;

		}

		public int[] steps() { return steps; }

		public int[] splits() { return splits; }

		public boolean[] revolution() { return revolution; }

		public double cost() { return cost; }

		@Override public boolean equals(Object o) {

			if (!(o instanceof State)) return false;

			State that = (State) o;

			return java.util.Arrays.equals(steps, that.steps) && java.util.Arrays.equals(splits, that.splits) && java.util.Arrays.equals(revolution, that.revolution) && java.util.Objects.equals(cost, that.cost);

		}

		@Override public int hashCode() { return java.util.Arrays.deepHashCode(new Object[] {steps, splits, revolution, cost}); }

	}

	/** The throws that carry at least one split cylinder, whose split angle is the planner's to choose. */
	private static int[] splitThrows(List<Cylinder> cylinders, int throwCount) {
		boolean[] has = new boolean[throwCount];
		for (Cylinder cylinder : cylinders)
			if (cylinder.split() && cylinder.crank() >= 0 && cylinder.crank() < throwCount)
				has[cylinder.crank()] = true;
		return java.util.stream.IntStream.range(0, throwCount)
			.filter(i -> has[i])
			.toArray();
	}

	private static int splitStep(double degrees) {
		int count = (int) (360 / SPLIT_STEP);
		return ((int) Math.round(degrees / SPLIT_STEP) % count + count) % count;
	}

	private static int[] optionsFor(Style style) {
		if (style.stride() == 0)
			return new int[0];
		int count = (int) (360 / THROW_STEP);
		List<Integer> options = new ArrayList<>();
		for (int step = 0; step < count; step += style.stride())
			options.add(step);
		return options.stream()
			.mapToInt(Integer::intValue)
			.toArray();
	}

	private static int angleStep(double degrees) {
		int count = (int) (360 / THROW_STEP);
		return ((int) Math.round(degrees / THROW_STEP) % count + count) % count;
	}

	/**
	 * For each cylinder, the first cylinder on the same lobe, which is the one the lobe's angle times; a cylinder that
	 * is the first on its lobe, or has no lobe, is its own.
	 */
	private static int[] leaders(List<Cylinder> cylinders) {
		int n = cylinders.size();
		int[] leaders = new int[n];
		for (int i = 0; i < n; i++) {
			leaders[i] = i;
			int lobe = cylinders.get(i)
				.lobe();
			for (int j = 0; lobe >= 0 && j < i; j++)
				if (cylinders.get(j)
					.lobe() == lobe) {
					leaders[i] = j;
					break;
				}
		}
		return leaders;
	}

	/** The cylinders that choose their own revolution: every one that leads its lobe. */
	private static int[] freeCylinders(int[] leaders) {
		return java.util.stream.IntStream.range(0, leaders.length)
			.filter(i -> leaders[i] == i)
			.toArray();
	}

	private static State anneal(Style style, int[] options, int direction, double[] current, int[] startSplits,
								int[] splitThrows, List<Cylinder> cylinders, int[] leaders, int[] free, Random random) {
		int n = cylinders.size();
		int t = current.length;
		int[] steps = new int[t];
		for (int i = 0; i < t; i++)
			steps[i] = style == Style.CAMS_ONLY ? angleStep(current[i]) : options[random.nextInt(options.length)];
		int splitCount = (int) (360 / SPLIT_STEP);
		int[] splits = startSplits.clone();
		for (int i : splitThrows)
			splits[i] = random.nextInt(splitCount);
		boolean[] revolution = new boolean[n];
		for (int i = 0; i < n; i++)
			revolution[i] = random.nextBoolean();

		double cost = cost(cylinders, leaders, direction, steps, splits, revolution);
		State best = new State(steps.clone(), splits.clone(), revolution.clone(), cost);
		boolean movableThrows = style != Style.CAMS_ONLY && t > 0;
		int budget = splitThrows.length > 0 ? SPLIT_STEPS : STEPS;
		for (int step = 0; step < budget && best.cost > 1e-9; step++) {
			double temperature = 0.05 * (1 - step / (double) budget) + 1e-6;
			int throwIndex = -1;
			int oldStep = 0;
			int flipped = -1;
			int splitIndex = -1;
			int oldSplit = 0;
			if (movableThrows && random.nextBoolean()) {
				throwIndex = random.nextInt(t);
				oldStep = steps[throwIndex];
				steps[throwIndex] = options[random.nextInt(options.length)];
			} else if (splitThrows.length > 0 && random.nextBoolean()) {
				splitIndex = splitThrows[random.nextInt(splitThrows.length)];
				oldSplit = splits[splitIndex];
				splits[splitIndex] = random.nextInt(splitCount);
			} else {
				flipped = free[random.nextInt(free.length)];
				revolution[flipped] = !revolution[flipped];
			}
			double next = cost(cylinders, leaders, direction, steps, splits, revolution);
			if (next <= cost || random.nextDouble() < Math.exp((cost - next) / temperature)) {
				cost = next;
				if (cost < best.cost)
					best = new State(steps.clone(), splits.clone(), revolution.clone(), cost);
					} else if (throwIndex >= 0)
						steps[throwIndex] = oldStep;
					else if (splitIndex >= 0)
						splits[splitIndex] = oldSplit;
					else
				revolution[flipped] = !revolution[flipped];
		}
		return best;
	}

	private static double topDeadCentre(Cylinder cylinder, int[] steps, int[] splits) {
		return cylinder.bore() - steps[cylinder.crank()] * THROW_STEP
			- cylinder.share() * splits[cylinder.crank()] * SPLIT_STEP;
	}

	/**
	 * The rotor angle each cylinder fires at. A cylinder that leads its lobe picks its revolution; one that shares a lobe
	 * fires as far after its leader as its top dead centre is after the leader's, within one crank turn.
	 */
	private static double[] fires(List<Cylinder> cylinders, int[] leaders, int direction, int[] steps, int[] splits,
								  boolean[] revolution) {
		int n = cylinders.size();
		double[] fire = new double[n];
		for (int i = 0; i < n; i++) {
			Cylinder cylinder = cylinders.get(i);
			double tdc = topDeadCentre(cylinder, steps, splits);
			if (leaders[i] == i)
				fire[i] = wrap(direction * tdc + (revolution[i] ? 360 : 0), CYCLE);
			else
				fire[i] = wrap(fire[leaders[i]]
					+ wrap(direction * (tdc - topDeadCentre(cylinders.get(leaders[i]), steps, splits)), 360), CYCLE);
		}
		return fire;
	}

	/** How bad a choice of throws and revolutions is: uneven spacing, and neighbours firing in a row. */
	private static double cost(List<Cylinder> cylinders, int[] leaders, int direction, int[] steps, int[] splits,
							   boolean[] revolution) {
		int n = cylinders.size();
		double[] fire = fires(cylinders, leaders, direction, steps, splits, revolution);

		double ideal = CYCLE / n;
		double cost = 0;
		for (double gap : intervals(fire)) {
			double off = (gap - ideal) / ideal;
			cost += off * off;
		}

		if (n > 2) {
			Integer[] order = new Integer[n];
			for (int i = 0; i < n; i++)
				order[i] = i;
			Arrays.sort(order, Comparator.comparingDouble(i -> fire[i]));
			int[] rank = new int[n];
			for (int i = 0; i < n; i++)
				rank[order[i]] = i;
			for (int i = 0; i + 1 < n; i++) {
				int distance = Math.abs(rank[i] - rank[i + 1]);
				distance = Math.min(distance, n - distance);
				cost += NEIGHBOUR_WEIGHT / Math.max(1, distance);
			}
		}
		return cost;
	}

	private static double wrap(double degrees, double period) {
		double wrapped = degrees % period;
		return wrapped < 0 ? wrapped + period : wrapped;
	}
}
