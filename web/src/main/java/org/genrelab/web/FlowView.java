package org.genrelab.web;

import java.util.List;
import org.genrelab.diagram.DiagramKind;
import org.genrelab.diagram.DiagramSpec;
import org.genrelab.diagram.Diagrams;
import org.genrelab.diagram.PlantUml;
import org.genrelab.model.CatalogFilter;

/**
 * The data-flow page: the documented system, the systems the reader ticked, and which
 * attributes move between them in which transfer mode.
 *
 * <p>A page of its own, as 1.x's {@code DataNodeServlet} was. The first rewrite folded it
 * into the attribute diagrams as a fourth "kind" beside the structure, mind map and JSON
 * views, which are three ways of drawing one entity's attributes. This one is about systems,
 * so it shared none of that page's controls, and ignored the one it looked like it used.
 *
 * <p>Nothing is drawn until at least one system is ticked. All of them at once is the
 * diagram the first version showed by default, and it is too dense to read at any size.
 */
public final class FlowView {

    public record Content(
            List<SystemChoice> systems,
            List<Chrome.NavItem> modes,
            boolean chosen,
            String clearHref,
            /** Inline SVG. Generated from our own data by PlantUML, never user-submitted HTML. */
            String svg,
            String source,
            String svgHref,
            String pumlHref,
            boolean empty,
            boolean failed,
            String message) {

        public boolean hasDiagram() {
            return chosen && !empty && !failed;
        }
    }

    public static Page build(AppModel model, Diagrams diagrams, FlowQuery query) {
        var lang = model.resolveLang(query.lang());
        var q = new FlowQuery(query.systems(), query.mode(), lang);
        var t = Messages.forLang(lang);
        var central = model.domain().centralSystem();

        var svg = "";
        var source = "";
        var empty = false;
        var failed = false;
        var message = "";
        if (q.systems().isEmpty()) {
            message = t.get("pickSystems");
        } else {
            var spec = new DiagramSpec(DiagramKind.FLOW, null, CatalogFilter.NONE, lang, q.systems(), q.mode());
            empty = diagrams.isEmpty(spec);
            if (empty) {
                message = t.get("nothingToDraw");
            } else {
                try {
                    source = diagrams.source(spec);
                    svg = diagrams.svg(spec);
                } catch (PlantUml.RenderException failure) {
                    failed = true;
                    message = t.get("diagramFailed");
                    System.err.printf("flow diagram failed: %s%n--- source ---%n%s%n",
                            failure.getMessage(), failure.source());
                }
            }
        }

        var items = model.catalog().items();
        // The documented system is always drawn. Ticking it as well asks for what originates
        // in it -- manual input, derived values -- which is the one thing it cannot show
        // through an arrow; listed first, because it is the centre of the picture.
        var ordered = new java.util.ArrayList<>(model.domain().systems());
        ordered.sort(java.util.Comparator.comparing(system -> !system.id().equals(central)));
        var systems = ordered.stream()
                .map(system -> new SystemChoice(
                        model.system(system.id(), lang),
                        system.color(),
                        (int) items.stream()
                                .filter(i -> i.flows().stream().anyMatch(f -> f.system().equals(system.id())
                                        && (q.mode() == null || f.mode().equals(q.mode()))))
                                .count(),
                        q.systems().contains(system.id()),
                        q.toggleSystem(system.id()).href(),
                        system.id().equals(central)))
                .toList();

        var modes = model.domain().transferModes().stream()
                .map(mode -> new Chrome.NavItem(
                        mode.id(),
                        model.transferMode(mode.id(), lang).label(),
                        q.withMode(mode.id().equals(q.mode()) ? null : mode.id()).href(),
                        mode.id().equals(q.mode())))
                .toList();

        var content = new Content(
                systems,
                modes,
                !q.systems().isEmpty(),
                FlowQuery.initial(lang).withMode(q.mode()).href(),
                svg,
                source,
                q.export("/diagram.svg"),
                q.export("/diagram.puml"),
                empty,
                failed,
                message);

        var title = t.get("navFlow") + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("flow", title, Chrome.of(model, lang, "flow"), content);
    }

    private FlowView() {}
}
