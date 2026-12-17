package com.createengines.engine.sim;

import java.util.Locale;

/**
 * How hot a refining column's base is, using the names of Create's heat conditions: a recipe that asks for "heated"
 * runs over a kindled Blaze Burner, and one that asks for "superheated" needs a seething one.
 */
public enum Heat {
	/** No heat at all. A recipe that asks for it runs cold. */
	NONE,
	HEATED,
	SUPERHEATED,
	/**
	 * The low heat of Create: Low-Heated (its Basic Burner), between none and heated: it runs "heated" routes, slowly.
	 * Only a base can be this hot; no recipe asks for it. Listed last because ordinals are saved.
	 */
	LOW;

	/** The share of its speed a "heated" route runs at over a low heat base. */
	public static final double LOW_HEAT_SPEED = 0.5;

	/** Whether a base this hot can run a recipe that asks for {@code needed}. Hotter than asked is always enough. */
	public boolean satisfies(Heat needed) {
		return (this == LOW ? HEATED : this).ordinal() >= needed.ordinal();
	}

	/** The share of its speed a route asking for {@code needed} runs at over a base this hot. */
	public double speedFor(Heat needed) {
		return this == LOW && needed == HEATED ? LOW_HEAT_SPEED : 1;
	}

	/** Every base from the coldest up. */
	private static final Heat[] RISING = {NONE, LOW, HEATED, SUPERHEATED};

	/** The warmer of two bases: low heat is above none and below heated, wherever it sits in the list. */
	public Heat hotter(Heat other) {
		return RISING[Math.max(warmth(), other.warmth())];
	}

	private int warmth() {
		return this == LOW ? 1 : this == NONE ? 0 : ordinal() + 1;
	}

	/** The name used in recipe files. */
	public String serializedName() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Parses a heat's name; null when there is none of it. A recipe file may name any but {@link #LOW}. */
	public static Heat fromName(String name) {
		for (Heat heat : values())
			if (heat.serializedName().equals(name))
				return heat;
		return null;
	}
}
