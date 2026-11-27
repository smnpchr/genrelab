package org.genrelab.diagram;

import java.util.Locale;
import org.genrelab.model.Domain;

/** Small helpers for assembling PlantUML source safely. */
final class Puml {

    /**
     * Make a string safe to drop into PlantUML node text.
     *
     * <p>Square brackets would open or close a link, and newlines would end the node, so both
     * are removed rather than escaped: catalog labels are short display strings, and silently
     * truncating a diagram is worse than losing a bracket.
     */
    static String text(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('[', '(')
                .replace(']', ')')
                .replaceAll("[\\r\\n]+", " ")
                .trim();
    }

    /** A node that links somewhere in the application: {@code [[/items/X Label]]}. */
    static String link(String href, String label) {
        return "[[%s %s]]".formatted(href, text(label));
    }

    /**
     * A {@code <style>} block giving every system its declared colour as a stereotype class,
     * so a highlighted node can be tagged {@code <<KIS>>}.
     */
    static String styles(Domain domain, String extra) {
        var builder = new StringBuilder("<style>\n");
        builder.append("rootNode {\n  FontStyle bold\n  FontSize 16\n}\n");
        for (var system : domain.systems()) {
            builder.append(".%s {\n  BackGroundColor %s\n}\n".formatted(system.id(), system.color()));
        }
        if (extra != null && !extra.isEmpty()) {
            builder.append(extra);
        }
        return builder.append("</style>\n").toString();
    }

    /** A PlantUML identifier derived from ids we control; never from free text. */
    static String id(String... parts) {
        return String.join("_", parts).replaceAll("[^A-Za-z0-9_]", "_").toUpperCase(Locale.ROOT);
    }

    private Puml() {}
}
