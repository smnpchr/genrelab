package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import org.genrelab.diagram.DiagramKind;
import org.genrelab.model.CatalogFilter;

/**
 * Everything the attribute-diagram page is showing, as one value that turns into a URL.
 *
 * <p>Each link on the page is this value with one thing changed -- a system toggled, the
 * style switched -- so every control keeps every other choice. Built as a record rather than
 * a method with eight positional parameters, which is what the single-highlight version had
 * and why adding a second system to it was not a small change.
 *
 * <p>URL parameters: {@code kind}; {@code entity}, repeatable, the root entities to draw (none
 * means all); {@code sys}, repeatable, the systems to mark; {@code tm}, the transfer mode to
 * narrow them to; and the {@link CatalogFilter} as {@code q}, {@code fentity}, {@code tag},
 * {@code system}, {@code mode}. {@code fentity} rather than {@code entity} for the filter,
 * because "draw this tree" and "only attributes of this entity" are different questions.
 */
public record DiagramQuery(
        DiagramKind kind,
        List<String> entities,
        CatalogFilter filter,
        List<String> systems,
        String mode,
        String lang) {

    public DiagramQuery {
        kind = kind == null || !kind.isPerEntity() ? DiagramKind.WBS : kind;
        entities = clean(entities);
        filter = filter == null ? CatalogFilter.NONE : filter;
        systems = clean(systems);
        mode = mode == null || mode.isBlank() ? null : mode;
    }

    public static DiagramQuery initial(String lang) {
        return new DiagramQuery(DiagramKind.WBS, List.of(), CatalogFilter.NONE, List.of(), null, lang);
    }

    public DiagramQuery withKind(DiagramKind value) {
        return new DiagramQuery(value, entities, filter, systems, mode, lang);
    }

    public DiagramQuery toggleEntity(String id) {
        return new DiagramQuery(kind, toggle(entities, id), filter, systems, mode, lang);
    }

    public DiagramQuery allEntities() {
        return new DiagramQuery(kind, List.of(), filter, systems, mode, lang);
    }

    public DiagramQuery withFilter(CatalogFilter value) {
        return new DiagramQuery(kind, entities, value, systems, mode, lang);
    }

    public DiagramQuery toggleSystem(String id) {
        var toggled = toggle(systems, id);
        // The mode narrows the marked systems; with none left it would narrow nothing, and
        // would silently reapply the next time a system is ticked.
        return new DiagramQuery(kind, entities, filter, toggled, toggled.isEmpty() ? null : mode, lang);
    }

    public DiagramQuery withMode(String value) {
        return new DiagramQuery(kind, entities, filter, systems, value, lang);
    }

    public DiagramQuery noSystems() {
        return new DiagramQuery(kind, entities, filter, List.of(), null, lang);
    }

    /** True when the reader picked particular root entities rather than all of them. */
    public boolean focused() {
        return !entities.isEmpty();
    }

    public String href() {
        return "/diagrams" + Links.query(params(entities));
    }

    /** One root entity's diagram as a download: {@code /diagram.svg} or {@code /diagram.puml}. */
    public String export(String path, String entity) {
        return path + Links.query(params(List.of(entity)));
    }

    private List<String[]> params(List<String> drawn) {
        var params = new ArrayList<String[]>();
        Links.add(params, "kind", kind.id());
        drawn.forEach(id -> params.add(new String[] {"entity", id}));
        Links.add(params, "q", filter.text());
        Links.add(params, "fentity", filter.entity());
        Links.add(params, "system", filter.system());
        Links.add(params, "mode", filter.mode());
        filter.tags().stream().sorted().forEach(tag -> params.add(new String[] {"tag", tag}));
        systems.forEach(id -> params.add(new String[] {"sys", id}));
        Links.add(params, "tm", mode);
        Links.add(params, "lang", lang);
        return params;
    }

    static List<String> toggle(List<String> values, String id) {
        var out = new ArrayList<>(values);
        if (!out.remove(id)) {
            out.add(id);
        }
        return List.copyOf(out);
    }

    static List<String> clean(List<String> values) {
        return values == null
                ? List.of()
                : values.stream().filter(v -> v != null && !v.isBlank()).distinct().toList();
    }
}
