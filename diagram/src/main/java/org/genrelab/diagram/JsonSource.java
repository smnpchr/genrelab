package org.genrelab.diagram;

import java.util.ArrayList;
import java.util.List;

/**
 * The entity rendered as a JSON document, with highlighted attributes picked out.
 *
 * <p>PlantUML addresses a highlight by its path through the document, so the paths have to be
 * built in exactly the order the document is written. Keeping both in one walk is what stops
 * them drifting -- in 1.x the document and the highlight indices were produced by two
 * separate recursions over the same data.
 *
 * <p>No {@link #legend}, unlike the tree diagrams: PlantUML 1.2024.8 reads one as part of the
 * document and draws "Your data does not sound like JSON data" instead of the diagram. A
 * {@code title} would draw, but its markup ends up in the SVG's tooltip.
 */
final class JsonSource extends EntityTreeSource {

    /**
     * A JSON diagram can only highlight a value through a style class. One neutral class
     * for every marked value: which systems it reaches is carried by the squares.
     */
    private static final String MARKED_STYLE = ".marked {\n  BackGroundColor %s\n}\n";

    static String build(DiagramContext context, DiagramSpec spec) {
        var highlights = new ArrayList<String>();
        var document = node(context, spec, spec.entity(), "", highlights);

        var builder = new StringBuilder("@startjson\n");
        builder.append(Puml.styles(spec.theme(), MARKED_STYLE.formatted(spec.theme().highlight)));
        for (var path : highlights) {
            builder.append("#highlight %s <<marked>>\n".formatted(path));
        }
        builder.append(document).append("\n@endjson\n");
        return builder.toString();
    }

    /** One entity as a JSON object, appending the paths of anything highlighted inside it. */
    private static String node(
            DiagramContext context, DiagramSpec spec, String entityId, String parentPath, List<String> highlights) {

        // Cleaned like every other diagram's labels: it is written raw into the highlight path
        // below as well as into the object key.
        var label = Puml.text(context.entityLabel(entityId, spec.lang()));
        var here = parentPath.isEmpty()
                ? "\"%s\"".formatted(label)
                : "%s / \"%s\"".formatted(parentPath, label);

        var members = new ArrayList<String>();
        var index = 0;

        for (var item : itemsOf(context, entityId, spec)) {
            var markers = markers(context, item, entityId, spec);
            if (!markers.isEmpty()) {
                highlights.add("%s / \"%d\"".formatted(here, index));
            }
            // Creole inside a JSON string value is rendered by PlantUML, so the squares sit
            // beside the label here exactly as in the tree diagrams.
            members.add(quote(context.itemLabel(item, spec.lang()) + markers));
            index++;
        }

        for (var child : childrenOf(context, entityId, spec)) {
            members.add(node(context, spec, child, "%s / \"%d\"".formatted(here, index), highlights));
            index++;
        }

        return "{%s: [%s]}".formatted(quote(label), String.join(", ", members));
    }

    private static String quote(String value) {
        return "\"%s\"".formatted(value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replaceAll("[\\p{Cntrl}\\x{85}\\x{2028}\\x{2029}]+", " "));
    }

    private JsonSource() {}
}
