package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CatalogFilterTest {

    private static final Catalog CATALOG =
            DataDirectory.load(Path.of(System.getProperty("genrelab.dataDir", "../data"))
                    .resolve("example")).catalog();

    private static List<String> ids(CatalogFilter filter) {
        return filter.apply(CATALOG).stream().map(Catalog.Item::id).toList();
    }

    @Test
    @DisplayName("an empty filter keeps everything")
    void emptyKeepsAll() {
        assertTrue(CatalogFilter.NONE.isEmpty());
        assertEquals(CATALOG.items().size(), CatalogFilter.NONE.apply(CATALOG).size());
    }

    @Test
    @DisplayName("blank strings are treated as absent, not as a filter on empty text")
    void blanksAreAbsent() {
        assertTrue(new CatalogFilter("  ", "", Set.of(), null, " ").isEmpty());
    }

    @Test
    @DisplayName("a blank tag is dropped, so an empty form field does not filter on nothing")
    void blankTagsAreDropped() {
        var filter = new CatalogFilter(null, null, new java.util.LinkedHashSet<>(
                java.util.Arrays.asList("", "  ", "TISSUE")), null, null);
        assertEquals(Set.of("TISSUE"), filter.tags());
        assertTrue(new CatalogFilter(null, null, Set.of(""), null, null).isEmpty());
    }

    @Test
    @DisplayName("filtering by entity keeps only items declaring it")
    void byEntity() {
        var result = CatalogFilter.NONE.withEntity("ALIQUOT").apply(CATALOG);
        assertFalse(result.isEmpty());
        assertTrue(result.stream().allMatch(i -> i.entities().contains("ALIQUOT")));
    }

    @Test
    @DisplayName("tags narrow: every tag must be present, matching 1.x containsAll")
    void tagsAreAnded() {
        var tissue = new CatalogFilter(null, null, Set.of("TISSUE"), null, null).apply(CATALOG);
        var both = new CatalogFilter(null, null, Set.of("TISSUE", "LIQUID"), null, null).apply(CATALOG);

        assertTrue(both.size() <= tissue.size(), "adding a tag must not widen the result");
        assertTrue(both.stream().allMatch(i -> i.tags().containsAll(Set.of("TISSUE", "LIQUID"))));
    }

    @Test
    @DisplayName("filtering by system keeps items with a flow to or from it")
    void bySystem() {
        var result = CatalogFilter.NONE.withSystem("FDPG").apply(CATALOG);
        assertFalse(result.isEmpty());
        assertTrue(result.stream().allMatch(i -> i.flows().stream().anyMatch(f -> f.system().equals("FDPG"))));
    }

    @Test
    @DisplayName("filtering by transfer mode keeps items with a flow in that mode")
    void byMode() {
        var result = CatalogFilter.NONE.withMode("DERIVED").apply(CATALOG);
        assertFalse(result.isEmpty());
        assertTrue(result.stream().allMatch(i -> i.flows().stream().anyMatch(f -> f.mode().equals("DERIVED"))));
    }

    @Test
    @DisplayName("text search covers id, label, alias and documentation, case-insensitively")
    void textSearch() {
        assertTrue(ids(new CatalogFilter("SPECIMEN_TYPE", null, Set.of(), null, null)).contains("SPECIMEN_TYPE"));
        assertTrue(ids(new CatalogFilter("probenart", null, Set.of(), null, null)).contains("SPECIMEN_TYPE"));
        assertTrue(ids(new CatalogFilter("kvnr", null, Set.of(), null, null)).contains("PAT_INSURANCE_NUMBER"));
        assertTrue(ids(new CatalogFilter("Ischämiezeit", null, Set.of(), null, null)).size() >= 1);
    }

    @Test
    @DisplayName("criteria are AND-ed")
    void criteriaCombine() {
        var filter = new CatalogFilter(null, "SPECIMEN", Set.of("TISSUE"), "DIZ", "OUT");
        for (var item : filter.apply(CATALOG)) {
            assertTrue(item.entities().contains("SPECIMEN"));
            assertTrue(item.tags().contains("TISSUE"));
            assertTrue(item.flows().stream().anyMatch(f -> f.system().equals("DIZ")));
            assertTrue(item.flows().stream().anyMatch(f -> f.mode().equals("OUT")));
        }
    }

    @Test
    @DisplayName("toggling a tag adds it, toggling again removes it")
    void toggleTag() {
        var once = CatalogFilter.NONE.toggleTag("TISSUE");
        assertEquals(Set.of("TISSUE"), once.tags());
        assertEquals(Set.of(), once.toggleTag("TISSUE").tags());
    }

    @Test
    @DisplayName("a filter matching nothing returns empty rather than everything")
    void noMatches() {
        assertEquals(List.of(), ids(new CatalogFilter("zzz-nothing-matches-zzz", null, Set.of(), null, null)));
    }

    @Test
    @DisplayName("an item with no documentation does not break text search")
    void textSearchWithoutDocumentation() {
        var bare = new Catalog.Item("BARE", Localized.of("de", "x", "en", "x"), List.of(), List.of("E"),
                List.of(), List.of(), List.of(), Map.of());
        assertTrue(new CatalogFilter("BARE", null, Set.of(), null, null).matches(bare));
        assertFalse(new CatalogFilter("nope", null, Set.of(), null, null).matches(bare));
    }
}
