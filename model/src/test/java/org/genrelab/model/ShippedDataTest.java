package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The shipped fixtures are the first thing a newcomer -- or an agent -- runs. If they do not
 * load and validate, nothing else in the repository can be trusted, so this is the test worth
 * reading before any other.
 *
 * <p>There are two on purpose:
 * <ul>
 *   <li>{@code data/minimal} -- five items, the output of migrating the 1.x sample. Small
 *       enough to read in full when debugging the loader.
 *   <li>{@code data/example} -- a realistic posture modelled on the publicly documented MII
 *       Kerndatensatz, large enough to exercise filtering, diagram layout and performance.
 * </ul>
 */
class ShippedDataTest {

    static final Path DATA = Path.of(System.getProperty("genrelab.dataDir", "../data"));

    /** Every directory under {@code data/}, so a new fixture is covered without editing this. */
    static Stream<Path> fixtures() throws IOException {
        try (var entries = Files.list(DATA)) {
            return entries.filter(Files::isDirectory).sorted().toList().stream();
        }
    }

    @ParameterizedTest(name = "{0} loads and satisfies every rule")
    @MethodSource("fixtures")
    void fixtureIsValid(Path dir) {
        var loaded = DataDirectory.load(dir);
        var result = Validator.validate(loaded.domain(), loaded.catalog());
        assertEquals("", Finding.format(result.errors()), dir + " must have no errors");
        assertTrue(result.isValid());
    }

    @ParameterizedTest(name = "{0} is internally consistent")
    @MethodSource("fixtures")
    void fixtureIsSelfConsistent(Path dir) {
        var loaded = DataDirectory.load(dir);
        var domain = loaded.domain();

        assertEquals(domain.id(), loaded.catalog().domain(), "catalog targets its own domain");
        assertFalse(loaded.catalog().items().isEmpty(), "a fixture with no items proves nothing");
        assertTrue(
                domain.systems().stream().anyMatch(s -> s.id().equals(domain.centralSystem())),
                "centralSystem resolves");
    }

    @Test
    @DisplayName("the MII fixture has the shape that makes it a useful development posture")
    void miiFixtureIsRealistic() {
        var loaded = DataDirectory.load(DATA.resolve("example"));
        var domain = loaded.domain();
        var catalog = loaded.catalog();

        assertEquals("MII_BIOBANK", domain.id());
        assertEquals("BIOBANK_LIMS", domain.centralSystem());

        // Enough breadth that diagram layout and filtering are actually exercised. These are
        // lower bounds, not exact counts, so adding to the fixture does not break the test.
        assertTrue(catalog.items().size() >= 50, "items: " + catalog.items().size());
        assertTrue(domain.entities().size() >= 12, "entities: " + domain.entities().size());
        assertTrue(domain.systems().size() >= 6, "systems: " + domain.systems().size());

        // Depth, so the recursive entity rendering has something to recurse into:
        // DIAGNOSIS -> TUMOR -> TNM_CLASSIFICATION.
        var index = DomainIndex.of(domain);
        assertTrue(index.children().get("DIAGNOSIS").contains("TUMOR"));
        assertTrue(index.children().get("TUMOR").contains("TNM_CLASSIFICATION"));

        // Several roots, so there is more than one top-level diagram.
        assertTrue(index.roots().size() >= 5, "roots: " + index.roots());
    }

    @Test
    @DisplayName("the MII fixture keeps a few untranslated labels, so warnings stay visible")
    void miiFixtureExercisesWarnings() {
        var loaded = DataDirectory.load(DATA.resolve("example"));
        var result = Validator.validate(loaded.domain(), loaded.catalog());

        assertTrue(result.isValid(), "warnings must not be errors");
        assertEquals(List.of("C8"), result.warningCodes());
        assertFalse(result.warnings().isEmpty(), "the fixture should still produce warnings");
    }

    @Test
    @DisplayName("the minimal fixture still describes the 1.x biobank domain")
    void minimalFixtureIsTheMigratedOne() {
        var loaded = DataDirectory.load(DATA.resolve("minimal"));
        var domain = loaded.domain();

        assertEquals("BIOBANK", domain.id());
        assertEquals(List.of("de", "en"), domain.languages());
        assertEquals(
                List.of("LIQUID_LIMS", "FORSCHUNGSNETZ", "KIS"),
                domain.systems().stream().map(Domain.SystemDef::id).toList());
    }

    @ParameterizedTest(name = "{0} is already in canonical form")
    @MethodSource("fixtures")
    void catalogsAreCanonical(Path dir) throws IOException {
        // A catalog formatted any other way is rewritten wholesale by the first edit, burying
        // a one-line change in a thousand-line diff -- which is exactly what happened the
        // first time a bulk edit ran against a fixture generated by a script. `./gradlew
        // :model:run --args="format <file>"` fixes a file that fails this.
        try (var files = Files.list(dir)) {
            for (var file : files.filter(f -> f.getFileName().toString().endsWith(".catalog.json")).toList()) {
                assertEquals(
                        CatalogStore.toJson(DataDirectory.loadCatalog(file)),
                        Files.readString(file),
                        file + " is not canonical; run the format command on it");
            }
        }
    }

    @ParameterizedTest(name = "{0}'s domain is in canonical form and survives a round trip")
    @MethodSource("fixtures")
    void domainsAreCanonical(Path dir) throws IOException {
        // The domain is written by the editor like the catalog, so the same reasoning holds:
        // a file in any other form would be rewritten wholesale by the first edit. Reading and
        // writing must also lose nothing -- the reasoning that used to sit in YAML comments
        // is in note fields now, and a comment would not survive this.
        try (var files = Files.list(dir)) {
            var domains = files.filter(f -> f.getFileName().toString().contains(".domain.")).toList();
            assertEquals(1, domains.size(), dir.toString());
            for (var file : domains) {
                var text = Files.readString(file);
                var domain = DataDirectory.loadDomain(file);
                assertEquals(DomainStore.toText(domain, file), text,
                        file + " is not canonical; run the format command on it");
                assertFalse(text.lines().anyMatch(line -> line.stripLeading().startsWith("#")),
                        file + " has a comment, which the next save would drop; make it a note");
                var copy = Files.createTempFile("domain", file.getFileName().toString());
                try {
                    DomainStore.write(copy, domain, null);
                    assertEquals(domain, DataDirectory.loadDomain(copy));
                } finally {
                    Files.deleteIfExists(copy);
                }
            }
        }
    }

    @Test
    @DisplayName("a directory with no domain file gives a clear error")
    void emptyDirectory(@TempDir Path empty) {
        var failure = assertThrows(DataDirectory.LoadException.class, () -> DataDirectory.load(empty));
        assertTrue(failure.getMessage().contains("no domain definition"), failure.getMessage());
    }

    @Test
    @DisplayName("two domain files in one directory is an error, not a silent pick")
    void ambiguousDirectory(@TempDir Path dir) throws Exception {
        var source = DATA.resolve("minimal").resolve("biobank.domain.yaml");
        Files.copy(source, dir.resolve("a.domain.yaml"));
        Files.copy(source, dir.resolve("b.domain.yaml"));

        var failure = assertThrows(DataDirectory.LoadException.class, () -> DataDirectory.load(dir));
        assertTrue(failure.getMessage().contains("expected exactly one"), failure.getMessage());
    }

    @Test
    @DisplayName("an unknown property in a domain file is rejected rather than ignored")
    void unknownPropertyRejected(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("x.domain.yaml"), """
                id: X
                schemaVersion: 1
                label: {de: x, en: x}
                languages: [de, en]
                defaultLanguage: de
                centralSystem: S
                entites: []
                entities: [{id: E, label: {de: e, en: e}}]
                transferModes: [{id: IN, label: {de: i, en: i}, direction: in}]
                edgeTypes: [{id: W, label: {de: w, en: w}}]
                systems: [{id: S, label: {de: s, en: s}, color: "#000000"}]
                docTypes: [{id: N, label: {de: n, en: n}}]
                """);
        assertThrows(DataDirectory.LoadException.class, () -> DataDirectory.loadDomain(dir.resolve("x.domain.yaml")));
    }

    @Test
    @DisplayName("an unsupported schemaVersion is refused")
    void unsupportedSchemaVersion(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("x.catalog.json"), """
                {"domain": "X", "schemaVersion": 99, "items": []}
                """);
        var failure = assertThrows(
                DataDirectory.LoadException.class, () -> DataDirectory.loadCatalog(dir.resolve("x.catalog.json")));
        assertTrue(failure.getMessage().contains("schemaVersion 99"), failure.getMessage());
    }

    @Test
    @DisplayName("absent collections load as empty, never null")
    void absentCollectionsBecomeEmpty(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("x.catalog.json"), """
                {"domain": "X", "schemaVersion": 1,
                 "items": [{"id": "A", "label": {"de": "a"}, "entities": ["E"]}]}
                """);
        var item = DataDirectory.loadCatalog(dir.resolve("x.catalog.json")).items().get(0);

        assertEquals(List.of(), item.aliases());
        assertEquals(List.of(), item.tags());
        assertEquals(List.of(), item.documentation());
        assertEquals(List.of(), item.flows());
        assertTrue(item.meta().isEmpty());
    }
}
