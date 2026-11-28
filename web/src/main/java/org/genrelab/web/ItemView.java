package org.genrelab.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.Direction;
import org.genrelab.model.Flows;

/** One attribute in full: what it means, how it is coded, and where it moves. */
public final class ItemView {

    public record Content(
            String id,
            String label,
            List<String> aliases,
            /** Pre-joined for display; the list stays for JSON consumers. */
            String aliasText,
            List<Ref> entities,
            List<Ref> tags,
            List<DocGroup> documentation,
            List<FlowRow> flows,
            List<Entry> meta,
            String editHref) {

        public boolean hasAliases() {
            return !aliases.isEmpty();
        }

        public boolean hasTags() {
            return !tags.isEmpty();
        }

        public boolean hasDocumentation() {
            return !documentation.isEmpty();
        }

        public boolean hasFlows() {
            return !flows.isEmpty();
        }

        public boolean hasMeta() {
            return !meta.isEmpty();
        }
    }

    public record Entry(String key, String value) {}

    /** Documentation grouped by type, in the domain's declared order. */
    public record DocGroup(Ref type, List<Line> entries) {
        public record Line(String lang, String value, Ref entity, List<Ref> tags) {
            public boolean hasEntity() {
                return entity != null;
            }

            public boolean hasTags() {
                return !tags.isEmpty();
            }
        }
    }

    /**
     * One flow, with the edge types already resolved against the system's defaults -- the
     * reader should see what actually applies, not have to know the fallback rule.
     */
    public record FlowRow(
            Ref mode,
            String direction,
            String arrow,
            Ref system,
            Ref from,
            Ref to,
            /** The entities this flow really renders for, wildcard resolved. */
            List<Ref> entities,
            boolean wildcard) {

        public boolean hasFrom() {
            return from != null;
        }

        public boolean hasTo() {
            return to != null;
        }
    }

    public static Page build(AppModel model, Catalog.Item item, String lang) {
        var content = new Content(
                item.id(),
                model.text(item.label(), lang, item.id()),
                item.aliases(),
                String.join(", ", item.aliases()),
                item.entities().stream().map(e -> entity(model, e, lang)).toList(),
                item.tags().stream()
                        .map(t -> model.tag(t, lang).withHref(Links.catalog(CatalogFilter.NONE.toggleTag(t), lang)))
                        .toList(),
                documentation(model, item, lang),
                flows(model, item, lang),
                item.meta().entrySet().stream().map(e -> new Entry(e.getKey(), e.getValue())).toList(),
                Links.edit(item.id(), lang));

        var title = content.label() + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("item", title, Chrome.of(model, lang, "catalog"), content);
    }

    /**
     * An entity chip that leads to every attribute of that entity. Chips used to be plain
     * text, so the page was a dead end: seeing "Bioprobe" on one attribute did not get you
     * to the others.
     */
    private static Ref entity(AppModel model, String id, String lang) {
        return model.entity(id, lang).withHref(Links.catalog(CatalogFilter.NONE.withEntity(id), lang));
    }

    private static List<DocGroup> documentation(AppModel model, Catalog.Item item, String lang) {
        var groups = new ArrayList<DocGroup>();
        for (var docType : model.docTypesInOrder()) {
            var lines = item.documentation().stream()
                    .filter(doc -> doc.type().equals(docType.id()))
                    // Requested language first, then the rest, so a reader sees their language
                    // at the top but is never left with a blank section.
                    .sorted(java.util.Comparator.comparing((Catalog.DocEntry d) -> d.lang().equals(lang) ? 0 : 1)
                            .thenComparing(Catalog.DocEntry::lang))
                    .map(doc -> new DocGroup.Line(
                            doc.lang(),
                            doc.value(),
                            doc.entity() == null ? null : model.entity(doc.entity(), lang),
                            doc.tags().stream().map(t -> model.tag(t, lang)).toList()))
                    .toList();
            if (!lines.isEmpty()) {
                groups.add(new DocGroup(model.docType(docType.id(), lang), lines));
            }
        }
        return groups;
    }

    private static List<FlowRow> flows(AppModel model, Catalog.Item item, String lang) {
        var rows = new ArrayList<FlowRow>();
        for (var flow : item.flows()) {
            var modeDef = model.index().transferModes().get(flow.mode());
            var direction = modeDef == null ? Direction.NONE : modeDef.direction();
            // An origin does not move anywhere, so it gets no arrow: a dot for "starts here".
            var origin = modeDef != null && modeDef.origin();

            rows.add(new FlowRow(
                    model.transferMode(flow.mode(), lang),
                    origin ? "origin" : direction.name().toLowerCase(java.util.Locale.ROOT),
                    origin ? "●" : switch (direction) {
                        case IN -> "←";
                        case OUT -> "→";
                        case NONE -> "·";
                    },
                    model.system(flow.system(), lang)
                            .withHref(Links.catalog(CatalogFilter.NONE.withSystem(flow.system()), lang)),
                    model.edgeType(Flows.effectiveFrom(flow, model.index()), lang),
                    model.edgeType(Flows.effectiveTo(flow, model.index()), lang),
                    Flows.resolvedEntities(flow, item).stream().map(e -> entity(model, e, lang)).toList(),
                    flow.entities().isEmpty()));
        }
        // Read in the order a value lives: where it starts, how it arrives, where it goes.
        var order = List.of("origin", "in", "none", "out");
        rows.sort(java.util.Comparator.<FlowRow>comparingInt(r -> order.indexOf(r.direction()))
                .thenComparing(r -> r.system().label()));
        return List.copyOf(rows);
    }

    /** Ordered map helper kept for JSON stability. */
    static Map<String, String> ordered(Map<String, String> source) {
        return new LinkedHashMap<>(source);
    }

    private ItemView() {}
}
