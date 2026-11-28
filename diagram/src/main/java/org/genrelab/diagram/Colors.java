package org.genrelab.diagram;

import java.util.Locale;

/**
 * Colour arithmetic for the per-system markers.
 *
 * <p>A system's declared colour is a fill: a chip or a box background, read with dark text on
 * top. A marker is the colour itself drawn as a small glyph on white, and several declared
 * colours are pastels -- the example's KIS is {@code #FFE4E1}, contrast 1.1:1 against white,
 * which makes its marker invisible. So a marker uses the declared colour darkened just enough
 * to be seen. The web layer draws its legend with the same function, which is what keeps the
 * sidebar key and the picture matching.
 */
public final class Colors {

    /** WCAG's threshold for graphical objects; a marker below it is easy to miss. */
    private static final double MIN_CONTRAST = 3.0;

    /**
     * The colour to draw a marker in: {@code hex} itself when it is already visible on white,
     * otherwise {@code hex} mixed towards black until it is. Anything that is not
     * {@code #RRGGBB} is returned unchanged -- the validator owns colour syntax, not this.
     */
    public static String marker(String hex) {
        if (hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) {
            return hex;
        }
        var r = Integer.parseInt(hex.substring(1, 3), 16);
        var g = Integer.parseInt(hex.substring(3, 5), 16);
        var b = Integer.parseInt(hex.substring(5, 7), 16);
        // Ten percent steps: at most ten iterations, and black always passes.
        for (var keep = 1.0; keep >= 0; keep -= 0.1) {
            var rr = (int) Math.round(r * keep);
            var gg = (int) Math.round(g * keep);
            var bb = (int) Math.round(b * keep);
            if (contrastOnWhite(rr, gg, bb) >= MIN_CONTRAST) {
                return "#%02X%02X%02X".formatted(rr, gg, bb).toUpperCase(Locale.ROOT);
            }
        }
        return "#000000";
    }

    /** WCAG contrast ratio of an sRGB colour against white. */
    static double contrastOnWhite(int r, int g, int b) {
        return 1.05 / (luminance(r, g, b) + 0.05);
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
