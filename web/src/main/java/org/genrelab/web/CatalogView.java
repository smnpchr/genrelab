package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.Direction;

/** The browse view: filters down the left, matching attributes on the right. */
public final class CatalogView {

    public record Content(
            String query,
            List<Facet> facets,
            List<Summary> items,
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
            /** Systems this attribute comes from. */
            List<Ref> sources,
            /** Systems it goes to. */
            List<Ref> targets,
            /**
             * Transfer modes whose "other system" is the documented system itself -- manual
             * entry and derivation. Without this they rendered as
             * "Biobank-LIMS -> Biobank-LIMS", which reads as nonsense.
             */
            List<Ref> origins) {

        public boolean hasShortText() {
            return shortText != null && !shortText.isEmpty();
        }

        public boolean hasSources() {
            return !sources.isEmpty();
        }

        public boolean hasTargets() {
            return !targets.isEmpty();
        }

        public boolean hasOrigins() {
            return !origins.isEmpty();
        }
    }

    public static Page build(AppModel model, CatalogFilter filter, String lang) {
        var matching = model.sorted(filter.apply(model.catalog()), lang);

        var summaries = matching.stream().map(item -> summarise(model, item, lang)).toList();

        var content = new Content(
                filter.text() == null ? "" : filter.text(),
                Facets.build(model, filter, lang, f -> Links.catalog(f, lang)),
                summaries,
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

    private static Summary summarise(AppModel model, Catalog.Item item, String lang) {
        var sources = new ArrayList<Ref>();
        var targets = new ArrayList<Ref>();
        var origins = new ArrayList<Ref>();
        var central = model.domain().centralSystem();

        for (var flow : item.flows()) {
            var mode = model.index().transferModes().get(flow.mode());

            // A flow whose counterpart is the documented system is not a transfer between two
            // systems: it is manual entry, or something computed in place.
            if (central.equals(flow.system())) {
                var modeRef = model.transferMode(flow.mode(), lang);
                if (origins.stream().noneMatch(r -> r.id().equals(modeRef.id()))) {
                    origins.add(modeRef);
                }
                continue;
            }

            var system = model.system(flow.system(), lang);
            var into = mode != null && mode.direction() == Direction.OUT ? targets : sources;
            if (into.stream().noneMatch(r -> r.id().equals(system.id()))) {
                into.add(system);
            }
        }

        return new Summary(
                item.id(),
                model.text(item.label(), lang, item.id()),
                Links.item(item.id(), lang),
                shortText(model, item, lang),
                item.entities().stream().map(e -> model.entity(e, lang)).toList(),
                item.tags().stream().map(t -> model.tag(t, lang)).toList(),
                List.copyOf(sources),
                List.copyOf(targets),
                List.copyOf(origins));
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
