package org.genrelab.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.Finding;
import org.genrelab.model.Flows;

/**
 * The edit form.
 *
 * <p>Plain HTML forms, no JavaScript. Documentation entries and flows are repeating groups,
 * which normally wants client-side row handling; instead each existing row has its own delete
 * button and there is one add form per section. That costs a round trip per row and buys a
 * page that works with nothing enabled, has no client state to desynchronise, and can be
 * tested end to end with an HTTP client.
 */
public final class EditView {

    public record Content(
            boolean creating,
            String id,
            List<Field> labels,
            String aliases,
            List<Choice> entities,
            List<Choice> tags,
            List<DocRow> documentation,
            List<FlowRow> flows,
            Options options,
            List<Entry> meta,
            String saveHref,
            String cancelHref,
            List<String> errors) {

        public boolean hasErrors() {
            return !errors.isEmpty();
        }

        public boolean hasMeta() {
            return !meta.isEmpty();
        }

        public boolean hasDocumentation() {
            return !documentation.isEmpty();
        }

        public boolean hasFlows() {
            return !flows.isEmpty();
        }

        public boolean existing() {
            return !creating;
        }
    }

    /** One translation of the label. */
    public record Field(String name, String lang, String value) {}

    /** A checkbox. */
    public record Choice(String value, String label, boolean checked) {}

    /** An option in a select. */
    public record Opt(String value, String label, boolean selected) {}

    public record Entry(String key, String value) {}

    public record DocRow(int index, String lang, String type, String typeLabel, String value, String entity) {
        public boolean hasEntity() {
            return entity != null && !entity.isEmpty();
        }
    }

    public record FlowRow(
            int index, String mode, String modeLabel, String system, String systemLabel,
            String color, String from, String to, String entities, boolean wildcard) {}

    /**
     * Everything the selects need, built from the domain so nothing is hardcoded. Each select
     * has its own list because each carries its own selection: the from and to selects offer
     * the same edge types but rarely have the same one chosen.
     */
    public record Options(
            List<Opt> languages,
            List<Opt> docTypes,
            List<Opt> entities,
            List<Opt> modes,
            List<Opt> systems,
            List<Opt> edgeTypesFrom,
            List<Opt> edgeTypesTo,
            /** Text typed into the add-documentation field and not yet added. */
            String docValue) {}

    /**
     * What the add rows held when the page was last submitted, so a rejected save or a click on
     * another row's button gives them back instead of blanking them.
     */
    public record Pending(Map<String, List<String>> fields) {
        public static final Pending NONE = new Pending(Map.of());

        public Pending {
            fields = fields == null ? Map.of() : fields;
        }

        String get(String name) {
            var values = fields.get(name);
            return values == null || values.isEmpty() ? null : values.get(0);
        }
    }

    public static Page build(AppModel model, Catalog.Item item, boolean creating, String lang,
            List<Finding> errors) {
        return build(model, item, creating, lang, errors, Pending.NONE);
    }

    public static Page build(AppModel model, Catalog.Item item, boolean creating, String lang,
            List<Finding> errors, Pending pending) {

        var resolved = model.resolveLang(lang);
        var t = Messages.forLang(resolved);

        var labels = model.domain().languages().stream()
                .map(code -> new Field("label." + code, code, nullToEmpty(item.label().get(code))))
                .toList();

        var entities = model.domain().entities().stream()
                .map(def -> new Choice(def.id(), model.entity(def.id(), resolved).label(),
                        item.entities().contains(def.id())))
                .toList();

        var tags = model.domain().tags().stream()
                .map(def -> new Choice(def.id(), model.tag(def.id(), resolved).label(),
                        item.tags().contains(def.id())))
                .toList();

        var docs = new ArrayList<DocRow>();
        for (var i = 0; i < item.documentation().size(); i++) {
            var doc = item.documentation().get(i);
            docs.add(new DocRow(i, doc.lang(), doc.type(), model.docType(doc.type(), resolved).label(),
                    doc.value(), doc.entity() == null ? "" : model.entity(doc.entity(), resolved).label()));
        }

        var flows = new ArrayList<FlowRow>();
        for (var i = 0; i < item.flows().size(); i++) {
            var flow = item.flows().get(i);
            var system = model.system(flow.system(), resolved);
            var resolvedEntities = Flows.resolvedEntities(flow, item).stream()
                    .map(e -> model.entity(e, resolved).label()).toList();
            flows.add(new FlowRow(
                    i,
                    flow.mode(), model.transferMode(flow.mode(), resolved).label(),
                    flow.system(), system.label(), system.color(),
                    labelOf(model.edgeType(Flows.effectiveFrom(flow, model.index()), resolved)),
                    labelOf(model.edgeType(Flows.effectiveTo(flow, model.index()), resolved)),
                    String.join(", ", resolvedEntities),
                    flow.entities().isEmpty()));
        }

        var options = new Options(
                model.domain().languages().stream()
                        .map(c -> new Opt(c, c, c.equals(pending.get("docLang")))).toList(),
                model.docTypesInOrder().stream()
                        .map(d -> new Opt(d.id(), model.docType(d.id(), resolved).label(),
                                d.id().equals(pending.get("docType")))).toList(),
                model.domain().entities().stream()
                        .map(d -> new Opt(d.id(), model.entity(d.id(), resolved).label(),
                                d.id().equals(pending.get("docEntity")))).toList(),
                model.domain().transferModes().stream()
                        .map(d -> new Opt(d.id(), model.transferMode(d.id(), resolved).label(),
                                d.id().equals(pending.get("flowMode")))).toList(),
                model.domain().systems().stream()
                        .map(d -> new Opt(d.id(), model.system(d.id(), resolved).label(),
                                d.id().equals(pending.get("flowSystem")))).toList(),
                edgeTypes(model, resolved, pending.get("flowFrom")),
                edgeTypes(model, resolved, pending.get("flowTo")),
                nullToEmpty(pending.get("docValue")));

        var content = new Content(
                creating,
                item.id(),
                labels,
                String.join(", ", item.aliases()),
                entities,
                tags,
                docs,
                flows,
                options,
                item.meta().entrySet().stream().map(e -> new Entry(e.getKey(), e.getValue())).toList(),
                creating ? "/items" : "/items/" + item.id(),
                creating ? Links.catalog(CatalogFilter.NONE, resolved) : Links.item(item.id(), resolved),
                errors.stream().map(f -> "[%s] %s: %s".formatted(f.code(), f.path(), f.message())).toList());

        var title = (creating ? t.get("newAttribute") : t.get("edit") + " " + item.id())
                + " - " + model.text(model.domain().label(), resolved, model.domain().id());
        return new Page("edit", title, Chrome.of(model, resolved, "catalog"), content);
    }

    private static List<Opt> edgeTypes(AppModel model, String lang, String selected) {
        return model.domain().edgeTypes().stream()
                .map(d -> new Opt(d.id(), model.edgeType(d.id(), lang).label(), d.id().equals(selected)))
                .toList();
    }

    private static String labelOf(Ref ref) {
        return ref == null ? "" : ref.label();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private EditView() {}
}
