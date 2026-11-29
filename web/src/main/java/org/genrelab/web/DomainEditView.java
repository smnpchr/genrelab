package org.genrelab.web;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.genrelab.model.Direction;
import org.genrelab.model.Domain;
import org.genrelab.model.DomainEdit;
import org.genrelab.model.DomainEdit.Kind;
import org.genrelab.model.Finding;
import org.genrelab.model.Localized;

/**
 * The form for one definition in the domain -- an entity, a system, a tag -- or for the
 * domain's own fields.
 *
 * <p>Each kind has its own fields, but the form is a list of typed fields, not a template per
 * kind: the template draws a text box, a choice, a set of checkboxes, and does not know what
 * a system is. Every definition converts to form values ({@link #values}) and back
 * ({@link #parse}), so a refused save is shown again with exactly what was typed.
 *
 * <p>The id is typed once, when a definition is created, and shown fixed afterwards: the
 * catalog refers to definitions by id.
 */
public final class DomainEditView {

    /** The form values: field name to values, a list for the multi-value fields. */
    public record Values(Map<String, List<String>> fields) {
        public Values {
            fields = fields == null ? Map.of() : fields;
        }

        String first(String name) {
            var values = fields.getOrDefault(name, List.of());
            return values.isEmpty() ? "" : values.get(0);
        }

        List<String> all(String name) {
            return fields.getOrDefault(name, List.of());
        }
    }

    public record Content(
            /** The kind's key ({@code systems}), or {@code domain} for the domain's own fields. */
            String kind,
            String heading,
            boolean creating,
            String id,
            String saveHref,
            String cancelHref,
            List<Field> fields,
            boolean deletable,
            List<FindingsView.Row> errors) {

        public boolean hasErrors() {
            return !errors.isEmpty();
        }
    }

    /**
     * One input. {@code type} is one of text, textarea, select, checks, checkbox, color,
     * number, fixed -- what the template draws, never what the field means.
     */
    public record Field(String name, String label, String type, String value, List<Option> options, String hint) {
        public boolean isText() { return "text".equals(type); }
        public boolean isTextarea() { return "textarea".equals(type); }
        public boolean isSelect() { return "select".equals(type); }
        public boolean isChecks() { return "checks".equals(type); }
        public boolean isCheckbox() { return "checkbox".equals(type); }
        public boolean isColor() { return "color".equals(type); }
        public boolean isNumber() { return "number".equals(type); }
        public boolean isFixed() { return "fixed".equals(type); }
        public boolean hasHint() { return hint != null && !hint.isEmpty(); }
        public boolean checked() { return "true".equals(value); }
    }

    public record Option(String value, String label, boolean selected) {}

    // ---- building the page ---------------------------------------------------------------

    /**
     * @param kind the kind, or null for the domain's own fields
     * @param id the definition's id when editing one, null when creating
     * @param values what to show: the stored definition's values, or what was submitted
     */
    public static Page build(AppModel model, Kind kind, String id, Values values, List<Finding> errors, String lang) {
        var resolved = model.resolveLang(lang);
        var t = Messages.forLang(resolved);
        var creating = kind != null && id == null;
        var fields = kind == null ? headerFields(model, values, t, resolved) : fields(model, kind, id, values, t, resolved);
        var kindHeading = kind == null ? t.get("editDomain") : t.get(Links.domainKindHeading(kind));
        var heading = kind == null ? kindHeading
                : creating ? t.get("newDefinition") + ": " + kindHeading
                : kindHeading + ": " + id;
        var content = new Content(
                kind == null ? "domain" : kind.key(),
                heading,
                creating,
                id,
                kind == null ? Links.domainSave(null, null, resolved) : Links.domainSave(kind, id, resolved),
                Links.domain(resolved),
                fields,
                kind != null && !creating,
                FindingsView.rows(model, errors, resolved));
        var title = heading + " - " + model.text(model.domain().label(), resolved, model.domain().id());
        return new Page("domainedit", title, Chrome.of(model, resolved, "domain"), content);
    }

    private static List<Field> headerFields(AppModel model, Values v, Map<String, String> t, String lang) {
        var out = new ArrayList<Field>();
        out.add(new Field("id", t.get("identifier"), "fixed", model.domain().id(), List.of(), null));
        labels(out, "label", t.get("label"), model.domain().languages(), v);
        out.add(new Field("languages", t.get("fieldLanguages"), "text", v.first("languages"), List.of(),
                t.get("fieldLanguagesHint")));
        out.add(new Field("defaultLanguage", t.get("fieldDefaultLanguage"), "select", null,
                options(model.domain().languages().stream().map(l -> new String[] {l, l}).toList(),
                        v.first("defaultLanguage"), false, t), null));
        out.add(new Field("centralSystem", t.get("documentedSystem"), "select", null,
                options(model.domain().systems().stream()
                        .map(s -> new String[] {s.id(), model.text(s.label(), lang, s.id())}).toList(),
                        v.first("centralSystem"), false, t), null));
        out.add(note(v, t));
        return out;
    }

    private static List<Field> fields(AppModel model, Kind kind, String id, Values v, Map<String, String> t,
            String lang) {
        var out = new ArrayList<Field>();
        out.add(id == null
                ? new Field("id", t.get("identifier"), "text", v.first("id"), List.of(), t.get("fieldIdHint"))
                : new Field("id", t.get("identifier"), "fixed", id, List.of(), null));
        var languages = model.domain().languages();
        labels(out, "label", t.get("label"), languages, v);
        if (kind != Kind.TRANSFER_MODES && kind != Kind.DOC_TYPES) {
            labels(out, "description", t.get("fieldDescription"), languages, v);
        }
        switch (kind) {
            case ENTITIES -> {
                var others = model.domain().entities().stream()
                        .filter(e -> !e.id().equals(id))
                        .map(e -> new Option(e.id(), model.text(e.label(), lang, e.id()), v.all("parents").contains(e.id())))
                        .toList();
                out.add(new Field("parents", t.get("fieldParents"), "checks", null, others, t.get("fieldParentsHint")));
            }
            case TRANSFER_MODES -> {
                out.add(new Field("direction", t.get("fieldDirection"), "select", null, options(List.of(
                        new String[] {"in", t.get("dirIn")},
                        new String[] {"out", t.get("dirOut")},
                        new String[] {"none", t.get("dirNone")}), v.first("direction"), false, t), null));
                out.add(new Field("origin", t.get("fieldOrigin"), "checkbox", v.first("origin"), List.of(),
                        t.get("fieldOriginHint")));
            }
            case SYSTEMS -> {
                out.add(new Field("color", t.get("fieldColor"), "color", v.first("color"), List.of(), null));
                var edges = model.domain().edgeTypes().stream()
                        .map(e -> new String[] {e.id(), model.text(e.label(), lang, e.id())}).toList();
                for (var mode : model.domain().transferModes()) {
                    out.add(new Field("defaultEdge." + mode.id(),
                            t.get("fieldDefaultEdge") + ": " + model.text(mode.label(), lang, mode.id()), "select",
                            null, options(edges, v.first("defaultEdge." + mode.id()), true, t), null));
                }
            }
            case TAGS -> out.add(new Field("icon", t.get("fieldIcon"), "text", v.first("icon"), List.of(),
                    t.get("fieldIconHint")));
            case DOC_TYPES -> {
                out.add(new Field("icon", t.get("fieldIcon"), "text", v.first("icon"), List.of(), t.get("fieldIconHint")));
                out.add(new Field("order", t.get("fieldOrder"), "number", v.first("order"), List.of(), null));
            }
            case EDGE_TYPES -> {
                // Label and description are all an interface has.
            }
        }
        out.add(note(v, t));
        return out;
    }

    private static void labels(List<Field> out, String name, String label, List<String> languages, Values v) {
        for (var language : languages) {
            out.add(new Field(name + "." + language, label + " (" + language + ")", "text",
                    v.first(name + "." + language), List.of(), null));
        }
    }

    private static Field note(Values v, Map<String, String> t) {
        return new Field("note", t.get("fieldNote"), "textarea", v.first("note"), List.of(), t.get("fieldNoteHint"));
    }

    private static List<Option> options(List<String[]> pairs, String selected, boolean withNone, Map<String, String> t) {
        var out = new ArrayList<Option>();
        if (withNone) {
            out.add(new Option("", t.get("noneOption"), selected == null || selected.isEmpty()));
        }
        pairs.forEach(p -> out.add(new Option(p[0], p[1], p[0].equals(selected))));
        return out;
    }

    // ---- stored definition -> form values ------------------------------------------------

    public static Values values(Domain domain) {
        var v = new LinkedHashMap<String, List<String>>();
        localized(v, "label", domain.label());
        put(v, "languages", String.join(", ", domain.languages()));
        put(v, "defaultLanguage", domain.defaultLanguage());
        put(v, "centralSystem", domain.centralSystem());
        put(v, "note", domain.note());
        return new Values(v);
    }

    /** The stored definition's values, or null when the domain has no such definition. */
    public static Values values(Domain domain, Kind kind, String id) {
        var v = new LinkedHashMap<String, List<String>>();
        switch (kind) {
            case ENTITIES -> domain.entities().stream().filter(d -> d.id().equals(id)).findFirst().ifPresent(d -> {
                common(v, d.id(), d.label(), d.description(), d.note());
                v.put("parents", d.parents());
            });
            case TRANSFER_MODES -> domain.transferModes().stream().filter(d -> d.id().equals(id)).findFirst().ifPresent(d -> {
                common(v, d.id(), d.label(), null, d.note());
                put(v, "direction", d.direction() == null ? "none" : d.direction().name().toLowerCase(java.util.Locale.ROOT));
                put(v, "origin", d.origin() ? "true" : "");
            });
            case EDGE_TYPES -> domain.edgeTypes().stream().filter(d -> d.id().equals(id)).findFirst().ifPresent(d ->
                    common(v, d.id(), d.label(), d.description(), d.note()));
            case SYSTEMS -> domain.systems().stream().filter(d -> d.id().equals(id)).findFirst().ifPresent(d -> {
                common(v, d.id(), d.label(), d.description(), d.note());
                put(v, "color", d.color());
                d.defaultEdges().forEach((mode, edge) -> put(v, "defaultEdge." + mode, edge));
            });
            case TAGS -> domain.tags().stream().filter(d -> d.id().equals(id)).findFirst().ifPresent(d -> {
                common(v, d.id(), d.label(), d.description(), d.note());
                put(v, "icon", d.icon());
            });
            case DOC_TYPES -> domain.docTypes().stream().filter(d -> d.id().equals(id)).findFirst().ifPresent(d -> {
                common(v, d.id(), d.label(), null, d.note());
                put(v, "icon", d.icon());
                put(v, "order", String.valueOf(d.order()));
            });
        }
        return v.isEmpty() ? null : new Values(v);
    }

    /** What a new definition's form starts with: sensible defaults, nothing domain-specific. */
    public static Values blank(Domain domain, Kind kind) {
        var v = new LinkedHashMap<String, List<String>>();
        switch (kind) {
            case TRANSFER_MODES -> put(v, "direction", "in");
            case SYSTEMS -> put(v, "color", "#CCCCCC");
            case DOC_TYPES -> put(v, "order", String.valueOf(domain.docTypes().size()));
            default -> {
                // Empty is the right start.
            }
        }
        return new Values(v);
    }

    private static void common(Map<String, List<String>> v, String id, Localized label, Localized description,
            String note) {
        put(v, "id", id);
        localized(v, "label", label);
        localized(v, "description", description);
        put(v, "note", note);
    }

    private static void localized(Map<String, List<String>> v, String name, Localized text) {
        if (text != null && text.values() != null) {
            text.values().forEach((language, value) -> put(v, name + "." + language, value));
        }
    }

    private static void put(Map<String, List<String>> v, String name, String value) {
        if (value != null) {
            v.put(name, List.of(value));
        }
    }

    // ---- form values -> definition -------------------------------------------------------

    /** The domain with its own fields as submitted. */
    public static Domain parseHeader(Domain domain, Values v) {
        var languages = Arrays.stream(v.first("languages").split("[,\\s]+"))
                .map(String::strip).filter(s -> !s.isEmpty()).distinct().toList();
        return DomainEdit.withHeader(domain, localized(v, "label", domain.languages(), values(domain)),
                v.first("note"), languages, v.first("defaultLanguage"), v.first("centralSystem"));
    }

    /**
     * The domain with one definition replaced or added as submitted.
     *
     * @param id the definition being edited, which keeps its id whatever the form says; null
     *     when creating, when the form's id is taken
     */
    public static Domain parse(Domain domain, Kind kind, String id, Values v) {
        var defId = id != null ? id : v.first("id").strip();
        var languages = domain.languages();
        var stored = id == null ? null : values(domain, kind, id);
        var label = localized(v, "label", languages, stored);
        var description = localized(v, "description", languages, stored);
        var note = v.first("note");
        // Creating appends without looking: an id already taken is then rule D1's to refuse,
        // inside the write lock, rather than an overwrite of a definition nobody showed.
        var create = id == null;
        return switch (kind) {
            case ENTITIES -> {
                var def = new Domain.EntityDef(defId, label, parents(v.all("parents"), stored), description, note);
                yield create ? DomainEdit.add(domain, def) : DomainEdit.upsert(domain, def);
            }
            case TRANSFER_MODES -> {
                var def = new Domain.TransferModeDef(
                        defId, label, direction(v.first("direction")), "true".equals(v.first("origin")), note);
                yield create ? DomainEdit.add(domain, def) : DomainEdit.upsert(domain, def);
            }
            case EDGE_TYPES -> {
                var def = new Domain.EdgeTypeDef(defId, label, description, note);
                yield create ? DomainEdit.add(domain, def) : DomainEdit.upsert(domain, def);
            }
            case SYSTEMS -> {
                // In the domain's mode order, so the file does not reshuffle on every save.
                var edges = new LinkedHashMap<String, String>();
                for (var mode : domain.transferModes()) {
                    var edge = v.first("defaultEdge." + mode.id());
                    if (!edge.isEmpty()) {
                        edges.put(mode.id(), edge);
                    }
                }
                var def = new Domain.SystemDef(
                        defId, label, line(v.first("color")).toUpperCase(java.util.Locale.ROOT), edges,
                        description, note);
                yield create ? DomainEdit.add(domain, def) : DomainEdit.upsert(domain, def);
            }
            case TAGS -> {
                var def = new Domain.TagDef(defId, label, blankToNull(line(v.first("icon"))), description, note);
                yield create ? DomainEdit.add(domain, def) : DomainEdit.upsert(domain, def);
            }
            case DOC_TYPES -> {
                var fallback = stored == null ? domain.docTypes().size() : order(stored.first("order"), 0);
                var def = new Domain.DocTypeDef(defId, label, blankToNull(line(v.first("icon"))),
                        order(v.first("order"), fallback), note);
                yield create ? DomainEdit.add(domain, def) : DomainEdit.upsert(domain, def);
            }
        };
    }

    /**
     * A label or description as submitted, one value per declared language. Text in a
     * language the domain no longer declares has no field on the form, so it is kept as stored
     * rather than silently dropped by the next save of this definition.
     */
    private static Localized localized(Values v, String name, List<String> languages, Values stored) {
        var map = new LinkedHashMap<String, String>();
        for (var language : languages) {
            var value = line(v.first(name + "." + language));
            if (!value.isEmpty()) {
                map.put(language, value);
            }
        }
        if (stored != null) {
            stored.fields().forEach((key, values) -> {
                if (key.startsWith(name + ".") && !values.isEmpty()) {
                    var language = key.substring(name.length() + 1);
                    if (!languages.contains(language)) {
                        map.put(language, values.get(0));
                    }
                }
            });
        }
        return map.isEmpty() ? null : new Localized(map);
    }

    /**
     * A one-line field's value: line breaks and other control characters become spaces. A text
     * input cannot send them, but a hand-made request can, and a label with a line break in it
     * ends up inside a PlantUML line or a JSON key.
     */
    private static String line(String value) {
        return value.replaceAll("[\\p{Cntrl}\\x{85}\\x{2028}\\x{2029}]+", " ").strip();
    }

    /** The ticked parents in the order they were stored, then any newly ticked ones. */
    private static List<String> parents(List<String> ticked, Values stored) {
        var out = new ArrayList<String>();
        if (stored != null) {
            stored.all("parents").stream().filter(ticked::contains).forEach(out::add);
        }
        ticked.stream().filter(p -> !out.contains(p)).forEach(out::add);
        return out;
    }

    private static Direction direction(String value) {
        return switch (value) {
            case "out" -> Direction.OUT;
            case "none" -> Direction.NONE;
            default -> Direction.IN;
        };
    }

    /** The order as typed; anything that is not a whole number keeps the previous one. */
    private static int order(String value, int fallback) {
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException notANumber) {
            return fallback;
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /** Form fields as parsed from a POST body or a query, into {@link Values}. */
    public static Values of(Map<String, List<String>> form) {
        return new Values(form);
    }

    private DomainEditView() {}
}
