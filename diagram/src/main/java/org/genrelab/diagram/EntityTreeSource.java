package org.genrelab.diagram;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
            builder.append(' ').append(marker(system.color(), spec.theme()));
        }
        return builder.toString();
    }

    /**
     * One system's square as creole. Larger than the label text: at label size a square is
     * a speck, and telling two speck colours apart is exactly what the reader has to do.
     */
    static String marker(String systemColor, Theme theme) {
        return "<color:%s><size:16>%s</size></color>".formatted(Colors.marker(systemColor, theme), MARKER);
    }

    /**
     * What each square stands for: the system, and the transfer modes by which the marked
     * attributes reach it. Part of the picture, because an exported SVG is read without the
     * sidebar. Only what is marked in this picture is listed; with nothing marked there is no
     * legend.
     */
    protected static String legend(DiagramContext context, DiagramSpec spec) {
        var used = new LinkedHashMap<String, Set<String>>();
        collectMarks(context, spec, spec.entity(), used);
        if (used.isEmpty()) {
            return "";
        }
        // The canvas, because Colors.marker makes the squares visible on it.
        var builder = new StringBuilder(
                "skinparam legendBackgroundColor %s\nlegend top left\n".formatted(spec.theme().canvas));
        for (var system : context.domain().systems()) {
            var modes = used.get(system.id());
            if (modes == null) {
                continue;
            }
            // The domain's order, then any mode it does not declare (a validation error).
            var ordered = new LinkedHashSet<String>();
            context.domain().transferModes().stream().map(m -> m.id()).filter(modes::contains).forEach(ordered::add);
            ordered.addAll(modes);
            var labels = ordered.stream().map(id -> Puml.text(context.modeLabel(id, spec.lang()))).toList();
            builder.append("%s %s: %s\n".formatted(marker(system.color(), spec.theme()),
                    Puml.text(context.systemLabel(system.id(), spec.lang())), String.join(", ", labels)));
        }
        return builder.append("endlegend\n").toString();
    }

    private static void collectMarks(
            DiagramContext context, DiagramSpec spec, String entityId, Map<String, Set<String>> used) {
        for (var item : itemsOf(context, entityId, spec)) {
            for (var system : context.marks(item, entityId, spec)) {
                used.computeIfAbsent(system.id(), k -> new LinkedHashSet<>())
                        .addAll(context.markingModes(item, entityId, system.id(), spec));
            }
        }
        childrenOf(context, entityId, spec).forEach(child -> collectMarks(context, spec, child, used));
    }

    /** One more level of the WBS/mindmap prefix: {@code *} then {@code **}. */
    protected static String deeper(String prefix) {
        return prefix + prefix.charAt(0);
    }
}
