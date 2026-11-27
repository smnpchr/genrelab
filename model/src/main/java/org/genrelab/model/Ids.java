package org.genrelab.model;

import java.util.regex.Pattern;

/** Identifier shapes. Enforced by {@link Validator} (D7, C10) so every problem is reported at once. */
public final class Ids {

    /**
     * Identifier for a <em>domain concept</em> (entity, system, tag, transfer mode, edge type,
     * doc type). These are enum-like: a small, closed, hand-curated set, cross-referenced from
     * catalogs and diagrams, and never shown to a user -- every concept carries a label for
     * that. UPPER_SNAKE_CASE makes a reference visually distinct from a label in YAML and in
     * diffs.
     */
    public static final Pattern CONCEPT = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    /**
     * Identifier for a catalog item. Deliberately looser than {@link #CONCEPT}: attribute names
     * come from the source systems being documented, so they must tolerate conventions we do
     * not control ({@code PATIENTID}, {@code patient.birthDate}, {@code sample-id}).
     */
    public static final Pattern ITEM = Pattern.compile("^[A-Za-z][A-Za-z0-9_.-]*$");

    /** An IETF-style language code: {@code de}, {@code en}, {@code de-AT}. */
    public static final Pattern LANG = Pattern.compile("^[a-z]{2}(-[A-Z]{2})?$");

    /**
     * A CSS hex colour. Hex rather than a colour name because renderers compute contrast and
     * hover shades from it, and because 1.x's X11 names ({@code MistyRose}) are only
     * coincidentally shared between PlantUML and CSS.
     */
    public static final Pattern HEX_COLOR = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private Ids() {}
}
