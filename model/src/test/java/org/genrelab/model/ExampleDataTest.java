package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The shipped example is the first thing a newcomer -- or an agent -- runs. If it does not load
 * and validate, nothing else in the repository can be trusted, so this is the test worth
 * reading before any other.
 */
class ExampleDataTest {

    private static final Path EXAMPLE = Path.of(System.getProperty("genrelab.exampleDir", "../data/example"));

    @Test
    @DisplayName("the shipped example loads and satisfies every rule")
    void exampleIsValid() {
        var loaded = DataDirectory.load(EXAMPLE);
        var result = Validator.validate(loaded.domain(), loaded.catalog());
        assertEquals("", Finding.format(result.errors()), "example data must have no errors");
        assertTrue(result.isValid());
    }

    @Test
    @DisplayName("the example still describes the biobank domain the project was written for")
    void exampleDescribesBiobank() {
        var loaded = DataDirectory.load(EXAMPLE);
        var domain = loaded.domain();

        assertEquals("BIOBANK", domain.id());
        assertEquals(List.of("de", "en"), domain.languages());
        assertTrue(domain.entities().stream().anyMatch(e -> e.id().equals("MASTER_SAMPLE")));
        assertEquals(
                List.of("LIQUID_LIMS", "FORSCHUNGSNETZ", "KIS"),
                domain.systems().stream().map(Domain.SystemDef::id).toList());
        assertEquals(domain.id(), loaded.catalog().domain());
        assertFalse(loaded.catalog().items().isEmpty());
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
        Files.copy(EXAMPLE.resolve("biobank.domain.yaml"), dir.resolve("a.domain.yaml"));
        Files.copy(EXAMPLE.resolve("biobank.domain.yaml"), dir.resolve("b.domain.yaml"));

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
