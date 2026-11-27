package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LegacyMigrationTest {

    /** Exactly the shape GenreLab 1.x wrote. */
    private static final String LEGACY_ITEM =
            """
            {"items": [{
              "name": "SAMPLE_ID",
              "descriptions": [{"lang": "de", "desc": "Proben-ID"}, {"lang": "en", "desc": "Sample ID"}],
              "aliases": ["SAMPLEID"],
              "entities": ["MASTER_SAMPLE", "ALIQUOT"],
              "documentation": [{"lang": "de", "docItems": [
                 {"type": "DESC_SHORT", "value": "Eindeutige Proben-ID", "tags": []},
                 {"type": "DESC", "value": "Format: ...", "reference": "MASTER_SAMPLE", "tags": []}
              ]}],
              "dataNodes": {
                "IN": [
                  {"type": "KIS", "descriptions": [], "entities": [], "from": "PROP_INTERFACE", "to": "NONE"},
                  {"type": "LIQUID_LIMS", "descriptions": [], "entities": ["PATIENT"]}
                ],
                "OUT": [{"type": "FORSCHUNGSNETZ", "descriptions": [], "entities": ["PATIENT"], "to": "DIZ"}],
                "MANUAL_IN": []
              },
              "tags": ["TISSUE", "LIQUID"]
            }]}
            """;

    private static LegacyMigration.Report migrate(String json) {
        try {
            JsonNode tree = DataDirectory.jsonMapper().readTree(json);
            return LegacyMigration.migrate(tree, "BIOBANK");
        } catch (Exception cause) {
            throw new AssertionError("fixture is not valid JSON", cause);
        }
    }

    private static Catalog.Item migratedItem() {
        return migrate(LEGACY_ITEM).catalog().items().get(0);
    }

    @Test
    @DisplayName("sets the target domain and schema version")
    void setsDomain() {
        var catalog = migrate(LEGACY_ITEM).catalog();
        assertEquals("BIOBANK", catalog.domain());
        assertEquals(Catalog.CURRENT_SCHEMA_VERSION, catalog.schemaVersion());
    }

    @Test
    @DisplayName("maps name to id and descriptions to a label map")
    void mapsLabels() {
        var item = migratedItem();
        assertEquals("SAMPLE_ID", item.id());
        assertEquals(Map.of("de", "Proben-ID", "en", "Sample ID"), item.label().values());
    }

    @Test
    @DisplayName("flattens documentation to one level, keeping the language on each entry")
    void flattensDocumentation() {
        var docs = migratedItem().documentation();
        assertEquals(2, docs.size());
        assertEquals("de", docs.get(0).lang());
        assertEquals("DESC_SHORT", docs.get(0).type());
        assertEquals("Eindeutige Proben-ID", docs.get(0).value());
    }

    @Test
    @DisplayName("renames docItem.reference to entity")
    void renamesReference() {
        assertEquals("MASTER_SAMPLE", migratedItem().documentation().get(1).entity());
    }

    @Test
    @DisplayName("flattens the dataNodes map into flows carrying their mode")
    void flattensFlows() {
        var flows = migratedItem().flows();
        assertEquals(3, flows.size());
        assertEquals(
                List.of("IN/KIS", "IN/LIQUID_LIMS", "OUT/FORSCHUNGSNETZ"),
                flows.stream().map(f -> f.mode() + "/" + f.system()).toList());
    }

    @Test
    @DisplayName("drops a transfer mode that held no nodes")
    void dropsEmptyMode() {
        assertFalse(migratedItem().flows().stream().anyMatch(f -> f.mode().equals("MANUAL_IN")));
    }

    @Test
    @DisplayName("omits from/to when the legacy node did not set them")
    void omitsAbsentEdges() {
        var flows = migratedItem().flows();
        var liquid = flows.stream().filter(f -> f.system().equals("LIQUID_LIMS")).findFirst().orElseThrow();
        assertNull(liquid.from());
        assertNull(liquid.to());

        var kis = flows.stream().filter(f -> f.system().equals("KIS")).findFirst().orElseThrow();
        assertEquals("PROP_INTERFACE", kis.from());
        assertEquals("NONE", kis.to());
    }

    @Test
    @DisplayName("migrates faithfully and reports suspect data instead of repairing it")
    void faithfulWithNotes() {
        var report = migrate(LEGACY_ITEM);
        var liquid = report.catalog().items().get(0).flows().stream()
                .filter(f -> f.system().equals("LIQUID_LIMS")).findFirst().orElseThrow();

        // Preserved exactly as 1.x stored it...
        assertEquals(List.of("PATIENT"), liquid.entities());
        // ...and surfaced, so the fix stays a decision the maintainer makes.
        assertEquals(2, report.notes().stream().filter(n -> n.contains("does not declare")).count());
    }

    @Test
    @DisplayName("the migrated data is then flagged by rule C5")
    void validatorCatchesWhatMigrationReported() {
        var base = Fixtures.validDomain();
        var entities = new ArrayList<>(base.entities());
        for (var id : List.of("MASTER_SAMPLE", "ALIQUOT", "PATIENT")) {
            entities.add(new Domain.EntityDef(id, Fixtures.labels("de", id, "en", id), List.of(), null));
        }
        var systems = new ArrayList<>(base.systems());
        for (var id : List.of("KIS", "LIQUID_LIMS", "FORSCHUNGSNETZ")) {
            systems.add(new Domain.SystemDef(id, Fixtures.labels("de", id, "en", id), "#ffffff", Map.of(), null));
        }
        var edges = new ArrayList<>(base.edgeTypes());
        for (var id : List.of("PROP_INTERFACE", "DIZ")) {
            edges.add(new Domain.EdgeTypeDef(id, Fixtures.labels("de", id, "en", id), null));
        }
        var tags = new ArrayList<>(base.tags());
        for (var id : List.of("TISSUE", "LIQUID")) {
            tags.add(new Domain.TagDef(id, Fixtures.labels("de", id, "en", id), null, null));
        }
        var docTypes = new ArrayList<>(base.docTypes());
        for (var id : List.of("DESC_SHORT", "DESC")) {
            docTypes.add(new Domain.DocTypeDef(id, Fixtures.labels("de", id, "en", id), null, 0));
        }

        var domain = new Domain(base.id(), base.schemaVersion(), base.label(), base.languages(),
                base.defaultLanguage(), base.centralSystem(), entities, base.transferModes(), edges, systems,
                tags, docTypes);

        assertTrue(Validator.validateCatalog(migrate(LEGACY_ITEM).catalog(), domain).errorCodes().contains("C5"));
    }

    @Test
    @DisplayName("skips an item with no name rather than emitting a broken one")
    void skipsNamelessItem() {
        var report = migrate("{\"items\": [{\"descriptions\": []}]}");
        assertEquals(List.of(), report.catalog().items());
        assertTrue(report.notes().stream().anyMatch(n -> n.contains("no 'name'")));
    }

    @Test
    @DisplayName("reports an empty legacy file instead of failing")
    void reportsEmptyFile() {
        var report = migrate("{\"items\": []}");
        assertEquals(List.of(), report.catalog().items());
        assertTrue(report.notes().stream().anyMatch(n -> n.contains("no items")));
    }
}
