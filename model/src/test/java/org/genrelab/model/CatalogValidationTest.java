package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CatalogValidationTest {

    private static final Domain DOMAIN = Fixtures.validDomain();

    private static ValidationResult check(Catalog catalog) {
        return Validator.validateCatalog(catalog, DOMAIN);
    }

    /** Rebuild the fixture item with one field replaced, keeping the test to one visible change. */
    private static Catalog.Item item(
            List<String> entities, List<String> tags, List<Catalog.DocEntry> docs, List<Catalog.Flow> flows) {
        var base = Fixtures.validItem();
        return new Catalog.Item(base.id(), base.label(), base.aliases(), entities, tags, docs, flows, Map.of());
    }

    @Test
    @DisplayName("a valid catalog passes with no warnings")
    void validCatalogPasses() {
        var result = check(Fixtures.validCatalog());
        assertEquals(List.of(), result.errors());
        assertEquals(List.of(), result.warnings());
    }

    @Test
    @DisplayName("C1: a duplicate item id is reported")
    void c1Duplicate() {
        var catalog = new Catalog("TESTDOMAIN", 1, List.of(Fixtures.validItem(), Fixtures.validItem()));
        assertTrue(check(catalog).errorCodes().contains("C1"));
    }

    @Test
    @DisplayName("C2: an unknown entity on an item is reported")
    void c2UnknownEntity() {
        var catalog = Fixtures.catalogOf(item(List.of("GHOST"), List.of(), List.of(), List.of()));
        assertTrue(check(catalog).errorCodes().contains("C2"));
    }

    @Test
    @DisplayName("C3: an unknown tag is reported on an item and on a doc entry")
    void c3UnknownTag() {
        var onItem = Fixtures.catalogOf(item(List.of("ROOT"), List.of("GHOST"), List.of(), List.of()));
        assertTrue(check(onItem).errorCodes().contains("C3"));

        var onDoc = Fixtures.catalogOf(item(List.of("ROOT"), List.of(),
                List.of(new Catalog.DocEntry("de", "NOTE", "text", null, List.of("GHOST"))), List.of()));
        assertTrue(check(onDoc).errorCodes().contains("C3"));
    }

    @Test
    @DisplayName("C4: unknown mode, system and edge references on a flow are each reported")
    void c4UnknownFlowRefs() {
        var flow = new Catalog.Flow("GHOST", "GHOST", List.of(), "GHOST", "GHOST", null);
        var result = check(Fixtures.catalogOf(item(List.of("ROOT"), List.of(), List.of(), List.of(flow))));
        assertTrue(result.errorCodes().contains("C4"));
        assertEquals(4, result.errors().stream().filter(f -> f.code().equals("C4")).count());
    }

    @Test
    @DisplayName("C5: a flow scoped to an entity the item does not declare is reported")
    void c5FlowOutsideDeclaredEntities() {
        // The shape 1.x's SAMPLE_ID had: declared on one entity, flows scoped to another, so the
        // flow silently never rendered anywhere.
        var flow = new Catalog.Flow("IN", "SOURCE", List.of("CHILD"), null, null, null);
        var result = check(Fixtures.catalogOf(item(List.of("ROOT"), List.of(), List.of(), List.of(flow))));

        assertTrue(result.errorCodes().contains("C5"));
        assertTrue(result.errors().stream().anyMatch(f -> f.message().contains("can never render")));
    }

    @Test
    @DisplayName("C5: an empty entity list is the wildcard, not an error")
    void c5WildcardIsFine() {
        var catalog = Fixtures.catalogOf(
                item(List.of("ROOT"), List.of(), List.of(), List.of(Catalog.Flow.of("IN", "SOURCE"))));
        assertFalse(check(catalog).errorCodes().contains("C5"));
    }

    @Test
    @DisplayName("C6: an unknown documentation type is reported")
    void c6UnknownDocType() {
        var catalog = Fixtures.catalogOf(item(List.of("ROOT"), List.of(),
                List.of(new Catalog.DocEntry("de", "GHOST", "text", null, List.of())), List.of()));
        assertTrue(check(catalog).errorCodes().contains("C6"));
    }

    @Test
    @DisplayName("C6: documentation in an undeclared language is reported")
    void c6UnknownDocLanguage() {
        var catalog = Fixtures.catalogOf(item(List.of("ROOT"), List.of(),
                List.of(new Catalog.DocEntry("fr", "NOTE", "texte", null, List.of())), List.of()));
        assertTrue(check(catalog).errorCodes().contains("C6"));
    }

    @Test
    @DisplayName("C6: documentation scoped to an entity the item does not declare is reported")
    void c6DocOutsideDeclaredEntities() {
        var catalog = Fixtures.catalogOf(item(List.of("ROOT"), List.of(),
                List.of(new Catalog.DocEntry("de", "NOTE", "text", "CHILD", List.of())), List.of()));
        assertTrue(check(catalog).errorCodes().contains("C6"));
    }

    @Test
    @DisplayName("C7: a catalog written against another domain is reported")
    void c7WrongDomain() {
        var catalog = new Catalog("OTHERDOMAIN", 1, List.of(Fixtures.validItem()));
        assertTrue(check(catalog).errorCodes().contains("C7"));
    }

    @Test
    @DisplayName("C8: a missing translation warns rather than errors")
    void c8MissingTranslationWarns() {
        var base = Fixtures.validItem();
        var partial = new Catalog.Item(base.id(), Fixtures.labels("de", "nur deutsch"), base.aliases(),
                base.entities(), base.tags(), base.documentation(), base.flows(), base.meta());

        var result = check(Fixtures.catalogOf(partial));
        assertEquals(List.of(), result.errors());
        assertTrue(result.warningCodes().contains("C8"));
    }

    @Test
    @DisplayName("C9: two flows for the same mode and system are reported")
    void c9DuplicateFlow() {
        var flows = List.of(
                new Catalog.Flow("IN", "SOURCE", List.of(), null, "WIRE", null),
                new Catalog.Flow("IN", "SOURCE", List.of(), null, "NONE", null));
        assertTrue(check(Fixtures.catalogOf(item(List.of("ROOT"), List.of(), List.of(), flows)))
                .errorCodes().contains("C9"));
    }

    @Test
    @DisplayName("C9: the same system on different modes is allowed")
    void c9DifferentModesAreFine() {
        var flows = List.of(Catalog.Flow.of("IN", "SOURCE"), Catalog.Flow.of("OUT", "SOURCE"));
        assertFalse(check(Fixtures.catalogOf(item(List.of("ROOT"), List.of(), List.of(), flows)))
                .errorCodes().contains("C9"));
    }

    @Test
    @DisplayName("C10: item ids tolerate the conventions source systems impose")
    void c10ItemIdShapes() {
        for (var id : List.of("PATIENTID", "patient.birthDate", "sample-id", "PAT_SURNAME")) {
            var base = Fixtures.validItem();
            var renamed = new Catalog.Item(id, base.label(), base.aliases(), base.entities(), base.tags(),
                    base.documentation(), base.flows(), base.meta());
            assertFalse(check(Fixtures.catalogOf(renamed)).errorCodes().contains("C10"), id);
        }

        var base = Fixtures.validItem();
        var bad = new Catalog.Item("9lives", base.label(), base.aliases(), base.entities(), base.tags(),
                base.documentation(), base.flows(), base.meta());
        assertTrue(check(Fixtures.catalogOf(bad)).errorCodes().contains("C10"));
    }

    @Test
    @DisplayName("C11: a documentation entry with no text is reported")
    void c11BlankDoc() {
        var catalog = Fixtures.catalogOf(item(List.of("ROOT"), List.of(),
                List.of(new Catalog.DocEntry("de", "NOTE", "   ", null, List.of())), List.of()));
        assertTrue(check(catalog).errorCodes().contains("C11"));
    }

    @Test
    @DisplayName("C12: an item declaring no entities is reported")
    void c12NoEntities() {
        var catalog = Fixtures.catalogOf(item(List.of(), List.of(), List.of(), List.of()));
        assertTrue(check(catalog).errorCodes().contains("C12"));
    }
}
