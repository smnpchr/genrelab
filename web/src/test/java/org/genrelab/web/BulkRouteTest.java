package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.genrelab.model.CatalogFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Bulk assignment over HTTP, against a copy of the fixture. */
class BulkRouteTest {

    @TempDir
    Path dir;

    private Server server;
    private HttpClient client;

    @BeforeEach
    void start() throws IOException {
        try (var files = Files.list(ViewTest.DATA.resolve("example"))) {
            for (var file : files.toList()) {
                Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
        server = new Server(AppModel.load(dir), "127.0.0.1", 0, true, true, false).start();
        client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.close();
        }
    }

    /** Post to the bulk endpoint; pairs may repeat a key, which is how selections are sent. */
    private HttpResponse<String> bulk(String... pairs) throws Exception {
        var body = new ArrayList<String>();
        for (var i = 0; i < pairs.length; i += 2) {
            body.add(URLEncoder.encode(pairs[i], StandardCharsets.UTF_8) + "="
                    + URLEncoder.encode(pairs[i + 1], StandardCharsets.UTF_8));
        }
        return client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/items/bulk"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(String.join("&", body), StandardCharsets.UTF_8))
                        .build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private List<String> tagsOf(String id) {
        return AppModel.load(dir).item(id).tags();
    }

    private static String location(HttpResponse<String> response) {
        return response.headers().firstValue("Location").orElseThrow();
    }

    @Test
    @DisplayName("a tag is applied to every ticked attribute in one request")
    void addTagToSelection() throws Exception {
        var response = bulk(
                "action", "addTag", "scope", "selected", "bulkTag", "MANDATORY",
                "item", "PAT_GENDER", "item", "PAT_VITAL_STATUS", "item", "ENC_CLASS");

        assertEquals(302, response.statusCode());
        assertTrue(location(response).contains("m=bulkApplied"));

        for (var id : List.of("PAT_GENDER", "PAT_VITAL_STATUS", "ENC_CLASS")) {
            assertTrue(tagsOf(id).contains("MANDATORY"), id);
        }
    }

    @Test
    @DisplayName("the reported count is what changed, not what was asked for")
    void countReflectsRealChanges() throws Exception {
        // PATIENT_ID already carries IDAT, so only the other one actually changes.
        var response = bulk("action", "addTag", "scope", "selected", "bulkTag", "IDAT",
                "item", "PATIENT_ID", "item", "PAT_GENDER");

        assertTrue(location(response).contains("n=1"), location(response));
    }

    @Test
    @DisplayName("'all matching' resolves the filter on the server, not from the form")
    void applyToEverythingMatching() throws Exception {
        var before = AppModel.load(dir);
        var matching = CatalogFilter.NONE.withEntity("ALIQUOT").apply(before.catalog());
        assertFalse(matching.isEmpty());

        // No item fields at all: the selection comes from the filter the server re-applies.
        var response = bulk("action", "addTag", "scope", "filtered", "bulkTag", "MANDATORY",
                "entity", "ALIQUOT");
        assertEquals(302, response.statusCode());

        for (var item : matching) {
            assertTrue(tagsOf(item.id()).contains("MANDATORY"), item.id());
        }
        // And nothing outside the filter was touched.
        var untouched = before.catalog().items().stream()
                .filter(i -> !i.entities().contains("ALIQUOT"))
                .filter(i -> !i.tags().contains("MANDATORY"))
                .toList();
        for (var item : untouched) {
            assertFalse(tagsOf(item.id()).contains("MANDATORY"), item.id());
        }
    }

    @Test
    @DisplayName("removing a tag in bulk leaves attributes that never had it alone")
    void removeTag() throws Exception {
        bulk("action", "removeTag", "scope", "selected", "bulkTag", "MDAT",
                "item", "PAT_GENDER", "item", "SPECIMEN_TYPE");

        assertFalse(tagsOf("PAT_GENDER").contains("MDAT"));
        // SPECIMEN_TYPE never had MDAT; removing it is a no-op, not an error.
        assertFalse(tagsOf("SPECIMEN_TYPE").contains("MDAT"));
    }

    @Test
    @DisplayName("a flow is added in bulk with the wildcard scope")
    void addFlow() throws Exception {
        bulk("action", "addFlow", "scope", "selected", "bulkMode", "OUT", "bulkSystem", "TUMOR_REGISTRY",
                "item", "PAT_GENDER", "item", "PAT_VITAL_STATUS");

        for (var id : List.of("PAT_GENDER", "PAT_VITAL_STATUS")) {
            var flow = AppModel.load(dir).item(id).flows().stream()
                    .filter(f -> f.system().equals("TUMOR_REGISTRY")).findFirst().orElseThrow();
            assertEquals("OUT", flow.mode());
            assertEquals(List.of(), flow.entities());
        }
    }

    @Test
    @DisplayName("an attribute that already has the flow does not fail the whole batch")
    void addFlowSkipsExistingRatherThanBreakingC9() throws Exception {
        // PATIENT_ID already has IN/KIS. Without skipping, rule C9 would reject everything.
        var response = bulk("action", "addFlow", "scope", "selected", "bulkMode", "IN", "bulkSystem", "KIS",
                "item", "PATIENT_ID", "item", "PAT_GENDER");

        assertEquals(302, response.statusCode(), response.body());
        assertEquals(1, AppModel.load(dir).item("PATIENT_ID").flows().stream()
                .filter(f -> f.mode().equals("IN") && f.system().equals("KIS")).count());
        assertTrue(AppModel.load(dir).item("PAT_GENDER").flows().stream()
                .anyMatch(f -> f.mode().equals("IN") && f.system().equals("KIS")));
    }

    @Test
    @DisplayName("a flow is removed in bulk")
    void removeFlow() throws Exception {
        bulk("action", "removeFlow", "scope", "selected", "bulkMode", "IN", "bulkSystem", "KIS",
                "item", "PATIENT_ID");

        assertFalse(AppModel.load(dir).item("PATIENT_ID").flows().stream()
                .anyMatch(f -> f.mode().equals("IN") && f.system().equals("KIS")));
    }

    @Test
    @DisplayName("a bulk change that would break a rule is refused and nothing is written")
    void invalidBulkIsRefused() throws Exception {
        var before = Files.readString(dir.resolve("mii.catalog.json"));

        var response = bulk("action", "addTag", "scope", "selected", "bulkTag", "NO_SUCH_TAG",
                "item", "PAT_GENDER");

        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("C3"));
        assertEquals(before, Files.readString(dir.resolve("mii.catalog.json")));
    }

    @Test
    @DisplayName("the whole batch is all or nothing")
    void batchIsAtomic() throws Exception {
        var before = Files.readString(dir.resolve("mii.catalog.json"));

        // One bad id in the batch -- unknown tag -- and none of the good ones land either.
        bulk("action", "addTag", "scope", "selected", "bulkTag", "GHOST",
                "item", "PAT_GENDER", "item", "PAT_VITAL_STATUS", "item", "ENC_CLASS");

        assertEquals(before, Files.readString(dir.resolve("mii.catalog.json")));
    }

    @Test
    @DisplayName("an empty selection says so instead of writing nothing silently")
    void emptySelection() throws Exception {
        var response = bulk("action", "addTag", "scope", "selected", "bulkTag", "MANDATORY");
        assertEquals(302, response.statusCode());
        assertTrue(location(response).contains("m=nothingSelected"));
    }

    @Test
    @DisplayName("the filter is carried back, so you return to the view you were looking at")
    void filterSurvivesTheRoundTrip() throws Exception {
        var response = bulk("action", "addTag", "scope", "filtered", "bulkTag", "MANDATORY",
                "entity", "ALIQUOT", "q", "Probe", "lang", "en");
        var back = location(response);

        assertTrue(back.contains("entity=ALIQUOT"), back);
        assertTrue(back.contains("q=Probe"), back);
        assertTrue(back.contains("lang=en"), back);
    }

    @Test
    @DisplayName("an unknown bulk action is rejected")
    void unknownAction() throws Exception {
        assertEquals(400, bulk("action", "frobnicate", "item", "PAT_GENDER").statusCode());
    }

    @Test
    @DisplayName("a read-only server refuses bulk edits and shows no bulk bar")
    void readOnlyRefuses() throws Exception {
        server.close();
        server = new Server(AppModel.load(dir), "127.0.0.1", 0, true, false, false).start();

        assertEquals(403, bulk("action", "addTag", "scope", "selected", "bulkTag", "MANDATORY",
                "item", "PAT_GENDER").statusCode());

        var page = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/catalog")).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertFalse(page.body().contains("/items/bulk"));
    }

    @Test
    @DisplayName("the bulk bar offers every tag and system the domain declares")
    void barIsBuiltFromTheDomain() throws Exception {
        var page = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/catalog")).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        var model = AppModel.load(dir);

        assertTrue(page.body().contains("/items/bulk"));
        for (var tag : model.domain().tags()) {
            assertTrue(page.body().contains("value=\"" + tag.id() + "\""), tag.id());
        }
        for (var system : model.domain().systems()) {
            assertTrue(page.body().contains("value=\"" + system.id() + "\""), system.id());
        }
    }
}
