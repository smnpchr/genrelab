package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.Domain;

/**
 * The vocabulary itself: which entities exist, which systems, which tags.
 *
 * <p>This view is the visible proof that the model is data. Everything on it comes from the
 * domain file, so a new concept appears here the moment it is declared.
 */
public final class DomainView {

    public record Content(
            Ref centralSystem,
            List<EntityNode> entities,
            List<SystemRow> systems,
            List<Counted> tags,
            List<Counted> transferModes,
            List<Counted> edgeTypes,
            List<Ref> docTypes,
            int itemCount) {}

    /** An entity and the entities nested under it. */
    public record EntityNode(Ref ref, int itemCount, String href, List<EntityNode> children) {
        public boolean hasChildren() {
            return !children.isEmpty();
        }
    }

    public record SystemRow(Ref ref, int inbound, int outbound, int itemCount, boolean central, String href) {}

    public record Counted(Ref ref, int count, String href) {
        public boolean hasHref() {
            return href != null;
        }
    }

    public static Page build(AppModel model, String lang) {
        var items = model.catalog().items();

        var roots = model.index().roots().stream()
                .map(id -> node(model, id, lang))
                .toList();

        var systems = model.domain().systems().stream()
                .map(def -> new SystemRow(
                        model.system(def.id(), lang),
                        countFlows(items, def.id(), model, org.genrelab.model.Direction.IN),
                        countFlows(items, def.id(), model, org.genrelab.model.Direction.OUT),
                        (int) items.stream()
                                .filter(i -> i.flows().stream().anyMatch(f -> f.system().equals(def.id())))
                                .count(),
                        def.id().equals(model.domain().centralSystem()),
                        Links.catalog(CatalogFilter.NONE.withSystem(def.id()), lang)))
                .toList();

        var tags = model.domain().tags().stream()
                .map(def -> new Counted(
                        model.tag(def.id(), lang),
                        (int) items.stream().filter(i -> i.tags().contains(def.id())).count(),
                        Links.catalog(CatalogFilter.NONE.toggleTag(def.id()), lang)))
                .toList();

        var modes = model.domain().transferModes().stream()
                .map(def -> new Counted(
                        model.transferMode(def.id(), lang),
                        (int) items.stream().filter(i -> i.flows().stream()
                                .anyMatch(f -> f.mode().equals(def.id()))).count(),
                        Links.catalog(CatalogFilter.NONE.withMode(def.id()), lang)))
                .toList();

        var edges = model.domain().edgeTypes().stream()
                .map(def -> new Counted(model.edgeType(def.id(), lang), countEdgeUses(model, def), null))
                .toList();

        var content = new Content(
                model.system(model.domain().centralSystem(), lang),
                roots,
                systems,
                tags,
                modes,
                edges,
                model.docTypesInOrder().stream().map(d -> model.docType(d.id(), lang)).toList(),
                items.size());

        var title = ("de".equals(model.resolveLang(lang)) ? "Modell" : "Model")
                + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("domain", title, Chrome.of(model, lang, "domain"), content);
    }

    private static EntityNode node(AppModel model, String id, String lang) {
        var children = new ArrayList<EntityNode>();
        for (var child : model.index().children().getOrDefault(id, List.of())) {
            children.add(node(model, child, lang));
        }
        var count = (int) model.catalog().items().stream().filter(i -> i.entities().contains(id)).count();
        return new EntityNode(
                model.entity(id, lang),
                count,
                Links.catalog(CatalogFilter.NONE.withEntity(id), lang),
                List.copyOf(children));
    }

    private static int countFlows(
            List<Catalog.Item> items, String systemId, AppModel model, org.genrelab.model.Direction direction) {
        return (int) items.stream()
                .flatMap(i -> i.flows().stream())
                .filter(f -> f.system().equals(systemId))
                .filter(f -> {
                    var mode = model.index().transferModes().get(f.mode());
                    return mode != null && mode.direction() == direction;
                })
                .count();
    }

    private static int countEdgeUses(AppModel model, Domain.EdgeTypeDef def) {
        return (int) model.catalog().items().stream()
                .flatMap(i -> i.flows().stream())
                .filter(f -> def.id().equals(org.genrelab.model.Flows.effectiveFrom(f, model.index()))
                        || def.id().equals(org.genrelab.model.Flows.effectiveTo(f, model.index())))
                .count();
    }

    private DomainView() {}
}
