package org.genrelab.diagram;

import java.util.Locale;

/** Small helpers for assembling PlantUML source safely. */
final class Puml {

    /**
     * Make a string safe to drop into PlantUML node text.
     *
     * <p>Square brackets would open or close a link, newlines and other control characters
     * would end the node, and a double quote would end the quoted name a node is declared with
     * -- a system labelled {@code K"IS} made the flow diagram a syntax error. All are replaced
     * rather than escaped: labels are short display strings, typed in the browser since the
     * domain became editable, and a whole diagram failing is worse than a quote becoming an
     * apostrophe.
     */
    static String text(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('[', '(')
                .replace(']', ')')
                .replace('"', '\'')
                .replaceAll("[\\p{Cntrl}\\x{85}\\x{2028}\\x{2029}]+", " ")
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
     * The settings every diagram shares, plus any {@code extra} style rules a kind needs.
     *
     * <p>This used to give every system its colour as a stereotype class, for filling a node
     * with one system's colour. Nodes are no longer filled per system -- they carry one
     * marker per system instead, see {@link EntityTreeSource#markers} -- so it no longer does.
     *
     * <p>Link text is the colour of every other label. A diagram carries eighty links;
     * colouring them all turns the picture into a wall of highlights and competes with the
     * system colours, which are the part that means something. The cursor carries the
     * affordance instead.
     */
    static String styles(Theme theme, String extra) {
        var builder = new StringBuilder();
        // PlantUML renders hyperlinks as 1990s blue-and-underlined. Both are settable, but
        // only as skinparams: `hyperlinkColor` also works inside <style>, `hyperlinkUnderline`
        // does not (verified against 1.2024.8), so both are set the one way that works for
        // both. This matters for the SVG *export*, which is read without the page's CSS;
        // the inlined copy is additionally styled by app.css.
        builder.append("skinparam hyperlinkColor %s\n".formatted(theme.text));
        builder.append("skinparam hyperlinkUnderline false\n");
        builder.append(theme.canvasSetting());
        builder.append("<style>\n");
        builder.append(theme.baseStyle());
        builder.append("rootNode {\n  FontStyle bold\n  FontSize 16\n}\n");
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
