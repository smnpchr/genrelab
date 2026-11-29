package org.genrelab.model;

import java.util.List;
import java.util.Map;

/**
 * Normalisation helpers for record compact constructors.
 *
 * <p>Absent JSON/YAML collections arrive as {@code null}. Turning them into immutable empties at
 * construction means nothing downstream -- validator, renderer, template -- ever null-checks a
 * collection. That is the main thing standing in for Kotlin's null safety here: parse at the
 * boundary, and the in-memory model is non-null by construction.
 */
final class Records {

    static <T> List<T> list(List<T> value) {
        return value == null ? List.of() : List.copyOf(value);
    }

    /** Order-preserving, for the same reason as {@link Localized}: stable serialisation. */
    /** A free-text note, or null for none: blank and absent are the same. */
    static String note(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    static <K, V> Map<K, V> map(Map<K, V> value) {
        return value == null
                ? Map.of()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(value));
    }

    private Records() {}
}
