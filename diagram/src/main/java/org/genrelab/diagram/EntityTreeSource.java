package org.genrelab.diagram;

import java.util.List;
import org.genrelab.model.Catalog;

/**
 * Shared walk for the per-entity diagrams (WBS, mind map).
 *
 * <p>Both draw the same tree -- a root entity, its attributes, then its child entities
 * recursively -- and differ only in the markup for a level. 1.x had the walk duplicated in
 * {@code WbsGenerator} and {@code MindMapGenerator}, which is why they drifted: WBS grew
 * grouping nodes and mind map did not.
 */
abstract class EntityTreeSource {

    /** A filled square: legible at text size, and the same glyph the page legend uses. */
    static final String MARKER = "\u25A0";

    /** Attributes of one entity, filtered and sorted, so a diagram never depends on file order. */
    protected static List<Catalog.Item> itemsOf(DiagramContext context, String entityId, DiagramSpec spec) {
        return spec.filter().apply(context.catalog()).stream()
                .filter(item -> item.entities().contains(entityId))
                .sorted(java.util.Comparator.comparing(item -> context.itemLabel(item, spec.lang())))
                .toList();
    }

    /** Child entities that have something to show, so the tree has no empty branches. */
    protected static List<String> childrenOf(DiagramContext context, String entityId, DiagramSpec spec) {
        return context.index().children().getOrDefault(entityId, List.of()).stream()
                .filter(child -> hasContent(context, child, spec))
                .toList();
    }

    protected static boolean hasContent(DiagramContext context, String entityId, DiagramSpec spec) {
        if (!itemsOf(context, entityId, spec).isEmpty()) {
            return true;
        }
        return context.index().children().getOrDefault(entityId, List.of()).stream()
                .anyMatch(child -> hasContent(context, child, spec));
    }

    /**
     * One coloured square per asked-about system this attribute moves to or from, as creole
     * after the label; empty when there are none. A square per system rather than a fill per
     * node, because a node can only have one fill and an attribute often reaches several of
     * the systems a reader is comparing.
     */
    protected static String markers(DiagramContext context, Catalog.Item item, String entityId, DiagramSpec spec) {
        var builder = new StringBuilder();
        for (var system : context.marks(item, entityId, spec)) {
            builder.append(' ').append(marker(system.color()));
        }
        return builder.toString();
    }

    /**
     * One system's square as creole. Larger than the label text: at label size a square is
     * a speck, and telling two speck colours apart is exactly what the reader has to do.
     */
    static String marker(String systemColor) {
        return "<color:%s><size:16>%s</size></color>".formatted(Colors.marker(systemColor), MARKER);
    }

    /** One more level of the WBS/mindmap prefix: {@code *} then {@code **}. */
    protected static String deeper(String prefix) {
        return prefix + prefix.charAt(0);
    }
}
