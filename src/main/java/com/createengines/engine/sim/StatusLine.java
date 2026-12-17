package com.createengines.engine.sim;

import java.util.List;

/**
 * One line a {@link TorqueSource} adds to the engine's goggle readout, such as a turbine's "Spool 80%". {@code key} is a
 * translation key from the pack's or addon's own language files; {@code args} fill its {@code %s} slots. It is plain data so
 * the engine can sync it to clients; the lengths are capped when it is taken (see {@link #LIMIT}).
 *
 * @param key  a translation key; a key nothing translates is shown as it is
 * @param args text for the key's placeholders
 * @param tone how it is coloured
 */
public final class StatusLine  {
	private final String key;
	private final List<String> args;
	private final Tone tone;
	public StatusLine(String key, List<String> args, Tone tone) {
		key = clip(key == null ? "" : key);
		args = args == null ? J8.listOf() : args.stream()
			.limit(MAX_ARGS)
			.map(arg -> clip(String.valueOf(arg)))
			.collect(java.util.stream.Collectors.toList());
		tone = tone == null ? Tone.NOTE : tone;
		this.key = key;
		this.args = args;
		this.tone = tone;
	}
	public String key() { return key; }
	public List<String> args() { return args; }
	public Tone tone() { return tone; }
	@Override public boolean equals(Object o) {
		if (!(o instanceof StatusLine)) return false;
		StatusLine that = (StatusLine) o;
		return java.util.Objects.equals(key, that.key) && java.util.Objects.equals(args, that.args) && java.util.Objects.equals(tone, that.tone);
	}
	@Override public int hashCode() { return java.util.Arrays.deepHashCode(new Object[] {key, args, tone}); }


	/** The most lines one engine shows from its added sources, in total. */
	public static final int LIMIT = 8;
	/** The most placeholder values one line takes, and the longest key or value kept. */
	public static final int MAX_ARGS = 4;
	public static final int MAX_TEXT = 96;

	public enum Tone {
		/** Plain information, grey. */
		NOTE,
		/** Working as it should, green. */
		GOOD,
		/** Something to look at, gold. */
		WARN,
		/** Something is wrong, red. */
		BAD
	}


	public static StatusLine of(String key, Tone tone, String... args) {
		return new StatusLine(key, J8.listOf(args), tone);
	}

	private static String clip(String text) {
		return text.substring(0, Math.min(text.length(), MAX_TEXT));
	}
}
