package org.genrelab.diagram;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import net.sourceforge.plantuml.FileFormat;
import net.sourceforge.plantuml.FileFormatOption;
import net.sourceforge.plantuml.SourceStringReader;
import net.sourceforge.plantuml.error.PSystemError;

/**
 * Turning PlantUML source into SVG, and refusing to serve a picture of a failure.
 *
 * <p>PlantUML draws its errors <em>into the image</em> rather than throwing, so a broken
 * diagram looks like a successful render of an apology. 1.x wrote those straight to disk and
 * served them; the whole system-flow view was a "Cannot find Graphviz" box on any machine
 * without a native dot, and nothing reported it.
 *
 * <p>Two different failures have to be caught, because they look different:
 * <ul>
 *   <li>a syntax error produces a {@link PSystemError} diagram -- detectable before rendering
 *   <li>a missing Graphviz does <em>not</em>; it renders normally, with the message inside
 *       the SVG. Only a scan of the output finds it. A JSON diagram whose document does
 *       not parse is the same.
 * </ul>
 */
public final class PlantUml {

    /** Markers PlantUML writes into an otherwise successful image. */
    private static final String[] FAILURE_MARKERS = {
        "Cannot find Graphviz", "Dot executable", "dot executable", "Syntax Error",
        "Your data does not sound like JSON data"
    };

    /**
     * Scale the drawing evenly, whatever shape of box it is given. PlantUML's default is
     * {@code none}, which stretches it to fill the box. The page's CSS keeps the box in
     * proportion, but a download is shown without it, so the SVG has to say so itself.
     */
    private static final String KEEP_PROPORTIONS = "xMidYMid meet";

    /** Thrown instead of returning an image that shows an error message. */
    public static final class RenderException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        private final String source;

        RenderException(String message, String source) {
            super(message);
            this.source = source;
        }

        /** The PlantUML that failed, for the log; never shown to a browser. */
        public String source() {
            return source;
        }
    }

    public static String toSvg(String source) {
        var reader = new SourceStringReader(source);

        var blocks = reader.getBlocks();
        if (blocks.isEmpty()) {
            throw new RenderException("PlantUML produced no diagram", source);
        }
        if (blocks.get(0).getDiagram() instanceof PSystemError) {
            throw new RenderException("PlantUML reported a syntax error", source);
        }

        var out = new ByteArrayOutputStream();
        try {
            reader.outputImage(out, new FileFormatOption(FileFormat.SVG)
                    .withPreserveAspectRatio(KEEP_PROPORTIONS));
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot render diagram", cause);
        }

        var svg = out.toString(StandardCharsets.UTF_8);
        // Error text is drawn with non-breaking spaces, which the markers would never match.
        var text = svg.replace("&#160;", " ").replace('\u00A0', ' ');
        for (var marker : FAILURE_MARKERS) {
            if (text.contains(marker)) {
                throw new RenderException("PlantUML rendered an error image: " + marker, source);
            }
        }
        return svg;
    }

    /**
     * Strip the XML prolog and doctype so the SVG can be inlined into an HTML page.
     *
     * <p>Inlining rather than {@code <img src>} is what makes the links inside the diagram
     * work as ordinary page links, and lets CSS style the thing.
     */
    public static String forInlining(String svg) {
        var start = svg.indexOf("<svg");
        return start < 0 ? svg : svg.substring(start);
    }

    private PlantUml() {}
}
