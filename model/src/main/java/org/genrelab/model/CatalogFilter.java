package org.genrelab.model;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Selecting a subset of a catalog.
 *
 * <p>In the model rather than in the web layer because the browse UI, the diagram generators
 * and any export all need exactly this, and 1.x having three slightly different versions of it
 * ({@code DataCatalog.itemsByEntity}, {@code DocGenServlet.getSelectedItems},
 * {@code JsonGenerator.highlightIndices}) is why the same filter could give different answers
 * in the list and in the picture.
 *
 * <p>Every criterion is AND-ed; an empty criterion matches everything. Tags are AND-ed with
 * each other, matching 1.x's {@code tags.containsAll(tagFilter)}: adding a tag narrows.
 */
public record CatalogFilter(
        /** Free text over id, label, aliases and documentation. Case-insensitive. */
        String text,
        /** An entity id the item must declare. */
        String entity,
        /** Tag ids the item must carry, all of them. */
        Set<String> tags,
        /** A system id the item must have a flow to or from. */
        String system,
        /** A transfer mode id the item must have a flow in. */
        String mode) {

    public static final CatalogFilter NONE = new CatalogFilter(null, null, Set.of(), null, null);

    public CatalogFilter {
        text = text == null || text.isBlank() ? null : text.trim();
        entity = blankToNull(entity);
        system = blankToNull(system);
        mode = blankToNull(mode);
        // Blank values are dropped, not kept as an empty tag: a URL like `?tag=` comes from an
        // empty form field and means "no tag filter", not "the tag whose id is the empty string".
        tags = tags == null
                ? Set.of()
                : tags.stream().filter(t -> t != null && !t.isBlank()).collect(
                        java.util.stream.Collectors.toUnmodifiableSet());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    public boolean isEmpty() {
        return text == null && entity == null && system == null && mode == null && tags.isEmpty();
    }

    public List<Catalog.Item> apply(Catalog catalog) {
        return catalog.items().stream().filter(this::matches).toList();
    }

    public boolean matches(Catalog.Item item) {
        if (entity != null && !item.entities().contains(entity)) {
            return false;
        }
        if (!tags.isEmpty() && !item.tags().containsAll(tags)) {
            return false;
        }
        if (system != null && item.flows().stream().noneMatch(f -> system.equals(f.system()))) {
            return false;
        }
        if (mode != null && item.flows().stream().noneMatch(f -> mode.equals(f.mode()))) {
            return false;
        }
        return text == null || matchesText(item);
    }

    private boolean matchesText(Catalog.Item item) {
        var needle = text.toLowerCase(Locale.ROOT);
        if (contains(item.id(), needle)) {
            return true;
        }
        for (var label : item.label().values().values()) {
            if (contains(label, needle)) {
                return true;
            }
        }
        for (var alias : item.aliases()) {
            if (contains(alias, needle)) {
                return true;
            }
        }
        for (var doc : item.documentation()) {
            if (contains(doc.value(), needle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(String haystack, String lowercaseNeedle) {
        return haystack != null && haystack.toLowerCase(Locale.ROOT).contains(lowercaseNeedle);
    }

    /** A copy with one tag added or removed -- what a tag toggle in the UI needs. */
    public CatalogFilter toggleTag(String tag) {
        var next = new java.util.LinkedHashSet<>(tags);
        if (!next.remove(tag)) {
            next.add(tag);
        }
        return new CatalogFilter(text, entity, next, system, mode);
    }

    public CatalogFilter withEntity(String value) {
        return new CatalogFilter(text, value, tags, system, mode);
    }

    public CatalogFilter withSystem(String value) {
        return new CatalogFilter(text, entity, tags, value, mode);
    }

    public CatalogFilter withMode(String value) {
        return new CatalogFilter(text, entity, tags, system, value);
    }
}
