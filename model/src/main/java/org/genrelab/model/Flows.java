package org.genrelab.model;

import java.util.List;

/**
 * Reading a {@link Catalog.Flow} against the domain that gives it meaning.
 *
 * <p>These two questions -- "which edge type actually applies" and "does this flow show up for
 * that entity" -- are asked by the browse UI, by the diagram generators and by any export.
 * 1.x answered them in several places with slightly different code
 * ({@code DataNode.defaultEdge}, {@code DataNode.hasEntity}, {@code Generator.nodeColor}),
 * which is how a flow could be scoped to an entity it could never match without anything
 * noticing.
 */
public final class Flows {

    /** The edge type at the source end, falling back to the system's default for the mode. */
    public static String effectiveFrom(Catalog.Flow flow, DomainIndex index) {
        return effective(flow.from(), flow, index);
    }

    /** The edge type at the target end, falling back to the system's default for the mode. */
    public static String effectiveTo(Catalog.Flow flow, DomainIndex index) {
        return effective(flow.to(), flow, index);
    }

    private static String effective(String explicit, Catalog.Flow flow, DomainIndex index) {
        if (explicit != null) {
            return explicit;
        }
        var system = index.systems().get(flow.system());
        return system == null ? null : system.defaultEdges().get(flow.mode());
    }

    /**
     * Whether a flow is shown for {@code entityId}.
     *
     * <p>An empty {@code flow.entities()} is the <strong>wildcard</strong>: the flow applies to
     * every entity the item declares. A non-empty list restricts it. This is the rule C5 exists
     * to protect -- a flow naming an entity the item does not declare can never be true here.
     */
    public static boolean appliesTo(Catalog.Flow flow, Catalog.Item item, String entityId) {
        if (!item.entities().contains(entityId)) {
            return false;
        }
        return flow.entities().isEmpty() || flow.entities().contains(entityId);
    }

    /** The entities a flow actually renders for, resolving the wildcard. */
    public static List<String> resolvedEntities(Catalog.Flow flow, Catalog.Item item) {
        return item.entities().stream().filter(entity -> appliesTo(flow, item, entity)).toList();
    }

    /**
     * Whether a flow in this mode brings a value into the documented system: a transfer, not an
     * origin, in any direction but out. Direction {@code none} counts, because a transfer the
     * domain leaves undirected (a sync, say) still delivers. Rule C13 and the browse list's
     * fork both ask this, and once asked it differently -- the list drew a direction-none
     * branch as complete while C13 warned about it.
     */
    public static boolean bringsIn(Domain.TransferModeDef mode) {
        return mode != null && !mode.origin() && mode.direction() != Direction.OUT;
    }

    private Flows() {}
}
