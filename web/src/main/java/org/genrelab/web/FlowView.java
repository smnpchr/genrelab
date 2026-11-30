package org.genrelab.web;

import java.util.List;
import org.genrelab.diagram.DiagramKind;
import org.genrelab.diagram.DiagramSpec;
import org.genrelab.diagram.Diagrams;
import org.genrelab.diagram.PlantUml;
import org.genrelab.diagram.Theme;
import org.genrelab.model.CatalogFilter;

/**
 * The data-flow tab's diagram view: the documented system, the systems the reader ticked,
 * and which attributes move between them in which transfer mode. {@link FlowWebView} is the
 * same tab's web view, which has no size limit; this one draws a picture to export.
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
            /** Web view or diagram view of this tab. */
            List<Chrome.NavItem> views,
            List<SystemChoice> systems,
            List<Chrome.NavItem> modes,
            boolean chosen,
            String clearHref,
            /** Inline SVG. Generated from our own data by PlantUML, never user-submitted HTML. */
            String svg,
            /** Whether the diagram also comes dark; the browser's setting picks, in CSS. */
            boolean dark,
            String darkSvg,
            String source,
            String svgHref,
            String darkSvgHref,
            String pumlHref,
            boolean empty,
            boolean failed,
            String message) {

        public boolean hasDiagram() {
            return chosen && !empty && !failed;
        }
    }

    public static Page build(AppModel model, Diagrams diagrams, FlowQuery query, boolean dark) {
        var lang = model.resolveLang(query.lang());
        var q = new FlowQuery(query.systems(), query.modes(), true, lang);
        var t = Messages.forLang(lang);

        var svg = "";
        var darkSvg = "";
        var source = "";
        var empty = false;
        var failed = false;
        var message = "";
        if (q.systems().isEmpty()) {
            message = t.get("pickSystems");
        } else {
            var spec = new DiagramSpec(DiagramKind.FLOW, null, CatalogFilter.NONE, lang, q.systems(), q.modes());
            empty = diagrams.isEmpty(spec);
            if (empty) {
                message = t.get("nothingToDraw");
            } else {
                try {
                    source = diagrams.source(spec);
                    svg = diagrams.svg(spec);
                    darkSvg = dark ? diagrams.svg(spec.withTheme(Theme.DARK)) : "";
                } catch (PlantUml.RenderException failure) {
                    failed = true;
                    message = t.get("diagramFailed");
                    System.err.printf("flow diagram failed: %s%n--- source ---%n%s%n",
                            failure.getMessage(), failure.source());
                }
            }
        }

        var content = new Content(
                Chrome.views(t, q.asDiagram(false).href(), q.href(), true),
                systems(model, q, lang),
                modes(model, q, lang),
                !q.systems().isEmpty(),
                q.noSystems().href(),
                svg,
                dark,
                darkSvg,
                source,
                q.export("/diagram.svg"),
                dark ? Links.dark(q.export("/diagram.svg")) : "",
                q.export("/diagram.puml"),
                empty,
                failed,
                message);

        var title = t.get("navFlow") + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("flow", title, Chrome.of(model, lang, "flowDiagram"), content);
    }

    /**
     * The sidebar's systems, shared by both views of the tab. The documented system is listed
     * first, because it is the centre of the picture. Ticking it asks for what originates in
     * it -- manual input, derived values -- which is the one thing it cannot show through an
     * arrow.
     */
    static List<SystemChoice> systems(AppModel model, FlowQuery q, String lang) {
        var items = model.catalog().items();
        var central = model.domain().centralSystem();
        var ordered = new java.util.ArrayList<>(model.domain().systems());
        ordered.sort(java.util.Comparator.comparing(system -> !system.id().equals(central)));
        return ordered.stream()
                .map(system -> new SystemChoice(
                        model.system(system.id(), lang),
                        org.genrelab.diagram.Colors.marker(system.color()),
                        org.genrelab.diagram.Colors.marker(system.color(), Theme.DARK),
                        SystemChoice.count(items, system.id(), q.modes()),
                        q.systems().contains(system.id()),
                        q.toggleSystem(system.id()).href(),
                        system.id().equals(central)))
                .toList();
    }

    /** The sidebar's transfer modes, shared by both views of the tab. */
    static List<Chrome.NavItem> modes(AppModel model, FlowQuery q, String lang) {
        return model.domain().transferModes().stream()
                .map(mode -> new Chrome.NavItem(
                        mode.id(),
                        model.transferMode(mode.id(), lang).label(),
                        q.toggleMode(mode.id()).href(),
                        q.modes().contains(mode.id())))
                .toList();
    }

    private FlowView() {}
}
