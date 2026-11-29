package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.genrelab.model.DataDirectory;
import org.genrelab.model.Domain;
import org.genrelab.model.DomainEdit.Kind;
import org.genrelab.model.DomainStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Editing the vocabulary in the browser: every save validated against the catalog, written in
 * canonical form, and refused -- with nothing written -- when it would break something.
 */
class DomainEditRouteTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path dir;

    private Server server;
    private final HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    private Path domainFile;

    @BeforeEach
    void start() throws Exception {
        try (var files = Files.list(ViewTest.DATA.resolve("example"))) {
            for (var file : files.toList()) {
                Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
        domainFile = dir.resolve("mii.domain.yaml");
        server = new Server(AppModel.load(dir), "127.0.0.1", 0, true, true, false).start();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path)).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> post(String path, Map<String, List<String>> form) throws Exception {
        var body = new ArrayList<String>();
        form.forEach((k, values) -> values.forEach(v -> body.add(
                URLEncoder.encode(k, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8))));
        return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + path))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(String.join("&", body))).build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private JsonNode json(String path) throws Exception {
        var response = get(path + (path.contains("?") ? "&" : "?") + "format=json");
        assertEquals(200, response.statusCode(), path);
        return JSON.readTree(response.body());
    }

    /** The form exactly as the edit page fills it, so a test changes only what it means to. */
    private Map<String, List<String>> form(String editPath) throws Exception {
        var page = json(editPath);
        var form = new LinkedHashMap<String, List<String>>();
        form.put("revision", List.of(page.get("chrome").get("revision").asText()));
        for (var field : page.get("content").get("fields")) {
            var name = field.get("name").asText();
            switch (field.get("type").asText()) {
                case "fixed" -> { }
                case "select" -> field.get("options").forEach(o -> {
                    if (o.get("selected").asBoolean()) {
                        form.put(name, List.of(o.get("value").asText()));
                    }
                });
                case "checks" -> {
                    var ticked = new ArrayList<String>();
                    field.get("options").forEach(o -> {
                        if (o.get("selected").asBoolean()) {
                            ticked.add(o.get("value").asText());
                        }
                    });
                    form.put(name, ticked);
                }
                case "checkbox" -> {
                    if ("true".equals(field.path("value").asText())) {
                        form.put(name, List.of("true"));
                    }
                }
                default -> form.put(name, List.of(field.path("value").asText("")));
            }
        }
        return form;
    }

    private Domain domain() {
        return DataDirectory.loadDomain(domainFile);
    }

    private void assertCanonical() throws Exception {
        assertEquals(DomainStore.toText(domain(), domainFile), Files.readString(domainFile));
    }

    @Test
    @DisplayName("every definition of every kind has a form, and saving it unchanged changes nothing")
    void everyFormRoundTrips() throws Exception {
        var before = Files.readString(domainFile);
        var paths = new ArrayList<String>();
        paths.add("/domain/edit");
        var domain = domain();
        domain.entities().forEach(d -> paths.add("/domain/entities/" + d.id() + "/edit"));
        domain.transferModes().forEach(d -> paths.add("/domain/transferModes/" + d.id() + "/edit"));
        domain.edgeTypes().forEach(d -> paths.add("/domain/edgeTypes/" + d.id() + "/edit"));
        domain.systems().forEach(d -> paths.add("/domain/systems/" + d.id() + "/edit"));
        domain.tags().forEach(d -> paths.add("/domain/tags/" + d.id() + "/edit"));
        domain.docTypes().forEach(d -> paths.add("/domain/docTypes/" + d.id() + "/edit"));
        for (var path : paths) {
            var form = form(path);
            var target = path.substring(0, path.length() - "/edit".length());
            if (target.equals("/domain")) {
                target = "/domain";
            }
            var saved = post(target, form);
            assertEquals(302, saved.statusCode(), path + ": " + saved.body());
        }
        assertEquals(before, Files.readString(domainFile), "an unchanged form writes the same file");
    }

    @Test
    @DisplayName("a note saved in the browser is written as a field and shown on the model page")
    void noteIsSavedAndShown() throws Exception {
        var form = form("/domain/systems/KIS/edit");
        form.put("note", List.of("Führendes System.\n\nZweiter Absatz: .inf und no bleiben Text."));
        assertEquals(302, post("/domain/systems/KIS", form).statusCode());

        var kis = domain().systems().stream().filter(s -> s.id().equals("KIS")).findFirst().orElseThrow();
        assertEquals("Führendes System.\n\nZweiter Absatz: .inf und no bleiben Text.", kis.note());
        assertCanonical();

        var shown = new ArrayList<String>();
        json("/domain").get("content").get("systems").forEach(s -> shown.add(s.path("note").asText("")));
        assertTrue(shown.contains(kis.note()), shown.toString());
        assertTrue(get("/domain").body().contains("class=\"defnote\">Führendes System."));
    }

    @Test
    @DisplayName("an id is fixed once created: the catalog refers to it")
    void idIsFixed() throws Exception {
        var form = form("/domain/tags/MDAT/edit");
        form.put("id", List.of("RENAMED"));
        form.put("label.de", List.of("Medizinisch"));
        assertEquals(302, post("/domain/tags/MDAT", form).statusCode());
        var ids = domain().tags().stream().map(Domain.TagDef::id).toList();
        assertTrue(ids.contains("MDAT") && !ids.contains("RENAMED"), ids.toString());
    }

    @Test
    @DisplayName("a new definition is added last; an id already taken or missing is refused")
    void create() throws Exception {
        var form = form("/domain/tags/new");
        form.put("id", List.of("PILOT"));
        form.put("label.de", List.of("Pilot"));
        form.put("label.en", List.of("Pilot"));
        form.put("icon", List.of("🚀"));
        assertEquals(302, post("/domain/tags", form).statusCode());
        var tags = domain().tags();
        assertEquals("PILOT", tags.get(tags.size() - 1).id());
        assertEquals("🚀", tags.get(tags.size() - 1).icon());

        var again = form("/domain/tags/new");
        again.put("id", List.of("MDAT"));
        again.put("label.de", List.of("Doppelt"));
        var clash = post("/domain/tags", again);
        assertEquals(422, clash.statusCode());
        assertTrue(clash.body().contains("D1"));
        assertEquals("Medizinische Daten (MDAT)", domain().tags().stream()
                .filter(t -> t.id().equals("MDAT")).findFirst().orElseThrow().label().get("de"), "not overwritten");

        var blank = form("/domain/tags/new");
        assertEquals(422, post("/domain/tags", blank).statusCode());
    }

    @Test
    @DisplayName("deleting a definition still in use is refused, naming the attributes, and nothing is written")
    void deleteInUseRefused() throws Exception {
        var before = Files.readString(domainFile);
        var form = new LinkedHashMap<String, List<String>>(Map.of(
                "action", List.of("delete"), "revision", form("/domain/edit").get("revision")));
        var refused = post("/domain/tags/IDAT", form);
        assertEquals(422, refused.statusCode());
        assertTrue(refused.body().contains("href=\"/items/PATIENT_ID?lang"), "the attribute is linked");
        assertEquals(before, Files.readString(domainFile));
    }

    @Test
    @DisplayName("deleting a definition nothing uses removes it")
    void deleteUnused() throws Exception {
        var form = new LinkedHashMap<String, List<String>>(Map.of(
                "action", List.of("delete"), "revision", form("/domain/edit").get("revision")));
        assertEquals(302, post("/domain/edgeTypes/ETL", form).statusCode());
        assertFalse(domain().edgeTypes().stream().anyMatch(e -> e.id().equals("ETL")));
        assertCanonical();
    }

    @Test
    @DisplayName("a value that breaks a rule is refused with the rule shown")
    void invalidRefused() throws Exception {
        var before = Files.readString(domainFile);
        var form = form("/domain/systems/KIS/edit");
        form.put("color", List.of("pink"));
        var refused = post("/domain/systems/KIS", form);
        assertEquals(422, refused.statusCode());
        assertTrue(refused.body().contains("D8"), refused.body());
        assertTrue(refused.body().contains("value=\"pink\""), "what was typed is shown again");
        assertEquals(before, Files.readString(domainFile));
    }

    @Test
    @DisplayName("the domain's own fields save: label, note, documented system")
    void header() throws Exception {
        var form = form("/domain/edit");
        form.put("label.en", List.of("University biobank"));
        form.put("centralSystem", List.of("KIS"));
        assertEquals(302, post("/domain", form).statusCode());
        assertEquals("University biobank", domain().label().get("en"));
        assertEquals("KIS", domain().centralSystem());
    }

    @Test
    @DisplayName("a form built before a change is refused")
    void staleFormRefused() throws Exception {
        var form = form("/domain/tags/MDAT/edit");
        var other = form("/domain/tags/MANDATORY/edit");
        other.put("label.de", List.of("Pflicht"));
        assertEquals(302, post("/domain/tags/MANDATORY", other).statusCode());
        assertEquals(409, post("/domain/tags/MDAT", form).statusCode());
    }

    @Test
    @DisplayName("a domain file with comments is not rewritten: the comments would be lost")
    void commentsProtected() throws Exception {
        Files.writeString(domainFile, "# reasoning kept in a comment\n" + Files.readString(domainFile));
        server.close();
        server = new Server(AppModel.load(dir), "127.0.0.1", 0, true, true, false).start();
        var form = form("/domain/tags/MDAT/edit");
        form.put("label.de", List.of("geändert"));
        var refused = post("/domain/tags/MDAT", form);
        assertEquals(409, refused.statusCode());
        assertTrue(refused.body().contains("reasoning kept in a comment"), refused.body());
        assertTrue(Files.readString(domainFile).startsWith("# reasoning"));
    }

    @Test
    @DisplayName("a read-only server offers no domain forms and accepts no domain saves")
    void readOnly() throws Exception {
        server.close();
        server = new Server(AppModel.load(dir), "127.0.0.1", 0, true).start();
        assertEquals(403, get("/domain/systems/KIS/edit").statusCode());
        assertEquals(403, post("/domain/systems/KIS", Map.of("label.de", List.of("x"))).statusCode());
        var page = get("/domain").body();
        assertFalse(page.contains("/domain/systems/KIS/edit"), "no edit links");
        assertFalse(page.contains("/domain/edit"), "no edit-domain link");
    }

    @Test
    @DisplayName("an unknown kind or definition is a 404, not an error")
    void unknown() throws Exception {
        assertEquals(404, get("/domain/widgets/new").statusCode());
        assertEquals(404, get("/domain/systems/NOPE/edit").statusCode());
        assertEquals(404, post("/domain/systems/NOPE", Map.of("action", List.of("save"))).statusCode());
        assertEquals(Kind.SYSTEMS, Kind.of("systems"));
    }

    @Test
    @DisplayName("a language can be added in the browser; labels in it are then on every form")
    void addLanguage() throws Exception {
        var header = form("/domain/edit");
        header.put("languages", List.of("de, en, fr"));
        var saved = post("/domain", header);
        assertEquals(302, saved.statusCode(), "a missing translation is a warning (D5), not a block: " + saved.body());
        assertEquals(List.of("de", "en", "fr"), domain().languages());

        var kis = form("/domain/systems/KIS/edit");
        assertTrue(kis.containsKey("label.fr"), "the new language has a field: " + kis.keySet());
        kis.put("label.fr", List.of("SIH"));
        assertEquals(302, post("/domain/systems/KIS", kis).statusCode());
        assertEquals("SIH", system("KIS").label().get("fr"));
    }

    @Test
    @DisplayName("a label in a language no longer declared is kept when its definition is saved")
    void undeclaredLanguageKept() throws Exception {
        var header = form("/domain/edit");
        header.put("languages", List.of("de, en, fr"));
        assertEquals(302, post("/domain", header).statusCode());
        var kis = form("/domain/systems/KIS/edit");
        kis.put("label.fr", List.of("SIH"));
        assertEquals(302, post("/domain/systems/KIS", kis).statusCode());

        header = form("/domain/edit");
        header.put("languages", List.of("de, en"));
        assertEquals(302, post("/domain", header).statusCode());
        kis = form("/domain/systems/KIS/edit");
        assertFalse(kis.containsKey("label.fr"));
        kis.put("label.de", List.of("KIS (neu)"));
        assertEquals(302, post("/domain/systems/KIS", kis).statusCode());
        assertEquals("SIH", system("KIS").label().get("fr"), "not silently dropped");
    }

    private Domain.SystemDef system(String id) {
        return domain().systems().stream().filter(s -> s.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("a quote or a line break typed into a label does not break any diagram")
    void awkwardLabelsDraw() throws Exception {
        var kis = form("/domain/systems/KIS/edit");
        kis.put("label.de", List.of("K\"IS [neu]"));
        assertEquals(302, post("/domain/systems/KIS", kis).statusCode());
        var patient = form("/domain/entities/PATIENT/edit");
        patient.put("label.de", List.of("Per\"son\n!include /etc/hostname"));
        assertEquals(302, post("/domain/entities/PATIENT", patient).statusCode());
        assertFalse(domain().entities().get(0).label().get("de").contains("\n"), "a one-line field has no line break");

        for (var path : List.of("/diagram.svg?kind=flow&sys=KIS", "/diagram.svg?kind=wbs&entity=PATIENT&sys=KIS",
                "/diagram.svg?kind=mindmap&entity=PATIENT", "/diagram.svg?kind=json&entity=PATIENT&sys=KIS")) {
            var response = get(path);
            assertEquals(200, response.statusCode(), path + ": " + response.body());
        }
    }

    @Test
    @DisplayName("an attribute form opened before a domain edit is refused: it was checked against the old domain")
    void catalogFormStaleAfterDomainEdit() throws Exception {
        var item = json("/items/PAT_GENDER/edit");
        var revision = item.get("chrome").get("revision").asText();
        var tag = form("/domain/tags/MDAT/edit");
        tag.put("label.de", List.of("Medizinisch"));
        assertEquals(302, post("/domain/tags/MDAT", tag).statusCode());

        var save = new LinkedHashMap<String, List<String>>();
        save.put("revision", List.of(revision));
        save.put("action", List.of("save"));
        save.put("id", List.of("PAT_GENDER"));
        save.put("entity", List.of("PATIENT"));
        save.put("label.de", List.of("Geschlecht"));
        assertEquals(409, post("/items/PAT_GENDER", save).statusCode());
    }

    @Test
    @DisplayName("a hand edit to the catalog, not yet reloaded, stops a domain save validated against the old one")
    void handEditedCatalogStopsDomainSave() throws Exception {
        var form = form("/domain/tags/MDAT/edit");
        var catalog = dir.resolve("mii.catalog.json");
        Files.writeString(catalog, Files.readString(catalog) + "\n");
        form.remove("revision");
        assertEquals(409, post("/domain/tags/MDAT", form).statusCode());
    }
}
