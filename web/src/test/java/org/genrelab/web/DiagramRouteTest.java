package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DiagramRouteTest {

    private static Server server;
    private static HttpClient client;
    private static final ObjectMapper JSON = new ObjectMapper();

    @BeforeAll
    static void start() {
        server = new Server(AppModel.load(ViewTest.DATA.resolve("example")), "127.0.0.1", 0, true).start();
        client = HttpClient.newHttpClient();
    }

    @AfterAll
    static void stop() {
        if (server != null) {
            server.close();
        }
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("the diagram page inlines the SVG rather than linking an image")
    void svgIsInlined() throws Exception {
        var response = get("/diagrams?kind=wbs&entity=SPECIMEN");
        assertEquals(200, response.statusCode());

        var body = response.body();
        assertTrue(body.contains("<svg"), "the SVG is in the page");
        assertFalse(body.contains("<img"), "not referenced as an image, or the links would be dead");
    }

    @Test
    @DisplayName("attributes in the picture link to their page")
    void diagramNodesAreClickable() throws Exception {
        var body = get("/diagrams?kind=wbs&entity=SPECIMEN").body();
        assertTrue(body.contains("href=\"/items/SPECIMEN_TYPE\""));
    }

    @Test
    @DisplayName("every attribute diagram style renders through the web layer")
    void everyKindRenders() throws Exception {
        for (var kind : new String[] {"wbs", "mindmap", "json"}) {
            var response = get("/diagrams?kind=" + kind + "&entity=SPECIMEN");
            assertEquals(200, response.statusCode(), kind);
            assertTrue(response.body().contains("<svg"), kind + " produced no diagram");
            assertFalse(response.body().contains("konnte nicht erzeugt"), kind + " reported a failure");
        }
    }

    @Test
    @DisplayName("an unknown kind falls back instead of failing")
    void unknownKindFallsBack() throws Exception {
        var response = get("/diagrams?kind=nonsense&entity=SPECIMEN");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("<svg"));
    }

    @Test
    @DisplayName("a filter matching nothing says so instead of rendering a broken picture")
    void emptySelectionIsExplained() throws Exception {
        var response = get("/diagrams?kind=wbs&entity=PATIENT&q=zzz-nothing-matches");
        assertEquals(200, response.statusCode());
        assertFalse(response.body().contains("<svg "), "no diagram should be drawn");
        assertTrue(response.body().contains("nichts zu zeichnen"));
    }

    @Test
    @DisplayName("the diagram filter is separate from the diagram's root entity")
    void filterEntityDoesNotClashWithRootEntity() throws Exception {
        // `entity` picks which tree to draw; `fentity` filters the attributes in it.
        var body = get("/diagrams?kind=wbs&entity=SPECIMEN&fentity=ALIQUOT").body();
        assertTrue(body.contains("<svg"));
    }

    @Test
    @DisplayName("the page serves JSON too, carrying the PlantUML source")
    void jsonCarriesSource() throws Exception {
        var root = JSON.readTree(get("/diagrams?kind=wbs&entity=SPECIMEN&format=json").body());
        var content = root.get("content");

        var section = content.get("sections").get(0);
        assertTrue(section.get("source").asText().startsWith("@startwbs"));
        assertTrue(section.get("svg").asText().startsWith("<svg"));
        assertFalse(section.get("failed").asBoolean());
        assertTrue(content.get("kinds").isArray());
        assertFalse(content.get("empty").asBoolean());
    }

    @Test
    @DisplayName("the SVG export is a real image response")
    void svgExport() throws Exception {
        var response = get("/diagram.svg?kind=wbs&entity=SPECIMEN");
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("image/svg+xml"));
        assertTrue(response.body().contains("<svg"));
    }

    @Test
    @DisplayName("the PlantUML export is the source, so it can be pasted anywhere")
    void pumlExport() throws Exception {
        var response = get("/diagram.puml?kind=flow");
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/plain"));
        assertTrue(response.body().startsWith("@startuml"));
        assertTrue(response.body().contains("!pragma layout smetana"));
    }

    @Test
    @DisplayName("exporting an empty selection is a 404, not an empty image")
    void emptyExportIs404() throws Exception {
        assertEquals(404, get("/diagram.svg?kind=wbs&entity=PATIENT&q=zzz-nothing").statusCode());
    }

    private static com.fasterxml.jackson.databind.JsonNode content(String path) throws Exception {
        var response = get(path + (path.contains("?") ? "&" : "?") + "format=json");
        assertEquals(200, response.statusCode(), path);
        return JSON.readTree(response.body()).get("content");
    }

    private static List<String> ids(com.fasterxml.jackson.databind.JsonNode array, String field) {
        var out = new ArrayList<String>();
        array.forEach(node -> out.add(node.get(field).asText()));
        return out;
    }

    @Test
    @DisplayName("the home page draws every root entity, not one per tab")
    void everyRootIsDrawn() throws Exception {
        var sections = ids(content("/diagrams").get("sections"), "entity");
        var model = AppModel.load(ViewTest.DATA.resolve("example"));
        assertEquals(model.index().roots(), sections);
    }

    @Test
    @DisplayName("several root entities can be picked together")
    void severalEntities() throws Exception {
        var content = content("/diagrams?entity=PATIENT&entity=SPECIMEN");
        assertEquals(List.of("PATIENT", "SPECIMEN"), ids(content.get("sections"), "entity"));

        // Ticking a third keeps the first two; ticking one again drops only that one.
        var entities = content.get("entities");
        for (var entity : entities) {
            var href = entity.get("href").asText();
            var drawn = ids(content(href).get("sections"), "entity");
            switch (entity.get("id").asText()) {
                case "PATIENT" -> assertEquals(List.of("SPECIMEN"), drawn);
                case "ENCOUNTER" -> assertEquals(List.of("PATIENT", "ENCOUNTER", "SPECIMEN"), drawn);
                default -> { }
            }
        }
    }

    @Test
    @DisplayName("several systems can be marked together, and each link toggles only its own")
    void severalSystemsMark() throws Exception {
        var content = content("/diagrams?entity=PATIENT&sys=KIS&sys=DIZ");
        var selected = new ArrayList<String>();
        String kisHref = null;
        for (var choice : content.get("systems")) {
            var id = choice.get("system").get("id").asText();
            if (choice.get("selected").asBoolean()) {
                selected.add(id);
            }
            if (id.equals("KIS")) {
                kisHref = choice.get("href").asText();
            }
        }
        assertEquals(List.of("KIS", "DIZ"), selected);

        var source = content.get("sections").get(0).get("source").asText();
        assertTrue(source.contains(org.genrelab.diagram.Colors.marker("#FFE4E1")), "KIS is marked");

        // Unticking KIS leaves DIZ ticked.
        var after = content(kisHref).get("systems");
        var still = new ArrayList<String>();
        after.forEach(c -> {
            if (c.get("selected").asBoolean()) {
                still.add(c.get("system").get("id").asText());
            }
        });
        assertEquals(List.of("DIZ"), still);
    }

    @Test
    @DisplayName("marking by system changes the exported picture")
    void markingChangesOutput() throws Exception {
        var plain = get("/diagram.puml?kind=wbs&entity=PATIENT").body();
        var marked = get("/diagram.puml?kind=wbs&entity=PATIENT&sys=KIS&sys=DIZ").body();

        var systems = AppModel.load(ViewTest.DATA.resolve("example")).index().systems();
        var kis = "<color:" + org.genrelab.diagram.Colors.marker(systems.get("KIS").color()) + ">";
        var diz = "<color:" + org.genrelab.diagram.Colors.marker(systems.get("DIZ").color()) + ">";

        assertFalse(plain.contains("<color:"));
        assertTrue(marked.contains(kis), "KIS is marked");
        assertTrue(marked.contains(diz), "DIZ is marked too");
    }

    @Test
    @DisplayName("the attribute diagrams offer no flow view and no system filter of their own")
    void diagramPageOffersOnlyWhatApplies() throws Exception {
        var content = content("/diagrams");
        assertFalse(ids(content.get("kinds"), "id").contains("flow"));
        var facets = ids(content.get("facets"), "key");
        assertFalse(facets.contains("system"), "systems are chosen by marking, not by a second filter");
        assertFalse(facets.contains("mode"));
    }

    @Test
    @DisplayName("an old flow link on the diagram page lands on the flow diagram")
    void oldFlowLinkRedirects() throws Exception {
        var response = get("/diagrams?kind=flow&sys=KIS");
        assertEquals(302, response.statusCode());
        assertTrue(response.headers().firstValue("Location").orElseThrow().startsWith("/flow/diagram?sys=KIS"));
    }

    @Test
    @DisplayName("the flow diagram draws nothing until a system is picked, and says so")
    void flowAsksFirst() throws Exception {
        var content = content("/flow/diagram");
        assertFalse(content.get("chosen").asBoolean());
        assertEquals("", content.get("svg").asText());
        assertFalse(content.get("message").asText().isBlank());
    }

    @Test
    @DisplayName("the flow page draws exactly the systems picked")
    void flowDrawsPickedSystems() throws Exception {
        var content = content("/flow/diagram?sys=KIS&sys=LIS");
        assertTrue(content.get("svg").asText().startsWith("<svg"));
        var source = content.get("source").asText();
        assertTrue(source.contains("as SYS_KIS "));
        assertTrue(source.contains("as SYS_LIS "));
        assertFalse(source.contains("as SYS_DIZ "), "DIZ was not picked");
    }

    @Test
    @DisplayName("both flow views offer systems and modes only, the documented system first")
    void flowSidebar() throws Exception {
        for (var page : List.of("/flow", "/flow/diagram")) {
            flowSidebar(content(page));
        }
    }

    private static void flowSidebar(com.fasterxml.jackson.databind.JsonNode content) {
        assertFalse(content.has("facets"), "entity and tag filters do not apply to the flow");
        var offered = new ArrayList<String>();
        content.get("systems").forEach(c -> offered.add(c.get("system").get("id").asText()));
        // The documented system is offered first and flagged: ticking it asks for what
        // originates in it, which no arrow can show.
        assertEquals("BIOBANK_LIMS", offered.get(0));
        assertTrue(content.get("systems").get(0).get("central").asBoolean());
        assertTrue(offered.containsAll(List.of("KIS", "LIS", "DIZ", "FDPG")), offered.toString());
    }

    @Test
    @DisplayName("transfer modes can be picked together, and each link toggles only its own")
    void modesCombine() throws Exception {
        for (var page : List.of("/flow?sys=KIS", "/flow/diagram?sys=KIS", "/diagrams?entity=ENCOUNTER&sys=KIS")) {
            var content = content(page + "&tm=IN&tm=MANUAL_IN");
            var picked = new ArrayList<String>();
            String inHref = null;
            for (var mode : content.get("modes")) {
                if (mode.get("current").asBoolean()) {
                    picked.add(mode.get("id").asText());
                }
                if (mode.get("id").asText().equals("IN")) {
                    inHref = mode.get("href").asText();
                }
            }
            assertEquals(List.of("IN", "MANUAL_IN"), picked, page);

            var after = new ArrayList<String>();
            content(inHref).get("modes").forEach(m -> {
                if (m.get("current").asBoolean()) {
                    after.add(m.get("id").asText());
                }
            });
            assertEquals(List.of("MANUAL_IN"), after, page + ": unticking inbound keeps manual input");
        }
    }

    @Test
    @DisplayName("the flow export draws the same selection as the page")
    void flowExport() throws Exception {
        var page = content("/flow/diagram?sys=DIZ&tm=OUT");
        var exported = get(page.get("pumlHref").asText()).body();
        assertEquals(page.get("source").asText(), exported);
    }

    @Test
    @DisplayName("the diagram and the list agree about what the filter selects")
    void diagramAndListAgree() throws Exception {
        // The same filter through two different pages must describe the same attributes --
        // which 1.x could not guarantee, because the servlet and the generators filtered
        // with separate code.
        var listed = JSON.readTree(get("/catalog?entity=ALIQUOT&tag=LIQUID&format=json").body())
                .get("content").get("items");
        var source = get("/diagram.puml?kind=wbs&entity=ALIQUOT&fentity=ALIQUOT&tag=LIQUID").body();

        assertTrue(listed.size() > 0);
        for (var item : listed) {
            assertTrue(source.contains("[[/items/" + item.get("id").asText() + "{"),
                    item.get("id").asText() + " is listed but not drawn");
        }
    }

    @Test
    @DisplayName("both diagram pages count a system by the selected transfer modes, and agree")
    void modeCountsAgree() throws Exception {
        var attributes = count(content("/diagrams?sys=KIS&tm=MANUAL_IN").get("systems"), "KIS");
        var flow = count(content("/flow?sys=KIS&tm=MANUAL_IN").get("systems"), "KIS");
        var expected = AppModel.load(ViewTest.DATA.resolve("example")).catalog().items().stream()
                .filter(i -> i.flows().stream().anyMatch(f -> f.system().equals("KIS") && f.mode().equals("MANUAL_IN")))
                .count();
        assertEquals(expected, attributes);
        assertEquals(expected, flow);
        assertTrue(count(content("/diagrams?sys=KIS").get("systems"), "KIS") > attributes,
                "without a mode every KIS flow counts");

        // A mode that leaves a system with nothing does not take it off the list.
        var offered = content("/diagrams").get("systems").size();
        assertEquals(offered, content("/diagrams?sys=KIS&tm=MANUAL_IN").get("systems").size());
    }

    @Test
    @DisplayName("a mode left in the URL with no system ticked does not narrow the counts")
    void strayModeIgnored() throws Exception {
        var plain = content("/diagrams").get("systems");
        var stray = content("/diagrams?tm=MANUAL_IN").get("systems");
        assertEquals(plain, stray);
        // And ticking a system from there does not bring the stray mode back.
        for (var choice : stray) {
            assertFalse(choice.get("href").asText().contains("tm="), choice.get("href").asText());
        }
    }

    @Test
    @DisplayName("the counts follow the focused entities: what the trees on screen mark")
    void countsFollowFocus() throws Exception {
        var model = AppModel.load(ViewTest.DATA.resolve("example"));
        var tree = new java.util.HashSet<String>();
        var pending = new java.util.ArrayDeque<>(List.of("PATIENT"));
        while (!pending.isEmpty()) {
            var e = pending.pop();
            if (tree.add(e)) {
                pending.addAll(model.index().children().getOrDefault(e, List.of()));
            }
        }
        var expected = model.catalog().items().stream()
                .filter(i -> i.entities().stream().anyMatch(tree::contains))
                .filter(i -> i.flows().stream().anyMatch(f -> f.system().equals("KIS")))
                .count();

        var focused = count(content("/diagrams?sys=KIS&entity=PATIENT").get("systems"), "KIS");
        assertEquals(expected, focused);
        assertTrue(focused < count(content("/diagrams?sys=KIS").get("systems"), "KIS"),
                "focusing one tree counts less than all of them");
        // The list offered stays the same.
        assertEquals(content("/diagrams").get("systems").size(),
                content("/diagrams?entity=PATIENT").get("systems").size());
    }

    private static long count(com.fasterxml.jackson.databind.JsonNode systems, String id) {
        for (var choice : systems) {
            if (choice.get("system").get("id").asText().equals(id)) {
                return choice.get("count").asLong();
            }
        }
        throw new AssertionError(id + " not offered");
    }

    // ---- the data flow's web view -------------------------------------------------------

    private static List<String> systemIds(com.fasterxml.jackson.databind.JsonNode nodes) {
        var out = new ArrayList<String>();
        nodes.forEach(n -> out.add(n.get("system").get("id").asText()));
        return out;
    }

    @Test
    @DisplayName("the flow web view shows every system at once, each on the side its flows take")
    void flowWebShowsEverySystem() throws Exception {
        var content = content("/flow");
        assertFalse(content.get("empty").asBoolean());
        var in = systemIds(content.get("inbound"));
        var out = systemIds(content.get("outbound"));
        assertTrue(in.containsAll(List.of("KIS", "LIS", "PATHOLOGY_SYSTEM", "TUMOR_REGISTRY",
                "CONSENT_MANAGER", "PSEUDONYM_SERVICE")), in.toString());
        assertTrue(out.containsAll(List.of("DIZ", "FDPG", "PSEUDONYM_SERVICE", "TUMOR_REGISTRY")), out.toString());
        assertFalse(in.contains("DIZ"), "DIZ only receives");
        assertFalse(in.contains("BIOBANK_LIMS") || out.contains("BIOBANK_LIMS"), "the documented system is the hub");
        var hubModes = new java.util.TreeSet<String>();
        content.get("hub").get("entities").forEach(e -> e.get("items").forEach(i -> {
            assertTrue(i.get("hasOrigin").asBoolean(), "everything in the hub originates there");
            i.get("modes").forEach(m -> hubModes.add(m.get("id").asText()));
        }));
        assertEquals(java.util.Set.of("MANUAL_IN", "DERIVED"), hubModes);
    }

    @Test
    @DisplayName("the flow web view accounts for every flow in the catalog, none cut off")
    void flowWebAccountsForEveryFlow() throws Exception {
        // Independently from the catalog: system -> mode -> distinct attributes.
        var expected = new java.util.TreeMap<String, Integer>();
        var model = AppModel.load(ViewTest.DATA.resolve("example"));
        for (var system : model.domain().systems()) {
            for (var mode : model.domain().transferModes()) {
                var n = (int) model.catalog().items().stream()
                        .filter(i -> i.flows().stream().anyMatch(
                                f -> f.system().equals(system.id()) && f.mode().equals(mode.id())))
                        .count();
                if (n > 0) {
                    expected.put(system.id() + "/" + mode.id(), n);
                }
            }
        }

        var content = content("/flow");
        // system/mode -> attributes, collected from every entity group of every box.
        var seen = new java.util.TreeMap<String, java.util.Set<String>>();
        var hub = content.get("hub");
        listed(hub.get("system").get("id").asText(), hub, seen);
        for (var side : List.of("inbound", "outbound")) {
            content.get(side).forEach(node -> listed(node.get("system").get("id").asText(), node, seen));
        }
        var shown = new java.util.TreeMap<String, Integer>();
        seen.forEach((key, items) -> shown.put(key, items.size()));
        assertEquals(expected, shown);
    }

    /** Files a box's attributes under system/mode, checking each count the box states. */
    private static void listed(String system, com.fasterxml.jackson.databind.JsonNode box,
            java.util.Map<String, java.util.Set<String>> seen) {
        var distinct = new java.util.HashSet<String>();
        box.get("entities").forEach(e -> {
            assertEquals(e.get("count").asInt(), e.get("items").size(), e.get("entity").toString());
            e.get("items").forEach(i -> {
                distinct.add(i.get("id").asText());
                i.get("modes").forEach(m -> seen.computeIfAbsent(system + "/" + m.get("id").asText(),
                        k -> new java.util.HashSet<>()).add(i.get("id").asText()));
            });
        });
        assertEquals(box.get("count").asInt(), distinct.size(), system);
    }

    @Test
    @DisplayName("the flow web view narrows to the systems and modes ticked, and opens them")
    void flowWebFollowsSelection() throws Exception {
        var kis = content("/flow?sys=KIS");
        assertEquals(List.of("KIS"), systemIds(kis.get("inbound")));
        assertEquals(0, kis.get("outbound").size());
        assertEquals(0, kis.get("hub").get("entities").size(), "the LIMS was not ticked");
        kis.get("inbound").get(0).get("entities").forEach(g -> assertTrue(g.get("open").asBoolean()));

        var typedPage = content("/flow?sys=KIS&tm=MANUAL_IN");
        var typed = typedPage.get("inbound").get(0);
        typed.get("entities").forEach(e -> e.get("items").forEach(i -> {
            assertEquals(List.of("MANUAL_IN"), ids(i.get("modes"), "id"));
            assertTrue(i.get("hasOrigin").asBoolean(), "typed into the KIS: marked as originating there");
        }));
        assertFalse(typed.get("transfers").asBoolean(), "typed in, not transferred: a dashed wire");
        assertEquals(0, typedPage.get("inModes").size(), "an origin labels no fork");

        assertTrue(content("/flow?sys=DIZ&tm=IN").get("empty").asBoolean());
    }

    @Test
    @DisplayName("each tab switches between web and diagram, keeping what both views can show")
    void viewSwitchKeepsChoices() throws Exception {
        var web = content("/flow?sys=KIS&tm=IN").get("views");
        assertTrue(web.get(0).get("current").asBoolean());
        var toDiagram = web.get(1).get("href").asText();
        assertTrue(toDiagram.startsWith("/flow/diagram?sys=KIS&tm=IN"), toDiagram);
        var back = content(toDiagram).get("views").get(0).get("href").asText();
        assertTrue(back.startsWith("/flow?sys=KIS&tm=IN"), back);

        // The diagram page's sidebar shows search and tags only. Everything else the list was
        // filtered by turns into something the diagrams show -- never a hidden filter.
        var list = content("/catalog?entity=SPECIMEN&system=KIS&mode=IN&q=zeit&tag=MDAT").get("views");
        var toDiagrams = list.get(1).get("href").asText();
        assertTrue(toDiagrams.startsWith("/diagrams"), toDiagrams);
        for (var hidden : List.of("fentity=", "system=", "mode=")) {
            assertFalse(toDiagrams.contains(hidden), hidden + " would narrow the trees unseen: " + toDiagrams);
        }
        for (var shown : List.of("entity=", "sys=KIS", "tm=IN", "q=zeit", "tag=MDAT")) {
            assertTrue(toDiagrams.contains(shown), shown + " missing: " + toDiagrams);
        }
        var diagrams = content(toDiagrams);
        var trees = new ArrayList<String>();
        diagrams.get("entities").forEach(e -> {
            if (e.get("current").asBoolean()) {
                trees.add(e.get("id").asText());
            }
        });
        assertEquals(DiagramView.roots(AppModel.load(ViewTest.DATA.resolve("example")), List.of("SPECIMEN")),
                trees, "the specimen's tree is the one drawn");
        assertTrue(diagrams.get("marking").asBoolean(), "KIS is marked");

        var toList = diagrams.get("views").get(0).get("href").asText();
        assertTrue(toList.startsWith("/catalog") && toList.contains("q=zeit") && toList.contains("tag=MDAT"), toList);

        var home = JSON.readTree(get("/diagrams?format=json").body()).get("chrome").get("homeHref").asText();
        assertTrue(home.startsWith("/catalog"), "the brand link leads home: " + home);
    }

    @Test
    @DisplayName("a flow naming none of its attribute's entities is still listed, under no entity")
    void flowWebListsUnassigned(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        try (var files = java.nio.file.Files.list(ViewTest.DATA.resolve("example"))) {
            for (var file : files.toList()) {
                java.nio.file.Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
        // PAT_GENDER is a Person attribute; scope its KIS flow to Specimen (a C5 error).
        var catalogFile = dir.resolve("mii.catalog.json");
        var tree = JSON.readTree(catalogFile.toFile());
        for (var item : tree.get("items")) {
            if ("PAT_GENDER".equals(item.get("id").asText())) {
                for (var flow : item.get("flows")) {
                    if ("KIS".equals(flow.get("system").asText())) {
                        ((com.fasterxml.jackson.databind.node.ObjectNode) flow).putArray("entities").add("SPECIMEN");
                    }
                }
            }
        }
        JSON.writeValue(catalogFile.toFile(), tree);

        var content = JSON.valueToTree(FlowWebView.build(AppModel.load(dir), new FlowQuery(
                List.of("KIS"), List.of("IN"), "de")).content());
        var groups = content.get("inbound").get(0).get("entities");
        var last = groups.get(groups.size() - 1);
        assertEquals("", last.get("entity").get("id").asText(), "the unassigned group comes last");
        assertEquals(List.of("PAT_GENDER"), ids(last.get("items"), "id"));
        assertEquals(1, last.get("count").asInt(), "counts are in the JSON");
    }

    @Test
    @DisplayName("the main navigation has two tabs with views, and both views light their tab")
    void navigationTabs() throws Exception {
        for (var page : List.of("/catalog", "/diagrams", "/flow", "/flow/diagram")) {
            var nav = JSON.readTree(get(page + "?format=json").body()).get("chrome").get("nav");
            assertEquals(List.of("attributes", "flow", "domain"), ids(nav, "id"));
            var current = new ArrayList<String>();
            nav.forEach(n -> {
                if (n.get("current").asBoolean()) {
                    current.add(n.get("id").asText());
                }
            });
            assertEquals(List.of(page.startsWith("/flow") ? "flow" : "attributes"), current, page);
        }
    }

    @Test
    @DisplayName("the flow web view renders as HTML with every attribute linked")
    void flowWebHtml() throws Exception {
        var html = get("/flow?sys=KIS").body();
        assertTrue(html.contains("class=\"flowweb"));
        assertTrue(html.contains("<details class=\"flowentity\" open>"));
        assertFalse(html.contains("<summary>Eingehend"), "the transfer mode is on the fork, not in the box");
        assertTrue(html.contains("href=\"/items/PAT_GENDER?lang"));
    }

    @Test
    @DisplayName("each fork is labelled with its side's transfer modes, and never with an origin")
    void forkLabels() throws Exception {
        var content = JSON.readTree(get("/flow?format=json&lang=en").body()).get("content");
        assertEquals(List.of("IN"), ids(content.get("inModes"), "id"), "MANUAL_IN is an origin, not on a wire");
        assertEquals(List.of("OUT"), ids(content.get("outModes"), "id"));
        var html = get("/flow?lang=en").body();
        assertTrue(html.contains("<div class=\"flowfork in\"><span class=\"forklabel\"><span>Inbound</span>"));
        assertTrue(html.contains("<div class=\"flowfork out\"><span class=\"forklabel\"><span>Outbound</span>"));
    }

    private static String body(Server from, String path) throws Exception {
        try (var client = java.net.http.HttpClient.newHttpClient()) {
            return client.send(java.net.http.HttpRequest.newBuilder(
                            java.net.URI.create("http://127.0.0.1:" + from.port() + path)).build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString()).body();
        }
    }

    @Test
    @DisplayName("with dark diagrams on, both diagram pages carry and offer both versions")
    void darkDiagramsOn() throws Exception {
        try (var dark = new Server(AppModel.load(ViewTest.DATA.resolve("example")), "127.0.0.1", 0, true, false,
                false, true).start()) {
            for (var path : List.of("/diagrams?entity=PATIENT&sys=KIS&lang=en", "/flow/diagram?sys=KIS&lang=en")) {
                var html = body(dark, path);
                assertTrue(html.contains("class=\"diagram themed\""), path);
                assertTrue(html.contains("<div class=\"in-light\"><svg"), path);
                assertTrue(html.contains("<div class=\"in-dark\"><svg"), path);
                assertTrue(html.contains("theme&#x3D;dark\" download"), path);
                assertTrue(html.contains("SVG (light)") && html.contains("SVG (dark)"), path);
            }
            assertTrue(body(dark, "/diagrams?sys=KIS").contains("--mark-dark:#FFE4E1"), "the sidebar matches");
            assertTrue(body(dark, "/diagram.svg?kind=wbs&entity=PATIENT&theme=dark").contains("background:#1D2024"));
            assertFalse(body(dark, "/diagram.svg?kind=wbs&entity=PATIENT").contains("background:#1D2024"));
        }
    }

    @Test
    @DisplayName("with dark diagrams off nothing is dark, even when the address asks")
    void darkDiagramsOff() throws Exception {
        for (var path : List.of("/diagrams?entity=PATIENT&sys=KIS", "/flow/diagram?sys=KIS")) {
            var html = get(path).body();
            assertFalse(html.contains("in-dark") || html.contains("theme&#x3D;dark") || html.contains("--mark-dark"), path);
        }
        assertFalse(get("/diagram.svg?kind=wbs&entity=PATIENT&theme=dark").body().contains("background:#1D2024"));
    }

    @Test
    @DisplayName("every diagram can be maximised, and closing it leads back to where it was")
    void maximise() throws Exception {
        var html = get("/diagrams?entity=PATIENT&entity=ENCOUNTER&lang=en").body();
        for (var entity : List.of("PATIENT", "ENCOUNTER")) {
            assertTrue(html.contains("id=\"max-" + entity + "\""), entity);
            assertTrue(html.contains("class=\"maximise\" href=\"#max-" + entity + "\""), entity);
            assertTrue(html.contains("class=\"restore\" href=\"#e-" + entity + "\""), entity);
            assertTrue(html.contains("id=\"e-" + entity + "\""), entity);
        }
        var flow = get("/flow/diagram?sys=KIS&lang=en").body();
        assertTrue(flow.contains("id=\"max-flow\"") && flow.contains("class=\"maximise\" href=\"#max-flow\""));
        assertTrue(flow.contains("id=\"diagram\"") && flow.contains("class=\"restore\" href=\"#diagram\""));
    }
}
