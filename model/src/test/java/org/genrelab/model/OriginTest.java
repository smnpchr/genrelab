package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Origin modes: a value typed into, or computed in, a system -- the documented one or another.
 * Uses the example domain, which marks MANUAL_IN and DERIVED as origins.
 */
class OriginTest {

    private static final Path DATA = Path.of(System.getProperty("genrelab.dataDir", "../data"));
    private static final DataDirectory.Loaded EXAMPLE = DataDirectory.load(DATA.resolve("example"));

    /** The example catalog with one item's flows replaced. */
    private static ValidationResult withFlows(String itemId, List<Catalog.Flow> flows) {
        var items = new ArrayList<Catalog.Item>();
        for (var item : EXAMPLE.catalog().items()) {
            items.add(item.id().equals(itemId)
                    ? new Catalog.Item(item.id(), item.label(), item.aliases(), item.entities(), item.tags(),
                            item.documentation(), flows, item.meta())
                    : item);
        }
        var catalog = new Catalog(EXAMPLE.catalog().domain(), EXAMPLE.catalog().schemaVersion(), items);
        return Validator.validateCatalog(catalog, EXAMPLE.domain());
    }

    /** Like {@link #withFlows}, validated against a domain with one more transfer mode. */
    private static ValidationResult withFlowsAndMode(
            String itemId, List<Catalog.Flow> flows, Domain.TransferModeDef extra) {
        var d = EXAMPLE.domain();
        var modes = new ArrayList<>(d.transferModes());
        modes.add(extra);
        var domain = new Domain(d.id(), d.schemaVersion(), d.label(), d.languages(), d.defaultLanguage(),
                d.centralSystem(), d.entities(), modes, d.edgeTypes(), d.systems(), d.tags(), d.docTypes());
        var items = new ArrayList<Catalog.Item>();
        for (var item : EXAMPLE.catalog().items()) {
            items.add(item.id().equals(itemId)
                    ? new Catalog.Item(item.id(), item.label(), item.aliases(), item.entities(), item.tags(),
                            item.documentation(), flows, item.meta())
                    : item);
        }
        return Validator.validateCatalog(
                new Catalog(EXAMPLE.catalog().domain(), EXAMPLE.catalog().schemaVersion(), items), domain);
    }

    private static Catalog.Flow scoped(String mode, String system, String... entities) {
        return new Catalog.Flow(mode, system, List.of(entities), null, null, null);
    }

    @Test
    @DisplayName("the example domain declares manual input and derivation as origins")
    void exampleDeclaresOrigins() {
        var modes = DomainIndex.of(EXAMPLE.domain()).transferModes();
        assertTrue(modes.get("MANUAL_IN").origin());
        assertTrue(modes.get("DERIVED").origin());
        assertFalse(modes.get("IN").origin());
    }

    @Test
    @DisplayName("C13: typed into the KIS and sent on is complete")
    void c13OriginWithInbound() {
        var result = withFlows("ENC_WARD", List.of(Catalog.Flow.of("MANUAL_IN", "KIS"), Catalog.Flow.of("IN", "KIS")));
        assertFalse(result.warningCodes().contains("C13"));
        assertTrue(result.isValid());
    }

    @Test
    @DisplayName("C13: typed into the KIS but never arriving is a warning, not an error")
    void c13OriginWithoutInbound() {
        var result = withFlows("ENC_WARD", List.of(Catalog.Flow.of("MANUAL_IN", "KIS")));
        assertTrue(result.warningCodes().contains("C13"));
        assertFalse(result.errorCodes().contains("C13"));
    }

    @Test
    @DisplayName("C13: an inbound flow scoped to another entity does not complete the origin")
    void c13ComparesEntities() {
        // SPECIMEN_ID is on SPECIMEN and ALIQUOT. Typed in for both, brought in for one.
        var result = withFlows("SPECIMEN_ID", List.of(
                Catalog.Flow.of("MANUAL_IN", "KIS"), scoped("IN", "KIS", "ALIQUOT")));
        assertTrue(result.warningCodes().contains("C13"));
        assertTrue(result.warnings().stream()
                .anyMatch(f -> f.code().equals("C13") && f.message().contains("SPECIMEN")
                        && !f.message().contains("ALIQUOT")), "names the entity that never arrives");

        var scopedOrigin = withFlows("SPECIMEN_ID", List.of(
                scoped("MANUAL_IN", "KIS", "ALIQUOT"), scoped("IN", "KIS", "ALIQUOT")));
        assertFalse(scopedOrigin.warningCodes().contains("C13"), "an origin scoped to what arrives is complete");
    }

    @Test
    @DisplayName("C13: a value arriving through another system is complete")
    void c13ArrivalThroughAnotherSystem() {
        // Typed into the KIS, passed on through the DIZ: the catalog can only record the last hop.
        var result = withFlows("ENC_WARD", List.of(Catalog.Flow.of("MANUAL_IN", "KIS"), Catalog.Flow.of("IN", "DIZ")));
        assertFalse(result.warningCodes().contains("C13"));
    }

    @Test
    @DisplayName("C13: an undirected transfer counts as bringing the value in")
    void c13UndirectedTransferCounts() {
        var sync = new Domain.TransferModeDef("SYNC", new Localized(java.util.Map.of("de", "Abgleich", "en", "Sync")),
                Direction.NONE, false);
        var result = withFlowsAndMode("ENC_WARD",
                List.of(Catalog.Flow.of("MANUAL_IN", "KIS"), Catalog.Flow.of("SYNC", "KIS")), sync);
        assertFalse(result.warningCodes().contains("C13"));
    }

    @Test
    @DisplayName("C13: an outbound flow to the same system does not count as arriving")
    void c13OutboundDoesNotCount() {
        var result = withFlows("ENC_WARD", List.of(Catalog.Flow.of("MANUAL_IN", "DIZ"), Catalog.Flow.of("OUT", "DIZ")));
        assertTrue(result.warningCodes().contains("C13"));
    }

    @Test
    @DisplayName("C13: an origin in the documented system needs no inbound flow")
    void c13CentralOrigin() {
        var result = withFlows("ENC_WARD", List.of(Catalog.Flow.of("MANUAL_IN", "BIOBANK_LIMS")));
        assertFalse(result.warningCodes().contains("C13"));
    }
}
