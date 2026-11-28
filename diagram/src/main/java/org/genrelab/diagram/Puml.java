package org.genrelab.diagram;

import java.util.Locale;
import org.genrelab.model.Domain;

/** Small helpers for assembling PlantUML source safely. */
final class Puml {

    /**
     * Link text is plain black, like every other label.
     *
     * <p>A diagram carries eighty of these; colouring them all turns the picture into a wall
     * of highlights and competes with the system colours, which are the part that means
     * something. The cursor and the hover underline carry the affordance instead.
     */
    static final String LINK_COLOR = "#000000";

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

    /**
     * A node that links somewhere in the application.
     *
     * <p>{@code [[href{tooltip} label]]}. Without an explicit tooltip PlantUML uses the URL,
     * so hovering an attribute showed "/items/SPECIMEN_TYPE". The id is more use: the label
     * is already on screen, the id is not.
     */
    static String link(String href, String label, String tooltip) {
        // Braces delimit the tooltip, so they cannot appear inside one.
        var clean = text(tooltip).replace("{", "(").replace("}", ")");
        return "[[%s{%s} %s]]".formatted(href, clean, text(label));
    }

    /**
     * A {@code <style>} block giving every system its declared colour as a stereotype class,
     * so a highlighted node can be tagged {@code <<KIS>>}.
     */
    static String styles(Domain domain, String extra) {
        var builder = new StringBuilder();

        // PlantUML renders hyperlinks as 1990s blue-and-underlined. Both are settable, but
        // only as skinparams: `hyperlinkColor` also works inside <style>, `hyperlinkUnderline`
        // does not (verified against 1.2024.8), so both are set the one way that works for
        // both. This matters for the SVG *export*, which is read without the page's CSS;
        // the inlined copy is additionally styled by app.css, which restores an underline on
        // hover so the affordance is not lost.
        builder.append("skinparam hyperlinkColor %s\n".formatted(LINK_COLOR));
        builder.append("skinparam hyperlinkUnderline false\n");

        builder.append("<style>\n");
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
