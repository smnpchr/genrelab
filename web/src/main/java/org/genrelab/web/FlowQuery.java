package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything the data-flow page is showing: which systems, which transfer mode.
 *
 * <p>Deliberately without a {@code CatalogFilter}. The flow page answers "what moves between
 * the documented system and these systems", and its sidebar offers systems and modes only.
 * The first version put the flow diagram on the attribute-diagram page, under a sidebar of
 * entity and tag filters plus a colouring control that the flow diagram ignored -- so the
 * controls on screen did not apply to the picture beside them.
 *
 * <p>URL parameters: {@code sys}, repeatable, and {@code tm}.
 */
public record FlowQuery(List<String> systems, String mode, String lang) {

    public FlowQuery {
        systems = DiagramQuery.clean(systems);
        mode = mode == null || mode.isBlank() ? null : mode;
    }

    public static FlowQuery initial(String lang) {
        return new FlowQuery(List.of(), null, lang);
    }

    public FlowQuery toggleSystem(String id) {
        return new FlowQuery(DiagramQuery.toggle(systems, id), mode, lang);
    }

    public FlowQuery withMode(String value) {
        return new FlowQuery(systems, value, lang);
    }

    public String href() {
        return "/flow" + Links.query(params());
    }

    /** The diagram as a download: {@code /diagram.svg} or {@code /diagram.puml}. */
    public String export(String path) {
        var params = new ArrayList<String[]>();
        params.add(new String[] {"kind", "flow"});
        params.addAll(params());
        return path + Links.query(params);
    }

    private List<String[]> params() {
        var params = new ArrayList<String[]>();
        systems.forEach(id -> params.add(new String[] {"sys", id}));
        Links.add(params, "tm", mode);
        Links.add(params, "lang", lang);
        return params;
    }
}
