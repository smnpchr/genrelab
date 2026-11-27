package org.genrelab.web;

/**
 * A reference to a domain concept, resolved for display.
 *
 * <p>One shape for entities, systems, tags, transfer modes and edge types, so templates and
 * JSON consumers treat them alike. {@code id} is always present and stable -- it is what a
 * future graph renderer keys on -- while {@code label} is already localised, so templates
 * never choose a language and JSON is readable without the domain beside it.
 *
 * <p>{@code icon}, {@code color} and {@code href} are null where they do not apply.
 */
public record Ref(String id, String label, String icon, String color, String href) {

    public static Ref of(String id, String label) {
        return new Ref(id, label, null, null, null);
    }

    public Ref withHref(String value) {
        return new Ref(id, label, icon, color, value);
    }

    public Ref withIcon(String value) {
        return new Ref(id, label, value, color, href);
    }

    public Ref withColor(String value) {
        return new Ref(id, label, icon, value, href);
    }

    /** Mustache convenience: {@code {{#hasIcon}}}. */
    public boolean hasIcon() {
        return icon != null && !icon.isEmpty();
    }
}
