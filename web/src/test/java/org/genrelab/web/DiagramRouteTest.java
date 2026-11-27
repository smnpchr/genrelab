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
    @DisplayName("every diagram kind renders through the web layer")
    void everyKindRenders() throws Exception {
        for (var kind : new String[] {"wbs", "mindmap", "json", "flow"}) {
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

        assertTrue(content.get("source").asText().startsWith("@startwbs"));
        assertTrue(content.get("svg").asText().startsWith("<svg"));
        assertTrue(content.get("kinds").isArray());
        assertFalse(content.get("empty").asBoolean());
        assertFalse(content.get("failed").asBoolean());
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

    @Test
    @DisplayName("highlighting by system changes the picture")
    void highlightingChangesOutput() throws Exception {
        var plain = get("/diagram.puml?kind=wbs&entity=PATIENT").body();
        var coloured = get("/diagram.puml?kind=wbs&entity=PATIENT&hs=KIS").body();

        assertFalse(plain.contains("<<KIS>>"));
        assertTrue(coloured.contains("<<KIS>>"));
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
            assertTrue(source.contains("[[/items/" + item.get("id").asText() + " "),
                    item.get("id").asText() + " is listed but not drawn");
        }
    }
}
