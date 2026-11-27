package org.genrelab.diagram;

import java.util.Locale;

/**
 * The diagram types the tool can draw.
 *
 * <p>Unlike entities, systems or tags, this <em>is</em> legitimately code: each kind has an
 * implementation behind it, so adding one means writing one. It is the only enum left that
 * names things, and that is deliberate.
 */
public enum DiagramKind {
    /**
     * Work breakdown structure. Not what WBS was designed for, but it packs a lot of
     * attributes into a readable picture, which is why 1.x used it and why it stays.
     */
    WBS(true),
    /** Mind map: the same tree, split left and right, better for a shallow wide entity. */
    MINDMAP(true),
    /** The entity as a JSON document, with matching attributes highlighted. */
    JSON(true),
    /** Systems and the attributes moving between them. Not per entity. */
    FLOW(false);

    private final boolean perEntity;

    DiagramKind(boolean perEntity) {
        this.perEntity = perEntity;
    }

    /** True when the diagram is drawn for one root entity at a time. */
    public boolean isPerEntity() {
        return perEntity;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static DiagramKind of(String id, DiagramKind fallback) {
        if (id == null) {
            return fallback;
        }
        for (var kind : values()) {
            if (kind.id().equalsIgnoreCase(id)) {
                return kind;
            }
        }
        return fallback;
    }
}
