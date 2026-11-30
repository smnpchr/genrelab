package org.genrelab.diagram;

/**
 * Colour arithmetic for the per-system markers.
 *
 * <p>A system's declared colour is a fill: a chip or a box background, read with dark text on
 * top. A marker is the colour itself drawn as a small glyph on white, and several declared
 * colours are pastels -- the example's KIS is {@code #FFE4E1}, contrast 1.1:1 against white,
 * which makes its marker invisible. So a marker uses the declared colour darkened just enough
 * to be seen. The web layer draws its legend with the same function, which is what keeps the
 * sidebar key and the picture matching.
 *
 * <p>On a dark canvas it is the other way round: pastels are fine as they are, and a colour
 * too dark to see is lightened. See {@link Theme}.
 */
public final class Colors {

    /** WCAG's threshold for graphical objects; a marker below it is easy to miss. */
    private static final double MIN_CONTRAST = 3.0;

    /** WCAG's threshold for text. */
    private static final double MIN_TEXT_CONTRAST = 4.5;

    private static final String HEX = "#[0-9A-Fa-f]{6}";

    /** {@link #marker(String, Theme)} on white. */
    public static String marker(String hex) {
        return marker(hex, Theme.LIGHT);
    }

    /**
     * The colour to draw a marker in: {@code hex} itself when it is already visible, otherwise
     * {@code hex} mixed towards black (on light) or white (on dark) until it is. Anything that
     * is not {@code #RRGGBB} is returned unchanged -- the validator owns colour syntax, not this.
     *
     * <p>On dark, visible means on the JSON highlight: it is the lightest thing a marker sits
     * on, so a marker visible there is visible on the boxes and the canvas too.
     */
    public static String marker(String hex, Theme theme) {
        return theme == Theme.LIGHT
                ? mix(hex, 0x00, theme.canvas, MIN_CONTRAST)
                : mix(hex, 0xFF, theme.highlight, MIN_CONTRAST);
    }

    /**
     * A system's box in the flow diagram, as PlantUML writes a node's colours. On light it is
     * the declared colour. On dark that would put light text on a pastel, so the fill is
     * darkened until the text is readable and the declared colour becomes the border.
     */
    static String box(String hex, Theme theme) {
        if (theme == Theme.LIGHT || hex == null) {
            return hex;
        }
        return hex.matches(HEX)
                ? "%s;line:%s".formatted(mix(hex, 0x00, theme.text, MIN_TEXT_CONTRAST), hex.substring(1))
                : theme.central;
    }

    /** {@code hex} moved towards {@code target} (a grey level) until it contrasts with {@code against}. */
    private static String mix(String hex, int target, String against, double contrast) {
        if (hex == null || !hex.matches(HEX)) {
            return hex;
        }
        // Ten percent steps: at most ten iterations, and the target itself always passes.
        for (var step = 10; step > 0; step--) {
            var keep = step / 10.0;
            var candidate = "#%02X%02X%02X".formatted(
                    blend(hex, 1, target, keep), blend(hex, 3, target, keep), blend(hex, 5, target, keep));
            if (contrast(candidate, against) >= contrast) {
                return candidate;
            }
        }
        return "#%02X%02X%02X".formatted(target, target, target);
    }

    private static int blend(String hex, int at, int target, double keep) {
        return (int) Math.round(Integer.parseInt(hex.substring(at, at + 2), 16) * keep + target * (1 - keep));
    }

    /** WCAG contrast ratio of two {@code #RRGGBB} colours. */
    static double contrast(String a, String b) {
        var la = luminance(a);
        var lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(String hex) {
        return luminance(Integer.parseInt(hex.substring(1, 3), 16), Integer.parseInt(hex.substring(3, 5), 16),
                Integer.parseInt(hex.substring(5, 7), 16));
    }

    private static double luminance(int r, int g, int b) {
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b);
    }

    private static double linear(int channel) {
        var c = channel / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private Colors() {}
}
