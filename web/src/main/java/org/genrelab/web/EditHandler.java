package org.genrelab.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogEdit;
import org.genrelab.model.Localized;

/**
 * Turning a submitted form into an edit.
 *
 * <p>Separated from the HTTP plumbing so the interesting part -- what a given set of form
 * fields does to a catalog -- is testable without a server. The handler never decides whether
 * a change is acceptable; it only describes it. {@link CatalogEditor} validates and persists.
 */
final class EditHandler {

    /** What the form asked for. */
    enum Action {
        SAVE, CREATE, DELETE, ADD_DOC, DELETE_DOC, ADD_FLOW, DELETE_FLOW, UNKNOWN;

        static Action of(String value) {
            if (value == null) {
                return UNKNOWN;
            }
            // A row's delete button carries its row as "deleteDoc/3": the page is one form,
            // so a button cannot have an index field of its own. See index().
            var slash = value.indexOf('/');
            if (slash >= 0) {
                value = value.substring(0, slash);
            }
            return switch (value) {
                case "save" -> SAVE;
                case "create" -> CREATE;
                case "delete" -> DELETE;
                case "addDoc" -> ADD_DOC;
                case "deleteDoc" -> DELETE_DOC;
                case "addFlow" -> ADD_FLOW;
                case "deleteFlow" -> DELETE_FLOW;
                default -> UNKNOWN;
            };
        }
    }

    /**
     * Rebuild an item's core fields from the form, preserving everything the form does not
     * carry. Documentation, flows and meta are edited through their own actions, so a save of
     * the main fields must not silently drop them.
     */
    static Catalog.Item applyCoreFields(Catalog.Item existing, Map<String, List<String>> form, List<String> languages) {
        // Without an id the form carries no core fields at all -- a scripted "add a flow"
        // posts only the flow -- and applying it would blank the labels, entities and tags.
        if (first(form, "id") == null) {
            return existing;
        }
        var labels = new LinkedHashMap<String, String>();
        for (var lang : languages) {
            labels.put(lang, first(form, "label." + lang));
        }

        return new Catalog.Item(
                orElse(first(form, "id"), existing.id()).trim(),
                CatalogEdit.labels(labels),
                splitList(first(form, "aliases")),
                form.getOrDefault("entity", List.of()),
                form.getOrDefault("tag", List.of()),
                existing.documentation(),
                existing.flows(),
                existing.meta());
    }

    static Catalog.DocEntry documentationFrom(Map<String, List<String>> form) {
        var entity = blankToNull(first(form, "docEntity"));
        return new Catalog.DocEntry(
                orElse(first(form, "docLang"), ""),
                orElse(first(form, "docType"), ""),
                orElse(first(form, "docValue"), "").trim(),
                entity,
                form.getOrDefault("docTag", List.of()));
    }

    static Catalog.Flow flowFrom(Map<String, List<String>> form) {
        return new Catalog.Flow(
                orElse(first(form, "flowMode"), ""),
                orElse(first(form, "flowSystem"), ""),
                form.getOrDefault("flowEntity", List.of()),
                blankToNull(first(form, "flowFrom")),
                blankToNull(first(form, "flowTo")),
                (Localized) null);
    }

    /** A short description of the change, for the Git commit message. */
    static String summarise(Action action, String itemId) {
        return switch (action) {
            case SAVE -> "update " + itemId;
            case CREATE -> "add " + itemId;
            case DELETE -> "remove " + itemId;
            case ADD_DOC -> "document " + itemId;
            case DELETE_DOC -> "remove documentation from " + itemId;
            case ADD_FLOW -> "add a flow to " + itemId;
            case DELETE_FLOW -> "remove a flow from " + itemId;
            case UNKNOWN -> "change " + itemId;
        };
    }

    /** Whether the form carries documentation text, typed but not yet added. */
    static boolean hasPendingDocumentation(Map<String, List<String>> form) {
        var value = first(form, "docValue");
        return value != null && !value.isBlank();
    }

    /** The row an action names: the suffix of {@code deleteDoc/3}, or an {@code index} field. */
    static int index(Map<String, List<String>> form) {
        var action = orElse(first(form, "action"), "");
        var slash = action.indexOf('/');
        try {
            return Integer.parseInt(slash >= 0 ? action.substring(slash + 1) : orElse(first(form, "index"), "-1"));
        } catch (NumberFormatException notANumber) {
            return -1;
        }
    }

    /** Split a comma-separated field, dropping blanks so "a,,b," yields two values. */
    static List<String> splitList(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        var out = new ArrayList<String>();
        for (var part : value.split(",")) {
            var trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
        return List.copyOf(out);
    }

    private static String first(Map<String, List<String>> form, String key) {
        var values = form.get(key);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    private static String orElse(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private EditHandler() {}
}
