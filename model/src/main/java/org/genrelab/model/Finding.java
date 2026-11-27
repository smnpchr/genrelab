package org.genrelab.model;

import java.util.List;

/**
 * One rule violation.
 *
 * <p>The {@code code} is part of the contract: tests assert on it, CI output is grepped for it,
 * and it is what a maintainer -- human or agent -- searches for. Codes are never renumbered or
 * reused; see {@link Rules}.
 */
public record Finding(String code, Severity severity, String path, String message) {

    public enum Severity {
        /** The data cannot work: a reference does not resolve, a flow can never render. */
        ERROR,
        /** The data is merely incomplete, e.g. an untranslated label. */
        WARNING
    }

    @Override
    public String toString() {
        return "%s [%s] %s: %s"
                .formatted(severity == Severity.ERROR ? "ERROR" : "warn ", code, path, message);
    }

    /** Render findings as indented lines for a terminal or a CI log. */
    public static String format(List<Finding> findings) {
        return findings.stream().map(f -> "  " + f).collect(java.util.stream.Collectors.joining("\n"));
    }
}
