package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DomainValidationTest {

    @Test
    @DisplayName("a well-formed domain passes")
    void validDomainPasses() {
        assertEquals(List.of(), Validator.validateDomain(Fixtures.validDomain()).errors());
    }

    @Test
    @DisplayName("D1: a duplicate id within one kind is reported")
    void d1Duplicate() {
        var domain = Fixtures.plusEntities(
                Fixtures.validDomain(),
                new Domain.EntityDef("ROOT", Fixtures.labels("de", "x", "en", "x"), List.of(), null));
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D1"));
    }

    @Test
    @DisplayName("D1: the same id across different kinds is allowed")
    void d1AcrossKindsIsFine() {
        // The biobank domain legitimately has MANUAL_IN as both a transfer mode and an edge type.
        var base = Fixtures.validDomain();
        var modes = new ArrayList<>(base.transferModes());
        modes.add(new Domain.TransferModeDef("SHARED", Fixtures.labels("de", "s", "en", "s"), Direction.IN));
        var edges = new ArrayList<>(base.edgeTypes());
        edges.add(new Domain.EdgeTypeDef("SHARED", Fixtures.labels("de", "s", "en", "s"), null));

        var domain = new Domain(base.id(), base.schemaVersion(), base.label(), base.languages(),
                base.defaultLanguage(), base.centralSystem(), base.entities(), modes, edges, base.systems(), base.tags(), base.docTypes());

        assertFalse(Validator.validateDomain(domain).errorCodes().contains("D1"));
    }

    @Test
    @DisplayName("D2: an unresolved parent is reported")
    void d2UnresolvedParent() {
        var domain = Fixtures.withEntities(Fixtures.validDomain(), List.of(
                new Domain.EntityDef("ROOT", Fixtures.labels("de", "w", "en", "r"), List.of(), null),
                new Domain.EntityDef("CHILD", Fixtures.labels("de", "k", "en", "c"), List.of("GHOST"), null)));
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D2"));
    }

    @Test
    @DisplayName("D3: a cycle in the entity hierarchy is reported")
    void d3Cycle() {
        var domain = Fixtures.withEntities(Fixtures.validDomain(), List.of(
                new Domain.EntityDef("ROOT", Fixtures.labels("de", "w", "en", "r"), List.of("CHILD"), null),
                new Domain.EntityDef("CHILD", Fixtures.labels("de", "k", "en", "c"), List.of("ROOT"), null)));
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D3"));
    }

    @Test
    @DisplayName("D3: an entity with two parents is a DAG, not a cycle")
    void d3DagIsFine() {
        var domain = Fixtures.withEntities(Fixtures.validDomain(), List.of(
                new Domain.EntityDef("ROOT", Fixtures.labels("de", "w", "en", "r"), List.of(), null),
                new Domain.EntityDef("SECOND", Fixtures.labels("de", "z", "en", "z"), List.of(), null),
                new Domain.EntityDef("CHILD", Fixtures.labels("de", "k", "en", "c"), List.of("ROOT", "SECOND"), null)));
        assertFalse(Validator.validateDomain(domain).errorCodes().contains("D3"));
    }

    @Test
    @DisplayName("D4: a default edge naming an unknown mode or edge type is reported twice")
    void d4UnknownDefaults() {
        var base = Fixtures.validDomain();
        var systems = List.of(new Domain.SystemDef(
                "SOURCE", base.systems().get(0).label(), "#112233",
                Map.of("GHOST_MODE", "WIRE", "IN", "GHOST_EDGE"), null));
        var domain = new Domain(base.id(), base.schemaVersion(), base.label(), base.languages(),
                base.defaultLanguage(), base.centralSystem(), base.entities(), base.transferModes(),
                base.edgeTypes(), systems,
                base.tags(), base.docTypes());

        var result = Validator.validateDomain(domain);
        assertTrue(result.errorCodes().contains("D4"));
        assertEquals(2, result.errors().stream().filter(f -> f.code().equals("D4")).count());
    }

    @Test
    @DisplayName("D5: a label missing a declared language is reported")
    void d5MissingLabel() {
        var domain = Fixtures.withEntities(Fixtures.validDomain(), List.of(
                new Domain.EntityDef("ROOT", Fixtures.labels("de", "nur deutsch"), List.of(), null)));
        assertTrue(Validator.validateDomain(domain).warningCodes().contains("D5"));
    }

    @Test
    @DisplayName("D5: an empty-string label counts as missing")
    void d5EmptyLabel() {
        var domain = Fixtures.withEntities(Fixtures.validDomain(), List.of(
                new Domain.EntityDef("ROOT", Fixtures.labels("de", "da", "en", ""), List.of(), null)));
        assertTrue(Validator.validateDomain(domain).warningCodes().contains("D5"));
    }

    @Test
    @DisplayName("D6: a defaultLanguage that is not declared is reported")
    void d6UnknownDefaultLanguage() {
        var base = Fixtures.validDomain();
        var domain = new Domain(base.id(), base.schemaVersion(), base.label(), base.languages(), "fr",
                base.centralSystem(), base.entities(), base.transferModes(), base.edgeTypes(), base.systems(), base.tags(),
                base.docTypes());
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D6"));
    }

    @Test
    @DisplayName("D7: a concept id that is not UPPER_SNAKE_CASE is reported")
    void d7BadConceptId() {
        var domain = Fixtures.withEntities(Fixtures.validDomain(), List.of(
                new Domain.EntityDef("lowerCase", Fixtures.labels("de", "x", "en", "x"), List.of(), null)));
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D7"));
    }

    @Test
    @DisplayName("D8: a colour that is not 6-digit hex is reported")
    void d8BadColour() {
        var base = Fixtures.validDomain();
        var systems = List.of(new Domain.SystemDef(
                "SOURCE", base.systems().get(0).label(), "MistyRose", Map.of(), null));
        var domain = new Domain(base.id(), base.schemaVersion(), base.label(), base.languages(),
                base.defaultLanguage(), base.centralSystem(), base.entities(), base.transferModes(),
                base.edgeTypes(), systems,
                base.tags(), base.docTypes());
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D8"));
    }

    @Test
    @DisplayName("D9: a malformed language code is reported")
    void d9BadLanguageCode() {
        var base = Fixtures.validDomain();
        var domain = new Domain(base.id(), base.schemaVersion(), base.label(), List.of("de", "English"), "de",
                base.centralSystem(), base.entities(), base.transferModes(), base.edgeTypes(), base.systems(), base.tags(),
                base.docTypes());
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D9"));
    }

    @Test
    @DisplayName("D10: a centralSystem that is not a declared system is reported")
    void d10UnknownCentralSystem() {
        var base = Fixtures.validDomain();
        var domain = new Domain(base.id(), base.schemaVersion(), base.label(), base.languages(),
                base.defaultLanguage(), "GHOST", base.entities(), base.transferModes(), base.edgeTypes(),
                base.systems(), base.tags(), base.docTypes());
        assertTrue(Validator.validateDomain(domain).errorCodes().contains("D10"));
    }

    @Test
    @DisplayName("the index resolves by id and derives children and roots")
    void indexing() {
        var index = DomainIndex.of(Fixtures.validDomain());
        assertEquals("Child", index.entities().get("CHILD").label().get("en"));
        assertEquals(List.of("CHILD"), index.children().get("ROOT"));
        assertEquals(List.of("ROOT"), index.roots());
    }
}
