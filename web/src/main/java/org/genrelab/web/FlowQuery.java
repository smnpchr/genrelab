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
 * <p>One query, two presentations: {@code /flow} is the web view, every system as HTML;
 * {@code /flow/diagram} the PlantUML picture. Switching between them keeps the choices.
 *
 * <p>URL parameters: {@code sys} and {@code tm}, both repeatable.
 */
public record FlowQuery(List<String> systems, List<String> modes, boolean diagram, String lang) {

    public FlowQuery {
        systems = DiagramQuery.clean(systems);
        modes = DiagramQuery.clean(modes);
    }

    /** The web view. */
    public FlowQuery(List<String> systems, List<String> modes, String lang) {
        this(systems, modes, false, lang);
    }

    public static FlowQuery initial(String lang) {
        return new FlowQuery(List.of(), List.of(), lang);
    }

    public FlowQuery toggleSystem(String id) {
        return new FlowQuery(DiagramQuery.toggle(systems, id), modes, diagram, lang);
    }

    public FlowQuery toggleMode(String id) {
        return new FlowQuery(systems, DiagramQuery.toggle(modes, id), diagram, lang);
    }

    /** No systems picked, the modes kept. */
    public FlowQuery noSystems() {
        return new FlowQuery(List.of(), modes, diagram, lang);
    }

    /** The same choices in the other presentation. */
    public FlowQuery asDiagram(boolean value) {
        return new FlowQuery(systems, modes, value, lang);
    }

    public String href() {
        return (diagram ? "/flow/diagram" : "/flow") + Links.query(params());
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
        modes.forEach(id -> params.add(new String[] {"tm", id}));
        Links.add(params, "lang", lang);
        return params;
    }
}
