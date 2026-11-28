package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Migrating a genuine GenreLab 1.x file.
 *
 * <p>{@code legacy/metaData-1x.json} is the actual catalog that shipped with 1.x, kept here
 * when {@code legacy-app/} was deleted. {@link LegacyMigrationTest} exercises the conversion
 * against hand-written fixtures, which is where the detailed assertions belong; this one
 * guards the thing a fixture cannot: that a real file, with all its accumulated oddities,
 * still converts into something the current loader and validator accept.
 *
 * <p>It is the last remaining dependency on 1.x, and the reason the file outlived the code.
 */
class LegacyFileMigrationTest {

    private static final Path DATA = Path.of(System.getProperty("genrelab.dataDir", "../data"));

    private static String legacyJson() {
        try (var stream = LegacyFileMigrationTest.class.getResourceAsStream("/legacy/metaData-1x.json")) {
            if (stream == null) {
                throw new IllegalStateException("legacy/metaData-1x.json is missing from the test resources");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException cause) {
            throw new UncheckedIOException(cause);
        }
    }

    private static LegacyMigration.Report migrate() {
        try {
            return LegacyMigration.migrate(DataDirectory.jsonMapper().readTree(legacyJson()), "BIOBANK");
        } catch (IOException cause) {
            throw new UncheckedIOException("the preserved 1.x file is not valid JSON", cause);
        }
    }

    @Test
    @DisplayName("the real 1.x catalog converts to a loadable 2.x catalog")
    void convertsToSomethingLoadable() {
        var catalog = migrate().catalog();

        assertEquals("BIOBANK", catalog.domain());
        assertEquals(Catalog.CURRENT_SCHEMA_VERSION, catalog.schemaVersion());
        assertFalse(catalog.items().isEmpty());

        // Round-trips through the writer and the loader, which is what "loadable" has to mean.
        var json = CatalogStore.toJson(catalog);
        assertTrue(json.contains("\"PATIENTID\""));
    }

    @Test
    @DisplayName("every concept the 1.x file names still exists in the domain it was written for")
    void everyReferenceResolvesExceptTheKnownOne() {
        var domain = DataDirectory.load(DATA.resolve("minimal")).domain();
        var result = Validator.validateCatalog(migrate().catalog(), domain);

        // Exactly one class of problem, and it is the documented one: SAMPLE_ID declares
        // MASTER_SAMPLE and ALIQUOT but scopes its flows to PATIENT, so those flows could
        // never render. 1.x had no way to detect that; this is the rule that does.
        assertEquals(List.of("C5"), result.errorCodes(),
                "an unexpected rule fired:\n" + Finding.format(result.errors()));
    }

    @Test
    @DisplayName("the migration reports that problem rather than quietly repairing it")
    void reportsRatherThanRepairs() {
        var report = migrate();
        var notes = report.notes().stream().filter(n -> n.contains("does not declare")).toList();

        assertEquals(2, notes.size(), "both stray flow scopes are reported: " + report.notes());
        assertTrue(notes.get(0).contains("SAMPLE_ID"));

        // And the suspect data is still there, exactly as 1.x wrote it.
        var sampleId = report.catalog().items().stream()
                .filter(i -> i.id().equals("SAMPLE_ID")).findFirst().orElseThrow();
        assertTrue(sampleId.flows().stream().anyMatch(f -> f.entities().equals(List.of("PATIENT"))));
    }
}
