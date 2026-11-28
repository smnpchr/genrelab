package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CatalogEditTest {

    private static final Catalog CATALOG = Fixtures.validCatalog();

    private static List<String> ids(Catalog catalog) {
        return catalog.items().stream().map(Catalog.Item::id).toList();
    }

    @Test
    @DisplayName("upsert replaces an existing item in place, keeping its position")
    void upsertReplacesInPlace() {
        var two = CatalogEdit.upsert(CATALOG, CatalogEdit.blank("ATTR_TWO"));
        var three = CatalogEdit.upsert(two, CatalogEdit.blank("ATTR_THREE"));
        assertEquals(List.of("ATTR_ONE", "ATTR_TWO", "ATTR_THREE"), ids(three));

        var renamedLabel = CatalogEdit.upsert(three,
                new Catalog.Item("ATTR_TWO", Localized.of("de", "neu", "en", "new"), List.of(),
                        List.of("ROOT"), List.of(), List.of(), List.of(), Map.of()));

        assertEquals(List.of("ATTR_ONE", "ATTR_TWO", "ATTR_THREE"), ids(renamedLabel), "order preserved");
        assertEquals("neu", renamedLabel.items().get(1).label().get("de"));
    }

    @Test
    @DisplayName("upsert appends an item that is not there yet")
    void upsertAppends() {
        var result = CatalogEdit.upsert(CATALOG, CatalogEdit.blank("NEW_ONE"));
        assertEquals(List.of("ATTR_ONE", "NEW_ONE"), ids(result));
    }

    @Test
    @DisplayName("the original catalog is never mutated")
    void editsArePure() {
        var before = ids(CATALOG);
        CatalogEdit.upsert(CATALOG, CatalogEdit.blank("X"));
        CatalogEdit.delete(CATALOG, "ATTR_ONE");
        CatalogEdit.rename(CATALOG, "ATTR_ONE", "Y");
        assertEquals(before, ids(CATALOG));
    }

    @Test
    @DisplayName("delete removes the item, and deleting a missing one is a no-op")
    void deleteWorks() {
        assertEquals(List.of(), ids(CatalogEdit.delete(CATALOG, "ATTR_ONE")));
        assertEquals(List.of("ATTR_ONE"), ids(CatalogEdit.delete(CATALOG, "NOT_THERE")));
    }

    @Test
    @DisplayName("rename keeps the item's position and everything else about it")
    void renameKeepsEverything() {
        var renamed = CatalogEdit.rename(CATALOG, "ATTR_ONE", "ATTR_RENAMED");
        var item = renamed.items().get(0);

        assertEquals("ATTR_RENAMED", item.id());
        assertEquals(CATALOG.items().get(0).label(), item.label());
        assertEquals(CATALOG.items().get(0).flows(), item.flows());
        assertEquals(CATALOG.items().get(0).documentation(), item.documentation());
    }

    @Test
    @DisplayName("documentation entries append and remove by position")
    void documentationEditing() {
        var item = Fixtures.validItem();
        assertEquals(1, item.documentation().size());

        var added = CatalogEdit.addDocumentation(item,
                new Catalog.DocEntry("en", "NOTE", "a note", null, List.of()));
        assertEquals(2, added.documentation().size());
        assertEquals("en", added.documentation().get(1).lang());

        var removed = CatalogEdit.removeDocumentation(added, 0);
        assertEquals(1, removed.documentation().size());
        assertEquals("en", removed.documentation().get(0).lang(), "the right one was removed");
    }

    @Test
    @DisplayName("an out-of-range index leaves the item alone rather than throwing")
    void outOfRangeIsHarmless() {
        var item = Fixtures.validItem();
        // The likely cause is a stale page; doing nothing is the right answer.
        assertSame(item.documentation(), CatalogEdit.removeDocumentation(item, 99).documentation());
        assertSame(item.flows(), CatalogEdit.removeFlow(item, -1).flows());
    }

    @Test
    @DisplayName("flows append and remove by position")
    void flowEditing() {
        var item = Fixtures.validItem();
        var added = CatalogEdit.addFlow(item, Catalog.Flow.of("OUT", "SOURCE"));
        assertEquals(2, added.flows().size());
        assertEquals(List.of("IN", "OUT"), added.flows().stream().map(Catalog.Flow::mode).toList());
        assertEquals(1, CatalogEdit.removeFlow(added, 1).flows().size());
    }

    @Test
    @DisplayName("blank translations are dropped rather than stored as empty strings")
    void blankLabelsAreDropped() {
        var labels = CatalogEdit.labels(new java.util.LinkedHashMap<>(Map.of("de", "  Text  ", "en", "   ")));
        assertEquals("Text", labels.get("de"));
        assertFalse(labels.values().containsKey("en"), "an untouched field must not store an empty label");
    }

    @Test
    @DisplayName("a blank item is valid once it is given an entity")
    void blankIsAStartingPoint() {
        var blank = CatalogEdit.blank("NEW_ATTR");
        var domain = Fixtures.validDomain();

        // Rule C12 catches it until an entity is chosen -- which is the point of validating
        // the result before writing it.
        assertTrue(Validator.validateCatalog(CatalogEdit.upsert(CATALOG, blank), domain)
                .errorCodes().contains("C12"));

        var withEntity = new Catalog.Item(blank.id(), Localized.of("de", "x", "en", "x"), List.of(),
                List.of("ROOT"), List.of(), List.of(), List.of(), Map.of());
        assertTrue(Validator.validateCatalog(CatalogEdit.upsert(CATALOG, withEntity), domain).isValid());
    }
}
