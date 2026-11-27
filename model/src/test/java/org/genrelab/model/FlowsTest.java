package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FlowsTest {

    private static final DomainIndex INDEX = DomainIndex.of(Fixtures.validDomain());

    private static Catalog.Item itemOn(List<String> entities) {
        var base = Fixtures.validItem();
        return new Catalog.Item(base.id(), base.label(), base.aliases(), entities, base.tags(),
                base.documentation(), base.flows(), Map.of());
    }

    @Test
    @DisplayName("an explicit edge type wins over the system default")
    void explicitEdgeWins() {
        var flow = new Catalog.Flow("IN", "SOURCE", List.of(), "NONE", "NONE", null);
        assertEquals("NONE", Flows.effectiveFrom(flow, INDEX));
        assertEquals("NONE", Flows.effectiveTo(flow, INDEX));
    }

    @Test
    @DisplayName("an absent edge type falls back to the system's default for that mode")
    void fallsBackToSystemDefault() {
        // SOURCE declares defaultEdges { IN: WIRE, OUT: NONE }.
        assertEquals("WIRE", Flows.effectiveFrom(Catalog.Flow.of("IN", "SOURCE"), INDEX));
        assertEquals("NONE", Flows.effectiveTo(Catalog.Flow.of("OUT", "SOURCE"), INDEX));
    }

    @Test
    @DisplayName("an unknown system yields no edge rather than throwing")
    void unknownSystemIsNull() {
        assertNull(Flows.effectiveFrom(Catalog.Flow.of("IN", "GHOST"), INDEX));
    }

    @Test
    @DisplayName("a mode the system has no default for yields no edge")
    void unknownModeIsNull() {
        assertNull(Flows.effectiveFrom(Catalog.Flow.of("MANUAL_IN", "SOURCE"), INDEX));
    }

    @Test
    @DisplayName("an empty entity list is the wildcard: the flow applies to every declared entity")
    void wildcardAppliesEverywhere() {
        var item = itemOn(List.of("ROOT", "CHILD"));
        var flow = Catalog.Flow.of("IN", "SOURCE");

        assertTrue(Flows.appliesTo(flow, item, "ROOT"));
        assertTrue(Flows.appliesTo(flow, item, "CHILD"));
        assertEquals(List.of("ROOT", "CHILD"), Flows.resolvedEntities(flow, item));
    }

    @Test
    @DisplayName("a scoped flow applies only to the entities it names")
    void scopedFlowIsRestricted() {
        var item = itemOn(List.of("ROOT", "CHILD"));
        var flow = new Catalog.Flow("IN", "SOURCE", List.of("CHILD"), null, null, null);

        assertFalse(Flows.appliesTo(flow, item, "ROOT"));
        assertTrue(Flows.appliesTo(flow, item, "CHILD"));
        assertEquals(List.of("CHILD"), Flows.resolvedEntities(flow, item));
    }

    @Test
    @DisplayName("a flow scoped outside the item's entities resolves to nothing -- the C5 case")
    void flowScopedOutsideDeclaredEntitiesRendersNowhere() {
        var item = itemOn(List.of("ROOT"));
        var flow = new Catalog.Flow("IN", "SOURCE", List.of("CHILD"), null, null, null);

        assertFalse(Flows.appliesTo(flow, item, "ROOT"));
        assertFalse(Flows.appliesTo(flow, item, "CHILD"));
        assertEquals(List.of(), Flows.resolvedEntities(flow, item));
    }
}
