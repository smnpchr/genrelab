package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.genrelab.diagram.Colors;
import org.genrelab.diagram.DiagramKind;
import org.genrelab.diagram.DiagramSpec;
import org.genrelab.diagram.Diagrams;
import org.genrelab.diagram.PlantUml;
import org.genrelab.diagram.Theme;
import org.genrelab.model.Catalog;
import org.genrelab.model.Flows;

/**
 * The Attributes tab's diagram view; the list ({@link CatalogView}) is its web view and the
 * home page.
 *
 * <p>Every root entity's tree on one page, as 1.x's landing page had it, rather than one
 * entity per tab: comparing entities is most of what the picture is for. The reader can
 * narrow it to some roots, and pick any number of systems to mark -- each marked attribute
 * carries one coloured square per picked system it reaches.
 *
 * <p>The SVG is <strong>inlined</strong> into the page rather than referenced with
 * {@code <img src>}. That is what makes the links PlantUML puts in the diagram behave as
 * ordinary page links -- click an attribute in the picture and you land on its page -- and it
 * lets CSS size and theme the thing. 1.x wrote SVG files to disk and showed them as images,
 * so the diagram was a dead end: you could look at it and nothing else.
 *
 * <p>The data-flow diagram is not here: it answers a different question and has its own
 * page, {@link FlowView}.
 */
public final class DiagramView {

    /** The filters that apply here; systems are chosen by marking instead. */
    private static final Set<String> FACETS = Set.of("tag");

    public record Content(
            /** Web view or diagram view of the Attributes tab; the list keeps the filter. */
            List<Chrome.NavItem> views,
            List<Chrome.NavItem> kinds,
            /** Root entities to draw; none selected means all are drawn. */
            List<Chrome.NavItem> entities,
            String allEntitiesHref,
            boolean focused,
            List<SystemChoice> systems,
            /** Transfer modes narrowing the marked systems; offered once one is marked. */
            List<Chrome.NavItem> modes,
            boolean marking,
            String clearMarksHref,
            List<Facet> facets,
            /** The search box resubmits the whole state; these are its hidden fields. */
            List<Hidden> hidden,
            String query,
            String clearHref,
            boolean filtered,
            List<Section> sections,
            /** Whether each diagram also comes dark; the browser's setting picks, in CSS. */
            boolean dark,
            boolean empty,
            String message) {

        public boolean hasModes() {
            return marking && !modes.isEmpty();
        }
    }

    /** One root entity's diagram. */
    public record Section(
            String entity,
            String label,
            /** Inline SVG. Generated from our own data by PlantUML, never user-submitted HTML. */
            String svg,
            /** The same diagram dark; empty unless the server is set to draw both. */
            String darkSvg,
            /** The PlantUML behind it: an export, and the thing to paste into a bug report. */
            String source,
            String svgHref,
            String darkSvgHref,
            String pumlHref,
            boolean failed,
            String message) {

        public String anchor() {
            return "e-" + entity;
        }
    }

    public record Hidden(String name, String value) {}

    /**
     * The asked-for entities as the root entities that are drawn. A child entity -- an old
     * bookmark from when any entity could be the diagram -- means the tree it is in; an
     * unknown one is dropped. Kept as asked, either showed "nothing to draw" and every toggle
     * link carried the bad value on.
     */
    static List<String> roots(AppModel model, List<String> asked) {
        var out = new java.util.LinkedHashSet<String>();
        for (var id : asked) {
            var entity = model.index().entities().get(id);
            var seen = new java.util.HashSet<String>();
            // An entity with two parents follows the first; a cycle (a D-rule error) stops.
            while (entity != null && !entity.parents().isEmpty() && seen.add(entity.id())) {
                entity = model.index().entities().get(entity.parents().get(0));
            }
            if (entity != null) {
                out.add(entity.id());
            }
        }
        return List.copyOf(out);
    }

    public static Page build(AppModel model, Diagrams diagrams, DiagramQuery query, boolean dark) {
        var lang = model.resolveLang(query.lang());
        // Modes narrow the marked systems and are only shown once one is marked. A URL with
        // modes and no system -- hand-edited, or an old bookmark -- would narrow the counts
        // with no visible mode to explain it or untick, so they go, as toggleSystem drops them.
        var q = new DiagramQuery(query.kind(), roots(model, query.entities()), query.filter(),
                query.systems(), query.systems().isEmpty() ? List.of() : query.modes(), lang);
        var t = Messages.forLang(lang);
        var roots = model.index().roots();

        var sections = new ArrayList<Section>();
        for (var root : roots) {
            if (q.focused() && !q.entities().contains(root)) {
                continue;
            }
            var spec = new DiagramSpec(q.kind(), root, q.filter(), lang, q.systems(), q.modes());
            // An entity with nothing to show under this filter is left out, not drawn empty:
            // PlantUML treats an empty tree as an error, and a column of blank boxes says less
            // than their absence.
            if (diagrams.isEmpty(spec)) {
                continue;
            }
            sections.add(section(model, diagrams, spec, q, t, dark));
        }

        var content = new Content(
                Chrome.views(t, Links.catalog(q.filter(), lang), q.href(), true),
                kinds(q, t),
                roots.stream()
                        .map(id -> new Chrome.NavItem(
                                id, model.entity(id, lang).label(), q.toggleEntity(id).href(),
                                q.entities().contains(id)))
                        .toList(),
                q.allEntities().href(),
                q.focused(),
                systems(model, q, lang),
                model.domain().transferModes().stream()
                        .map(mode -> new Chrome.NavItem(
                                mode.id(),
                                model.transferMode(mode.id(), lang).label(),
                                q.toggleMode(mode.id()).href(),
                                q.modes().contains(mode.id())))
                        .toList(),
                !q.systems().isEmpty(),
                q.noSystems().href(),
                Facets.build(model, q.filter(), lang, f -> q.withFilter(f).href(), FACETS),
                hidden(q),
                q.filter().text() == null ? "" : q.filter().text(),
                q.withFilter(org.genrelab.model.CatalogFilter.NONE).href(),
                !q.filter().isEmpty(),
                sections,
                dark,
                sections.isEmpty(),
                sections.isEmpty() ? t.get("nothingToDraw") : "");

        var title = t.get("navAttributes") + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("diagram", title, Chrome.of(model, lang, "diagrams"), content);
    }

    private static Section section(
            AppModel model, Diagrams diagrams, DiagramSpec spec, DiagramQuery q, java.util.Map<String, String> t,
            boolean dark) {
        var label = model.entity(spec.entity(), spec.lang()).label();
        try {
            var svgHref = q.export("/diagram.svg", spec.entity());
            return new Section(spec.entity(), label, diagrams.svg(spec),
                    dark ? diagrams.svg(spec.withTheme(Theme.DARK)) : "", diagrams.source(spec),
                    svgHref, dark ? Links.dark(svgHref) : "", q.export("/diagram.puml", spec.entity()),
                    false, "");
        } catch (PlantUml.RenderException failure) {
            // Never show the reader a picture of an apology; say what happened and log the
            // source. This is the failure mode 1.x shipped silently. One entity failing does
            // not take the others down with it.
            System.err.printf("diagram %s/%s failed: %s%n--- source ---%n%s%n",
                    spec.kind().id(), spec.entity(), failure.getMessage(), failure.source());
            return new Section(spec.entity(), label, "", "", "", "", "", "", true, t.get("diagramFailed"));
        }
    }

    private static List<Chrome.NavItem> kinds(DiagramQuery q, java.util.Map<String, String> t) {
        var items = new ArrayList<Chrome.NavItem>();
        for (var kind : DiagramKind.values()) {
            if (kind.isPerEntity()) {
                items.add(new Chrome.NavItem(
                        kind.id(), t.getOrDefault("diagram." + kind.id(), kind.id()),
                        q.withKind(kind).href(), kind == q.kind()));
            }
        }
        return items;
    }

    /**
     * The systems the sidebar offers, each with how many attributes the diagrams on screen
     * mark for it.
     *
     * <p>Which systems are offered depends on the filter alone: ticking a mode or focusing an
     * entity should not make systems vanish from the list being picked from. The count follows
     * everything that narrows the picture -- the filter, the selected modes, and the focused
     * root entities -- so it is the number of attributes marked on screen. It once ignored the
     * focus, and showed 29 for the KIS beside a Person tree marking 9.
     */
    private static List<SystemChoice> systems(AppModel model, DiagramQuery q, String lang) {
        var filtered = q.filter().apply(model.catalog());
        var drawn = q.focused() ? inTrees(model, filtered, q.entities()) : filtered;
        return model.domain().systems().stream()
                .filter(system -> q.systems().contains(system.id())
                        || SystemChoice.count(filtered, system.id(), List.of()) > 0)
                .map(system -> new SystemChoice(
                        model.system(system.id(), lang),
                        Colors.marker(system.color()),
                        Colors.marker(system.color(), Theme.DARK),
                        SystemChoice.count(drawn, system.id(), q.modes()),
                        q.systems().contains(system.id()),
                        q.toggleSystem(system.id()).href(),
                        system.id().equals(model.domain().centralSystem())))
                .toList();
    }

    /**
     * The items as the given root entities' trees draw them: only the entities inside those
     * trees, and only the flows that apply to one of them. A flow scoped to an entity outside
     * the trees marks nothing there, so it must not count either.
     */
    static List<Catalog.Item> inTrees(AppModel model, List<Catalog.Item> items, List<String> roots) {
        var inside = new java.util.HashSet<String>();
        var pending = new java.util.ArrayDeque<>(roots);
        while (!pending.isEmpty()) {
            var entity = pending.pop();
            if (inside.add(entity)) {
                pending.addAll(model.index().children().getOrDefault(entity, List.of()));
            }
        }
        var out = new ArrayList<Catalog.Item>();
        for (var item : items) {
            var entities = item.entities().stream().filter(inside::contains).toList();
            if (entities.isEmpty()) {
                continue;
            }
            var flows = item.flows().stream()
                    .filter(flow -> entities.stream().anyMatch(e -> Flows.appliesTo(flow, item, e)))
                    .toList();
            out.add(new Catalog.Item(item.id(), item.label(), item.aliases(), entities, item.tags(),
                    item.documentation(), flows, item.meta()));
        }
        return List.copyOf(out);
    }

    /** The state the search box must carry, so searching does not reset everything else. */
    private static List<Hidden> hidden(DiagramQuery q) {
        var out = new ArrayList<Hidden>();
        out.add(new Hidden("kind", q.kind().id()));
        q.entities().forEach(id -> out.add(new Hidden("entity", id)));
        if (q.filter().entity() != null) {
            out.add(new Hidden("fentity", q.filter().entity()));
        }
        q.filter().tags().stream().sorted().forEach(tag -> out.add(new Hidden("tag", tag)));
        if (q.filter().system() != null) {
            out.add(new Hidden("system", q.filter().system()));
        }
        if (q.filter().mode() != null) {
            out.add(new Hidden("mode", q.filter().mode()));
        }
        q.systems().forEach(id -> out.add(new Hidden("sys", id)));
        q.modes().forEach(id -> out.add(new Hidden("tm", id)));
        out.add(new Hidden("lang", q.lang()));
        return out;
    }

    private DiagramView() {}
}
