package com.createengines.engine.sim;

import java.util.Map;

import javax.annotation.Nullable;

/**
 * Physical description of one cylinder tier.
 * <p>
 * The simulation works in normalized units: ambient pressure = 1, ambient temperature = 1, swept volume = 1.
 * Rates that are "per second" are deliberately time-based rather than angle-based, so that breathing and
 * combustion get worse as RPM rises without any explicit RPM penalty.
 *
 * @param compressionRatio    (swept + clearance) / clearance
 * @param rodRatio            crank throw radius / connecting rod length
 * @param intakeFlow          pressure relaxation rate through a fully open intake valve, 1/s
 * @param exhaustFlow         pressure relaxation rate through a fully open exhaust valve, 1/s
 * @param maxFuelPerShot      fuel injected per cycle at full rack, mB
 * @param ignitionDelay       time between injection and autoignition, s
 * @param burnDuration        time to burn a full shot once ignited, s
 * @param frictionStatic      friction torque per cylinder that does not depend on speed
 * @param frictionViscous     friction torque per cylinder per rad/s
 * @param inertia             effective rotating/reciprocating inertia this cylinder adds to the crank
 * @param displacement        swept volume, in the normalized units where an ordinary cylinder's is 1; gas, work and the
 *                            fuel it can burn all scale with it, so set {@code maxFuelPerShot} to match
 * @param injectorFlow        how much more than the usual most an injector can deliver (twice {@code maxFuelPerShot}) this
 *                            one can: 1 for a plain injector. It matters to an engine that boost has outgrown, and to
 *                            a MAF sensor, which asks the injector for as much as the air can burn
 */
public final class CylinderSpec  {
	private final double compressionRatio;
	private final double rodRatio;
	private final double intakeFlow;
	private final double exhaustFlow;
	private final double maxFuelPerShot;
	private final double ignitionDelay;
	private final double burnDuration;
	private final double frictionStatic;
	private final double frictionViscous;
	private final double inertia;
	private final double displacement;
	private final double injectorFlow;
	public CylinderSpec(double compressionRatio, double rodRatio, double intakeFlow, double exhaustFlow, double maxFuelPerShot, double ignitionDelay, double burnDuration, double frictionStatic, double frictionViscous, double inertia, double displacement, double injectorFlow) {
		this.compressionRatio = compressionRatio;
		this.rodRatio = rodRatio;
		this.intakeFlow = intakeFlow;
		this.exhaustFlow = exhaustFlow;
		this.maxFuelPerShot = maxFuelPerShot;
		this.ignitionDelay = ignitionDelay;
		this.burnDuration = burnDuration;
		this.frictionStatic = frictionStatic;
		this.frictionViscous = frictionViscous;
		this.inertia = inertia;
		this.displacement = displacement;
		this.injectorFlow = injectorFlow;
	}
	public double compressionRatio() { return compressionRatio; }
	public double rodRatio() { return rodRatio; }
	public double intakeFlow() { return intakeFlow; }
	public double exhaustFlow() { return exhaustFlow; }
	public double maxFuelPerShot() { return maxFuelPerShot; }
	public double ignitionDelay() { return ignitionDelay; }
	public double burnDuration() { return burnDuration; }
	public double frictionStatic() { return frictionStatic; }
	public double frictionViscous() { return frictionViscous; }
	public double inertia() { return inertia; }
	public double displacement() { return displacement; }
	public double injectorFlow() { return injectorFlow; }
	@Override public boolean equals(Object o) {
		if (!(o instanceof CylinderSpec)) return false;
		CylinderSpec that = (CylinderSpec) o;
		return java.util.Objects.equals(compressionRatio, that.compressionRatio) && java.util.Objects.equals(rodRatio, that.rodRatio) && java.util.Objects.equals(intakeFlow, that.intakeFlow) && java.util.Objects.equals(exhaustFlow, that.exhaustFlow) && java.util.Objects.equals(maxFuelPerShot, that.maxFuelPerShot) && java.util.Objects.equals(ignitionDelay, that.ignitionDelay) && java.util.Objects.equals(burnDuration, that.burnDuration) && java.util.Objects.equals(frictionStatic, that.frictionStatic) && java.util.Objects.equals(frictionViscous, that.frictionViscous) && java.util.Objects.equals(inertia, that.inertia) && java.util.Objects.equals(displacement, that.displacement) && java.util.Objects.equals(injectorFlow, that.injectorFlow);
	}
	@Override public int hashCode() { return java.util.Arrays.deepHashCode(new Object[] {compressionRatio, rodRatio, intakeFlow, exhaustFlow, maxFuelPerShot, ignitionDelay, burnDuration, frictionStatic, frictionViscous, inertia, displacement, injectorFlow}); }


	/** A cylinder of the usual swept volume, 1, with a plain injector. */
	public CylinderSpec(double compressionRatio, double rodRatio, double intakeFlow, double exhaustFlow,
						double maxFuelPerShot, double ignitionDelay, double burnDuration, double frictionStatic,
						double frictionViscous, double inertia, double displacement) {
		this(compressionRatio, rodRatio, intakeFlow, exhaustFlow, maxFuelPerShot, ignitionDelay, burnDuration,
			frictionStatic, frictionViscous, inertia, displacement, 1);
	}

	/** A cylinder of the usual swept volume, 1. */
	public CylinderSpec(double compressionRatio, double rodRatio, double intakeFlow, double exhaustFlow,
						double maxFuelPerShot, double ignitionDelay, double burnDuration, double frictionStatic,
						double frictionViscous, double inertia) {
		this(compressionRatio, rodRatio, intakeFlow, exhaustFlow, maxFuelPerShot, ignitionDelay, burnDuration,
			frictionStatic, frictionViscous, inertia, 1);
	}

	/**
	 * How much faster every combustion engine turns than the original tuning. Burn and ignition times shrink, breathing
	 * and viscous drag scale up, so the whole torque curve slides up the RPM axis by this factor with its torque
	 * unchanged. Stress per torque is lowered by the same factor, so an engine's SU at its best speed stays where it was.
	 */
	public static final double SPEED_GAIN = 1.27;

	/** Andesite-age cylinder: low compression, slow breathing, slow combustion, lots of friction. */
	public static final CylinderSpec CRUDE =
		new CylinderSpec(12, 4 / 14d, 20 * SPEED_GAIN, 20 * SPEED_GAIN, 0.5, 0.02 / SPEED_GAIN, 0.06 / SPEED_GAIN, 0.08,
			0.01 / SPEED_GAIN, 0.15);

	/**
	 * Swept volume of a rotor's chamber against an ordinary cylinder's. A rotor fires once a turn of the shaft to a
	 * cylinder's once in two, so this puts one rotor at a little over two cylinders' worth of power.
	 */
	private static final double ROTARY_DISPLACEMENT = 0.65;

	/**
	 * One chamber of a Wankel rotor. A rotor has three, and the housing shares what they burn between them, so each is a
	 * little lighter than a piston. Compared with a crude cylinder it has:
	 * <ul>
	 *     <li>lower compression (a rotor cannot be squeezed as hard before the seals leak);</li>
	 *     <li>ports that breathe better than valves (it keeps pace at speed);</li>
	 *     <li>a long, thin chamber that burns slowly (the flame has a long way to travel);</li>
	 *     <li>more wall friction (the seals scrape the housing all the way round) but little inertia.</li>
	 * </ul>
	 * Its volume is a plain sine of the cycle angle, so the rod ratio is next to nothing.
	 */
	public static final CylinderSpec ROTARY =
		new CylinderSpec(9.5, 1e-4, 32 * SPEED_GAIN, 32 * SPEED_GAIN, 0.5 * ROTARY_DISPLACEMENT, 0.02 / SPEED_GAIN,
			0.09 / SPEED_GAIN, 0.05, 0.006 / SPEED_GAIN, 0.07, ROTARY_DISPLACEMENT);

	/**
	 * A rotary chamber with a precision injector fitted: it lights sooner and burns faster, as in a piston engine. The
	 * server's rotary power setting scales the chamber's swept volume and the fuel it can burn.
	 */
	public static CylinderSpec buildRotary(boolean precisionInjector) {
		return buildRotary(precisionInjector, null);
	}

	/**
	 * As above, with a rotor that is not the stock one: {@code rotor} is its part, or null. A rotor takes the compression factor
	 * from a compression part, and the compression, drag and inertia from a lightweight or precision one.
	 */
	public static CylinderSpec buildRotary(boolean precisionInjector, @Nullable PartEffects.Part rotor) {
		if (rotor == null)
			return buildStockRotary(precisionInjector);
		CylinderSpec stock = buildStockRotary(precisionInjector);
		PartEffects.Effect effect = PartEffects.of(rotor);
		boolean moves = rotor == PartEffects.Part.LIGHTWEIGHT_ROTOR || rotor == PartEffects.Part.PRECISION_ROTOR;
		double bonus = Tuning.precisionBonus;
		double ratio = stock.compressionRatio * Tuning.blend(effect.compression(), bonus);
		return new CylinderSpec(Math.max(PartStats.MIN_COMPRESSION, ratio), stock.rodRatio, stock.intakeFlow, stock.exhaustFlow,
			stock.maxFuelPerShot, stock.ignitionDelay, stock.burnDuration,
			stock.frictionStatic * (moves ? Tuning.blend(effect.frictionStatic(), bonus) : 1),
			stock.frictionViscous * (moves ? Tuning.blend(effect.frictionViscous(), bonus) : 1),
			stock.inertia * (moves ? Tuning.blend(effect.inertia(), bonus) : 1), stock.displacement, stock.injectorFlow);
	}

	private static CylinderSpec buildStockRotary(boolean precisionInjector) {
		double power = Tuning.rotaryPower;
		if (!precisionInjector && power == 1)
			return ROTARY;
		PartEffects.Effect injector = PartEffects.of(PartEffects.Part.INJECTOR);
		double delay = precisionInjector ? Tuning.blend(injector.ignitionDelay(), Tuning.precisionBonus) : 1;
		double burn = precisionInjector ? Tuning.blend(injector.burn(), Tuning.precisionBonus) : 1;
		return new CylinderSpec(ROTARY.compressionRatio, ROTARY.rodRatio, ROTARY.intakeFlow, ROTARY.exhaustFlow,
			ROTARY.maxFuelPerShot * power, ROTARY.ignitionDelay * delay, ROTARY.burnDuration * burn, ROTARY.frictionStatic,
			ROTARY.frictionViscous, ROTARY.inertia, ROTARY.displacement * power,
			precisionInjector ? Tuning.blend(injector.injectorFlow(), Tuning.precisionBonus) : 1);
	}

	/**
	 * A cylinder built from parts of the given grades. Every precision part improves one aspect of the crude cylinder,
	 * so each is worth fitting alone and they add up:
	 * <ul>
	 *     <li>the <b>bore</b> is a machined liner: higher compression and less wall friction;</li>
	 *     <li>the <b>head</b> has four valves and a pent roof: it breathes better and lights faster;</li>
	 *     <li>the <b>piston</b> is forged and light: less inertia and less drag;</li>
	 *     <li>the <b>injector</b> atomises the fuel finely: it ignites sooner and burns faster, and its wider nozzle can feed
 *     the extra air that boost gives.</li>
	 * </ul>
	 */
	public static CylinderSpec build(boolean precisionBore, boolean precisionHead, boolean precisionPiston,
									 boolean precisionInjector) {
		return build(precisionBore, precisionHead, precisionPiston, precisionInjector, J8.listOf());
	}

	/**
	 * As above, with the effects of parts that are a pack's or an addon's own multiplied in after this mod's (by the ids of their
	 * {@code part_effects} files, see {@link PartEffects#ofCustom}). With none, this is exactly the cylinder above.
	 */
	public static CylinderSpec build(boolean precisionBore, boolean precisionHead, boolean precisionPiston,
									 boolean precisionInjector, java.util.List<String> own) {
		return build(precisionBore, precisionHead, precisionPiston, precisionInjector, null, own);
	}

	/** As above, with a high or low compression piston's effect (null for neither) multiplied in with the other parts'. */
	public static CylinderSpec build(boolean precisionBore, boolean precisionHead, boolean precisionPiston,
									 boolean precisionInjector, @Nullable PartEffects.Part compressionPart,
									 java.util.List<String> own) {
		double compression = CRUDE.compressionRatio;
		double intake = CRUDE.intakeFlow;
		double exhaust = CRUDE.exhaustFlow;
		double delay = CRUDE.ignitionDelay;
		double burn = CRUDE.burnDuration;
		double frictionStatic = CRUDE.frictionStatic;
		double frictionViscous = CRUDE.frictionViscous;
		double inertia = CRUDE.inertia;
		double injectorFlow = 1;
		double bonus = Tuning.precisionBonus;
		// Each part multiplies in what its effect says (data: see PartEffects). A scale of 1 leaves the stat as it was exactly.
		PartEffects.Part[] parts = PartEffects.Part.values();
		boolean[] fitted = { precisionBore, precisionHead, precisionPiston, precisionInjector,
			compressionPart == PartEffects.Part.HIGH_COMPRESSION, compressionPart == PartEffects.Part.LOW_COMPRESSION,
			// The rotors' own parts never go in a cylinder
			false, false };
		for (int i = 0; i < parts.length + own.size(); i++) {
			if (i < parts.length && !fitted[i])
				continue;
			PartEffects.Effect effect = i < parts.length ? PartEffects.of(parts[i]) : PartEffects.ofCustom(own.get(i - parts.length));
			compression *= Tuning.blend(effect.compression(), bonus);
			intake *= Tuning.blend(effect.breathing(), bonus);
			exhaust *= Tuning.blend(effect.breathing(), bonus);
			delay *= Tuning.blend(effect.ignitionDelay(), bonus);
			burn *= Tuning.blend(effect.burn(), bonus);
			frictionStatic *= Tuning.blend(effect.frictionStatic(), bonus);
			frictionViscous *= Tuning.blend(effect.frictionViscous(), bonus);
			inertia *= Tuning.blend(effect.inertia(), bonus);
			injectorFlow *= Tuning.blend(effect.injectorFlow(), bonus);
		}
		// Every part's scale is range-checked alone, but they multiply, and a ratio near or under 1 has no clearance volume to
		// compress into (the sim's gas work goes NaN). The same floor a part_stats retuning has; no shipped cylinder is near it.
		compression = Math.max(PartStats.MIN_COMPRESSION, compression);
		return new CylinderSpec(compression, CRUDE.rodRatio, intake, exhaust, CRUDE.maxFuelPerShot, delay, burn,
			frictionStatic, frictionViscous, inertia, 1, injectorFlow);
	}

	/** What a high compression piston or rotor does to the compression ratio: more from the fuel, less room for boost. */
	public static final double HIGH_COMPRESSION = 1.2;
	/** What a low compression piston or rotor does to it: less without boost, and gasoline takes far more boost. */
	public static final double LOW_COMPRESSION = 0.8;
	/** A high compression piston's share of the friction that grows with speed: the harder squeeze pays off once it is turning. */
	public static final double HIGH_COMPRESSION_VISCOUS = 0.65;
	/**
	 * What makes a high compression piston harder to crank: extra drag torque on its cylinder at a standstill, fading in a
	 * straight line to nothing at {@link #CRANK_DRAG_FADE_RPM}.
	 */
	public static final double HIGH_COMPRESSION_CRANK_DRAG = 0.15;
	public static final double CRANK_DRAG_FADE_RPM = 96;
	/**
	 * A rotor's long chamber runs too cool for any compression here to light a charge early by temperature alone, so the two
	 * rotors that are a choice carry their half of the trade directly, per atmosphere of boost (up to one), on a fuel that
	 * lights early sooner than ethanol does: a high compression rotor loses this share of its burn to pre-ignition...
	 */
	public static final double HIGH_ROTOR_EARLY_LOSS = 0.08;
	/** ...and a low compression rotor, with room in its deep pockets, gets this share more from the burn. */
	public static final double LOW_ROTOR_BOOST_GAIN = 0.12;
	/**
	 * Every rotor that is a choice runs its exhaust out fuller of energy: a turbo gets this much of what a stock rotor would give
	 * it, and so does an exhaust heat exchanger. It does not heat the engine more.
	 */
	public static final double ROTOR_EXHAUST_ENERGY = 1.15;
	/** The most piston rings one piston takes. */
	public static final int MAX_RINGS = 3;
	/** Each piston ring seals the charge a little better: this share more heat from the same burn. */
	public static final double RING_GAIN = 0.01;

	public static final double PRECISION_COMPRESSION = 1.2;
	public static final double PRECISION_BORE_STATIC = 0.7;
	public static final double PRECISION_BORE_VISCOUS = 0.8;
	public static final double PRECISION_BREATHING = 1.5;
	public static final double PRECISION_HEAD_DELAY = 0.8;
	public static final double PRECISION_PISTON_INERTIA = 0.7;
	public static final double PRECISION_PISTON_STATIC = 0.8;
	public static final double PRECISION_PISTON_VISCOUS = 0.7;
	public static final double PRECISION_INJECTOR_DELAY = 0.8;
	public static final double PRECISION_INJECTOR_BURN = 0.7;
	/** A precision injector's nozzle passes this much more fuel at its limit than a plain one, which heavy boost needs. */
	public static final double PRECISION_INJECTOR_FLOW = 1.3;

	public double clearanceVolume() {
		return 1 / (compressionRatio - 1);
	}

	/** Cylinder volume at a crank angle measured from top dead centre, in degrees (slider-crank kinematics). */
	public double volumeAt(double crankDegrees) {
		double theta = Math.toRadians(crankDegrees);
		double sin = Math.sin(theta);
		double rod = (1 - Math.sqrt(1 - rodRatio * rodRatio * sin * sin)) / rodRatio;
		double stroke = 0.5 * ((1 - Math.cos(theta)) + rod);
		return displacement * (clearanceVolume() + stroke);
	}

	/** The tables for this shape of cylinder, built the first time one is asked for and shared by every cylinder of it. */
	public Geometry geometry() {
		return GEOMETRIES.computeIfAbsent(this, Geometry::new);
	}

	/** The tables built so far, the {@link TableCache#LIMIT} most recently asked for (every distinct shape makes its own). */
	private static final Map<CylinderSpec, Geometry> GEOMETRIES = TableCache.create();

	/**
	 * {@link #volumeAt} and the heating a volume change gives gas, read from tables. A running engine asks for them
	 * thousands of times a tick and they only depend on the crank angle, so they are worked out once for each shape of
	 * cylinder. The tables are fine enough that reading between two entries is exact to a few parts in a million.
	 */
	public static final class Geometry {

		/** Table entries per degree. */
		private static final int PER_DEGREE = 8;
		private static final int SIZE = 360 * PER_DEGREE;

		/** Volume at each angle through a revolution, with two entries past the end that repeat the start. */
		private final double[] volume = new double[SIZE + 2];
		/** Volume to the power {@code GAMMA - 1} at each of them: a gas squeezed adiabatically heats by the ratio of these. */
		private final double[] heat = new double[SIZE + 2];

		private Geometry(CylinderSpec spec) {
			for (int i = 0; i < volume.length; i++) {
				volume[i] = spec.volumeAt((double) i / PER_DEGREE);
				heat[i] = Math.pow(volume[i], CylinderModel.GAMMA - 1);
			}
		}

		/** Cylinder volume at a crank angle past top dead centre, in degrees. */
		public double volume(double crankDegrees) {
			return read(volume, crankDegrees);
		}

		/** The volume raised to the power {@code GAMMA - 1}; the temperature a gas has times this stays put as it is compressed. */
		public double heat(double crankDegrees) {
			return read(heat, crankDegrees);
		}

		private static double read(double[] table, double crankDegrees) {
			double at = SimMath.wrap(crankDegrees, 360) * PER_DEGREE;
			int index = (int) at;
			double low = table[index];
			return low + (table[index + 1] - low) * (at - index);
		}
	}

	/** Friction torque of one cylinder turning at {@code omega}, with its parts oiled to {@code film}. */
	public double frictionAt(double omega, double film) {
		return frictionStatic * Lubrication.staticFactor(film) + frictionViscous * omega * Lubrication.viscousFactor(film);
	}
}
