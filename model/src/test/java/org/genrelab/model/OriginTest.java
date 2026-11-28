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
