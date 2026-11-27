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
 */
final class JsonSource extends EntityTreeSource {

    static String build(DiagramContext context, DiagramSpec spec) {
        var highlights = new ArrayList<String>();
        var document = node(context, spec, spec.entity(), "", highlights);

        var builder = new StringBuilder("@startjson\n");
        builder.append(Puml.styles(context.domain(), null));
        for (var path : highlights) {
            builder.append("#highlight %s <<%s>>\n".formatted(path, spec.highlightSystem()));
        }
        builder.append(document).append("\n@endjson\n");
        return builder.toString();
    }

    /** One entity as a JSON object, appending the paths of anything highlighted inside it. */
    private static String node(
            DiagramContext context, DiagramSpec spec, String entityId, String parentPath, List<String> highlights) {

        var label = context.entityLabel(entityId, spec.lang());
        var here = parentPath.isEmpty()
                ? "\"%s\"".formatted(label)
                : "%s / \"%s\"".formatted(parentPath, label);

        var members = new ArrayList<String>();
        var index = 0;

        for (var item : itemsOf(context, entityId, spec)) {
            if (context.highlighted(item, entityId, spec)) {
                highlights.add("%s / \"%d\"".formatted(here, index));
            }
            members.add(quote(context.itemLabel(item, spec.lang())));
            index++;
        }

        for (var child : childrenOf(context, entityId, spec)) {
            members.add(node(context, spec, child, "%s / \"%d\"".formatted(here, index), highlights));
            index++;
        }

        return "{%s: [%s]}".formatted(quote(label), String.join(", ", members));
    }

    private static String quote(String value) {
        return "\"%s\"".formatted(value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\""));
    }

    private JsonSource() {}
}
