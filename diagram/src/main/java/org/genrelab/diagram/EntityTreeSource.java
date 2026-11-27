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

    /** The stereotype that colours a node, or empty when it is not highlighted. */
    protected static String highlight(DiagramContext context, Catalog.Item item, String entityId, DiagramSpec spec) {
        return context.highlighted(item, entityId, spec) ? " <<%s>>".formatted(spec.highlightSystem()) : "";
    }

    /** One more level of the WBS/mindmap prefix: {@code *} then {@code **}. */
    protected static String deeper(String prefix) {
        return prefix + prefix.charAt(0);
    }
}
