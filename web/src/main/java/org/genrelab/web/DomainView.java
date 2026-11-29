package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.Domain;
import org.genrelab.model.DomainEdit.Kind;

/**
 * The vocabulary itself: which entities exist, which systems, which tags.
 *
 * <p>This view is the visible proof that the model is data. Everything on it comes from the
 * domain file, so a new concept appears here the moment it is declared.
 *
 * <p>It is also where the vocabulary is edited, on a writable server: each definition links
 * to its form, each section to a form for a new one. Each definition's note -- the
 * maintainer's reasoning -- is shown under it, because this is where someone wondering why a
 * mode exists will look.
 */
public final class DomainView {

    public record Content(
            Ref centralSystem,
            /** The maintainer's note on the domain as a whole; null for none. */
            String note,
            /** The form for the domain's own fields. */
            String editHref,
            /** The form for a new definition, by kind key ({@code systems}). */
            Map<String, String> newHrefs,
            List<EntityNode> entities,
            List<SystemRow> systems,
            List<Counted> tags,
            List<Counted> transferModes,
            List<Counted> edgeTypes,
            List<Counted> docTypes,
            int itemCount) {}

    /** An entity and the entities nested under it. */
    public record EntityNode(Ref ref, int itemCount, String href, String note, String editHref,
            List<EntityNode> children) {
        public boolean hasChildren() {
            return !children.isEmpty();
        }
    }

    public record SystemRow(Ref ref, int inbound, int outbound, int itemCount, boolean central, String href,
            String note, String editHref) {}

    public record Counted(Ref ref, int count, String href, String note, String editHref) {
        public boolean hasHref() {
            return href != null;
        }
    }

    /** The page as a read-only server shows it: no edit links, in the HTML or the JSON. */
    public static Page build(AppModel model, String lang) {
        return build(model, lang, false);
    }

    /** @param writable whether this server edits; links to forms it would refuse are left out */
    public static Page build(AppModel model, String lang, boolean writable) {
        var items = model.catalog().items();

        var roots = model.index().roots().stream()
                .map(id -> node(model, id, lang, writable))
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
                        Links.catalog(CatalogFilter.NONE.withSystem(def.id()), lang),
                        def.note(),
                        edit(writable, Kind.SYSTEMS, def.id(), lang)))
                .toList();

        var tags = model.domain().tags().stream()
                .map(def -> new Counted(
                        model.tag(def.id(), lang),
                        (int) items.stream().filter(i -> i.tags().contains(def.id())).count(),
                        Links.catalog(CatalogFilter.NONE.toggleTag(def.id()), lang),
                        def.note(),
                        edit(writable, Kind.TAGS, def.id(), lang)))
                .toList();

        var modes = model.domain().transferModes().stream()
                .map(def -> new Counted(
                        model.transferMode(def.id(), lang),
                        (int) items.stream().filter(i -> i.flows().stream()
                                .anyMatch(f -> f.mode().equals(def.id()))).count(),
                        Links.catalog(CatalogFilter.NONE.withMode(def.id()), lang),
                        def.note(),
                        edit(writable, Kind.TRANSFER_MODES, def.id(), lang)))
                .toList();

        var edges = model.domain().edgeTypes().stream()
                .map(def -> new Counted(model.edgeType(def.id(), lang), countEdgeUses(model, def), null,
                        def.note(), edit(writable, Kind.EDGE_TYPES, def.id(), lang)))
                .toList();

        var newHrefs = new java.util.LinkedHashMap<String, String>();
        for (var kind : Kind.values()) {
            if (writable) {
                newHrefs.put(kind.key(), Links.domainNew(kind, lang));
            }
        }

        var content = new Content(
                model.system(model.domain().centralSystem(), lang),
                model.domain().note(),
                writable ? Links.domainHeaderEdit(lang) : null,
                newHrefs,
                roots,
                systems,
                tags,
                modes,
                edges,
                model.docTypesInOrder().stream()
                        .map(d -> new Counted(model.docType(d.id(), lang),
                                (int) items.stream().flatMap(i -> i.documentation().stream())
                                        .filter(doc -> d.id().equals(doc.type())).count(),
                                null, d.note(), edit(writable, Kind.DOC_TYPES, d.id(), lang)))
                        .toList(),
                items.size());

        var title = ("de".equals(model.resolveLang(lang)) ? "Modell" : "Model")
                + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("domain", title, Chrome.of(model, lang, "domain"), content);
    }

    private static EntityNode node(AppModel model, String id, String lang, boolean writable) {
        var children = new ArrayList<EntityNode>();
        for (var child : model.index().children().getOrDefault(id, List.of())) {
            children.add(node(model, child, lang, writable));
        }
        var count = (int) model.catalog().items().stream().filter(i -> i.entities().contains(id)).count();
        var def = model.index().entities().get(id);
        return new EntityNode(
                model.entity(id, lang),
                count,
                Links.catalog(CatalogFilter.NONE.withEntity(id), lang),
                def == null ? null : def.note(),
                edit(writable, Kind.ENTITIES, id, lang),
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

    private static String edit(boolean writable, Kind kind, String id, String lang) {
        return writable ? Links.domainEdit(kind, id, lang) : null;
    }

    private DomainView() {}
}
