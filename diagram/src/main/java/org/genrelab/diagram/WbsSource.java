package org.genrelab.diagram;

/**
 * Work breakdown structure: a root entity, its attributes, then nested entities.
 *
 * <p>Attributes and sub-entities sit under separate grouping nodes, as in 1.x, because
 * otherwise a wide entity mixes two different kinds of child and becomes hard to scan.
 */
final class WbsSource extends EntityTreeSource {

    private static final String ROOT = "*";
    // Literal glyphs rather than PlantUML's OpenIconic names: they render at text size and
    // read as what they are, and the same characters work in the HTML legend.
    private static final String ATTRIBUTES_MARKER = "\uD83D\uDCDC";
    private static final String ENTITIES_MARKER = "\uD83D\uDCC2";

    static String build(DiagramContext context, DiagramSpec spec) {
        var builder = new StringBuilder("@startwbs\n");
        builder.append(Puml.styles(context.domain(), null));
        builder.append("%s %s\n".formatted(ROOT, Puml.text(context.entityLabel(spec.entity(), spec.lang()))));
        append(context, spec, spec.entity(), ROOT, builder);
        return builder.append("@endwbs\n").toString();
    }

    private static void append(
            DiagramContext context, DiagramSpec spec, String entityId, String prefix, StringBuilder builder) {

        var group = deeper(prefix);
        var leaf = deeper(group);

        var items = itemsOf(context, entityId, spec);
        if (!items.isEmpty()) {
            builder.append("%s %s\n".formatted(group, ATTRIBUTES_MARKER));
            for (var item : items) {
                var stereotype = highlight(context, item, entityId, spec);
                // A WBS node prefixed with `_` is drawn without a box -- and a node with no box
                // has nothing to fill, so a background colour on it is silently ignored. So
                // plain attributes stay boxless and quiet, and a highlighted one gets a box
                // precisely so its colour can show. 1.x did the same, without saying why.
                builder.append("%s%s %s%s\n".formatted(
                        leaf,
                        stereotype.isEmpty() ? "_" : "",
                        Puml.link("/items/" + item.id(), context.itemLabel(item, spec.lang()), item.id()),
                        stereotype));
            }
        }

        var children = childrenOf(context, entityId, spec);
        if (!children.isEmpty()) {
            builder.append("%s %s\n".formatted(group, ENTITIES_MARKER));
            for (var child : children) {
                builder.append("%s %s\n".formatted(leaf, Puml.text(context.entityLabel(child, spec.lang()))));
                append(context, spec, child, leaf, builder);
            }
        }
    }

    private WbsSource() {}
}
