package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import org.genrelab.diagram.DiagramKind;
import org.genrelab.diagram.DiagramSpec;
import org.genrelab.diagram.Diagrams;
import org.genrelab.diagram.PlantUml;
import org.genrelab.model.CatalogFilter;

/**
 * The picture.
 *
 * <p>The SVG is <strong>inlined</strong> into the page rather than referenced with
 * {@code <img src>}. That is what makes the links PlantUML puts in the diagram behave as
 * ordinary page links -- click an attribute in the picture and you land on its page -- and it
 * lets CSS size and theme the thing. 1.x wrote SVG files to disk and showed them as images,
 * so the diagram was a dead end: you could look at it and nothing else.
 */
public final class DiagramView {

    public record Content(
            List<Chrome.NavItem> kinds,
            List<Chrome.NavItem> entities,
            boolean perEntity,
            List<Facet> facets,
            List<Highlight> highlights,
            String clearHref,
            boolean filtered,
            boolean highlighting,
            String clearHighlightHref,
            /** Inline SVG. Generated from our own data by PlantUML, never user-submitted HTML. */
            String svg,
            /** The PlantUML behind it: an export, and the thing to paste into a bug report. */
            String source,
            String svgHref,
            String pumlHref,
            boolean empty,
            boolean failed,
            String message) {

        public boolean hasDiagram() {
            return !empty && !failed;
        }

        public boolean hasEntities() {
            return perEntity && !entities.isEmpty();
        }
    }

    /** A system to colour by, with its transfer modes as sub-choices. */
    public record Highlight(Ref system, boolean selected, String href, List<Chrome.NavItem> modes) {
        public boolean hasModes() {
            return !modes.isEmpty();
        }
    }

    public static Page build(
            AppModel model,
            Diagrams diagrams,
            DiagramKind kind,
            String entity,
            CatalogFilter filter,
            String lang,
            String highlightSystem,
            String highlightMode) {

        var resolved = model.resolveLang(lang);
        var t = Messages.forLang(resolved);
        var roots = model.index().roots();
        var chosen = kind.isPerEntity() ? firstPresent(entity, roots) : null;

        var spec = new DiagramSpec(kind, chosen, filter, resolved, highlightSystem, highlightMode);

        var empty = diagrams.isEmpty(spec);
        var failed = false;
        var svg = "";
        var source = "";
        var message = "";

        if (empty) {
            message = t.get("nothingToDraw");
        } else {
            try {
                source = diagrams.source(spec);
                svg = diagrams.svg(spec);
            } catch (PlantUml.RenderException failure) {
                // Never show the reader a picture of an apology; say what happened and log
                // the source. This is the failure mode 1.x shipped silently.
                failed = true;
                message = t.get("diagramFailed");
                System.err.printf("diagram %s/%s failed: %s%n--- source ---%n%s%n",
                        kind.id(), chosen, failure.getMessage(), failure.source());
            }
        }

        var content = new Content(
                kinds(model, kind, chosen, filter, resolved, highlightSystem, highlightMode),
                entities(model, kind, chosen, filter, resolved, highlightSystem, highlightMode, roots),
                kind.isPerEntity(),
                Facets.build(model, filter, resolved, f -> Links.diagram(
                        "/diagrams", kind.id(), chosen, f, resolved, highlightSystem, highlightMode)),
                highlights(model, kind, chosen, filter, resolved, highlightSystem, highlightMode),
                Links.diagram("/diagrams", kind.id(), chosen, CatalogFilter.NONE, resolved,
                        highlightSystem, highlightMode),
                !filter.isEmpty(),
                highlightSystem != null,
                Links.diagram("/diagrams", kind.id(), chosen, filter, resolved, null, null),
                svg,
                source,
                Links.diagram("/diagram.svg", kind.id(), chosen, filter, resolved, highlightSystem, highlightMode),
                Links.diagram("/diagram.puml", kind.id(), chosen, filter, resolved, highlightSystem, highlightMode),
                empty,
                failed,
                message);

        var title = t.get("diagrams") + " - " + model.text(model.domain().label(), resolved, model.domain().id());
        return new Page("diagram", title, Chrome.of(model, resolved, "diagrams"), content);
    }

    private static List<Chrome.NavItem> kinds(
            AppModel model, DiagramKind current, String entity, CatalogFilter filter,
            String lang, String hs, String hm) {

        var t = Messages.forLang(lang);
        var items = new ArrayList<Chrome.NavItem>();
        for (var kind : DiagramKind.values()) {
            items.add(new Chrome.NavItem(
                    kind.id(),
                    t.getOrDefault("diagram." + kind.id(), kind.id()),
                    Links.diagram("/diagrams", kind.id(), entity, filter, lang, hs, hm),
                    kind == current));
        }
        return items;
    }

    private static List<Chrome.NavItem> entities(
            AppModel model, DiagramKind kind, String current, CatalogFilter filter,
            String lang, String hs, String hm, List<String> roots) {

        if (!kind.isPerEntity()) {
            return List.of();
        }
        return roots.stream()
                .map(id -> new Chrome.NavItem(
                        id,
                        model.entity(id, lang).label(),
                        Links.diagram("/diagrams", kind.id(), id, filter, lang, hs, hm),
                        id.equals(current)))
                .toList();
    }

    private static List<Highlight> highlights(
            AppModel model, DiagramKind kind, String entity, CatalogFilter filter,
            String lang, String hs, String hm) {

        var out = new ArrayList<Highlight>();
        for (var system : model.domain().systems()) {
            var selected = system.id().equals(hs);

            var modes = model.domain().transferModes().stream()
                    .filter(mode -> system.defaultEdges().containsKey(mode.id()))
                    .map(mode -> new Chrome.NavItem(
                            mode.id(),
                            model.transferMode(mode.id(), lang).label(),
                            Links.diagram("/diagrams", kind.id(), entity, filter, lang, system.id(),
                                    selected && mode.id().equals(hm) ? null : mode.id()),
                            selected && mode.id().equals(hm)))
                    .toList();

            out.add(new Highlight(
                    model.system(system.id(), lang),
                    selected,
                    Links.diagram("/diagrams", kind.id(), entity, filter, lang,
                            selected && hm == null ? null : system.id(), null),
                    modes));
        }
        return out;
    }

    private static String firstPresent(String requested, List<String> roots) {
        if (requested != null && roots.contains(requested)) {
            return requested;
        }
        return roots.isEmpty() ? null : roots.get(0);
    }

    private DiagramView() {}
}
