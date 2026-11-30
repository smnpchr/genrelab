package org.genrelab.web;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.Flows;

/**
 * The browse view: filters down the left, matching attributes on the right, grouped by entity.
 *
 * <p>Grouped, not one alphabetical list, because the entity is the structural node of the
 * catalog and an attribute only means something inside one: "Datum" under Probe and "Datum"
 * under Diagnose are different questions. An earlier version showed the entity as one chip
 * among the tags on each row, which made the main structural relation look like a label. An
 * attribute declared on two entities is listed under both -- the repetition is cheaper than
 * hiding which entity it belongs to.
 */
public final class CatalogView {

    public record Content(
            /** Web view or diagram view of the Attributes tab; the diagrams keep the filter. */
            List<Chrome.NavItem> views,
            String query,
            List<Facet> facets,
            /** Every matching attribute once, alphabetically: the API's view, and the counts'. */
            List<Summary> items,
            /** The same attributes by entity, in the domain's tree order: the page's view. */
            List<Group> groups,
            int total,
            int shown,
            boolean filtered,
            String clearHref,
            Bulk bulk) {

        public boolean hasItems() {
            return !items.isEmpty();
        }
    }

    /**
     * The choices the bulk bar offers, and the current filter carried as hidden fields so the
     * POST can return to the same view.
     *
     * <p>Built from the domain like everything else: a new tag or system appears here the
     * moment it is declared.
     */
    public record Bulk(List<Ref> tags, List<Ref> modes, List<Ref> systems,
            List<Hidden> filter, int matching,
            /** Pre-filled with the count, because a template cannot interpolate. */
            String allMatchingLabel) {}

    /**
     * The attributes of one entity.
     *
     * @param path the entity's ancestors, root first, so "TNM" reads as "Diagnose › Tumor › TNM"
     */
    public record Group(Ref entity, List<Ref> path, List<Row> items) {
        public String anchor() {
            return "e-" + entity.id();
        }

        public int count() {
            return items.size();
        }

        public boolean hasPath() {
            return !path.isEmpty();
        }

        /** Nesting depth, for indenting the jump navigation like the tree it mirrors. */
        public int depth() {
            return path.size();
        }
    }

    /**
     * An attribute as listed under one entity.
     *
     * @param entityChips all of the attribute's entities, in its own order. The one this group is
     *     for has no link; the others link to where the attribute is listed again, so a repeated
     *     row reads as a repeat rather than a duplicate. Named apart from {@link Summary#entities}
     *     because a template inside the row would otherwise find that one first.
     */
    public record Row(Summary item, List<EntityChip> entityChips) {}

    /** One entity on a row: {@code current} when it is the group the row is shown in. */
    public record EntityChip(Ref entity, boolean current) {}

    /**
     * One system on one side of the fork, with how the value moves to or from it.
     *
     * @param via the interface kinds at that system's end, e.g. "HL7 v2", in the order the flows give them
     * @param origins origin modes that happen in that system, e.g. typed into the KIS
     * @param transfers false when the system only originates the value and no transfer from that
     *     system is documented, so its wire is drawn dashed. Rule C13 warns only when no
     *     inbound flow from any system covers the entity, since the value may arrive through
     *     another one.
     */
    public record Branch(Ref system, List<Ref> via, List<Ref> origins, boolean transfers) {
        public boolean hasVia() {
            return !via.isEmpty();
        }

        public boolean hasOrigins() {
            return !origins.isEmpty();
        }
    }

    /** A filter parameter carried through a form post. */
    public record Hidden(String name, String value) {}

    /** One row in the list: enough to recognise the attribute and see where it flows. */
    public record Summary(
            String id,
            String label,
            String href,
            String shortText,
            List<Ref> entities,
            List<Ref> tags,
            /**
             * Systems this attribute comes from, each a branch of the fork into the documented
             * system. An earlier version drew the flow as one line of chips, "A B → LIMS → C D",
             * which loses which interface goes where and reads as a sequence rather than a
             * fan-in and fan-out.
             */
            List<Branch> inbound,
            /** Systems it goes to: the fork out of the documented system. */
            List<Branch> outbound,
            /**
             * Transfer modes whose "other system" is the documented system itself -- manual
             * entry and derivation. Without this they rendered as
             * "Biobank-LIMS -> Biobank-LIMS", which reads as nonsense.
             */
            List<Ref> origins) {

        /** The source systems alone, without how. */
        public List<Ref> sources() {
            return inbound.stream().map(Branch::system).toList();
        }

        /** The target systems alone, without how. */
        public List<Ref> targets() {
            return outbound.stream().map(Branch::system).toList();
        }

        public boolean hasShortText() {
            return shortText != null && !shortText.isEmpty();
        }

        public boolean hasTags() {
            return !tags.isEmpty();
        }

        public boolean hasInbound() {
            return !inbound.isEmpty();
        }

        public boolean hasOutbound() {
            return !outbound.isEmpty();
        }

        public boolean hasOrigins() {
            return !origins.isEmpty();
        }

        /** Without one the fork would be the documented system alone, which says nothing. */
        public boolean hasFlow() {
            return hasInbound() || hasOutbound() || hasOrigins();
        }
    }

    public static Page build(AppModel model, CatalogFilter filter, String lang) {
        var matching = model.sorted(filter.apply(model.catalog()), lang);

        var summaries = matching.stream().map(item -> summarise(model, item, lang)).toList();

        var content = new Content(
                Chrome.views(Messages.forLang(model.resolveLang(lang)), Links.catalog(filter, lang),
                        toDiagrams(model, filter, lang).href(), false),
                filter.text() == null ? "" : filter.text(),
                Facets.build(model, filter, lang, f -> Links.catalog(f, lang)),
                summaries,
                groups(model, matching, summaries, filter, lang),
                model.catalog().items().size(),
                summaries.size(),
                !filter.isEmpty(),
                Links.catalog(CatalogFilter.NONE, lang),
                new Bulk(
                        model.domain().tags().stream().map(t -> model.tag(t.id(), lang)).toList(),
                        model.domain().transferModes().stream()
                                .map(m -> model.transferMode(m.id(), lang)).toList(),
                        model.domain().systems().stream().map(sy -> model.system(sy.id(), lang)).toList(),
                        hiddenFilter(filter, lang),
                        summaries.size(),
                        Messages.forLang(model.resolveLang(lang)).get("allMatching")
                                .replace("{n}", String.valueOf(summaries.size()))));

        return new Page("catalog", title(model, lang), Chrome.of(model, lang, "catalog"), content);
    }

    /**
     * The matching attributes under each entity, in the domain's tree order: a parent, then its
     * children, so the list reads like the model page. Entities with nothing matching are left
     * out. With an entity filter set, only that entity's group is shown -- otherwise an
     * attribute on two entities would drag the other one's heading into a filtered page.
     */
    private static List<Group> groups(
            AppModel model, List<Catalog.Item> matching, List<Summary> summaries,
            CatalogFilter filter, String lang) {
        var byEntity = new LinkedHashMap<String, List<Integer>>();
        for (var i = 0; i < matching.size(); i++) {
            for (var entity : matching.get(i).entities()) {
                byEntity.computeIfAbsent(entity, k -> new ArrayList<>()).add(i);
            }
        }
        var order = new ArrayList<String>();
        var paths = new LinkedHashMap<String, List<String>>();
        var seen = new HashSet<String>();
        for (var root : model.index().roots()) {
            walk(model, root, List.of(), order, paths, seen);
        }
        // An entity the domain does not declare fails validation, but should still be listed.
        byEntity.keySet().stream().filter(e -> !seen.contains(e)).forEach(order::add);

        Set<String> shown = filter.entity() == null
                ? byEntity.keySet()
                : Set.of(filter.entity());
        var groups = new ArrayList<Group>();
        for (var entity : order) {
            var indices = byEntity.get(entity);
            if (indices == null || !shown.contains(entity)) {
                continue;
            }
            var rows = indices.stream().map(i -> new Row(summaries.get(i),
                    matching.get(i).entities().stream()
                            .map(other -> new EntityChip(
                                    model.entity(other, lang).withHref(shown.contains(other)
                                            ? "#e-" + other
                                            : Links.catalog(CatalogFilter.NONE.withEntity(other), lang)),
                                    other.equals(entity)))
                            .toList()))
                    .toList();
            groups.add(new Group(
                    model.entity(entity, lang),
                    paths.getOrDefault(entity, List.of()).stream().map(a -> model.entity(a, lang)).toList(),
                    rows));
        }
        return List.copyOf(groups);
    }

    private static void walk(AppModel model, String entity, List<String> path,
            List<String> order, Map<String, List<String>> paths, Set<String> seen) {
        // An entity with two parents is listed once, under the first.
        if (!seen.add(entity)) {
            return;
        }
        order.add(entity);
        paths.put(entity, path);
        var below = new ArrayList<>(path);
        below.add(entity);
        for (var child : model.index().children().getOrDefault(entity, List.of())) {
            walk(model, child, List.copyOf(below), order, paths, seen);
        }
    }

    /**
     * The list's filter as the diagram page can show it. That page's sidebar offers the search
     * box and tags only, so those carry over as they are; the rest is translated into what the
     * diagrams do have, rather than narrowing every tree by a filter nothing on screen shows.
     * An entity becomes its root's tree, and a system (narrowed by its mode) becomes a system
     * marked on the trees.
     */
    static DiagramQuery toDiagrams(AppModel model, CatalogFilter filter, String lang) {
        var shown = new CatalogFilter(filter.text(), null, filter.tags(), null, null);
        var roots = filter.entity() == null ? List.<String>of() : DiagramView.roots(model, List.of(filter.entity()));
        var systems = filter.system() == null ? List.<String>of() : List.of(filter.system());
        var modes = filter.system() == null || filter.mode() == null ? List.<String>of() : List.of(filter.mode());
        return new DiagramQuery(org.genrelab.diagram.DiagramKind.WBS, roots, shown, systems, modes, lang);
    }

    private static Summary summarise(AppModel model, Catalog.Item item, String lang) {
        var inbound = new LinkedHashMap<String, BranchBuilder>();
        var outbound = new LinkedHashMap<String, BranchBuilder>();
        var origins = new ArrayList<Ref>();
        var central = model.domain().centralSystem();

        for (var flow : item.flows()) {
            var mode = model.index().transferModes().get(flow.mode());
            var origin = mode != null && mode.origin();

            // A flow whose counterpart is the documented system is not a transfer between two
            // systems: it is manual entry, or something computed in place.
            if (central.equals(flow.system())) {
                addOnce(origins, model.transferMode(flow.mode(), lang));
                continue;
            }

            // An origin elsewhere -- typed into the KIS -- is where the value comes from, so it
            // sits with the sources, inside that system's branch.
            // The same test rule C13 uses, so a branch drawn complete is one C13 accepts.
            var out = mode != null && !origin && !Flows.bringsIn(mode);
            var branch = (out ? outbound : inbound)
                    .computeIfAbsent(flow.system(), id -> new BranchBuilder(model.system(id, lang)));
            if (origin) {
                addOnce(branch.origins, model.transferMode(flow.mode(), lang));
            } else {
                branch.transfers = true;
                // The interface at the other system's end: how it leaves the KIS, how it
                // arrives at the DIZ.
                var edge = out ? Flows.effectiveTo(flow, model.index()) : Flows.effectiveFrom(flow, model.index());
                if (edge != null) {
                    addOnce(branch.via, model.edgeType(edge, lang));
                }
            }
        }

        return new Summary(
                item.id(),
                model.text(item.label(), lang, item.id()),
                Links.item(item.id(), lang),
                shortText(model, item, lang),
                item.entities().stream().map(e -> model.entity(e, lang)).toList(),
                item.tags().stream().map(t -> model.tag(t, lang)).toList(),
                inOrder(model, inbound),
                inOrder(model, outbound),
                List.copyOf(origins));
    }

    private static final class BranchBuilder {
        final Ref system;
        final List<Ref> via = new ArrayList<>();
        final List<Ref> origins = new ArrayList<>();
        boolean transfers;

        BranchBuilder(Ref system) {
            this.system = system;
        }
    }

    /** Branches in the domain's system order, so two rows with the same systems line up alike. */
    private static List<Branch> inOrder(AppModel model, Map<String, BranchBuilder> branches) {
        var out = new ArrayList<Branch>();
        for (var system : model.domain().systems()) {
            var b = branches.remove(system.id());
            if (b != null) {
                out.add(new Branch(b.system, List.copyOf(b.via), List.copyOf(b.origins), b.transfers));
            }
        }
        branches.values().forEach(b ->
                out.add(new Branch(b.system, List.copyOf(b.via), List.copyOf(b.origins), b.transfers)));
        return List.copyOf(out);
    }

    private static void addOnce(List<Ref> refs, Ref ref) {
        if (refs.stream().noneMatch(r -> r.id().equals(ref.id()))) {
            refs.add(ref);
        }
    }

    /**
     * The first documentation entry of the lowest-ordered doc type, in the requested language if
     * there is one. Which type counts as "short" is a domain decision (its {@code order}), not a
     * hardcoded DESC_SHORT as in 1.x.
     */
    private static String shortText(AppModel model, Catalog.Item item, String lang) {
        for (var docType : model.docTypesInOrder()) {
            var inLang = item.documentation().stream()
                    .filter(d -> d.type().equals(docType.id()) && d.lang().equals(lang))
                    .findFirst();
            if (inLang.isPresent()) {
                return inLang.get().value();
            }
            var any = item.documentation().stream().filter(d -> d.type().equals(docType.id())).findFirst();
            if (any.isPresent()) {
                return any.get().value();
            }
        }
        return null;
    }


    /**
     * The active filter as form fields. The bulk post needs it for two reasons: to send the
     * person back to the view they were looking at, and because "apply to everything matching
     * the filter" is resolved on the server rather than trusted from a checkbox list.
     */
    private static List<Hidden> hiddenFilter(CatalogFilter filter, String lang) {
        var fields = new ArrayList<Hidden>();
        if (filter.text() != null) {
            fields.add(new Hidden("q", filter.text()));
        }
        if (filter.entity() != null) {
            fields.add(new Hidden("entity", filter.entity()));
        }
        if (filter.system() != null) {
            fields.add(new Hidden("system", filter.system()));
        }
        if (filter.mode() != null) {
            fields.add(new Hidden("mode", filter.mode()));
        }
        filter.tags().stream().sorted().forEach(tag -> fields.add(new Hidden("tag", tag)));
        fields.add(new Hidden("lang", lang));
        return List.copyOf(fields);
    }

    private static String title(AppModel model, String lang) {
        return model.text(model.domain().label(), lang, model.domain().id());
    }

    private CatalogView() {}
}
