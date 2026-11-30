package org.genrelab.diagram;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
        return DiagramSpec.plain(kind, entity, CatalogFilter.NONE, "de");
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
        var svg = DIAGRAMS.svg(DiagramSpec.plain(DiagramKind.FLOW, null, CatalogFilter.NONE, "de"));
        assertTrue(svg.startsWith("<svg"));
        assertFalse(svg.contains("Graphviz"), "must not be an apology image");
        assertTrue(svg.length() > 2000);
    }

    @Test
    @DisplayName("the flow source asks for Smetana, which is what makes that possible")
    void flowUsesSmetana() {
        var source = DIAGRAMS.source(DiagramSpec.plain(DiagramKind.FLOW, null, CatalogFilter.NONE, "de"));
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
                DiagramSpec.plain(DiagramKind.WBS, "SPECIMEN", filter, "de"));

        assertTrue(tissue.length() < all.length());
        // Every attribute drawn is one the same filter keeps.
        var kept = filter.apply(CONTEXT.catalog()).stream().map(i -> i.id()).toList();
        for (var item : CONTEXT.catalog().items()) {
            if (!kept.contains(item.id()) && tissue.contains("[[/items/" + item.id() + "{")) {
                throw new AssertionError(item.id() + " was drawn but the filter excludes it");
            }
        }
    }

    /** A per-entity spec asking about some systems. */
    private static DiagramSpec asking(DiagramKind kind, String entity, String mode, String... systems) {
        return new DiagramSpec(kind, entity, CatalogFilter.NONE, "de", List.of(systems),
                mode == null ? List.of() : List.of(mode));
    }

    /** The creole marker a system's square is drawn with. */
    private static String marker(String systemId) {
        return EntityTreeSource.marker(CONTEXT.index().systems().get(systemId).color(), Theme.LIGHT);
    }

    /** The source line drawing one attribute. */
    private static String lineOf(String source, String itemId) {
        return source.lines().filter(l -> l.contains("[[/items/" + itemId + "{")).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("asking about a system marks the attributes that reach it")
    void marking() {
        var plain = DIAGRAMS.source(spec(DiagramKind.WBS, "PATIENT"));
        assertFalse(plain.contains(EntityTreeSource.MARKER));

        var marked = DIAGRAMS.source(asking(DiagramKind.WBS, "PATIENT", null, "KIS"));
        assertTrue(lineOf(marked, "PAT_GENDER").contains(marker("KIS")));
    }

    @Test
    @DisplayName("several systems combine: one marker per system, in the domain's order")
    void severalSystemsCombine() {
        // Asked in the reverse of the domain's order, to show the order is the domain's.
        var source = DIAGRAMS.source(asking(DiagramKind.WBS, "PATIENT", null, "DIZ", "KIS"));

        var gender = lineOf(source, "PAT_GENDER");    // KIS in, DIZ out
        assertTrue(gender.endsWith(marker("KIS") + " " + marker("DIZ")), gender);

        var id = lineOf(source, "PATIENT_ID");        // KIS in, but never to the DIZ
        assertTrue(id.endsWith(marker("KIS")), id);
        assertFalse(id.contains(marker("DIZ")), id);
    }

    @Test
    @DisplayName("every per-entity kind carries the markers")
    void everyKindMarks() {
        for (var kind : new DiagramKind[] {DiagramKind.WBS, DiagramKind.MINDMAP, DiagramKind.JSON}) {
            var spec = asking(kind, "PATIENT", null, "KIS", "DIZ");
            var source = DIAGRAMS.source(spec);
            assertTrue(source.contains(marker("KIS")) && source.contains(marker("DIZ")), kind.id());
            assertTrue(DIAGRAMS.svg(spec).startsWith("<svg"), kind + " still renders");
        }
    }

    /** The legend's lines, empty when there is no legend. */
    private static List<String> legendOf(String source) {
        return source.lines().dropWhile(l -> !l.startsWith("legend")).skip(1)
                .takeWhile(l -> !l.equals("endlegend")).toList();
    }

    @Test
    @DisplayName("the tree diagrams explain their squares: the system, and how values reach it")
    void legend() {
        for (var kind : new DiagramKind[] {DiagramKind.WBS, DiagramKind.MINDMAP}) {
            assertEquals(List.of(), legendOf(DIAGRAMS.source(spec(kind, "ENCOUNTER"))), "nothing marked");

            var spec = asking(kind, "ENCOUNTER", null, "DIZ", "KIS");
            var lines = legendOf(DIAGRAMS.source(spec));
            assertEquals(2, lines.size(), lines.toString());
            assertEquals(marker("KIS") + " " + CONTEXT.systemLabel("KIS", "de") + ": "
                    + CONTEXT.modeLabel("IN", "de") + ", " + CONTEXT.modeLabel("MANUAL_IN", "de"), lines.get(0));
            assertTrue(lines.get(1).startsWith(marker("DIZ")), lines.get(1));
            // Drawn, not only written: the SVG splits text into words, so look for the mode.
            assertTrue(DIAGRAMS.svg(spec).contains(CONTEXT.modeLabel("OUT", "de")), kind.id());
        }
    }

    @Test
    @DisplayName("a JSON diagram has no legend, and a picture of its parse error is refused")
    void jsonHasNoLegend() {
        assertEquals(List.of(), legendOf(DIAGRAMS.source(asking(DiagramKind.JSON, "ENCOUNTER", null, "KIS"))));
        // What a legend in one does: PlantUML reports no error and draws one.
        assertThrows(PlantUml.RenderException.class,
                () -> PlantUml.toSvg("@startjson\nlegend\nx\nendlegend\n{\"a\": 1}\n@endjson\n"));
    }

    @Test
    @DisplayName("the legend follows the picked modes and leaves out a system that marks nothing")
    void legendFollowsMarks() {
        var lines = legendOf(DIAGRAMS.source(asking(DiagramKind.WBS, "ENCOUNTER", "MANUAL_IN", "KIS", "DIZ")));
        assertEquals(List.of(marker("KIS") + " " + CONTEXT.systemLabel("KIS", "de") + ": "
                + CONTEXT.modeLabel("MANUAL_IN", "de")), lines);
    }

    @Test
    @DisplayName("a marked WBS node is boxed and an unmarked one is not")
    void markedNodesAreBoxed() {
        var source = DIAGRAMS.source(asking(DiagramKind.WBS, "PATIENT", null, "KIS"));

        for (var line : source.lines().filter(l -> l.contains("[[/items/")).toList()) {
            var boxless = line.contains("_ [[");
            var marked = line.contains(EntityTreeSource.MARKER);
            assertTrue(boxless != marked, "boxed exactly when marked: " + line);
        }
    }

    @Test
    @DisplayName("marking respects the transfer mode when one is given")
    void markingByMode() {
        var inbound = DIAGRAMS.source(asking(DiagramKind.WBS, "PATIENT", "IN", "KIS"));
        var outbound = DIAGRAMS.source(asking(DiagramKind.WBS, "PATIENT", "OUT", "KIS"));

        assertTrue(inbound.contains(marker("KIS")), "KIS delivers person data inbound");
        assertFalse(outbound.contains(marker("KIS")), "nothing flows out to the KIS");
    }

    @Test
    @DisplayName("the JSON diagram's highlight paths address the document it emits")
    void jsonHighlightPathsMatchDocument() {
        var spec = asking(DiagramKind.JSON, "SPECIMEN", null, "DIZ");
        var source = DIAGRAMS.source(spec);

        assertTrue(source.contains("#highlight"));
        // Each highlight path names the root entity label the document actually uses.
        var root = CONTEXT.entityLabel("SPECIMEN", "de");
        source.lines().filter(l -> l.startsWith("#highlight"))
                .forEach(line -> assertTrue(line.contains('"' + root + '"'), line));
        // And it still renders, which is the real check that the paths are well formed.
        assertTrue(DIAGRAMS.svg(spec).startsWith("<svg"));
    }

    @Test
    @DisplayName("the flow diagram draws only the systems asked for")
    void flowDrawsOnlyAskedSystems() {
        var source = DIAGRAMS.source(asking(DiagramKind.FLOW, null, null, "KIS", "DIZ"));

        assertTrue(source.contains("as SYS_KIS "), source);
        assertTrue(source.contains("as SYS_DIZ "), source);
        assertFalse(source.contains("as SYS_LIS "), "LIS was not asked for");
        assertFalse(source.contains("as SYS_FDPG "), "FDPG was not asked for");
    }

    @Test
    @DisplayName("the flow diagram without a selection draws every system")
    void flowWithoutSelectionDrawsAll() {
        var source = DIAGRAMS.source(spec(DiagramKind.FLOW, null));
        for (var system : List.of("KIS", "LIS", "DIZ", "FDPG")) {
            assertTrue(source.contains("as SYS_" + system + " "), system);
        }
    }

    @Test
    @DisplayName("the flow diagram respects the transfer mode")
    void flowByMode() {
        // Nothing leaves the LIMS for the KIS, so asking for outbound KIS draws nothing.
        assertTrue(DIAGRAMS.isEmpty(asking(DiagramKind.FLOW, null, "OUT", "KIS")));
        assertFalse(DIAGRAMS.isEmpty(asking(DiagramKind.FLOW, null, "IN", "KIS")));

        var source = DIAGRAMS.source(asking(DiagramKind.FLOW, null, "OUT", "DIZ", "KIS"));
        assertTrue(source.contains("as SYS_DIZ "));
        assertFalse(source.contains("as SYS_KIS "), "KIS has no outbound flows to draw");
    }

    /** The PlantUML block opened by a line containing {@code header}, up to its closing brace. */
    private static String block(String source, String header) {
        var lines = source.lines().toList();
        var start = -1;
        for (var i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains(header)) {
                start = i;
                break;
            }
        }
        assertTrue(start >= 0, "no block " + header + " in\n" + source);
        var depth = 0L;
        var out = new StringBuilder();
        for (var i = start; i < lines.size(); i++) {
            var line = lines.get(i);
            out.append(line).append('\n');
            depth += line.chars().filter(c -> c == '{').count() - line.chars().filter(c -> c == '}').count();
            if (depth == 0 && i > start) {
                break;
            }
        }
        return out.toString();
    }

    @Test
    @DisplayName("what is typed into the KIS sits inside the KIS, with no arrow of its own")
    void originInAnotherSystem() {
        var source = DIAGRAMS.source(asking(DiagramKind.FLOW, null, null, "KIS"));
        var kis = block(source, "as SYS_KIS ");

        assertTrue(kis.contains("as SYS_KIS_MANUAL_IN "), "a manual-input folder inside the KIS");
        assertTrue(kis.contains(CONTEXT.itemLabel(CONTEXT.catalog().items().stream()
                .filter(i -> i.id().equals("ENC_WARD")).findFirst().orElseThrow(), "de")));
        assertFalse(source.contains("CENTRAL <-- SYS_KIS_MANUAL_IN"), "nothing moves, so no arrow");
        assertTrue(source.contains("CENTRAL <-- SYS_KIS_IN "), "the transfer keeps its arrow");
    }

    @Test
    @DisplayName("the documented system's own origins are listed inside it, not as a bare note")
    void originInDocumentedSystem() {
        var source = DIAGRAMS.source(asking(DiagramKind.FLOW, null, null, "BIOBANK_LIMS"));
        var central = block(source, "as CENTRAL ");

        assertTrue(central.contains("as CENTRAL_MANUAL_IN "));
        assertTrue(central.contains("as CENTRAL_DERIVED "));
        assertFalse(source.contains("note "), "the attribute-less note is gone");
        assertTrue(DIAGRAMS.svg(asking(DiagramKind.FLOW, null, null, "BIOBANK_LIMS")).startsWith("<svg"));
    }

    @Test
    @DisplayName("asking for manual input shows every system it happens in, and nothing else")
    void manualInputAcrossSystems() {
        var source = DIAGRAMS.source(asking(DiagramKind.FLOW, null, "MANUAL_IN"));
        assertTrue(source.contains("as CENTRAL_MANUAL_IN "));
        assertTrue(source.contains("as SYS_KIS_MANUAL_IN "));
        assertFalse(source.contains("as SYS_KIS_IN "), "no transfers when only manual input is asked for");
        assertFalse(source.contains("CENTRAL <--"), "and so no arrows");
        assertTrue(DIAGRAMS.svg(asking(DiagramKind.FLOW, null, "MANUAL_IN")).startsWith("<svg"));
    }

    @Test
    @DisplayName("transfer modes combine: inbound and manual input together, nothing else")
    void modesCombine() {
        var spec = new DiagramSpec(DiagramKind.FLOW, null, CatalogFilter.NONE, "de",
                List.of("KIS", "DIZ"), List.of("IN", "MANUAL_IN"));
        var source = DIAGRAMS.source(spec);

        assertTrue(source.contains("as SYS_KIS_IN "));
        assertTrue(source.contains("as SYS_KIS_MANUAL_IN "));
        assertFalse(source.contains("as SYS_DIZ_OUT "), "outbound was not asked for");
        assertTrue(DIAGRAMS.svg(spec).startsWith("<svg"));

        // The same combination marks attributes in the per-entity diagrams.
        var marked = DIAGRAMS.source(new DiagramSpec(DiagramKind.WBS, "ENCOUNTER", CatalogFilter.NONE, "de",
                List.of("KIS", "DIZ"), List.of("IN", "MANUAL_IN")));
        assertTrue(lineOf(marked, "ENC_WARD").contains(marker("KIS")));
        assertFalse(lineOf(marked, "ENC_ID").contains(marker("DIZ")), "DIZ is reached outbound only");
    }

    @Test
    @DisplayName("a pastel marker is darkened until it is visible, a strong one is kept")
    void markerColours() {
        assertEquals("#4C6EF5", Colors.marker("#4C6EF5"));
        var pale = Colors.marker("#FFE4E1");
        assertNotEquals("#FFE4E1", pale);
        assertTrue(Colors.contrast(pale, "#FFFFFF") >= 3.0, pale);
        assertEquals("not-a-colour", Colors.marker("not-a-colour"));
    }

    @Test
    @DisplayName("on dark, every marker and every flow box's text can be seen")
    void darkContrast() {
        assertEquals("#FFE4E1", Colors.marker("#FFE4E1", Theme.DARK), "a pastel is fine as it is");
        assertNotEquals("#000080", Colors.marker("#000080", Theme.DARK));
        var colours = new java.util.ArrayList<>(List.of("#000000", "#FFFFFF", "#000080"));
        CONTEXT.domain().systems().forEach(system -> colours.add(system.color()));
        for (var colour : colours) {
            var marker = Colors.marker(colour, Theme.DARK);
            for (var behind : List.of(Theme.DARK.canvas, Theme.DARK.central, Theme.DARK.highlight)) {
                assertTrue(Colors.contrast(marker, behind) >= 3.0, colour + " on " + behind);
            }
            var box = Colors.box(colour, Theme.DARK);
            assertTrue(Colors.contrast(box.substring(0, 7), Theme.DARK.text) >= 4.5, box);
            assertTrue(box.endsWith(";line:" + colour.substring(1)), "the declared colour is the border");
            assertEquals(colour, Colors.box(colour, Theme.LIGHT));
        }
        for (var behind : List.of(Theme.DARK.canvas, Theme.DARK.central, Theme.DARK.transfer,
                Theme.DARK.origin, Theme.DARK.highlight)) {
            assertTrue(Colors.contrast(Theme.DARK.text, behind) >= 4.5, "text on " + behind);
        }
    }

    @Test
    @DisplayName("every kind keeps its proportions, in both themes")
    void keepsProportions() {
        for (var kind : DiagramKind.values()) {
            var spec = asking(kind, kind.isPerEntity() ? "SPECIMEN" : null, null, "KIS", "DIZ");
            for (var theme : Theme.values()) {
                var svg = DIAGRAMS.svg(spec.withTheme(theme));
                var root = svg.substring(0, svg.indexOf('>'));
                assertTrue(root.contains("preserveAspectRatio=\"xMidYMid meet\""), kind + " " + theme + ": " + root);
                assertTrue(root.contains("viewBox="), "there are proportions to keep: " + root);
            }
        }
    }

    @Test
    @DisplayName("every kind draws dark, with none of the light colours left")
    void everyKindDrawsDark() {
        for (var kind : DiagramKind.values()) {
            var light = asking(kind, kind.isPerEntity() ? "SPECIMEN" : null, null, "KIS", "LIS", "DIZ", "BIOBANK_LIMS");
            var svg = DIAGRAMS.svg(light.withTheme(Theme.DARK));
            assertNotEquals(DIAGRAMS.svg(light), svg, "cached apart");
            assertTrue(svg.contains("background:" + Theme.DARK.canvas), kind + " has its own background");
            assertTrue(svg.contains("fill=\"" + Theme.DARK.text + "\""), kind.id());
            for (var left : List.of("#000000", "#181818", "#F1F1F1", "#FFF3BF", "#F5F5F5", "#D3D3D3", "#FFFFFF")) {
                assertFalse(svg.contains("fill=\"" + left) || svg.contains("stroke:" + left), kind + " has " + left);
            }
        }
    }

    @Test
    @DisplayName("labels follow the requested language")
    void languageIsHonoured() {
        assertTrue(DIAGRAMS.source(spec(DiagramKind.WBS, "SPECIMEN")).contains("Probenart"));
        assertTrue(DIAGRAMS.source(
                DiagramSpec.plain(DiagramKind.WBS, "SPECIMEN", CatalogFilter.NONE, "en"))
                .contains("Specimen type"));
    }

    // ---- emptiness, which PlantUML treats as a syntax error --------------------------

    @ParameterizedTest
    @EnumSource(DiagramKind.class)
    @DisplayName("a filter matching nothing is reported as empty, not rendered")
    void emptyIsDetected(DiagramKind kind) {
        var nothing = new CatalogFilter("zzz-no-such-attribute-zzz", null, Set.of(), null, null);
        var spec = DiagramSpec.plain(kind, "PATIENT", nothing, "de");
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
        assertFalse(DIAGRAMS.isEmpty(DiagramSpec.plain(DiagramKind.WBS, "DIAGNOSIS", onlyTnm, "de")));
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
        var spec = DiagramSpec.plain(DiagramKind.WBS, "CONSENT", CatalogFilter.NONE, "de");

        var first = fresh.svg(spec);
        var second = fresh.svg(spec);
        assertEquals(first, second);
        assertTrue(fresh.stats().contains("1 hits"), fresh.stats());
    }

    @Test
    @DisplayName("specs differing only in language or highlight are cached separately")
    void cacheKeyCoversTheWholeSpec() {
        var fresh = load("example");
        var de = DiagramSpec.plain(DiagramKind.WBS, "SPECIMEN", CatalogFilter.NONE, "de");
        var en = DiagramSpec.plain(DiagramKind.WBS, "SPECIMEN", CatalogFilter.NONE, "en");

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
                var spec = DiagramSpec.plain(kind, entity, CatalogFilter.NONE, "de");
                if (!minimal.isEmpty(spec)) {
                    assertTrue(minimal.svg(spec).startsWith("<svg"), kind + "/" + entity);
                }
            }
        }
    }
}
