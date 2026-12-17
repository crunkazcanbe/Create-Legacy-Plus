package com.createengines.engine.sim;

/**
 * The finer balance settings the simulation and the machines read, each a multiplier whose default of 1 is the shipped
 * balance. Plain fields for the same reason as {@link Tuning}: a unit test never loads a config. {@code CEBalanceConfig}
 * copies each setting into the field of the same name.
 */
public final class Balance {

	/** {@code power.roughnessPenalty}: The rating an engine loses for uneven running. 0 rates rough engines as smooth ones. */
	public static volatile double roughnessPenalty = 1;
	/** {@code electrical.starterStress}: Stress a starter's input shaft feels while it turns an engine over. */
	public static volatile double starterStress = 1;
	/** {@code fuel.refiningSpeed}: Feed a refining column passes each tick. */
	public static volatile double refiningSpeed = 1;
	/** {@code wear.pistonWear}: How fast pistons wear in the wear mode, on top of wear.wearRate. 0 stops it. */
	public static volatile double pistonWear = 1;
	/** {@code wear.rodWear}: How fast connecting rods wear in the wear mode, on top of wear.wearRate. 0 stops it. */
	public static volatile double rodWear = 1;
	/** {@code wear.gasketWear}: How fast head gaskets wear in the wear mode, on top of wear.wearRate. 0 stops it. */
	public static volatile double gasketWear = 1;
	/** {@code wear.sealWear}: How fast a rotor's apex seals wear in the wear mode, on top of wear.wearRate. 0 stops it. */
	public static volatile double sealWear = 1;
	/** {@code wear.turboWear}: How fast turbochargers wear in the wear mode, on top of wear.wearRate. 0 stops it. */
	public static volatile double turboWear = 1;
	/** {@code wear.plugWear}: How fast spark plugs wear in the wear mode, on top of wear.wearRate. 0 stops it. */
	public static volatile double plugWear = 1;
	/** {@code wear.knockWear}: The extra piston wear a knocking engine takes in the wear mode. 0 makes knock harmless to pistons. */
	public static volatile double knockWear = 1;
	/** {@code wear.batteryWear}: How fast drawing charge wears a battery in the wear mode, on top of wear.wearRate. 0 stops it. */
	public static volatile double batteryWear = 1;
	/** {@code wear.failureChance}: The chance that a badly worn rod, gasket, apex seal set or turbo fails. 0 means worn parts never fail. */
	public static volatile double failureChance = 1;
	/** {@code wear.seizeRate}: How fast a cylinder running dry (or far too hot) works towards seizing in the wear mode. 0 means pistons never seize. */
	public static volatile double seizeRate = 1;
	/** {@code oil.oilUse}: Engine oil used for each turn of each moving part. */
	public static volatile double oilUse = 1;
	/** {@code oil.oilAgeRate}: How fast engine oil goes off with use. Needs oilAgeing. */
	public static volatile double oilAgeRate = 1;
	/** {@code oil.oilDilutionRate}: How fast unburned fuel thins the oil of a rich-running engine. Needs oilDilution. */
	public static volatile double oilDilutionRate = 1;
	/** {@code heat.coolantUse}: Coolant used to carry off the same heat, and boiled off by a radiator. */
	public static volatile double coolantUse = 1;
	/** {@code oil.dryFriction}: The extra friction of an engine short of oil. 0 lets a dry engine turn as freely as an oiled one. */
	public static volatile double dryFriction = 1;
	/** {@code heat.coldFriction}: The extra friction of a cold engine. Needs engineTemperature. */
	public static volatile double coldFriction = 1;
	/** {@code exhaust.sootYield}: Soot a Soot Trap gathers from the same unburned fuel. 0 gathers none. */
	public static volatile double sootYield = 1;
	/** {@code electrical.sparkFoulingRate}: How fast a spark plug fouls on a rich mixture. Needs sparkFouling. */
	public static volatile double sparkFoulingRate = 1;
	/** {@code induction.turboResponse}: How quickly turbochargers spool up and down: at 2 the wheels act half as heavy. */
	public static volatile double turboResponse = 1;
	/** {@code induction.turboBackPressure}: The exhaust back-pressure a turbine puts on its engine. */
	public static volatile double turboBackPressure = 1;
	/** {@code induction.antiLagFuel}: Fuel anti-lag burns for the same effect. */
	public static volatile double antiLagFuel = 1;
	/** {@code induction.intercooling}: How much of the compressed air's extra heat an Intercooler takes out. */
	public static volatile double intercooling = 1;
	/** {@code induction.superchargerStress}: Stress a Supercharger puts on its shaft for the boost it makes. */
	public static volatile double superchargerStress = 1;
	/** {@code induction.nitrousGain}: The extra charge nitrous oxide adds to the cylinders downstream of a Nitrous Vaporiser. 0 makes the gas do nothing. */
	public static volatile double nitrousGain = 1;
	/** {@code induction.nitrousUse}: Liquid nitrous oxide a Nitrous Vaporiser boils off for each firing of a cylinder. 0 makes the liquid last forever. */
	public static volatile double nitrousUse = 1;
	/** {@code heat.radiatorStrength}: Heat a Radiator sheds. */
	public static volatile double radiatorStrength = 1;
	/** {@code electrical.sparkCost}: Battery charge one spark takes. */
	public static volatile double sparkCost = 1;
	/** {@code electrical.batteryColdLoss}: The share of its charge the cold keeps back from a battery. Needs batteryCold. */
	public static volatile double batteryColdLoss = 1;
	/** {@code electrical.crankingDrawRate}: Battery charge a starter draws while it turns a spark engine over. Needs crankingDraw. */
	public static volatile double crankingDrawRate = 1;
	/** {@code electrical.alternatorCharge}: Battery charge an Alternator makes at the same shaft speed. Forge Energy output is set by electrical.alternatorEnergy. */
	public static volatile double alternatorCharge = 1;
	/** {@code electrical.alternatorStress}: Stress an Alternator puts on its shaft while it charges or supplies. */
	public static volatile double alternatorStress = 1;
	/** {@code electrical.electricStarterSpeed}: The speed a starter turns an engine at on battery power alone, against the usual 48 RPM. */
	public static volatile double electricStarterSpeed = 1;

	private Balance() {
	}

	/** Puts every setting back to the shipped balance. */
	public static void reset() {
		roughnessPenalty = 1;
		starterStress = 1;
		refiningSpeed = 1;
		pistonWear = 1;
		rodWear = 1;
		gasketWear = 1;
		sealWear = 1;
		turboWear = 1;
		plugWear = 1;
		knockWear = 1;
		batteryWear = 1;
		failureChance = 1;
		seizeRate = 1;
		oilUse = 1;
		oilAgeRate = 1;
		oilDilutionRate = 1;
		coolantUse = 1;
		dryFriction = 1;
		coldFriction = 1;
		sootYield = 1;
		sparkFoulingRate = 1;
		turboResponse = 1;
		turboBackPressure = 1;
		antiLagFuel = 1;
		intercooling = 1;
		superchargerStress = 1;
		nitrousGain = 1;
		nitrousUse = 1;
		radiatorStrength = 1;
		sparkCost = 1;
		batteryColdLoss = 1;
		crankingDrawRate = 1;
		alternatorCharge = 1;
		alternatorStress = 1;
		electricStarterSpeed = 1;
	}
}
