package org.genrelab.model;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts a GenreLab 1.x {@code metaData.json} to a 2.x catalog.
 *
 * <p>The conversion is deliberately <strong>faithful</strong>: it does not repair questionable
 * data, because silently fixing a catalog during migration hides exactly the modelling mistakes
 * the validator exists to surface. Migrate, then validate, then fix what is reported.
 *
 * <p>Shape changes, and why:
 * <pre>
 *   name                        -> id
 *   descriptions: [{lang,desc}] -> label: {lang: text}        map, not a list to scan
 *   documentation[].docItems[]  -> documentation[]            one level, lang on the entry
 *   docItem.reference           -> documentation[].entity     says what it refers to
 *   dataNodes: {MODE: [...]}    -> flows: [{mode, system,...}] flat, no merge-on-load
 *   dataNode.type               -> flow.system
 * </pre>
 */
public final class LegacyMigration {

    /** The converted catalog, plus everything that looked wrong but was left alone. */
    public record Report(Catalog catalog, List<String> notes) {
        public Report {
            notes = List.copyOf(notes);
        }
    }

    public static Report migrate(JsonNode legacy, String domainId) {
        var notes = new ArrayList<String>();
        var items = new ArrayList<Catalog.Item>();

        var rawItems = legacy == null ? null : legacy.get("items");
        if (rawItems == null || !rawItems.isArray() || rawItems.isEmpty()) {
            notes.add("the legacy file contained no items");
        }

        if (rawItems != null && rawItems.isArray()) {
            for (var raw : rawItems) {
                var id = text(raw, "name");
                if (id == null) {
                    notes.add("skipped an item with no 'name'");
                    continue;
                }

                var label = toLocalized(raw.get("descriptions"));
                if (label.values().isEmpty()) {
                    notes.add("%s: no descriptions; label left empty (rule C8 will warn)".formatted(id));
                }

                var entities = toStringList(raw.get("entities"));
                if (entities.isEmpty()) {
                    notes.add("%s: no entities; rule C12 will reject it until one is added".formatted(id));
                }

                var flows = toFlows(raw.get("dataNodes"));
                for (var flow : flows) {
                    var stray = flow.entities().stream().filter(e -> !entities.contains(e)).toList();
                    if (!stray.isEmpty()) {
                        notes.add(("%s: flow %s/%s is scoped to %s, which the item does not declare "
                                        + "-- it never rendered in 1.x either (rule C5)")
                                .formatted(id, flow.mode(), flow.system(), String.join(", ", stray)));
                    }
                }

                items.add(new Catalog.Item(
                        id,
                        label,
                        toStringList(raw.get("aliases")),
                        entities,
                        toStringList(raw.get("tags")),
                        toDocEntries(raw.get("documentation")),
                        flows,
                        Map.of()));
            }
        }

        return new Report(new Catalog(domainId, Catalog.CURRENT_SCHEMA_VERSION, items), notes);
    }

    private static List<Catalog.Flow> toFlows(JsonNode dataNodes) {
        var flows = new ArrayList<Catalog.Flow>();
        if (dataNodes == null || !dataNodes.isObject()) {
            return flows;
        }
        dataNodes.properties().forEach(entry -> {
            var mode = entry.getKey();
            var nodes = entry.getValue();
            if (nodes == null || !nodes.isArray()) {
                return;
            }
            for (var node : nodes) {
                var system = text(node, "type");
                if (system == null) {
                    continue;
                }
                var note = toLocalized(node.get("descriptions"));
                flows.add(new Catalog.Flow(
                        mode,
                        system,
                        toStringList(node.get("entities")),
                        text(node, "from"),
                        text(node, "to"),
                        note.values().isEmpty() ? null : note));
            }
        });
        return flows;
    }

    private static List<Catalog.DocEntry> toDocEntries(JsonNode documentation) {
        var entries = new ArrayList<Catalog.DocEntry>();
        if (documentation == null || !documentation.isArray()) {
            return entries;
        }
        for (var group : documentation) {
            var lang = text(group, "lang");
            if (lang == null) {
                continue;
            }
            var docItems = group.get("docItems");
            if (docItems == null || !docItems.isArray()) {
                continue;
            }
            for (var docItem : docItems) {
                var type = text(docItem, "type");
                var value = text(docItem, "value");
                if (type == null || value == null) {
                    continue;
                }
                entries.add(new Catalog.DocEntry(
                        lang, type, value, text(docItem, "reference"), toStringList(docItem.get("tags"))));
            }
        }
        return entries;
    }

    private static Localized toLocalized(JsonNode descriptions) {
        var values = new LinkedHashMap<String, String>();
        if (descriptions != null && descriptions.isArray()) {
            for (var description : descriptions) {
                var lang = text(description, "lang");
                var desc = description.get("desc");
                if (lang != null && desc != null && desc.isTextual()) {
                    values.put(lang, desc.asText());
                }
            }
        }
        return new Localized(values);
    }

    private static List<String> toStringList(JsonNode array) {
        var values = new ArrayList<String>();
        if (array != null && array.isArray()) {
            for (var element : array) {
                if (element.isTextual()) {
                    values.add(element.asText());
                }
            }
        }
        return values;
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        var value = node.get(field);
        if (value == null || !value.isTextual() || value.asText().isEmpty()) {
            return null;
        }
        return value.asText();
    }

    private LegacyMigration() {}
}
