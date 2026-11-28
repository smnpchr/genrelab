package org.genrelab.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Producing a changed catalog from an existing one.
 *
 * <p>Every operation is pure: it takes a catalog and returns a new one, touching no files.
 * That is what lets the caller validate the <em>result</em> before deciding whether to keep
 * it, which is the whole safety property of editing here -- an invalid catalog never reaches
 * disk, so the file on disk is always loadable.
 *
 * <p>Order is preserved and new items are appended. Re-sorting on write would churn the diff
 * of a file whose whole point is being reviewable in Git, and would throw away whatever
 * grouping a human gave it.
 */
public final class CatalogEdit {

    /** Replace the item with this id, or append it when there is none. */
    public static Catalog upsert(Catalog catalog, Catalog.Item item) {
        var items = new ArrayList<Catalog.Item>(catalog.items().size() + 1);
        var replaced = false;
        for (var existing : catalog.items()) {
            if (existing.id().equals(item.id())) {
                items.add(item);
                replaced = true;
            } else {
                items.add(existing);
            }
        }
        if (!replaced) {
            items.add(item);
        }
        return new Catalog(catalog.domain(), catalog.schemaVersion(), items);
    }

    /** Remove an item. Removing one that is not there is not an error; the result is the same. */
    public static Catalog delete(Catalog catalog, String itemId) {
        return new Catalog(
                catalog.domain(),
                catalog.schemaVersion(),
                catalog.items().stream().filter(item -> !item.id().equals(itemId)).toList());
    }

    /**
     * Rename an item, keeping its position.
     *
     * <p>Only the catalog is touched: nothing else in the model refers to an item by id, so
     * there are no cross-references to repair. If that ever changes, this is where the repair
     * belongs.
     */
    public static Catalog rename(Catalog catalog, String fromId, String toId) {
        return new Catalog(
                catalog.domain(),
                catalog.schemaVersion(),
                catalog.items().stream()
                        .map(item -> item.id().equals(fromId) ? withId(item, toId) : item)
                        .toList());
    }

    public static Catalog.Item withId(Catalog.Item item, String id) {
        return new Catalog.Item(id, item.label(), item.aliases(), item.entities(), item.tags(),
                item.documentation(), item.flows(), item.meta());
    }

    public static Catalog.Item withDocumentation(Catalog.Item item, List<Catalog.DocEntry> documentation) {
        return new Catalog.Item(item.id(), item.label(), item.aliases(), item.entities(), item.tags(),
                documentation, item.flows(), item.meta());
    }

    public static Catalog.Item withFlows(Catalog.Item item, List<Catalog.Flow> flows) {
        return new Catalog.Item(item.id(), item.label(), item.aliases(), item.entities(), item.tags(),
                item.documentation(), flows, item.meta());
    }

    /** Append a documentation entry. */
    public static Catalog.Item addDocumentation(Catalog.Item item, Catalog.DocEntry entry) {
        var entries = new ArrayList<>(item.documentation());
        entries.add(entry);
        return withDocumentation(item, entries);
    }

    /** Append a flow. */
    public static Catalog.Item addFlow(Catalog.Item item, Catalog.Flow flow) {
        var flows = new ArrayList<>(item.flows());
        flows.add(flow);
        return withFlows(item, flows);
    }

    /**
     * Remove the nth documentation entry.
     *
     * <p>Addressed by position because the UI shows a list and entries have no identity of
     * their own. An out-of-range index returns the item unchanged rather than throwing: the
     * most likely cause is a stale page, and the right answer there is "nothing happened".
     */
    public static Catalog.Item removeDocumentation(Catalog.Item item, int index) {
        return withDocumentation(item, without(item.documentation(), index));
    }

    /** Remove the nth flow. See {@link #removeDocumentation} on indices. */
    public static Catalog.Item removeFlow(Catalog.Item item, int index) {
        return withFlows(item, without(item.flows(), index));
    }

    private static <T> List<T> without(List<T> values, int index) {
        if (index < 0 || index >= values.size()) {
            return values;
        }
        var remaining = new ArrayList<>(values);
        remaining.remove(index);
        return List.copyOf(remaining);
    }

    /** An empty item, as a starting point for creating one. */
    public static Catalog.Item blank(String id) {
        return new Catalog.Item(id, new Localized(Map.of()), List.of(), List.of(), List.of(),
                List.of(), List.of(), Map.of());
    }

    /** A label map with blank translations dropped, so an untouched field does not store "". */
    public static Localized labels(Map<String, String> byLang) {
        var cleaned = new LinkedHashMap<String, String>();
        byLang.forEach((lang, text) -> {
            if (text != null && !text.isBlank()) {
                cleaned.put(lang, text.trim());
            }
        });
        return new Localized(cleaned);
    }

    private CatalogEdit() {}
}
