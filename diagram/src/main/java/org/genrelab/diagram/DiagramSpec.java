package org.genrelab.diagram;

import org.genrelab.model.CatalogFilter;

/**
 * What to draw.
 *
 * <p>The same {@link CatalogFilter} the browse list uses, so a picture and a list of the same
 * selection can never disagree -- which they could in 1.x, where the servlet and the
 * generators filtered separately.
 */
public record DiagramSpec(
        DiagramKind kind,
        /** Root entity id for a per-entity diagram; ignored by {@link DiagramKind#FLOW}. */
        String entity,
        CatalogFilter filter,
        String lang,
        /**
         * Colour attributes that touch this system. 1.x called this "Einfärben" and could only
         * colour by a compiled-in {@code DataNode.Type}.
         */
        String highlightSystem,
        /** Narrow the highlight to one transfer mode; null means any. */
        String highlightMode) {

    public DiagramSpec {
        filter = filter == null ? CatalogFilter.NONE : filter;
    }

    public boolean highlights() {
        return highlightSystem != null && !highlightSystem.isBlank();
    }
}
