package org.genrelab.diagram;

/**
 * The colours a diagram is drawn in, other than the systems' own.
 *
 * <p>Our own dark colours rather than a PlantUML {@code !theme}: a theme knows nothing of the
 * colours this module sets itself -- link text, markers, highlights, the flow's boxes -- and
 * those were chosen for white. {@link Colors} adapts the systems' colours to each of these.
 *
 * @see Colors
 */
public enum Theme {

    /** PlantUML's own defaults, plus the colours this module has always set. */
    LIGHT("#FFFFFF", "#000000", "#FFF3BF", "#WhiteSmoke", "#LightGrey", "#White"),

    /** The canvas is app.css's dark {@code --surface}, so the figure and its SVG are one area. */
    DARK("#1D2024", "#E6E8EA", "#3D371F", "#262A30", "#3A4048", "#1D2024");

    private static final String DARK_BOX = "#262A30";
    private static final String DARK_LINE = "#9AA3AD";

    /** What everything is drawn on, and the legend's background. */
    final String canvas;
    /** Text, links included: see {@link Puml#styles}. */
    final String text;
    /** Behind a marked value in a JSON diagram: the furthest from the canvas a marker sits on. */
    final String highlight;
    /** The documented system in the flow diagram. */
    final String central;
    /** A folder something is transferred through. */
    final String transfer;
    /** A folder of origins. Closer to the canvas: a different kind of thing, and nothing leaves it. */
    final String origin;

    Theme(String canvas, String text, String highlight, String central, String transfer, String origin) {
        this.canvas = canvas;
        this.text = text;
        this.highlight = highlight;
        this.central = central;
        this.transfer = transfer;
        this.origin = origin;
    }

    /** {@code dark} means dark; anything else, including nothing, is light. */
    public static Theme of(String value) {
        return "dark".equalsIgnoreCase(value) ? DARK : LIGHT;
    }

    /**
     * The canvas, as PlantUML source. Nothing for light, where PlantUML's defaults are what is
     * wanted. Part of the SVG, so a download is dark without the page's CSS.
     */
    String canvasSetting() {
        return this == LIGHT ? "" : "skinparam backgroundColor %s\n".formatted(canvas);
    }

    /** Rules for a {@code <style>} block covering everything not coloured individually. */
    String baseStyle() {
        return this == LIGHT ? "" : """
                root {
                  BackGroundColor %s
                  FontColor %s
                  LineColor %s
                }
                document {
                  BackGroundColor %s
                }
                """.formatted(DARK_BOX, text, DARK_LINE, canvas);
    }
}
