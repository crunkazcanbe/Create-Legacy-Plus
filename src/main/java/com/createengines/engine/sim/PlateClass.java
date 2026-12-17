package com.createengines.engine.sim;

/**
 * A Maker's Plate's performance rating and class, and when its stamp has gone stale. The one owner of these figures:
 * the docs read the class table from here ({@code PlateClassDocsTest}). Worked out from the figures a plate already
 * holds, so a plate stamped before ratings existed has one without being stamped again. Changes nothing about the engine.
 * <p>
 * The rating is a blend of peak power and peak torque (the author's choice, 2026-12-03): {@value #POWER_WEIGHT} of the
 * log of the power and {@value #TORQUE_WEIGHT} of the log of the torque, scaled so that a single crude cylinder on plant
 * oil rates {@value #MIN_RATING} and a 32-cylinder precision gasoline engine with two turbos and an intercooler rates
 * {@value #MAX_RATING}, and held between the two. The torque is read as at {@code power.rpmScale} 1, so the setting,
 * which trades shaft speed for torque at the same power, never moves a rating.
 */
public final class PlateClass {

	public static final double POWER_WEIGHT = 0.7;
	public static final double TORQUE_WEIGHT = 0.3;
	public static final int MIN_RATING = 100;
	public static final int MAX_RATING = 999;
	/** The blend of the engine that rates {@link #MIN_RATING}: one crude cylinder on plant oil ({@code PlateClassTest}). */
	static final double LOW = 6.794528017255627;
	/** The blend of the engine that rates {@link #MAX_RATING}: 32 precision cylinders, gasoline, two turbos, an intercooler. */
	static final double HIGH = 11.811227656766446;
	/** How far peak power or peak torque has to move from the stamp before the stamp is out of date, so rounding never does. */
	public static final double STALE_SHARE = 0.02;

	/** The classes, worst to best, each with the lowest rating it takes. X is simply the best there is: {@value #MAX_RATING}. */
	public enum Tier {
		D(100),
		C(250),
		B(400),
		A(550),
		S1(700),
		S2(850),
		X(MAX_RATING);

		public final int from;

		Tier(int from) {
			this.from = from;
		}

		/** What the plate shows: the name as it is written. */
		public String label() {
			return name();
		}
	}

	private PlateClass() {
	}

	/** The blend the rating is scaled from. */
	public static double blend(double power, double torque) {
		return POWER_WEIGHT * Math.log(power) + TORQUE_WEIGHT * Math.log(torque);
	}

	/**
	 * The rating for a peak power (SU) and peak torque (SU per RPM, as at rpmScale 1), {@value #MIN_RATING} to
	 * {@value #MAX_RATING}; 0 for figures with no power in them.
	 */
	public static int rating(double power, double torque) {
		if (!(power > 0) || !(torque > 0) || !Double.isFinite(power) || !Double.isFinite(torque))
			return 0;
		double scaled = MIN_RATING + (MAX_RATING - MIN_RATING) * (blend(power, torque) - LOW) / (HIGH - LOW);
		// A hair over, so the engine pinned at the top is not put one under it by the last bit of a double
		return (int) SimMath.clamp(Math.floor(scaled + 1e-9), MIN_RATING, MAX_RATING);
	}

	/**
	 * The rating for a plate's figures, stamped with the shaft turning {@code speedScale} times as fast as the engine
	 * ({@code power.rpmScale}): its torque is read back to the engine's own, so the setting does not move it.
	 */
	public static int rating(PlateFigures figures, double speedScale) {
		if (figures == null || !figures.stamped())
			return 0;
		return rating(figures.peakPower(), figures.peakTorque() * Math.max(speedScale, 1e-6));
	}

	/** The class a rating falls in; null for no rating. */
	public static Tier tier(int rating) {
		if (rating < MIN_RATING)
			return null;
		Tier[] all = Tier.values();
		for (int i = all.length - 1; i > 0; i--)
			if (rating >= all[i].from)
				return all[i];
		return all[0];
	}

	/** The class badge a plate and a blueprint show: "[ S1 742 ]", or nothing for no rating. */
	public static String badge(int rating) {
		Tier tier = tier(rating);
		return tier == null ? "" : "[ " + tier.label() + " " + rating + " ]";
	}

	/**
	 * Whether an engine now reading {@code now} is no longer the engine stamped as {@code stamped}: peak power or peak torque
	 * has moved by more than {@link #STALE_SHARE}, up or down. Both are the engine as built and as new, so wear never counts.
	 */
	public static boolean stale(PlateFigures stamped, PlateFigures now) {
		if (stamped == null || now == null || !stamped.stamped() || !now.stamped())
			return false;
		return moved(stamped.peakPower(), now.peakPower()) || moved(stamped.peakTorque(), now.peakTorque());
	}

	private static boolean moved(double before, double after) {
		return Math.abs(after - before) > STALE_SHARE * Math.max(before, 1e-6);
	}
}
