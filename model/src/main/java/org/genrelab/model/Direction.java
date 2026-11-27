package org.genrelab.model;

/**
 * Which way data moves, from the documented system's point of view. Renderers use this to
 * orient arrows, so it is a closed set of three rather than free text.
 */
public enum Direction {
    IN,
    OUT,
    NONE;

    @com.fasterxml.jackson.annotation.JsonCreator
    static Direction fromJson(String value) {
        return valueOf(value.toUpperCase(java.util.Locale.ROOT));
    }

    @com.fasterxml.jackson.annotation.JsonValue
    String toJson() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
