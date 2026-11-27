package org.genrelab.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Human-readable text keyed by language code: {@code {de: "Stammprobe", en: "Master sample"}}.
 *
 * <p>Which languages are <em>required</em> is not expressible here, because it depends on the
 * languages a domain declares. That is checked by {@link Validator} (rules D5 and C8).
 *
 * <p>In JSON and YAML this is just an object, not a wrapper: {@code label: {de: ..., en: ...}}.
 */
public record Localized(Map<String, String> values) {

    public Localized {
        values = values == null ? Map.of() : Map.copyOf(values);
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    static Localized fromMap(Map<String, String> values) {
        return new Localized(values);
    }

    @JsonValue
    Map<String, String> asMap() {
        return values;
    }

    public static Localized of(String lang, String text) {
        return new Localized(Map.of(lang, text));
    }

    public static Localized of(String lang1, String text1, String lang2, String text2) {
        var map = new LinkedHashMap<String, String>();
        map.put(lang1, text1);
        map.put(lang2, text2);
        return new Localized(map);
    }

    /** The text for {@code lang}, or {@code null} when absent or empty. */
    public String get(String lang) {
        var text = values.get(lang);
        return text == null || text.isEmpty() ? null : text;
    }

    /** True when there is non-empty text for {@code lang}. */
    public boolean has(String lang) {
        return get(lang) != null;
    }

    /** The text for {@code lang}, falling back through {@code fallbacks}, else {@code null}. */
    public String getOrFallback(String lang, List<String> fallbacks) {
        var direct = get(lang);
        if (direct != null) {
            return direct;
        }
        for (var candidate : fallbacks) {
            var text = get(candidate);
            if (text != null) {
                return text;
            }
        }
        return null;
    }
}
