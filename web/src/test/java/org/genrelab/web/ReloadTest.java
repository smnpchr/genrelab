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
        assertEquals("Station", label(reader, "ENC_WARD"), "and again, without retrying the broken file");

        Files.writeString(file, good.replace("\"Station\"", "\"Station (repariert)\""));
        assertEquals("Station (repariert)", label(reader, "ENC_WARD"));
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
