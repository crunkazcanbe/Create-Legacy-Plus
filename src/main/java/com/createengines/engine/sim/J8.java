package com.createengines.engine.sim;

import java.util.*;

/** Create Legacy+ (Java 8): stand-ins for the Java 9+ collection factories the original simulation uses. */
final class J8 {

	@SafeVarargs static <T> List<T> listOf(T... a) { return Collections.unmodifiableList(new ArrayList<>(Arrays.asList(a))); }
	static <T> List<T> listCopy(Collection<? extends T> c) { return Collections.unmodifiableList(new ArrayList<>(c)); }
	@SafeVarargs static <T> Set<T> setOf(T... a) { return Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(a))); }
	static <K, V> Map<K, V> mapOf() { return Collections.emptyMap(); }
	static <K, V> Map<K, V> mapCopy(Map<? extends K, ? extends V> m) { return Collections.unmodifiableMap(new LinkedHashMap<>(m)); }
}
