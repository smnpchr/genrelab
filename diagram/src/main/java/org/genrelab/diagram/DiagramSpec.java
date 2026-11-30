package org.genrelab.diagram;

import java.util.List;
import org.genrelab.model.CatalogFilter;

/**
 * What to draw.
 *
 * <p>The same {@link CatalogFilter} the browse list uses, so a picture and a list of the same
 * selection can never disagree -- which they could in 1.x, where the servlet and the
 * generators filtered separately.
 *
 * <p>{@code systems} and {@code modes} mean one thing for every kind: the systems the reader
 * asked about, optionally narrowed to some transfer modes. A per-entity diagram marks the
 * attributes that move to or from them; the flow diagram draws only those systems. An earlier
 * version took a single "highlight" system that the flow diagram ignored, so ticking a system
 * there changed nothing and every system was drawn regardless.
 */
public record DiagramSpec(
        DiagramKind kind,
        /** Root entity id for a per-entity diagram; ignored by {@link DiagramKind#FLOW}. */
        String entity,
        CatalogFilter filter,
        String lang,
        /**
         * The systems asked about, in any order; generators follow the domain's order. Empty
         * means none marked in a per-entity diagram, and every system in the flow diagram.
         */
        List<String> systems,
        /**
         * Narrow {@code systems} to these transfer modes, combined; empty means any. A list
         * because "inbound and manual input" is an ordinary question.
         */
        List<String> modes,
        /** Part of the spec, so the cache cannot hand a light picture to a dark page. */
        Theme theme) {

    public DiagramSpec {
        theme = theme == null ? Theme.LIGHT : theme;
        filter = filter == null ? CatalogFilter.NONE : filter;
        systems = systems == null
                ? List.of()
                : systems.stream().filter(s -> s != null && !s.isBlank()).distinct().toList();
        modes = modes == null
                ? List.of()
                : modes.stream().filter(m -> m != null && !m.isBlank()).distinct().toList();
    }

    /** A light diagram. */
    public DiagramSpec(DiagramKind kind, String entity, CatalogFilter filter, String lang,
            List<String> systems, List<String> modes) {
        this(kind, entity, filter, lang, systems, modes, Theme.LIGHT);
    }

    public DiagramSpec withTheme(Theme value) {
        return new DiagramSpec(kind, entity, filter, lang, systems, modes, value);
    }

    /** A spec with nothing asked about: the plain picture. */
    public static DiagramSpec plain(DiagramKind kind, String entity, CatalogFilter filter, String lang) {
        return new DiagramSpec(kind, entity, filter, lang, List.of(), List.of());
    }

    /** Whether a flow in this mode is asked about: any mode when none was picked. */
    public boolean asksMode(String modeId) {
        return modes.isEmpty() || modes.contains(modeId);
    }

    /** True when the reader asked about at least one system. */
    public boolean marks() {
        return !systems.isEmpty();
    }
}
