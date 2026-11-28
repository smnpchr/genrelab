package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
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

/** End to end over real HTTP, on an ephemeral port. */
class ServerTest {

    private static Server server;
    private static HttpClient client;
    private static final ObjectMapper JSON = new ObjectMapper();

    @BeforeAll
    static void start() {
        server = new Server(AppModel.load(ViewTest.DATA.resolve("example")), "127.0.0.1", 0, true).start();
        client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @AfterAll
    static void stop() {
        if (server != null) {
            server.close();
        }
    }

    private static HttpResponse<String> get(String path, String... headers) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path));
        for (var i = 0; i < headers.length; i += 2) {
            builder.header(headers[i], headers[i + 1]);
        }
        return client.send(builder.GET().build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("the root redirects to the attribute diagrams, the home page")
    void rootRedirects() throws Exception {
        var response = get("/");
        assertEquals(302, response.statusCode());
        assertTrue(response.headers().firstValue("Location").orElseThrow().startsWith("/diagrams"));
    }

    @Test
    @DisplayName("the catalog renders HTML containing real attribute names")
    void catalogHtml() throws Exception {
        var response = get("/catalog");
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));

        var body = response.body();
        assertTrue(body.startsWith("<!doctype html>"));
        assertTrue(body.contains("Probenart"), "an attribute label should appear");
        assertTrue(body.contains("78") && body.contains("Attribute"), "the count should appear");
        // UTF-8 all the way through, not mojibake.
        assertTrue(body.contains("Universitätsbiobank"));
        // Grouped by entity, with a jump to each group.
        assertTrue(body.contains("id=\"e-SPECIMEN\""));
        assertTrue(body.contains("href=\"#e-SPECIMEN\""));
        assertTrue(body.contains("class=\"fork"), "the data flow is a fork, not a line of chips");
    }

    @Test
    @DisplayName("the same URL serves JSON when asked, with the same content")
    void catalogJson() throws Exception {
        var response = get("/catalog?format=json");
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));

        JsonNode root = JSON.readTree(response.body());
        assertEquals(78, root.get("content").get("total").asInt());
        assertFalse(root.has("view"), "the template name is a rendering detail, not API surface");
        assertTrue(root.get("chrome").has("lang"));
        assertTrue(root.get("content").get("items").isArray());
        assertTrue(root.get("content").get("items").get(0).has("id"), "items carry stable ids");
    }

    @Test
    @DisplayName("an API client gets JSON from the Accept header alone")
    void acceptHeaderNegotiation() throws Exception {
        var response = get("/catalog", "Accept", "application/json");
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
    }

    @Test
    @DisplayName("a browser Accept header still gets HTML")
    void browserGetsHtml() throws Exception {
        var response = get("/catalog", "Accept",
                "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,*/*;q=0.8");
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));
    }

    @Test
    @DisplayName("filters narrow the result and survive into the JSON")
    void filtersApply() throws Exception {
        var all = JSON.readTree(get("/catalog?format=json").body());
        var filtered = JSON.readTree(get("/catalog?entity=ALIQUOT&format=json").body());

        assertTrue(filtered.get("content").get("shown").asInt() < all.get("content").get("shown").asInt());
        assertTrue(filtered.get("content").get("filtered").asBoolean());
    }

    @Test
    @DisplayName("search finds an attribute by its German label, and by documentation text")
    void searchWorks() throws Exception {
        var response = JSON.readTree(get("/catalog?q=Probenart&format=json").body());
        var ids = new java.util.ArrayList<String>();
        response.get("content").get("items").forEach(item -> ids.add(item.get("id").asText()));

        assertTrue(ids.contains("SPECIMEN_TYPE"), "matched by label: " + ids);
        // SPECIMEN_SPREC_CODE's note mentions "Probenart", so search reaches documentation too.
        assertTrue(ids.contains("SPECIMEN_SPREC_CODE"), "matched by documentation: " + ids);
        assertTrue(ids.size() < 10, "search should narrow, not return everything: " + ids.size());
    }

    @Test
    @DisplayName("an item page renders its flows")
    void itemPage() throws Exception {
        var response = get("/items/SPECIMEN_TYPE");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Probenart"));
        assertTrue(response.body().contains("Datenfluss"));
    }

    @Test
    @DisplayName("an item's JSON exposes resolved edge types and entities")
    void itemJson() throws Exception {
        var root = JSON.readTree(get("/items/PATIENT_ID?format=json").body());
        var flows = root.get("content").get("flows");
        assertTrue(flows.isArray() && !flows.isEmpty());

        var first = flows.get(0);
        assertTrue(first.has("mode") && first.has("system") && first.has("arrow"));
        assertTrue(first.get("system").has("color"), "a graph renderer needs the colour");
    }

    @Test
    @DisplayName("an unknown item is a 404 page, not a crash")
    void unknownItem() throws Exception {
        var response = get("/items/NO_SUCH_ATTRIBUTE");
        assertEquals(404, response.statusCode());
        assertTrue(response.body().contains("Nicht gefunden"));
    }

    @Test
    @DisplayName("the model page lists the domain's own vocabulary")
    void domainPage() throws Exception {
        var response = get("/domain");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Entitäten"));
        assertTrue(response.body().contains("Bioprobe"));
        assertTrue(response.body().contains("dokumentiertes System"));
    }

    @Test
    @DisplayName("the stylesheet is served from the jar")
    void stylesheet() throws Exception {
        var response = get("/static/app.css");
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/css"));
        assertTrue(response.body().contains("--accent"));
    }

    @Test
    @DisplayName("static serving cannot be walked out of, unlike 1.x")
    void noPathTraversal() throws Exception {
        for (var attempt : new String[] {
            "/static/../../../../etc/passwd",
            "/static/..%2f..%2f..%2fetc%2fpasswd",
            "/static/subdir/app.css",
            "/static/.env",
        }) {
            var response = get(attempt);
            assertEquals(404, response.statusCode(), attempt);
            assertFalse(response.body().contains("root:"), attempt);
        }
    }

    @Test
    @DisplayName("a POST is refused rather than silently treated as a GET")
    void postRefused() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/catalog"))
                .POST(HttpRequest.BodyPublishers.ofString("x=1"))
                .build();
        assertEquals(405, client.send(request, HttpResponse.BodyHandlers.ofString()).statusCode());
    }

    @Test
    @DisplayName("empty query parameters are ignored rather than filtering on empty")
    void emptyParameters() throws Exception {
        var response = JSON.readTree(get("/catalog?q=&tag=&entity=&format=json").body());
        assertFalse(response.get("content").get("filtered").asBoolean());
        assertEquals(78, response.get("content").get("shown").asInt());
    }

    @Test
    @DisplayName("a malformed percent-escape is treated literally rather than throwing")
    void malformedEscapeIsTolerated() {
        // java.net.URI refuses to build such a URL at all, so this is exercised at the parser:
        // a client that sends it by hand must not take the server down.
        var params = Server.parseQuery("q=%zz&entity=SPECIMEN");
        assertEquals("%zz", params.get("q").get(0));
        assertEquals("SPECIMEN", params.get("entity").get(0));
    }

    @Test
    @DisplayName("a repeated parameter keeps every value, which is how tags stack")
    void repeatedParameters() {
        var params = Server.parseQuery("tag=TISSUE&tag=LIQUID");
        assertEquals(java.util.List.of("TISSUE", "LIQUID"), params.get("tag"));
    }

    @Test
    @DisplayName("health responds without touching the catalog")
    void health() throws Exception {
        var response = get("/health");
        assertEquals(200, response.statusCode());
        assertEquals("ok", response.body());
    }

    @Test
    @DisplayName("the banner's count links to a page listing every finding")
    void findingsPage() throws Exception {
        var catalog = get("/catalog").body();
        // Mustache escapes '=' in attributes; the browser decodes it.
        assertTrue(catalog.contains("href=\"/findings?lang"), "the banner links to the findings");

        var response = get("/findings");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("C8"));
        assertTrue(response.body().contains("href=\"/items/ENC_WARD?lang"),
                "a finding about an attribute links to it");
    }

    @Test
    @DisplayName("the findings page serves JSON too, with each finding tied to its attribute")
    void findingsJson() throws Exception {
        var content = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(get("/findings?format=json").body()).get("content");
        assertEquals(0, content.get("errors").size());
        var warnings = content.get("warnings");
        assertEquals(3, warnings.size());
        var ids = new java.util.ArrayList<String>();
        warnings.forEach(w -> {
            assertEquals("C8", w.get("code").asText());
            assertFalse(w.get("rule").asText().isBlank());
            ids.add(w.get("item").get("id").asText());
        });
        assertTrue(ids.contains("ENC_WARD"), ids.toString());
    }
}
