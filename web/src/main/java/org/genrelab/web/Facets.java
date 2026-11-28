package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.genrelab.model.CatalogFilter;

/**
 * Building the filter sidebar.
 *
 * <p>Shared by the list and the diagram page, and given a link builder rather than hardcoding
 * one, so both show the same facets with the same counts and clicking one keeps you where you
 * are. The counts come from applying the real {@link CatalogFilter}, which is the same object
 * the diagram generators filter with -- a facet saying twelve and a picture drawing nine is
 * the class of bug this removes.
 */
final class Facets {

    static List<Facet> build(
            AppModel model, CatalogFilter filter, String lang, Function<CatalogFilter, String> href) {
        return build(model, filter, lang, href, Set.of("entity", "tag", "system", "mode"));
    }

    /**
     * Only the facets named in {@code keys}. A page offers the filters that apply to what it
     * shows: the attribute diagrams mark systems with a control of their own, so a system
     * facet beside it would be a second, different way of saying the same thing.
     */
    static List<Facet> build(
            AppModel model, CatalogFilter filter, String lang, Function<CatalogFilter, String> href,
            Set<String> keys) {

        var items = model.catalog().items();
        var facets = new ArrayList<Facet>();
        var t = Messages.forLang(model.resolveLang(lang));

        facets.add(facet("entity", t.get("entitiesHeading"),
                model.domain().entities().stream()
                        .map(def -> option(
                                model.entity(def.id(), lang),
                                (int) items.stream().filter(i -> i.entities().contains(def.id())).count(),
                                def.id().equals(filter.entity()),
                                href.apply(filter.withEntity(
                                        def.id().equals(filter.entity()) ? null : def.id()))))
                        .toList()));

        facets.add(facet("tag", t.get("tagsHeading"),
                model.domain().tags().stream()
                        .map(def -> option(
                                model.tag(def.id(), lang),
                                (int) items.stream().filter(i -> i.tags().contains(def.id())).count(),
                                filter.tags().contains(def.id()),
                                href.apply(filter.toggleTag(def.id()))))
                        .toList()));

        facets.add(facet("system", t.get("systemsHeading"),
                model.domain().systems().stream()
                        .map(def -> option(
                                model.system(def.id(), lang),
                                (int) items.stream().filter(i -> i.flows().stream()
                                        .anyMatch(f -> f.system().equals(def.id()))).count(),
                                def.id().equals(filter.system()),
                                href.apply(filter.withSystem(
                                        def.id().equals(filter.system()) ? null : def.id()))))
                        .toList()));

        facets.add(facet("mode", t.get("transferModesHeading"),
                model.domain().transferModes().stream()
                        .map(def -> option(
                                model.transferMode(def.id(), lang),
                                (int) items.stream().filter(i -> i.flows().stream()
                                        .anyMatch(f -> f.mode().equals(def.id()))).count(),
                                def.id().equals(filter.mode()),
                                href.apply(filter.withMode(
                                        def.id().equals(filter.mode()) ? null : def.id()))))
                        .toList()));

        return facets.stream().filter(f -> keys.contains(f.key())).filter(Facet::hasOptions).toList();
    }

    private static Facet facet(String key, String label, List<Facet.Option> options) {
        return new Facet(key, label, options.stream().filter(o -> o.count() > 0).toList());
    }

    private static Facet.Option option(Ref ref, int count, boolean selected, String href) {
        return new Facet.Option(ref, count, selected, href);
    }

    private Facets() {}
}
