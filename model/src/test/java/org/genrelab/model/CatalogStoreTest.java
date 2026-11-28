package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CatalogStoreTest {

    private static final Path DATA = Path.of(System.getProperty("genrelab.dataDir", "../data"));

    @Test
    @DisplayName("what is written loads back identical")
    void roundTrips(@TempDir Path dir) {
        var original = DataDirectory.loadCatalog(DATA.resolve("example").resolve("mii.catalog.json"));
        var file = dir.resolve("out.catalog.json");

        CatalogStore.write(file, original, null);
        assertEquals(original, DataDirectory.loadCatalog(file));
    }

    @Test
    @DisplayName("writing the same catalog twice produces identical bytes")
    void outputIsStable() throws Exception {
        var catalog = Fixtures.validCatalog();
        assertEquals(CatalogStore.toJson(catalog), CatalogStore.toJson(catalog));

        // And the serialisation does not depend on having been loaded from a file.
        var viaFile = Files.createTempFile("genrelab", ".json");
        try {
            CatalogStore.write(viaFile, catalog, null);
            assertEquals(CatalogStore.toJson(catalog), Files.readString(viaFile));
        } finally {
            Files.deleteIfExists(viaFile);
        }
    }

    @Test
    @DisplayName("label key order survives a round trip, so saving twice is byte-identical")
    void labelOrderIsStable(@TempDir Path dir) throws Exception {
        // Map.copyOf returns an unordered map; using it here made the same labels serialise
        // with the keys in different orders between writes, churning the Git diff.
        var item = new Catalog.Item("A",
                Localized.of("de", "deutsch", "en", "english"),
                List.of(), List.of("E"), List.of(), List.of(), List.of(), Map.of());
        var catalog = new Catalog("D", 1, List.of(item));

        var json = CatalogStore.toJson(catalog);
        assertTrue(json.indexOf("\"de\"") < json.indexOf("\"en\""), "declared order is kept:\n" + json);

        var file = dir.resolve("a.catalog.json");
        CatalogStore.write(file, catalog, null);
        var reloaded = DataDirectory.loadCatalog(file);

        // And the order survives loading, so a save after a load does not reshuffle it.
        assertEquals(json, CatalogStore.toJson(reloaded));
        assertEquals(List.of("de", "en"), List.copyOf(reloaded.items().get(0).label().values().keySet()));
    }

    @Test
    @DisplayName("empty collections are left out, so a diff shows only real content")
    void emptyCollectionsAreOmitted() {
        var json = CatalogStore.toJson(new Catalog("D", 1, List.of(CatalogEdit.blank("A"))));
        assertFalse(json.contains("\"aliases\""));
        assertFalse(json.contains("\"flows\""));
        assertFalse(json.contains("\"meta\""));
        assertTrue(json.contains("\"id\" : \"A\""));
    }

    @Test
    @DisplayName("the revision changes when the file changes, and is null when there is none")
    void revisionTracksContent(@TempDir Path dir) {
        var file = dir.resolve("c.catalog.json");
        assertNull(CatalogStore.revision(file));

        var first = CatalogStore.write(file, Fixtures.validCatalog(), null);
        assertEquals(first, CatalogStore.revision(file));

        var changed = CatalogEdit.upsert(Fixtures.validCatalog(), CatalogEdit.blank("B"));
        var second = CatalogStore.write(file, changed, first);
        assertNotEquals(first, second);
    }

    @Test
    @DisplayName("a write refuses when the file changed underneath it")
    void staleWriteIsRefused(@TempDir Path dir) throws Exception {
        var file = dir.resolve("c.catalog.json");
        var loadedRevision = CatalogStore.write(file, Fixtures.validCatalog(), null);

        // Someone edits the file in a text editor, or a pull lands, while a page is open.
        Files.writeString(file, Files.readString(file).replace("Attribut", "Attribut (edited)"));

        var failure = assertThrows(CatalogStore.StaleWriteException.class,
                () -> CatalogStore.write(file, Fixtures.validCatalog(), loadedRevision));
        assertTrue(failure.getMessage().contains("reload"));

        // And the outside edit survives: nothing was clobbered.
        assertTrue(Files.readString(file).contains("(edited)"));
    }

    @Test
    @DisplayName("passing no expected revision skips the check, for first writes")
    void nullRevisionSkipsTheCheck(@TempDir Path dir) {
        var file = dir.resolve("c.catalog.json");
        CatalogStore.write(file, Fixtures.validCatalog(), null);
        CatalogStore.write(file, Fixtures.validCatalog(), null);
        assertTrue(CatalogStore.revision(file) != null);
    }

    @Test
    @DisplayName("no temporary file is left behind")
    void noTempFileRemains(@TempDir Path dir) throws Exception {
        var file = dir.resolve("c.catalog.json");
        CatalogStore.write(file, Fixtures.validCatalog(), null);

        try (var entries = Files.list(dir)) {
            assertEquals(List.of("c.catalog.json"),
                    entries.map(p -> p.getFileName().toString()).sorted().toList());
        }
    }

    @Test
    @DisplayName("a failed write leaves the previous file intact")
    void failedWriteDoesNotTruncate(@TempDir Path dir) throws Exception {
        var file = dir.resolve("c.catalog.json");
        CatalogStore.write(file, Fixtures.validCatalog(), null);
        var before = Files.readString(file);

        // A directory where the temporary file needs to go makes the write fail late.
        Files.createDirectory(dir.resolve("c.catalog.json.tmp"));
        assertThrows(RuntimeException.class,
                () -> CatalogStore.write(file, CatalogEdit.delete(Fixtures.validCatalog(), "ATTR_ONE"), null));

        assertEquals(before, Files.readString(file), "the catalog on disk is untouched");
    }
}
