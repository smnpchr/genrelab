package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A server follows its data directory: a change on disk shows at the next request, with no
 * restart. This is what lets a read-only server on the network and an editing server on the
 * maintainer's machine share one directory.
 */
class ReloadTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    @TempDir
    Path dir;
    private Server reader;

    @BeforeEach
    void start() throws Exception {
        try (var files = Files.list(ViewTest.DATA.resolve("example"))) {
            for (var file : files.toList()) {
                Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
        // Rechecking on every request, so the test needs no sleep.
        reader = new Server(AppModel.load(dir), "127.0.0.1", 0, true, false, false, Duration.ZERO).start();
    }

    @AfterEach
    void stop() {
        reader.close();
    }

    private String label(Server server, String id) throws Exception {
        var body = client.send(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.port() + "/catalog?format=json")).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertEquals(200, body.statusCode());
        for (var item : JSON.readTree(body.body()).get("content").get("items")) {
            if (item.get("id").asText().equals(id)) {
                return item.get("label").asText();
            }
        }
        return null;
    }

    private void relabel(String id, String label) throws Exception {
        var file = dir.resolve("mii.catalog.json");
        var tree = JSON.readTree(file.toFile());
        for (var item : tree.get("items")) {
            if (item.get("id").asText().equals(id)) {
                ((ObjectNode) item.get("label")).put("de", label);
            }
        }
        JSON.writeValue(file.toFile(), tree);
    }

    @Test
    @DisplayName("a file changed on disk is served at the next request")
    void followsTheFiles() throws Exception {
        assertEquals("Station", label(reader, "ENC_WARD"));
        relabel("ENC_WARD", "Station (neu)");
        assertEquals("Station (neu)", label(reader, "ENC_WARD"));
    }

    @Test
    @DisplayName("a file that no longer loads leaves the last good data served, until it is fixed")
    void survivesABrokenFile() throws Exception {
        var file = dir.resolve("mii.catalog.json");
        var good = Files.readString(file);
        Files.writeString(file, good.substring(0, good.length() / 2));
        assertEquals("Station", label(reader, "ENC_WARD"), "still the previous version");
        assertEquals("Station", label(reader, "ENC_WARD"), "and again");
        assertEquals(1, reader.failedReloads(), "the broken file was tried once, not per request");

        Files.writeString(file, good.replace("\"Station\"", "\"Station (repariert)\""));
        assertEquals("Station (repariert)", label(reader, "ENC_WARD"));
    }

    @Test
    @DisplayName("a README or a backup file beside the data is not a change")
    void ignoresOtherFiles() throws Exception {
        var before = AppModel.load(dir).stamp();
        Files.writeString(dir.resolve("README.md"), "notes");
        Files.writeString(dir.resolve("mii.catalog.json~"), "backup");
        assertEquals(before, DataStamp.of(dir));
    }

    private HttpResponse<String> save(Server server, String revision, String label) throws Exception {
        var form = "action=save&id=PAT_GENDER&entity=PATIENT&label.en=&label.de="
                + URLEncoder.encode(label, StandardCharsets.UTF_8)
                + (revision == null ? "" : "&revision=" + URLEncoder.encode(revision, StandardCharsets.UTF_8));
        return client.send(HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.port() + "/items/PAT_GENDER"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private String formRevision(Server server) throws Exception {
        var page = client.send(HttpRequest.newBuilder(URI.create(
                        "http://127.0.0.1:" + server.port() + "/items/PAT_GENDER/edit?format=json")).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return JSON.readTree(page.body()).get("chrome").get("revision").asText();
    }

    @Test
    @DisplayName("a form built before a change on disk is refused after the change is reloaded")
    void staleFormRefused() throws Exception {
        var editor = new Server(AppModel.load(dir), "127.0.0.1", 0, true, true, false, Duration.ZERO).start();
        try {
            var opened = formRevision(editor);
            relabel("PAT_GENDER", "von Hand geändert");
            // Any page request now reloads the changed file...
            assertEquals("von Hand geändert", label(editor, "PAT_GENDER"));
            // ...but the form opened before it must not overwrite it.
            assertEquals(409, save(editor, opened, "aus dem alten Formular").statusCode());
            assertEquals("von Hand geändert", label(editor, "PAT_GENDER"));

            // A form opened after the change saves.
            assertEquals(302, save(editor, formRevision(editor), "neu").statusCode());
            assertEquals("neu", label(editor, "PAT_GENDER"));
        } finally {
            editor.close();
        }
    }

    @Test
    @DisplayName("every form that saves carries the revision it was built from")
    void formsCarryTheRevision() throws Exception {
        var editor = new Server(AppModel.load(dir), "127.0.0.1", 0, true, true, false, Duration.ZERO).start();
        try {
            for (var page : java.util.List.of("/items/PAT_GENDER/edit", "/items/new", "/catalog")) {
                var html = client.send(HttpRequest.newBuilder(
                                URI.create("http://127.0.0.1:" + editor.port() + page)).build(),
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).body();
                var forms = html.split("<form method=\"post\"", -1).length - 1;
                var carried = html.split("name=\"revision\" value=\"" + AppModel.load(dir).dataRevision() + "\"", -1).length - 1;
                assertEquals(forms, carried, page);
                org.junit.jupiter.api.Assertions.assertTrue(forms > 0, page);
            }
        } finally {
            editor.close();
        }
    }

    @Test
    @DisplayName("a read-only server shows what an editing server on the same directory saved")
    void followsAnotherServersEdits() throws Exception {
        var editor = new Server(AppModel.load(dir), "127.0.0.1", 0, true, true, false).start();
        try {
            var form = "action=save&id=PAT_GENDER&entity=PATIENT&label.en=&label.de="
                    + URLEncoder.encode("Geschlecht (bearbeitet)", StandardCharsets.UTF_8);
            var saved = client.send(HttpRequest.newBuilder(
                            URI.create("http://127.0.0.1:" + editor.port() + "/items/PAT_GENDER"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            assertEquals(302, saved.statusCode(), saved.body());
            assertEquals("Geschlecht (bearbeitet)", label(reader, "PAT_GENDER"));
        } finally {
            editor.close();
        }
    }
}
