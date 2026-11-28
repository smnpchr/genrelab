package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Bulk assignment, the one feature 1.x had that the rewrite lacked until now. */
class CatalogBulkEditTest {

    private static final Path DATA = Path.of(System.getProperty("genrelab.dataDir", "../data"));
    private static final Catalog CATALOG = DataDirectory.load(DATA.resolve("example")).catalog();

    private static Catalog.Item item(Catalog catalog, String id) {
        return catalog.items().stream().filter(i -> i.id().equals(id)).findFirst().orElseThrow();
    }

    private static Set<String> three() {
        return Set.of("PAT_GENDER", "PAT_VITAL_STATUS", "ENC_CLASS");
    }

    @Test
    @DisplayName("a tag is added to exactly the named items and nothing else")
    void addTagTouchesOnlyTheNamed() {
        var after = CatalogEdit.addTag(CATALOG, three(), "MANDATORY");

        for (var id : three()) {
            assertTrue(item(after, id).tags().contains("MANDATORY"), id);
        }
        // Everything else is untouched -- byte-identical, not merely similar.
        for (var before : CATALOG.items()) {
            if (!three().contains(before.id())) {
                assertEquals(before, item(after, before.id()), before.id());
            }
        }
    }

    @Test
    @DisplayName("adding a tag an item already carries is a no-op, not a duplicate")
    void addTagIsIdempotent() {
        var once = CatalogEdit.addTag(CATALOG, three(), "MANDATORY");
        var twice = CatalogEdit.addTag(once, three(), "MANDATORY");

        assertEquals(once, twice);
        assertEquals(1, item(twice, "PAT_GENDER").tags().stream().filter(t -> t.equals("MANDATORY")).count());
    }

    @Test
    @DisplayName("removing a tag leaves the others in order")
    void removeTag() {
        var before = item(CATALOG, "PATIENT_ID").tags();
        assertTrue(before.contains("IDAT"));

        var after = item(CatalogEdit.removeTag(CATALOG, Set.of("PATIENT_ID"), "IDAT"), "PATIENT_ID");
        assertFalse(after.tags().contains("IDAT"));
        assertEquals(before.stream().filter(t -> !t.equals("IDAT")).toList(), after.tags());
    }

    @Test
    @DisplayName("removing a tag an item does not have changes nothing")
    void removeTagIsIdempotent() {
        var after = CatalogEdit.removeTag(CATALOG, Set.of("PATIENT_ID"), "BROAD_CONSENT");
        assertEquals(CATALOG, after);
    }

    @Test
    @DisplayName("a bulk flow is added with the wildcard scope and the system's defaults")
    void addFlowUsesSaneDefaults() {
        var after = CatalogEdit.addFlow(CATALOG, Set.of("PAT_GENDER"), "OUT", "TUMOR_REGISTRY");
        var added = item(after, "PAT_GENDER").flows().stream()
                .filter(f -> f.system().equals("TUMOR_REGISTRY")).findFirst().orElseThrow();

        assertEquals("OUT", added.mode());
        assertEquals(List.of(), added.entities(), "wildcard: every entity the item declares");
        // Left null so the system's defaultEdges apply; anything else is a per-item decision.
        assertEquals(null, added.from());
        assertEquals(null, added.to());
    }

    @Test
    @DisplayName("items that already have the flow are skipped, so one of them cannot fail the batch")
    void addFlowSkipsExisting() {
        // PATIENT_ID already has IN/KIS. Without skipping, rule C9 would reject the whole
        // operation because of one already-correct item.
        var ids = Set.of("PATIENT_ID", "PAT_GENDER", "PAT_VITAL_STATUS");
        var after = CatalogEdit.addFlow(CATALOG, ids, "IN", "KIS");

        var domain = DataDirectory.load(DATA.resolve("example")).domain();
        assertTrue(Validator.validateCatalog(after, domain).isValid(),
                Finding.format(Validator.validateCatalog(after, domain).errors()));

        for (var id : ids) {
            assertEquals(1, item(after, id).flows().stream()
                    .filter(f -> f.mode().equals("IN") && f.system().equals("KIS")).count(), id);
        }
    }

    @Test
    @DisplayName("removing a flow removes only the matching mode and system pair")
    void removeFlowIsPrecise() {
        var before = item(CATALOG, "PATIENT_ID").flows();
        var after = item(CatalogEdit.removeFlow(CATALOG, Set.of("PATIENT_ID"), "IN", "KIS"), "PATIENT_ID");

        assertEquals(before.size() - 1, after.flows().size());
        assertFalse(after.flows().stream().anyMatch(f -> f.mode().equals("IN") && f.system().equals("KIS")));
        // The OUT flow to the pseudonymisation service survives.
        assertTrue(after.flows().stream().anyMatch(f -> f.system().equals("PSEUDONYM_SERVICE")));
    }

    @Test
    @DisplayName("an empty selection changes nothing at all")
    void emptySelectionIsHarmless() {
        assertEquals(CATALOG, CatalogEdit.addTag(CATALOG, Set.of(), "MANDATORY"));
        assertEquals(CATALOG, CatalogEdit.addFlow(CATALOG, Set.of(), "OUT", "DIZ"));
    }

    @Test
    @DisplayName("an id that is not in the catalog is ignored rather than creating anything")
    void unknownIdsAreIgnored() {
        var after = CatalogEdit.addTag(CATALOG, Set.of("NO_SUCH_ATTRIBUTE"), "MANDATORY");
        assertEquals(CATALOG.items().size(), after.items().size());
        assertEquals(CATALOG, after);
    }

    @Test
    @DisplayName("the change count reports what actually differs, not what was asked for")
    void changeCountIsHonest() {
        // Three asked for, but PATIENT_ID already has IDAT, so only two change.
        var ids = Set.of("PATIENT_ID", "PAT_GENDER", "PAT_VITAL_STATUS");
        var after = CatalogEdit.addTag(CATALOG, ids, "IDAT");

        assertTrue(item(CATALOG, "PATIENT_ID").tags().contains("IDAT"), "precondition");
        assertEquals(2, CatalogEdit.changedItems(CATALOG, after));
        assertEquals(0, CatalogEdit.changedItems(CATALOG, CATALOG));
    }

    @Test
    @DisplayName("bulk edits are pure: the original catalog is never mutated")
    void bulkEditsArePure() {
        var tagsBefore = item(CATALOG, "PAT_GENDER").tags();
        CatalogEdit.addTag(CATALOG, three(), "MANDATORY");
        CatalogEdit.removeTag(CATALOG, three(), "MDAT");
        CatalogEdit.addFlow(CATALOG, three(), "OUT", "DIZ");

        assertSame(tagsBefore, item(CATALOG, "PAT_GENDER").tags());
    }

    @Test
    @DisplayName("a bulk result still has to satisfy the rules, which is what the editor checks")
    void bulkCanStillProduceAnInvalidResult() {
        var domain = DataDirectory.load(DATA.resolve("example")).domain();
        var broken = CatalogEdit.addTag(CATALOG, Set.of("PAT_GENDER"), "NO_SUCH_TAG");

        // Nothing here validates -- that is CatalogEditor's job, and this proves it still has
        // something to catch.
        assertTrue(Validator.validateCatalog(broken, domain).errorCodes().contains("C3"));
    }
}
