package com.createengines.engine.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The forced induction of one engine: its turbochargers, superchargers and intercoolers, and how together they set the
 * air each cylinder breathes. Moved out of {@link EngineSimulation}, which owns the crank and the cylinders and hands
 * this the speed and the cylinders once a tick.
 */
final class Induction {

	final List<Turbocharger> turbos = new ArrayList<>();
	final List<Supercharger> superchargers = new ArrayList<>();
	final List<Intercooler> intercoolers = new ArrayList<>();
	/** Nitrous vaporisers, whose gas goes into the air last of all; an engine with one always takes the full path below. */
	final List<Nitrous> nitrous = new ArrayList<>();
	/**
	 * Sources that are not cylinders but breathe through the engine's networks like one ({@link Breather}), and were attached
	 * to a port: they get the same pressures a cylinder on that network does, and are not given the engine-wide average.
	 */
	final List<Breather> attached = new ArrayList<>();
	/** Kept and emptied each tick rather than made new: this runs for every engine every tick. */
	private final Parallel intake = new Parallel(false);
	private final Parallel exhaust = new Parallel(false);
	/** Turbos in series on a cylinder that shares them with another, multiplied together so the whole stack can be held under its ceiling. */
	private final Parallel stacked = new Parallel(true);
	/**
	 * For each turbo, the other turbos that compress air for any of the same cylinders: what its wastegate reads besides its
	 * own wheel. Worked out again whenever the list of turbos changes size, which is when an engine is built.
	 */
	private Turbocharger[][] peers = new Turbocharger[0][];
	private int peersFound = -1;
	/** Ambient air density, 1 at sea level: what every cylinder's intake pressure starts from. */
	double density = 1;
	/** The temperature of the air at the intakes as a share of ambient, 1 in temperate air (see {@link BiomeAir}). */
	double airTemperature = 1;
	/** The density the cylinders were last given with no compressor to set their pressure, so an unchanged one is left alone. */
	private double givenDensity = 1;

	/**
	 * Lets each turbo spool and each blower turn on this tick, then sets every cylinder's air. They spin down even while
	 * the crank is stopped.
	 *
	 * @param crankRpm the crank's speed, which a blower geared to it follows
	 * @param cool     the engine's {@link Thermal#chargeFactor()}: a cool engine draws a denser charge
	 */
	void tick(double crankRpm, List<CylinderModel> cylinders, double cool) {
		int turboN = turbos.size();
		findPeers();
		// Every wastegate reads the charge as the tick starts, before any wheel has moved, so the order they tick in does not matter
		for (int turboI = 0; turboI < turboN; turboI++)
			turbos.get(turboI).alongside = alongside(turboI);
		for (int turboI = 0; turboI < turboN; turboI++)
			turbos.get(turboI).tick(EngineSimulation.TICK);
		for (int blowerI = 0, blowerN = superchargers.size(); blowerI < blowerN; blowerI++) {
			Supercharger blower = superchargers.get(blowerI);
			if (blower.followsCrank())
				blower.rpm = blower.driveRatio * crankRpm;
			blower.tick(EngineSimulation.TICK);
		}
		for (int nitrousI = 0, nitrousN = nitrous.size(); nitrousI < nitrousN; nitrousI++)
			nitrous.get(nitrousI).tick(EngineSimulation.TICK);
		apply(cylinders, cool);
	}

	/**
	 * What the other turbos on a turbo's cylinders do to the charge, as a ratio: those in series multiply it, and those side by
	 * side with it share the flow, so the cylinder gets their average with this one's. 1 for a turbo with none: its wastegate
	 * then reads its own boost, as it always has.
	 */
	private double alongside(int index) {
		Turbocharger turbo = turbos.get(index);
		Turbocharger[] others = peers[index];
		if (others.length == 0)
			return 1;
		double own = 1 + turbo.boost();
		double series = 1;
		double shared = turbo.parallelCompressor ? own : 0;
		int sharing = turbo.parallelCompressor ? 1 : 0;
		for (Turbocharger other : others) {
			double ratio = 1 + other.boost();
			if (other.parallelCompressor) {
				shared += ratio;
				sharing++;
			} else
				series *= ratio;
		}
		double charge = (turbo.parallelCompressor ? 1 : own) * series * (sharing > 0 ? shared / sharing : 1);
		return charge / own;
	}

	/** Finds each turbo's {@link #peers}, if the list of turbos has changed size since they were last found. */
	private void findPeers() {
		int count = turbos.size();
		if (count == peersFound)
			return;
		peersFound = count;
		List<Set<Breather>> fed = new ArrayList<>(count);
		for (Turbocharger turbo : turbos) {
			Set<Breather> cylinders = Collections.newSetFromMap(new IdentityHashMap<>());
			cylinders.addAll(turbo.compressor());
			fed.add(cylinders);
		}
		peers = new Turbocharger[count][];
		for (int i = 0; i < count; i++) {
			List<Turbocharger> found = new ArrayList<>();
			for (int j = 0; j < count; j++)
				if (i != j && !Collections.disjoint(fed.get(i), turbos.get(j)
					.compressor()))
					found.add(turbos.get(j));
			peers[i] = found.toArray(new Turbocharger[0]);
		}
	}

	/** Whether another turbo in series compresses air for some of the same cylinders as turbo {@code index}. */
	private boolean stackedInSeries(int index) {
		for (Turbocharger other : peers[index])
			if (!other.parallelCompressor)
				return true;
		return false;
	}

	/**
	 * Sets the air every cylinder breathes. The compressors on a cylinder's intake run in turn, so their pressure and
	 * temperature ratios multiply; the intercoolers then take heat out of the result; and the turbines on its exhaust
	 * run each hold it up, so their back-pressures add.
	 */
	private void apply(List<CylinderModel> cylinders, double cool) {
		if (turbos.isEmpty() && superchargers.isEmpty() && intercoolers.isEmpty() && nitrous.isEmpty()) {
			// No compressors, but a cool engine still draws a denser charge
			for (int cylinderI = 0, cylinderN = cylinders.size(); cylinderI < cylinderN; cylinderI++) {
				CylinderModel cylinder = cylinders.get(cylinderI);
				cylinder.intakeTemperature = cool * airTemperature;
				cylinder.airChill = Math.min(1, airTemperature);
				if (density != givenDensity)
					cylinder.intakePressure = density;
			}
			for (int attachedI = 0, attachedN = attached.size(); attachedI < attachedN; attachedI++) {
				Breather source = attached.get(attachedI);
				// Always written: a source's own starting values are its business, and there are few of these
				source.setIntakeTemperature(cool * airTemperature);
				source.setIntakePressure(density);
			}
			givenDensity = density;
			return;
		}
		// Heat the air arrived with goes in ahead of the intercoolers, which take their share of it back. Cold air is applied
		// after them, as a cool engine is: an intercooler never warms the air
		double warm = Math.max(1, airTemperature);
		double chill = cool * Math.min(1, airTemperature);
		for (int cylinderI = 0, cylinderN = cylinders.size(); cylinderI < cylinderN; cylinderI++) {
			CylinderModel cylinder = cylinders.get(cylinderI);
			cylinder.intakePressure = density;
			givenDensity = density;
			cylinder.intakeTemperature = warm;
			cylinder.airChill = Math.min(1, airTemperature);
			cylinder.exhaustPressure = 1;
		}
		for (int attachedI = 0, attachedN = attached.size(); attachedI < attachedN; attachedI++) {
			Breather source = attached.get(attachedI);
			source.setIntakePressure(density);
			source.setIntakeTemperature(warm);
			source.setExhaustPressure(1);
		}
		// Stages in series multiply (or add) straight onto the cylinder; stages in parallel each handle a share of the
		// air, so the cylinder gets their average, whatever the number of them
		intake.clear();
		exhaust.clear();
		stacked.clear();
		// The server can scale boost, or switch forced induction off, in which case the turbines add no back-pressure either
		double strength = Tuning.forcedInduction ? Tuning.boostStrength : 0;
		double turbine = Tuning.forcedInduction ? 1 : 0;
		for (int turboI = 0, turboN = turbos.size(); turboI < turboN; turboI++) {
			Turbocharger turbo = turbos.get(turboI);
			double pressure = 1 + turbo.boost() * strength;
			double temperature = Tuning.blend(turbo.chargeTemperature(), strength);
			boolean inStack = !turbo.parallelCompressor && stackedInSeries(turboI);
			for (int cylinderI = 0, cylinderN = turbo.compressor().size(); cylinderI < cylinderN; cylinderI++) {
				Breather cylinder = turbo.compressor().get(cylinderI);
				if (turbo.parallelCompressor)
					intake.add(cylinder, pressure, temperature);
				else if (inStack)
					stacked.add(cylinder, pressure, temperature);
				else {
					cylinder.setIntakePressure(cylinder.intakePressure() * pressure);
					cylinder.setIntakeTemperature(cylinder.intakeTemperature() * temperature);
				}
			}
			double back = (turbo.backPressure() - 1) * turbine;
			for (int cylinderI = 0, cylinderN = turbo.turbine().size(); cylinderI < cylinderN; cylinderI++) {
				Breather cylinder = turbo.turbine().get(cylinderI);
				if (turbo.parallelTurbine)
					exhaust.add(cylinder, back, 0);
				else
					cylinder.setExhaustPressure(cylinder.exhaustPressure() + back);
			}
		}
		// However many turbos are stacked in series, together they never make more than one can at the most
		double ceiling = 1 + Turbocharger.MAX_STACK_BOOST * strength;
		stacked.forEach((cylinder, pressure, temperature) -> {
			cylinder.setIntakePressure(cylinder.intakePressure() * Math.min(pressure, ceiling));
			cylinder.setIntakeTemperature(cylinder.intakeTemperature() * temperature);
		});
		for (int blowerI = 0, blowerN = superchargers.size(); blowerI < blowerN; blowerI++) {
			Supercharger blower = superchargers.get(blowerI);
			double pressure = 1 + blower.boost() * strength;
			double temperature = Tuning.blend(blower.chargeTemperature(), strength);
			for (int cylinderI = 0, cylinderN = blower.compressor().size(); cylinderI < cylinderN; cylinderI++) {
				Breather cylinder = blower.compressor().get(cylinderI);
				if (blower.parallel)
					intake.add(cylinder, pressure, temperature);
				else {
					cylinder.setIntakePressure(cylinder.intakePressure() * pressure);
					cylinder.setIntakeTemperature(cylinder.intakeTemperature() * temperature);
				}
			}
		}
		intake.forEach((cylinder, pressure, temperature) -> {
			cylinder.setIntakePressure(cylinder.intakePressure() * pressure);
			cylinder.setIntakeTemperature(cylinder.intakeTemperature() * temperature);
		});
		exhaust.forEach((cylinder, back, $) -> cylinder.setExhaustPressure(cylinder.exhaustPressure() + back));
		for (int coolerI = 0, coolerN = intercoolers.size(); coolerI < coolerN; coolerI++) {
			Intercooler cooler = intercoolers.get(coolerI);
			cooler.cool();
		}
		for (int nitrousI = 0, nitrousN = nitrous.size(); nitrousI < nitrousN; nitrousI++)
			nitrous.get(nitrousI).apply();
		if (chill != 1)
			for (int cylinderI = 0, cylinderN = cylinders.size(); cylinderI < cylinderN; cylinderI++) {
				CylinderModel cylinder = cylinders.get(cylinderI);
				cylinder.intakeTemperature *= chill;
			}
		if (chill != 1)
			for (int attachedI = 0, attachedN = attached.size(); attachedI < attachedN; attachedI++) {
				Breather source = attached.get(attachedI);
				source.setIntakeTemperature(source.intakeTemperature() * chill);
			}
	}

	/** What {@link #airForSources} last worked out, for the sources that are not cylinders. */
	double sourcePressure = 1;
	double sourceTemperature = 1;

	/**
	 * Works out the air for sources that are not cylinders, which have no intake of their own: the average of what the
	 * cylinders were just given, or, on an engine with no cylinders, what its blowers make in series. A turbo has nothing to
	 * spool it without cylinders' exhaust, and parallel and intercooler settings are about cylinders' ports.
	 */
	void airForSources(List<CylinderModel> cylinders, double cool) {
		int count = cylinders.size();
		if (count > 0) {
			double pressure = 0;
			double temperature = 0;
			for (int cylinderI = 0; cylinderI < count; cylinderI++) {
				CylinderModel cylinder = cylinders.get(cylinderI);
				pressure += cylinder.intakePressure;
				temperature += cylinder.intakeTemperature;
			}
			sourcePressure = pressure / count;
			sourceTemperature = temperature / count;
			return;
		}
		double strength = Tuning.forcedInduction ? Tuning.boostStrength : 0;
		double pressure = 1;
		double temperature = 1;
		for (int blowerI = 0, blowerN = superchargers.size(); blowerI < blowerN; blowerI++) {
			Supercharger blower = superchargers.get(blowerI);
			pressure *= 1 + blower.boost() * strength;
			temperature *= Tuning.blend(blower.chargeTemperature(), strength);
		}
		sourcePressure = pressure;
		sourceTemperature = temperature * cool * airTemperature;
	}

	/**
	 * Running averages (or, made with {@code product}, running products) of what several stages make for each cylinder they serve. The slots are kept from tick to
	 * tick and only their sums are zeroed: an engine with stages side by side builds this every tick, and a map and an
	 * array per cylinder made new each time was over a kilobyte of garbage per engine per tick.
	 */
	private static final class Parallel {
		/** Made when the first stage in parallel is added: most engines have none. */
		private Map<Breather, Slot> slots;
		/** The slots added to since the last {@link #clear}, in the order they were first added to. */
		private final List<Slot> active = new ArrayList<>();
		/** Multiplies what is added rather than averaging it. */
		private final boolean product;

		Parallel(boolean product) {
			this.product = product;
		}

		void clear() {
			for (int i = 0, n = active.size(); i < n; i++)
				active.get(i).count = 0;
			active.clear();
		}

		void add(Breather cylinder, double first, double second) {
			if (slots == null)
				slots = new IdentityHashMap<>();
			Slot slot = slots.get(cylinder);
			if (slot == null) {
				slot = new Slot(cylinder);
				slots.put(cylinder, slot);
			}
			if (slot.count == 0) {
				slot.first = product ? 1 : 0;
				slot.second = product ? 1 : 0;
				active.add(slot);
			}
			if (product) {
				slot.first *= first;
				slot.second *= second;
			} else {
				slot.first += first;
				slot.second += second;
			}
			slot.count++;
		}

		void forEach(Average average) {
			for (int i = 0, n = active.size(); i < n; i++) {
				Slot slot = active.get(i);
				int divisor = product ? 1 : slot.count;
				average.accept(slot.cylinder, slot.first / divisor, slot.second / divisor);
			}
		}

		private static final class Slot {
			final Breather cylinder;
			double first;
			double second;
			int count;

			Slot(Breather cylinder) {
				this.cylinder = cylinder;
			}
		}

		interface Average {
			void accept(Breather cylinder, double first, double second);
		}
	}
}
