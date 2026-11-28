package org.genrelab.diagram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.DataDirectory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class DiagramTest {

    private static final Path DATA = Path.of(System.getProperty("genrelab.dataDir", "../data"));
    private static final Diagrams DIAGRAMS = load("example");
    private static final DiagramContext CONTEXT = DIAGRAMS.context();

    private static Diagrams load(String fixture) {
        var loaded = DataDirectory.load(DATA.resolve(fixture));
        return new Diagrams(DiagramContext.of(loaded.domain(), loaded.catalog()));
    }

    private static DiagramSpec spec(DiagramKind kind, String entity) {
        return new DiagramSpec(kind, entity, CatalogFilter.NONE, "de", null, null);
    }

    /** Every per-entity diagram kind crossed with every root entity. */
    static Stream<Arguments> perEntityDiagrams() {
        return CONTEXT.index().roots().stream()
                .flatMap(entity -> Stream.of(DiagramKind.values())
                        .filter(DiagramKind::isPerEntity)
                        .map(kind -> Arguments.of(kind, entity)));
    }

    // ---- the test that matters most --------------------------------------------------

    @ParameterizedTest(name = "{0} of {1} renders a real diagram")
    @MethodSource("perEntityDiagrams")
    void everyPerEntityDiagramRenders(DiagramKind kind, String entity) {
        var spec = spec(kind, entity);
        if (DIAGRAMS.isEmpty(spec)) {
            return;
        }
        // Throws if PlantUML reported a syntax error, or quietly drew one into the image.
        var svg = DIAGRAMS.svg(spec);
        assertTrue(svg.startsWith("<svg"), "inlineable");
        assertTrue(svg.length() > 500, kind + "/" + entity + " is suspiciously small: " + svg.length());
    }

    @Test
    @DisplayName("the system-flow diagram renders without a native Graphviz")
    void flowRendersWithoutGraphviz() {
        // The container has no `dot`. 1.x produced a "Cannot find Graphviz" image here and
        // served it as if nothing were wrong.
        var svg = DIAGRAMS.svg(new DiagramSpec(DiagramKind.FLOW, null, CatalogFilter.NONE, "de", null, null));
        assertTrue(svg.startsWith("<svg"));
        assertFalse(svg.contains("Graphviz"), "must not be an apology image");
        assertTrue(svg.length() > 2000);
    }

    @Test
    @DisplayName("the flow source asks for Smetana, which is what makes that possible")
    void flowUsesSmetana() {
        var source = DIAGRAMS.source(new DiagramSpec(DiagramKind.FLOW, null, CatalogFilter.NONE, "de", null, null));
        assertTrue(source.contains("!pragma layout smetana"));
    }

    // ---- source structure ------------------------------------------------------------

    @Test
    @DisplayName("WBS nodes link to the attribute page, so the picture is navigable")
    void wbsNodesAreLinks() {
        var source = DIAGRAMS.source(spec(DiagramKind.WBS, "SPECIMEN"));
        assertTrue(source.contains("[[/items/SPECIMEN_TYPE{"), source);

        var svg = DIAGRAMS.svg(spec(DiagramKind.WBS, "SPECIMEN"));
        assertTrue(svg.contains("href=\"/items/SPECIMEN_TYPE\""), "the link survives into the SVG");
    }

    @Test
    @DisplayName("links are not rendered as blue underlined text")
    void linksAreStyled() {
        // PlantUML's default is #0000FF with an underline, which in a dense WBS is unreadable
        // and looks nothing like the rest of the page.
        var source = DIAGRAMS.source(spec(DiagramKind.WBS, "SPECIMEN"));
        assertTrue(source.contains("skinparam hyperlinkUnderline false"), source);
        assertTrue(source.contains("skinparam hyperlinkColor "), source);

        var svg = DIAGRAMS.svg(spec(DiagramKind.WBS, "SPECIMEN"));
        assertFalse(svg.contains("text-decoration=\"underline\""), "no underline at rest");
        assertFalse(svg.contains("fill=\"#0000FF\""), "not PlantUML's default blue");

        // Assert on the text inside the anchor, not on the document: #000000 appears
        // elsewhere too, so a bare contains() would pass whatever the links looked like.
        var anchor = java.util.regex.Pattern
                .compile("<a href=\"/items/SPECIMEN_TYPE\".*?</a>", java.util.regex.Pattern.DOTALL)
                .matcher(svg);
        assertTrue(anchor.find(), "the link is in the SVG");
        assertTrue(anchor.group().contains("fill=\"#000000\""), "link text is black: " + anchor.group());
        assertFalse(anchor.group().contains("text-decoration"), "and not underlined");
    }

    @Test
    @DisplayName("a link's tooltip is the attribute id, not the raw URL")
    void linkTooltipIsUseful() {
        // The label is already on screen; the id is the thing worth revealing on hover.
        var svg = DIAGRAMS.svg(spec(DiagramKind.WBS, "SPECIMEN"));
        assertTrue(svg.contains("title=\"SPECIMEN_TYPE\""), "tooltip shows the id");
        assertFalse(svg.contains("title=\"/items/SPECIMEN_TYPE\""), "not the URL");
        // The link itself is unaffected.
        assertTrue(svg.contains("href=\"/items/SPECIMEN_TYPE\""));
    }

    @Test
    @DisplayName("the mind map is styled the same way")
    void mindMapLinksMatch() {
        var svg = DIAGRAMS.svg(spec(DiagramKind.MINDMAP, "SPECIMEN"));
        assertFalse(svg.contains("fill=\"#0000FF\""));
        assertFalse(svg.contains("text-decoration=\"underline\""));
    }

    @Test
    @DisplayName("the tree nests child entities under their parent")
    void treeNests() {
        var source = DIAGRAMS.source(spec(DiagramKind.WBS, "DIAGNOSIS"));
        assertTrue(source.contains(CONTEXT.entityLabel("TUMOR", "de")));
        assertTrue(source.contains(CONTEXT.entityLabel("TNM_CLASSIFICATION", "de")));
    }

    @Test
    @DisplayName("a filter narrows the diagram the same way it narrows the list")
    void filterNarrowsDiagram() {
        var all = DIAGRAMS.source(spec(DiagramKind.WBS, "SPECIMEN"));
        var filter = new CatalogFilter(null, null, Set.of("TISSUE"), null, null);
        var tissue = DIAGRAMS.source(
                new DiagramSpec(DiagramKind.WBS, "SPECIMEN", filter, "de", null, null));

        assertTrue(tissue.length() < all.length());
        // Every attribute drawn is one the same filter keeps.
        var kept = filter.apply(CONTEXT.catalog()).stream().map(i -> i.id()).toList();
        for (var item : CONTEXT.catalog().items()) {
            if (!kept.contains(item.id()) && tissue.contains("[[/items/" + item.id() + "{")) {
                throw new AssertionError(item.id() + " was drawn but the filter excludes it");
            }
        }
    }

    @Test
    @DisplayName("highlighting tags matching attributes with the system's stereotype")
    void highlighting() {
        var plain = DIAGRAMS.source(spec(DiagramKind.WBS, "PATIENT"));
        assertFalse(plain.contains("<<KIS>>"));

        var highlighted = DIAGRAMS.source(
                new DiagramSpec(DiagramKind.WBS, "PATIENT", CatalogFilter.NONE, "de", "KIS", null));
        assertTrue(highlighted.contains("<<KIS>>"));
        // The style for that system is declared, or the stereotype would do nothing.
        assertTrue(highlighted.contains(".KIS {"));
    }

    @Test
    @DisplayName("a highlighted WBS node is boxed, because a boxless node cannot show colour")
    void highlightedNodesAreBoxed() {
        var spec = new DiagramSpec(DiagramKind.WBS, "PATIENT", CatalogFilter.NONE, "de", "KIS", null);
        var source = DIAGRAMS.source(spec);

        for (var line : source.lines().filter(l -> l.contains("[[/items/")).toList()) {
            var boxless = line.contains("_ [[");
            var highlighted = line.contains("<<KIS>>");
            assertFalse(boxless && highlighted,
                    "a highlighted node must be boxed or its colour is ignored: " + line);
            assertTrue(boxless || highlighted,
                    "an unhighlighted node should stay boxless: " + line);
        }
    }

    @Test
    @DisplayName("highlighting respects the transfer mode when one is given")
    void highlightingByMode() {
        var inbound = DIAGRAMS.source(
                new DiagramSpec(DiagramKind.WBS, "PATIENT", CatalogFilter.NONE, "de", "KIS", "IN"));
        var outbound = DIAGRAMS.source(
                new DiagramSpec(DiagramKind.WBS, "PATIENT", CatalogFilter.NONE, "de", "KIS", "OUT"));

        assertTrue(inbound.contains("<<KIS>>"), "KIS delivers person data inbound");
        assertFalse(outbound.contains("<<KIS>>"), "nothing flows out to the KIS");
    }

    @Test
    @DisplayName("the JSON diagram's highlight paths address the document it emits")
    void jsonHighlightPathsMatchDocument() {
        var source = DIAGRAMS.source(
                new DiagramSpec(DiagramKind.JSON, "SPECIMEN", CatalogFilter.NONE, "de", "DIZ", null));

        assertTrue(source.contains("#highlight"));
        // Each highlight path names the root entity label the document actually uses.
        var root = CONTEXT.entityLabel("SPECIMEN", "de");
        source.lines().filter(l -> l.startsWith("#highlight"))
                .forEach(line -> assertTrue(line.contains('"' + root + '"'), line));
        // And it still renders, which is the real check that the paths are well formed.
        assertTrue(DIAGRAMS.svg(new DiagramSpec(
                DiagramKind.JSON, "SPECIMEN", CatalogFilter.NONE, "de", "DIZ", null)).startsWith("<svg"));
    }

    @Test
    @DisplayName("labels follow the requested language")
    void languageIsHonoured() {
        assertTrue(DIAGRAMS.source(spec(DiagramKind.WBS, "SPECIMEN")).contains("Probenart"));
        assertTrue(DIAGRAMS.source(
                new DiagramSpec(DiagramKind.WBS, "SPECIMEN", CatalogFilter.NONE, "en", null, null))
                .contains("Specimen type"));
    }

    // ---- emptiness, which PlantUML treats as a syntax error --------------------------

    @ParameterizedTest
    @EnumSource(DiagramKind.class)
    @DisplayName("a filter matching nothing is reported as empty, not rendered")
    void emptyIsDetected(DiagramKind kind) {
        var nothing = new CatalogFilter("zzz-no-such-attribute-zzz", null, Set.of(), null, null);
        var spec = new DiagramSpec(kind, "PATIENT", nothing, "de", null, null);
        assertTrue(DIAGRAMS.isEmpty(spec), kind + " should report empty rather than render");
    }

    @Test
    @DisplayName("an unknown entity is empty rather than an exception")
    void unknownEntityIsEmpty() {
        assertTrue(DIAGRAMS.isEmpty(spec(DiagramKind.WBS, "NO_SUCH_ENTITY")));
        assertTrue(DIAGRAMS.isEmpty(spec(DiagramKind.WBS, null)));
    }

    @Test
    @DisplayName("an entity whose only content is in a child still has content")
    void parentWithOnlyChildContentIsNotEmpty() {
        var onlyTnm = new CatalogFilter(null, "TNM_CLASSIFICATION", Set.of(), null, null);
        assertFalse(DIAGRAMS.isEmpty(new DiagramSpec(DiagramKind.WBS, "DIAGNOSIS", onlyTnm, "de", null, null)));
    }

    // ---- the renderer's own guarantees ------------------------------------------------

    @Test
    @DisplayName("a syntax error throws instead of returning a picture of the error")
    void syntaxErrorThrows() {
        var failure = assertThrows(PlantUml.RenderException.class,
                () -> PlantUml.toSvg("@startwbs\nnot valid at all ###\n@endwbs"));
        assertTrue(failure.getMessage().contains("syntax error"));
    }

    @Test
    @DisplayName("a diagram needing Graphviz throws instead of serving the apology image")
    void graphvizApologyThrows() {
        // Exactly what 1.x's DataNodeGenerator produced on a machine without dot.
        var failure = assertThrows(PlantUml.RenderException.class,
                () -> PlantUml.toSvg("@startuml\ncomponent A\ncomponent B\nA --> B\n@enduml"));
        assertTrue(failure.getMessage().contains("error image"), failure.getMessage());
    }

    @Test
    @DisplayName("an empty diagram body throws rather than rendering PlantUML's welcome screen")
    void emptyBodyThrows() {
        assertThrows(PlantUml.RenderException.class, () -> PlantUml.toSvg("@startwbs\n@endwbs"));
    }

    @Test
    @DisplayName("rendered output is ready to inline, with or without an XML prolog")
    void inliningYieldsAnSvgElement() {
        // 1.2024.8 emits no prolog, so forInlining is a no-op here. It is kept because older
        // PlantUML versions do emit one and a prolog mid-document breaks the page silently.
        var raw = PlantUml.toSvg("@startwbs\n* Root\n** Child\n@endwbs");
        assertTrue(PlantUml.forInlining(raw).startsWith("<svg"));

        var withProlog = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"no\"?>\n<svg>x</svg>";
        assertEquals("<svg>x</svg>", PlantUml.forInlining(withProlog));
    }

    // ---- cache -------------------------------------------------------------------------

    @Test
    @DisplayName("the same spec is rendered once and then served from memory")
    void cacheWorks() {
        var fresh = load("example");
        var spec = new DiagramSpec(DiagramKind.WBS, "CONSENT", CatalogFilter.NONE, "de", null, null);

        var first = fresh.svg(spec);
        var second = fresh.svg(spec);
        assertEquals(first, second);
        assertTrue(fresh.stats().contains("1 hits"), fresh.stats());
    }

    @Test
    @DisplayName("specs differing only in language or highlight are cached separately")
    void cacheKeyCoversTheWholeSpec() {
        var fresh = load("example");
        var de = new DiagramSpec(DiagramKind.WBS, "SPECIMEN", CatalogFilter.NONE, "de", null, null);
        var en = new DiagramSpec(DiagramKind.WBS, "SPECIMEN", CatalogFilter.NONE, "en", null, null);

        assertFalse(fresh.svg(de).equals(fresh.svg(en)));
        assertTrue(fresh.stats().contains("2 cached"), fresh.stats());
    }

    // ---- the other fixture ---------------------------------------------------------------

    @Test
    @DisplayName("the minimal fixture draws too, so diagrams are not tuned to one domain")
    void minimalFixtureAlsoDraws() {
        var minimal = load("minimal");
        var roots = minimal.context().index().roots();
        assertFalse(roots.isEmpty());

        for (var entity : roots) {
            for (var kind : List.of(DiagramKind.WBS, DiagramKind.MINDMAP, DiagramKind.JSON)) {
                var spec = new DiagramSpec(kind, entity, CatalogFilter.NONE, "de", null, null);
                if (!minimal.isEmpty(spec)) {
                    assertTrue(minimal.svg(spec).startsWith("<svg"), kind + "/" + entity);
                }
            }
        }
    }
}
