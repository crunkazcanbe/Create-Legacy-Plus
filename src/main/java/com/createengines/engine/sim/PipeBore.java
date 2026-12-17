package com.createengines.engine.sim;

/**
 * How wide a run of manifold pipe is, from how much of it is Hi-flow (wide) and how much standard (thin), at its mouth (the
 * pipes against an opening) and through its body (the rest). 2.8.
 *
 * <p>A wide pipe carries more air before it chokes, so it lets a cylinder fill further at high speed, but the air in it moves
 * slower, so at low speed it rams a little less in than a thin one. The four shapes a run can take:
 * <ul>
 * <li><b>thin all through</b> (every run before 2.8): exactly as it always was, {@link #capacity()} 1 and no loss;</li>
 * <li><b>wide all through</b>: the most air at high speed, {@link #GAIN}, and the most lost at low speed, {@link #LOW_SPEED_LOSS};</li>
 * <li><b>thin mouth, wide body</b>: a restrictive inlet feeding a bigger chamber. The mouth caps what the body can carry, and
 * the narrow inlet keeps some of the air's speed;</li>
 * <li><b>wide mouth, thin body</b>: a flared mouth, a velocity stack on an intake or a megaphone on an exhaust. Less is lost
 * getting in or out, and the thin body keeps the air fast, so it gains a little and loses nothing at low speed.</li>
 * </ul>
 * A run part wide and part thin sits between these by its shares of wide pipe. Neither figure depends on how the pipes are
 * laid out, only on how many of them are wide.
 *
 * @param mouth share of the pipes against an opening that are wide, 0 to 1
 * @param body  share of the other pipes that are wide, 0 to 1
 */
public final class PipeBore  {
	private final double mouth;
	private final double body;
	public PipeBore(double mouth, double body) {
		mouth = clamp(mouth);
		body = clamp(body);
		this.mouth = mouth;
		this.body = body;
	}
	public double mouth() { return mouth; }
	public double body() { return body; }
	@Override public boolean equals(Object o) {
		if (!(o instanceof PipeBore)) return false;
		PipeBore that = (PipeBore) o;
		return java.util.Objects.equals(mouth, that.mouth) && java.util.Objects.equals(body, that.body);
	}
	@Override public int hashCode() { return java.util.Arrays.deepHashCode(new Object[] {mouth, body}); }


	/** A run with no wide pipe in it: every run before 2.8. */
	public static final PipeBore THIN = new PipeBore(0, 0);

	/** How much more a run that is wide all through carries before it chokes. Author, 2026-12-04. */
	public static final double GAIN = 0.15;
	/** Share of {@link #GAIN} a thin mouth leaves a wide body: the inlet is the restriction. */
	static final double THIN_MOUTH_SHARE = 0.4;
	/** Share of {@link #GAIN} a wide mouth gives a thin body: the flare only saves what is lost at the entry. */
	static final double FLARE_SHARE = 0.3;
	/** Share of the charge's push a run that is wide all through loses at a standstill, from slower air. */
	public static final double LOW_SPEED_LOSS = 0.03;
	/** Shaft speed by which the low-speed loss has faded out, where the wide pipe's capacity starts to tell. */
	public static final double LOW_SPEED_FADE_RPM = 128;


	/**
	 * The bore of a run from its pipe counts. A run with no mouth pipe takes its body for its mouth, and one with no body
	 * its mouth for its body, so a single wide pipe is a run that is wide all through.
	 */
	public static PipeBore of(int wideMouths, int mouths, int wideBodies, int bodies) {
		if (mouths <= 0 && bodies <= 0)
			return THIN;
		double mouth = mouths > 0 ? (double) wideMouths / mouths : (double) wideBodies / bodies;
		double body = bodies > 0 ? (double) wideBodies / bodies : mouth;
		return mouth == 0 && body == 0 ? THIN : new PipeBore(mouth, body);
	}

	/** Whether any of the run is wide. */
	public boolean wide() {
		return mouth > 0 || body > 0;
	}

	/** What the run carries before it chokes, against a thin run's 1. Exactly 1 for a thin run. */
	public double capacity() {
		if (!wide())
			return 1;
		double gain = body * (THIN_MOUTH_SHARE + (1 - THIN_MOUTH_SHARE) * mouth) + FLARE_SHARE * mouth * (1 - body);
		return 1 + GAIN * gain;
	}

	/** Share of the charge's push lost at a standstill from slower air: none for a thin run or a thin body. */
	public double lowSpeedLoss() {
		if (!wide())
			return 0;
		// A narrow inlet keeps half the air's speed through a wide body
		return LOW_SPEED_LOSS * body * (0.5 + 0.5 * mouth);
	}

	/** How much of the low-speed loss applies at {@code rpm}: all of it standing, none from {@link #LOW_SPEED_FADE_RPM}. */
	public static double lowSpeedShare(double rpm) {
		return Math.max(0, 1 - Math.abs(rpm) / LOW_SPEED_FADE_RPM);
	}

	private static double clamp(double share) {
		return Double.isNaN(share) ? 0 : Math.max(0, Math.min(1, share));
	}
}
