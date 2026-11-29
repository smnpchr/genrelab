package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.genrelab.model.CatalogFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * View models are built and asserted without HTTP, which is the point of having them: the
 * interesting logic -- facet counts, wildcard resolution, documentation ordering -- is
 * testable without a server, a browser or a parsed page.
 */
class ViewTest {

    static final Path DATA = Path.of(System.getProperty("genrelab.dataDir", "../data"));
    private static final AppModel MODEL = AppModel.load(DATA.resolve("example"));

    private static CatalogView.Content catalog(CatalogFilter filter, String lang) {
        return (CatalogView.Content) CatalogView.build(MODEL, filter, lang).content();
    }

    @Test
    @DisplayName("the catalog view lists every attribute when unfiltered")
    void unfilteredListsAll() {
        var content = catalog(CatalogFilter.NONE, "de");
        assertEquals(MODEL.catalog().items().size(), content.shown());
        assertEquals(content.total(), content.shown());
        assertFalse(content.filtered());
    }

    @Test
    @DisplayName("facets are derived from the domain, so no concept is named in code")
    void facetsComeFromTheDomain() {
        var content = catalog(CatalogFilter.NONE, "de");
        var keys = content.facets().stream().map(Facet::key).toList();
        assertEquals(List.of("entity", "tag", "system", "mode"), keys);

        var entityFacet = content.facets().get(0);
        // Every option corresponds to a declared entity, and none is invented.
        var declared = MODEL.domain().entities().stream().map(e -> e.id()).toList();
        assertTrue(entityFacet.options().stream().allMatch(o -> declared.contains(o.ref().id())));
        assertTrue(entityFacet.options().stream().allMatch(o -> o.count() > 0),
                "a facet option with no items would be a dead end");
    }

    @Test
    @DisplayName("facet counts match what the filter actually returns")
    void facetCountsAreHonest() {
        var content = catalog(CatalogFilter.NONE, "de");
        for (var facet : content.facets()) {
            for (var option : facet.options()) {
                var filter = switch (facet.key()) {
                    case "entity" -> CatalogFilter.NONE.withEntity(option.ref().id());
                    case "tag" -> CatalogFilter.NONE.toggleTag(option.ref().id());
                    case "system" -> CatalogFilter.NONE.withSystem(option.ref().id());
                    case "mode" -> CatalogFilter.NONE.withMode(option.ref().id());
                    default -> throw new AssertionError("unexpected facet " + facet.key());
                };
                assertEquals(option.count(), filter.apply(MODEL.catalog()).size(),
                        facet.key() + "=" + option.ref().id());
            }
        }
    }

    @Test
    @DisplayName("a selected facet option is marked, and its link clears it again")
    void facetToggling() {
        var filter = CatalogFilter.NONE.withEntity("SPECIMEN");
        var content = catalog(filter, "de");
        var entityFacet = content.facets().stream().filter(f -> f.key().equals("entity")).findFirst().orElseThrow();

        var selected = entityFacet.options().stream().filter(Facet.Option::selected).toList();
        assertEquals(1, selected.size());
        assertEquals("SPECIMEN", selected.get(0).ref().id());
        assertFalse(selected.get(0).href().contains("entity="), "clicking a selected facet clears it");
        assertTrue(content.filtered());
    }

    @Test
    @DisplayName("labels follow the requested language")
    void languageIsHonoured() {
        var de = catalog(CatalogFilter.NONE.withEntity("SPECIMEN"), "de");
        var en = catalog(CatalogFilter.NONE.withEntity("SPECIMEN"), "en");

        var deLabels = de.items().stream().map(CatalogView.Summary::label).toList();
        var enLabels = en.items().stream().map(CatalogView.Summary::label).toList();
        assertNotEquals(deLabels, enLabels);
        assertTrue(deLabels.contains("Probenart"));
        assertTrue(enLabels.contains("Specimen type"));
    }

    @Test
    @DisplayName("an item with no label in the requested language falls back rather than blanking")
    void labelFallback() {
        var en = catalog(new CatalogFilter("Fixationsdauer", null, Set.of(), null, null), "en");
        assertEquals(1, en.shown());
        // HISTO_FIXATION_TIME is deliberately de-only; English must still show something.
        assertEquals("Fixationsdauer", en.items().get(0).label());
    }

    @Test
    @DisplayName("the summary shows where an attribute comes from and goes to")
    void summaryShowsLineage() {
        var content = catalog(new CatalogFilter("PATIENT_ID", null, Set.of(), null, null), "de");
        var summary = content.items().stream().filter(i -> i.id().equals("PATIENT_ID")).findFirst().orElseThrow();

        assertTrue(summary.sources().stream().anyMatch(r -> r.id().equals("KIS")));
        assertTrue(summary.targets().stream().anyMatch(r -> r.id().equals("PSEUDONYM_SERVICE")));
        // Identifying data must not be shown as flowing to the national portal.
        assertFalse(summary.targets().stream().anyMatch(r -> r.id().equals("FDPG")));
    }

    @Test
    @DisplayName("the list is grouped by entity, parents before their children")
    void groupedByEntity() {
        var content = catalog(CatalogFilter.NONE, "de");
        var order = content.groups().stream().map(g -> g.entity().id()).toList();

        assertTrue(order.indexOf("SPECIMEN") < order.indexOf("ALIQUOT"));
        assertTrue(order.indexOf("DIAGNOSIS") < order.indexOf("TUMOR"));
        assertTrue(order.indexOf("TUMOR") < order.indexOf("TNM_CLASSIFICATION"));
        var tnm = content.groups().get(order.indexOf("TNM_CLASSIFICATION"));
        assertEquals(List.of("DIAGNOSIS", "TUMOR"), tnm.path().stream().map(Ref::id).toList());
        // Every group's rows are attributes that declare that entity.
        for (var group : content.groups()) {
            for (var row : group.items()) {
                assertTrue(MODEL.item(row.item().id()).entities().contains(group.entity().id()), row.item().id());
            }
        }
    }

    @Test
    @DisplayName("an attribute on two entities is listed under both, its chips marking which group this is")
    void listedUnderEveryEntity() {
        var content = catalog(CatalogFilter.NONE, "de");
        for (var entity : List.of("SPECIMEN", "ALIQUOT")) {
            var row = content.groups().stream().filter(g -> g.entity().id().equals(entity))
                    .flatMap(g -> g.items().stream())
                    .filter(r -> r.item().id().equals("SPECIMEN_ID")).findFirst().orElseThrow();
            var other = entity.equals("SPECIMEN") ? "ALIQUOT" : "SPECIMEN";
            var chips = row.entityChips();
            assertEquals(List.of("SPECIMEN", "ALIQUOT"), chips.stream().map(c -> c.entity().id()).toList());
            var current = chips.stream().filter(CatalogView.EntityChip::current).toList();
            assertEquals(List.of(entity), current.stream().map(c -> c.entity().id()).toList());
            var link = chips.stream().filter(c -> !c.current()).findFirst().orElseThrow();
            assertEquals(other, link.entity().id());
            assertEquals("#e-" + other, link.entity().href());
        }
        // The flat list, which the counts and the API use, still has it once.
        assertEquals(1, content.items().stream().filter(i -> i.id().equals("SPECIMEN_ID")).count());
    }

    @Test
    @DisplayName("an entity filter shows that entity's group alone")
    void entityFilterShowsOneGroup() {
        var content = catalog(CatalogFilter.NONE.withEntity("ALIQUOT"), "de");
        assertEquals(List.of("ALIQUOT"), content.groups().stream().map(g -> g.entity().id()).toList());
        var row = content.groups().get(0).items().stream()
                .filter(r -> r.item().id().equals("SPECIMEN_ID")).findFirst().orElseThrow();
        // The other group is not on this page, so the link leaves for it.
        var other = row.entityChips().stream().filter(c -> !c.current()).findFirst().orElseThrow();
        assertTrue(other.entity().href().startsWith("/catalog?"), other.entity().href());
    }

    @Test
    @DisplayName("each branch of the fork names its interface, and origins sit in their system")
    void forkBranches() {
        var content = catalog(CatalogFilter.NONE, "de");
        var ward = content.items().stream().filter(i -> i.id().equals("ENC_WARD")).findFirst().orElseThrow();

        assertEquals(1, ward.inbound().size(), "one branch per system, not per flow");
        var kis = ward.inbound().get(0);
        assertEquals("KIS", kis.system().id());
        assertEquals(List.of("HL7_V2"), kis.via().stream().map(Ref::id).toList());
        assertEquals(List.of("MANUAL_IN"), kis.origins().stream().map(Ref::id).toList());
        assertTrue(kis.transfers());

        var patient = content.items().stream().filter(i -> i.id().equals("PATIENT_ID")).findFirst().orElseThrow();
        var pseudonym = patient.outbound().stream()
                .filter(b -> b.system().id().equals("PSEUDONYM_SERVICE")).findFirst().orElseThrow();
        assertEquals(List.of("FHIR_REST"), pseudonym.via().stream().map(Ref::id).toList());
    }

    @Test
    @DisplayName("a diagram link naming a child entity draws the tree it is in; an unknown one is dropped")
    void diagramEntitiesResolveToRoots() {
        assertEquals(List.of("DIAGNOSIS", "SPECIMEN"),
                DiagramView.roots(MODEL, List.of("TNM_CLASSIFICATION", "NO_SUCH_ENTITY", "ALIQUOT", "TUMOR")));
    }

    @Test
    @DisplayName("the item view resolves edge types against the system defaults")
    void itemResolvesDefaultEdges() {
        var item = MODEL.item("SPECIMEN_TYPE");
        var content = (ItemView.Content) ItemView.build(MODEL, item, "de").content();

        var manual = content.flows().stream()
                .filter(f -> f.system().id().equals("BIOBANK_LIMS")).findFirst().orElseThrow();
        // The flow sets no edge types, so the system's defaultEdges for MANUAL_IN apply.
        assertNotNull(manual.from());
        assertEquals("MANUAL_ENTRY", manual.from().id());
    }

    @Test
    @DisplayName("the item view resolves the entity wildcard instead of showing an empty list")
    void itemResolvesWildcard() {
        var item = MODEL.item("SPECIMEN_TYPE");
        var content = (ItemView.Content) ItemView.build(MODEL, item, "de").content();

        var flow = content.flows().get(0);
        assertTrue(flow.wildcard());
        assertEquals(item.entities().size(), flow.entities().size());
    }

    @Test
    @DisplayName("documentation is grouped by type in the domain's declared order")
    void documentationOrdering() {
        var item = MODEL.item("DIAG_ICD10_CODE");
        var content = (ItemView.Content) ItemView.build(MODEL, item, "de").content();

        var typeIds = content.documentation().stream().map(g -> g.type().id()).toList();
        var declaredOrder = MODEL.docTypesInOrder().stream().map(d -> d.id()).toList();
        assertEquals(typeIds, declaredOrder.stream().filter(typeIds::contains).toList());
    }

    @Test
    @DisplayName("the model view counts entities, systems and tags from the domain")
    void domainViewCounts() {
        var content = (DomainView.Content) DomainView.build(MODEL, "de").content();

        assertEquals(MODEL.catalog().items().size(), content.itemCount());
        assertEquals(MODEL.index().roots().size(), content.entities().size());
        assertEquals(MODEL.domain().systems().size(), content.systems().size());
        assertEquals("BIOBANK_LIMS", content.centralSystem().id());
        assertTrue(content.systems().stream().filter(DomainView.SystemRow::central).count() == 1);
    }

    @Test
    @DisplayName("the model view nests entities three deep, as the domain declares")
    void domainViewNesting() {
        var content = (DomainView.Content) DomainView.build(MODEL, "de").content();
        var diagnosis = content.entities().stream()
                .filter(e -> e.ref().id().equals("DIAGNOSIS")).findFirst().orElseThrow();
        var tumour = diagnosis.children().stream()
                .filter(e -> e.ref().id().equals("TUMOR")).findFirst().orElseThrow();

        assertTrue(tumour.children().stream().anyMatch(e -> e.ref().id().equals("TNM_CLASSIFICATION")));
    }

    @Test
    @DisplayName("the documented system is never shown as its own source or target")
    void centralSystemIsNotItsOwnNeighbour() {
        var central = MODEL.domain().centralSystem();
        var content = catalog(CatalogFilter.NONE, "de");

        for (var summary : content.items()) {
            assertFalse(summary.sources().stream().anyMatch(r -> r.id().equals(central)), summary.id());
            assertFalse(summary.targets().stream().anyMatch(r -> r.id().equals(central)), summary.id());
        }

        // Those flows are not dropped -- they surface as how the value originates.
        var additive = content.items().stream()
                .filter(i -> i.id().equals("SPECIMEN_ADDITIVE")).findFirst().orElseThrow();
        assertTrue(additive.hasOrigins());
        assertTrue(additive.origins().stream().anyMatch(r -> r.id().equals("MANUAL_IN")));
    }

    @Test
    @DisplayName("interface wording follows the requested language, not just the content")
    void chromeIsLocalised() {
        var de = CatalogView.build(MODEL, CatalogFilter.NONE, "de").chrome();
        var en = CatalogView.build(MODEL, CatalogFilter.NONE, "en").chrome();

        assertEquals("Datenfluss", de.t().get("dataFlow"));
        assertEquals("Data flow", en.t().get("dataFlow"));
        assertEquals("Attribute", de.nav().get(0).label());
        assertEquals("Attributes", en.nav().get(0).label());
        assertTrue(de.languages().stream().anyMatch(l -> l.id().equals("de") && l.current()));
    }

    @Test
    @DisplayName("an unknown chrome language falls back to English rather than blanking")
    void chromeFallsBack() {
        assertEquals("Data flow", Messages.forLang("fr").get("dataFlow"));
    }

    @Test
    @DisplayName("chrome counts errors only: warnings are the check's business, not the UI's")
    void chromeCountsErrorsOnly() {
        assertFalse(MODEL.validation().warnings().isEmpty(), "the fixture should have warnings");
        var chrome = CatalogView.build(MODEL, CatalogFilter.NONE, "de").chrome();
        assertEquals(0, chrome.errorCount());
        assertFalse(chrome.hasErrors());
    }

    private static void assertNotEquals(Object a, Object b) {
        org.junit.jupiter.api.Assertions.assertNotEquals(a, b);
    }

    @Test
    @DisplayName("an origin flow on the item page has no arrow and comes first")
    void originRow() {
        var model = AppModel.load(DATA.resolve("example"));
        var content = (ItemView.Content) ItemView.build(model, model.item("ENC_WARD"), "de").content();
        var first = content.flows().get(0);
        assertEquals("origin", first.direction());
        assertEquals("KIS", first.system().id());
        assertEquals("MANUAL_IN", first.mode().id());
    }

    @Test
    @DisplayName("the item page's chips lead to every attribute sharing that entity, tag or system")
    void chipsLink() {
        var model = AppModel.load(DATA.resolve("example"));
        var item = model.item("PAT_GENDER");
        var content = (ItemView.Content) ItemView.build(model, item, "de").content();

        for (var entity : content.entities()) {
            var href = entity.href();
            assertEquals(Links.catalog(org.genrelab.model.CatalogFilter.NONE.withEntity(entity.id()), "de"), href);
        }
        for (var tag : content.tags()) {
            assertEquals(Links.catalog(org.genrelab.model.CatalogFilter.NONE.toggleTag(tag.id()), "de"), tag.href());
        }
        for (var flow : content.flows()) {
            assertEquals(Links.catalog(org.genrelab.model.CatalogFilter.NONE.withSystem(flow.system().id()), "de"),
                    flow.system().href());
        }
        assertFalse(content.entities().isEmpty() || content.tags().isEmpty() || content.flows().isEmpty());
    }
}
