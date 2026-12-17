package com.createengines.engine.sim;

import java.util.List;

/**
 * What a braking engine asks of the network that is turning it. Create has nothing that brakes rotation: a network is
 * only ever loaded. So a brake that something else drives puts a stress on the crank, as large as the torque its
 * cylinders are taking, and never more than the network has to spare.
 */
public final class BrakeLoad {

	/** The share of a network's spare capacity a brake takes at most, so that rounding never overstresses it. */
	static final double SPARE_SHARE = 0.99;

	private BrakeLoad() {
	}

	/**
	 * The torque the braked cylinders are taking from the crank, in engine torque units: the work each one's gas took
	 * over its last whole cycle, spread over the turning of that cycle. Never negative and always finite; nothing for a
	 * cylinder with no brake on it.
	 */
	public static double torque(List<CylinderModel> cylinders) {
		double taken = 0;
		for (int i = 0; i < cylinders.size(); i++) {
			CylinderModel cylinder = cylinders.get(i);
			if (!(cylinder.brake > 0 || cylinder.choke > 0))
				continue;
			CycleStats last = cylinder.lastCycle();
			// A cycle with fuel in it is one from before the brake took hold, and says nothing of what it takes
			if (last.fuelInjected > 0 || !Double.isFinite(last.work))
				continue;
			taken -= Math.min(0, last.work) / Math.toRadians(cylinder.cycleDegrees());
		}
		return taken;
	}

	/**
	 * The stress per RPM the brake puts on its crank. Times the speed, it is what the network is charged: the torque at the
	 * engine's own rate of stress, cut to what the network has left over from everything else on it.
	 *
	 * @param torque      what the cylinders take, engine torque units
	 * @param torqueScale stress per shaft RPM for a unit of torque
	 * @param spare       the network's capacity less the stress of everything else on it, SU
	 * @param rpm         how fast the crank is being turned
	 */
	public static double impact(double torque, double torqueScale, double spare, double rpm) {
		double speed = Math.abs(rpm);
		if (speed == 0 || !Double.isFinite(speed))
			return 0;
		double wanted = Math.max(0, torque) * Math.max(0, torqueScale);
		double impact = Math.min(wanted, spare * SPARE_SHARE / speed);
		return Double.isFinite(impact) ? Math.max(0, impact) : 0;
	}
}
