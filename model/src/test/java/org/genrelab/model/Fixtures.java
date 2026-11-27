package org.genrelab.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal valid fixtures, so each test can break exactly one thing.
 *
 * <p>Kept small on purpose: a test that needs 200 lines of fixture read before one assertion
 * makes sense is not a useful test.
 */
final class Fixtures {

    static Domain validDomain() {
        return new Domain(
                "TESTDOMAIN",
                Domain.CURRENT_SCHEMA_VERSION,
                Localized.of("de", "Test", "en", "Test"),
                List.of("de", "en"),
                "de",
                "SOURCE",
                List.of(
                        new Domain.EntityDef("ROOT", Localized.of("de", "Wurzel", "en", "Root"), List.of(), null),
                        new Domain.EntityDef("CHILD", Localized.of("de", "Kind", "en", "Child"), List.of("ROOT"), null)),
                List.of(
                        new Domain.TransferModeDef("IN", Localized.of("de", "Eingehend", "en", "Inbound"), Direction.IN),
                        new Domain.TransferModeDef("OUT", Localized.of("de", "Ausgehend", "en", "Outbound"), Direction.OUT)),
                List.of(
                        new Domain.EdgeTypeDef("WIRE", Localized.of("de", "Leitung", "en", "Wire"), null),
                        new Domain.EdgeTypeDef("NONE", Localized.of("de", "keine", "en", "none"), null)),
                List.of(new Domain.SystemDef(
                        "SOURCE",
                        Localized.of("de", "Quelle", "en", "Source"),
                        "#112233",
                        Map.of("IN", "WIRE", "OUT", "NONE"),
                        null)),
                List.of(new Domain.TagDef("MARKED", Localized.of("de", "Markiert", "en", "Marked"), null, null)),
                List.of(new Domain.DocTypeDef("NOTE", Localized.of("de", "Hinweis", "en", "Note"), null, 0)));
    }

    static Catalog validCatalog() {
        return new Catalog(
                "TESTDOMAIN",
                Catalog.CURRENT_SCHEMA_VERSION,
                List.of(validItem()));
    }

    static Catalog.Item validItem() {
        return new Catalog.Item(
                "ATTR_ONE",
                Localized.of("de", "Attribut", "en", "Attribute"),
                List.of(),
                List.of("ROOT"),
                List.of("MARKED"),
                List.of(new Catalog.DocEntry("de", "NOTE", "ein Hinweis", null, List.of())),
                List.of(Catalog.Flow.of("IN", "SOURCE")),
                Map.of());
    }

    /** A catalog holding exactly one item, for the many single-item cases. */
    static Catalog catalogOf(Catalog.Item item) {
        return new Catalog("TESTDOMAIN", Catalog.CURRENT_SCHEMA_VERSION, List.of(item));
    }

    /** Copy a domain with its entity list replaced. */
    static Domain withEntities(Domain domain, List<Domain.EntityDef> entities) {
        return new Domain(
                domain.id(), domain.schemaVersion(), domain.label(), domain.languages(), domain.defaultLanguage(),
                domain.centralSystem(), entities, domain.transferModes(), domain.edgeTypes(), domain.systems(), domain.tags(),
                domain.docTypes());
    }

    /** Copy a domain with extra entities appended. */
    static Domain plusEntities(Domain domain, Domain.EntityDef... extra) {
        var entities = new ArrayList<>(domain.entities());
        entities.addAll(List.of(extra));
        return withEntities(domain, entities);
    }

    static Localized labels(String... pairs) {
        var map = new LinkedHashMap<String, String>();
        for (var i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return new Localized(map);
    }

    private Fixtures() {}
}
