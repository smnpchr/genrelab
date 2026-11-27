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
            String clearHref) {

        public boolean hasItems() {
            return !items.isEmpty();
        }
    }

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
                facets(model, filter, lang),
                summaries,
                model.catalog().items().size(),
                summaries.size(),
                !filter.isEmpty(),
                Links.catalog(CatalogFilter.NONE, lang));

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

    private static List<Facet> facets(AppModel model, CatalogFilter filter, String lang) {
        var facets = new ArrayList<Facet>();
        var all = model.catalog().items();

        facets.add(new Facet("entity", label(model, "Entität", "Entity", lang),
                model.domain().entities().stream()
                        .map(def -> option(
                                model.entity(def.id(), lang),
                                (int) all.stream().filter(i -> i.entities().contains(def.id())).count(),
                                def.id().equals(filter.entity()),
                                Links.catalog(
                                        filter.withEntity(def.id().equals(filter.entity()) ? null : def.id()),
                                        lang)))
                        .filter(o -> o.count() > 0)
                        .toList()));

        facets.add(new Facet("tag", label(model, "Tag", "Tag", lang),
                model.domain().tags().stream()
                        .map(def -> option(
                                model.tag(def.id(), lang),
                                (int) all.stream().filter(i -> i.tags().contains(def.id())).count(),
                                filter.tags().contains(def.id()),
                                Links.catalog(filter.toggleTag(def.id()), lang)))
                        .filter(o -> o.count() > 0)
                        .toList()));

        facets.add(new Facet("system", label(model, "System", "System", lang),
                model.domain().systems().stream()
                        .map(def -> option(
                                model.system(def.id(), lang),
                                (int) all.stream()
                                        .filter(i -> i.flows().stream().anyMatch(f -> f.system().equals(def.id())))
                                        .count(),
                                def.id().equals(filter.system()),
                                Links.catalog(
                                        filter.withSystem(def.id().equals(filter.system()) ? null : def.id()),
                                        lang)))
                        .filter(o -> o.count() > 0)
                        .toList()));

        facets.add(new Facet("mode", label(model, "Transfer", "Transfer", lang),
                model.domain().transferModes().stream()
                        .map(def -> option(
                                model.transferMode(def.id(), lang),
                                (int) all.stream()
                                        .filter(i -> i.flows().stream().anyMatch(f -> f.mode().equals(def.id())))
                                        .count(),
                                def.id().equals(filter.mode()),
                                Links.catalog(
                                        filter.withMode(def.id().equals(filter.mode()) ? null : def.id()),
                                        lang)))
                        .filter(o -> o.count() > 0)
                        .toList()));

        return facets.stream().filter(Facet::hasOptions).toList();
    }

    private static Facet.Option option(Ref ref, int count, boolean selected, String href) {
        return new Facet.Option(ref, count, selected, href);
    }

    /**
     * UI chrome wording. Kept to the two languages the fixtures declare; a domain with more
     * would need a message bundle, which is noted in docs/ARCHITECTURE.md as outstanding.
     */
    private static String label(AppModel model, String de, String en, String lang) {
        return "de".equals(model.resolveLang(lang)) ? de : en;
    }

    private static String title(AppModel model, String lang) {
        return model.text(model.domain().label(), lang, model.domain().id());
    }

    private CatalogView() {}
}
