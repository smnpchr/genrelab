package org.genrelab.diagram;

/**
 * The same tree as {@link WbsSource}, but with sub-entities thrown to the left side so a
 * root with many direct attributes stays legible.
 */
final class MindMapSource extends EntityTreeSource {

    private static final String ROOT = "*";

    static String build(DiagramContext context, DiagramSpec spec) {
        var right = new StringBuilder("@startmindmap\n");
        right.append(Puml.styles(spec.theme(), null));
        right.append(legend(context, spec));
        right.append("%s %s\n".formatted(ROOT, Puml.text(context.entityLabel(spec.entity(), spec.lang()))));

        var level = deeper(ROOT);
        for (var item : itemsOf(context, spec.entity(), spec)) {
            right.append("%s %s%s\n".formatted(
                    level,
                    Puml.link("/items/" + item.id(), context.itemLabel(item, spec.lang()), item.id()),
                    markers(context, item, spec.entity(), spec)));
        }

        var children = childrenOf(context, spec.entity(), spec);
        if (!children.isEmpty()) {
            right.append("\nleft side\n\n");
            for (var child : children) {
                append(context, spec, child, level, right);
            }
        }

        return right.append("@endmindmap\n").toString();
    }

    private static void append(
            DiagramContext context, DiagramSpec spec, String entityId, String prefix, StringBuilder builder) {

        builder.append("%s %s\n".formatted(prefix, Puml.text(context.entityLabel(entityId, spec.lang()))));
        var level = deeper(prefix);

        for (var item : itemsOf(context, entityId, spec)) {
            builder.append("%s %s%s\n".formatted(
                    level,
                    Puml.link("/items/" + item.id(), context.itemLabel(item, spec.lang()), item.id()),
                    markers(context, item, entityId, spec)));
        }
        for (var child : childrenOf(context, entityId, spec)) {
            append(context, spec, child, level, builder);
        }
    }

    private MindMapSource() {}
}
