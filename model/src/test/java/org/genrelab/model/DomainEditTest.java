package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.genrelab.model.DomainEdit.Kind;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DomainEditTest {

    private static final Domain DOMAIN = Fixtures.validDomain();

    @Test
    @DisplayName("an edited definition keeps its place; order is what the sidebar and legend show")
    void replaceKeepsPosition() {
        var edited = DomainEdit.upsert(DOMAIN, new Domain.EdgeTypeDef("WIRE",
                Localized.of("de", "Kabel", "en", "Cable"), null, "renamed"));
        assertEquals(List.of("WIRE", "NONE"), edited.edgeTypes().stream().map(Domain.EdgeTypeDef::id).toList());
        assertEquals("renamed", edited.edgeTypes().get(0).note());
        assertEquals(DOMAIN.systems(), edited.systems(), "nothing else changes");
    }

    @Test
    @DisplayName("a new definition is added last")
    void newGoesLast() {
        var added = DomainEdit.upsert(DOMAIN, new Domain.SystemDef("SINK",
                Localized.of("de", "Senke", "en", "Sink"), "#445566", Map.of(), null));
        assertEquals(List.of("SOURCE", "SINK"), added.systems().stream().map(Domain.SystemDef::id).toList());
        assertTrue(DomainEdit.has(added, Kind.SYSTEMS, "SINK"));
    }

    @Test
    @DisplayName("deleting leaves what refers to it for validation to report, not silently removed")
    void deleteLeavesReferences() {
        var without = DomainEdit.delete(DOMAIN, Kind.ENTITIES, "ROOT");
        assertFalse(DomainEdit.has(without, Kind.ENTITIES, "ROOT"));
        assertEquals(List.of("ROOT"), without.entities().get(0).parents(), "CHILD still names its parent");
        assertTrue(Validator.validateDomain(without).errors().stream().anyMatch(f -> f.code().equals("D2")));
    }

    @Test
    @DisplayName("every kind can be found by the key the file and the URLs use")
    void kindsByKey() {
        for (var kind : Kind.values()) {
            assertEquals(kind, Kind.of(kind.key()));
        }
        assertEquals(null, Kind.of("nonsense"));
    }

    @Test
    @DisplayName("the domain's own fields change without touching its lists")
    void header() {
        var edited = DomainEdit.withHeader(DOMAIN, Localized.of("de", "Neu", "en", "New"), "why", List.of("de", "en"),
                "en", "SOURCE");
        assertEquals("why", edited.note());
        assertEquals("en", edited.defaultLanguage());
        assertEquals(DOMAIN.entities(), edited.entities());
    }

    @Test
    @DisplayName("creating appends without looking, so a taken id is a duplicate D1 refuses, not an overwrite")
    void addLeavesDuplicatesToD1() {
        var twice = DomainEdit.add(DOMAIN, new Domain.TagDef("MARKED", Localized.of("de", "Neu", "en", "New"), null, null));
        assertEquals(2, twice.tags().size());
        assertEquals("Markiert", twice.tags().get(0).label().get("de"), "the existing one is untouched");
        assertTrue(Validator.validateDomain(twice).errorCodes().contains("D1"));
    }

    @Test
    @DisplayName("a refused delete names what still refers to the definition")
    void referencesNamed() {
        var found = Validator.validateDomain(DomainEdit.delete(DOMAIN, Kind.EDGE_TYPES, "WIRE")).errors();
        assertTrue(found.stream().anyMatch(f -> f.code().equals("D4") && f.message().contains("SOURCE")), found.toString());
    }
}
