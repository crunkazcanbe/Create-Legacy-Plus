package com.createengines.engine.sim;

/**
 * How warm the air an engine breathes is, from the temperature of the biome at its intakes. The result is the charge's
 * temperature as a share of ambient, which is all the simulation needs: a cylinder fills with less of a warmer charge (see
 * {@link Ports}), and a warmer charge is nearer to lighting itself early on a boosted spark engine (see {@link Combustion}).
 * <p>
 * Temperate biomes, from {@link #TEMPERATE_LOW} to {@link #TEMPERATE_HIGH}, are the {@link #REFERENCE_CELSIUS} degrees every
 * engine was rated in, so an engine there is exactly as it is with the setting off. Colder and hotter biomes move away from
 * it in a straight line, held between {@link #COLDEST} and {@link #HOTTEST} whatever a mod's biome says.
 * <p>
 * Pure Java, like the rest of this package.
 */
public final class BiomeAir {

	/** The coldest biome temperature that is still temperate air; vanilla's rivers and oceans are 0.5. */
	public static final double TEMPERATE_LOW = 0.5;
	/** The warmest that is still temperate; vanilla's jungle is 0.95. */
	public static final double TEMPERATE_HIGH = 0.95;
	/** The air of a temperate biome, and the temperature a charge of 1 stands for (see {@link Thermal#chargeDegrees}). */
	public static final double REFERENCE_CELSIUS = 20;
	/** Degrees lost for each whole unit of biome temperature below {@link #TEMPERATE_LOW}: a snowy plain (0) is -10. */
	public static final double DEGREES_PER_COLD_UNIT = 60;
	/** Degrees gained for each unit above {@link #TEMPERATE_HIGH}: a desert or the Nether (2) is 40. */
	public static final double DEGREES_PER_HOT_UNIT = 19;
	/** As cold as a snowy plain: a peak or a frozen ocean counts as this, so no biome is much better than another cold one. */
	public static final double COLDEST = -10;
	/** Hotter than any vanilla biome, for a mod's. */
	public static final double HOTTEST = 45;

	private static final double ZERO_KELVIN_CELSIUS = -273.15;

	private BiomeAir() {
	}

	/** The air's temperature in degrees Celsius where the biome's temperature is this. Not a number is temperate. */
	public static double celsius(double biomeTemperature) {
		if (Double.isNaN(biomeTemperature))
			return REFERENCE_CELSIUS;
		// How far outside the temperate band, each way: nothing inside it
		double colder = Math.max(0, TEMPERATE_LOW - biomeTemperature);
		double hotter = Math.max(0, biomeTemperature - TEMPERATE_HIGH);
		return SimMath.clamp(REFERENCE_CELSIUS - colder * DEGREES_PER_COLD_UNIT + hotter * DEGREES_PER_HOT_UNIT, COLDEST, HOTTEST);
	}

	/** The charge's temperature for air this many degrees, as a share of ambient: exactly 1 at {@link #REFERENCE_CELSIUS}. */
	public static double chargeTemperature(double celsius) {
		if (Double.isNaN(celsius))
			return 1;
		return (SimMath.clamp(celsius, COLDEST, HOTTEST) - ZERO_KELVIN_CELSIUS) / (REFERENCE_CELSIUS - ZERO_KELVIN_CELSIUS);
	}

	/** A charge temperature held to what a biome can give; not a number is 1, no change. */
	public static double clamp(double chargeTemperature) {
		if (Double.isNaN(chargeTemperature))
			return 1;
		return SimMath.clamp(chargeTemperature, chargeTemperature(COLDEST), chargeTemperature(HOTTEST));
	}

	/** How much charge fits a cylinder compared with temperate air, from its temperature alone. */
	public static double density(double celsius) {
		return 1 / chargeTemperature(celsius);
	}
}
