package org.genrelab.model;

/** Alias so call sites can read {@code Severity.ERROR} without nesting. */
public final class Severity {
    public static final Finding.Severity ERROR = Finding.Severity.ERROR;
    public static final Finding.Severity WARNING = Finding.Severity.WARNING;

    private Severity() {}
}
