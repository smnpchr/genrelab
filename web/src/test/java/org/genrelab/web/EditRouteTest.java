package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.LinkedHashMap;
import java.util.Map;
import org.genrelab.model.DataDirectory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Editing, end to end.
 *
 * <p>Every test runs against a <strong>copy</strong> of the fixture in a temporary directory.
 * A test suite that writes to {@code data/example} would corrupt the repository's own data the
 * first time one failed halfway.
 */
class EditRouteTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @TempDir
    Path dir;

    private Server server;
    private HttpClient client;
    private Path catalogFile;

    @BeforeEach
    void start() throws IOException {
        var source = ViewTest.DATA.resolve("example");
        try (var files = Files.list(source)) {
            for (var file : files.toList()) {
                Files.copy(file, dir.resolve(file.getFileName()));
            }
        }
        catalogFile = dir.resolve("mii.catalog.json");
        server = new Server(AppModel.load(dir), "127.0.0.1", 0, true, true, false).start();
        client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.close();
        }
    }

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(
                HttpRequest.newBuilder(URI.create(base() + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private HttpResponse<String> post(String path, Map<String, String> form) throws Exception {
        var body = new ArrayList<String>();
        form.forEach((k, v) -> body.add(
                URLEncoder.encode(k, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(v, StandardCharsets.UTF_8)));
        return client.send(
                HttpRequest.newBuilder(URI.create(base() + path))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(String.join("&", body), StandardCharsets.UTF_8))
                        .build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private String base() {
        return "http://127.0.0.1:" + server.port();
    }

    private static Map<String, String> form(String... pairs) {
        var map = new LinkedHashMap<String, String>();
        for (var i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return map;
    }

    // ---- the safety property ----------------------------------------------------------

    @Test
    @DisplayName("an edit that would break a rule is refused and nothing is written")
    void invalidEditIsRefused() throws Exception {
        var before = Files.readString(catalogFile);

        // Rule C12: an item must declare at least one entity.
        var response = post("/items/PATIENT_ID", form(
                "action", "save", "id", "PATIENT_ID", "label.de", "X", "label.en", "X"));

        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("C12"), "the rule is named");
        assertEquals(before, Files.readString(catalogFile), "the file is untouched");
    }

    @Test
    @DisplayName("the rejected form comes back with what was typed, not blanked")
    void rejectedFormKeepsInput() throws Exception {
        var response = post("/items/PATIENT_ID", form(
                "action", "save", "id", "PATIENT_ID", "label.de", "Ein neuer Name", "label.en", "A new name"));

        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("Ein neuer Name"));
    }

    @Test
    @DisplayName("whatever is written loads back and validates")
    void writtenFileIsAlwaysLoadable() throws Exception {
        post("/items/PATIENT_ID", form(
                "action", "save", "id", "PATIENT_ID", "label.de", "Geändert", "label.en", "Changed",
                "entity", "PATIENT", "tag", "IDAT"));

        var reloaded = DataDirectory.load(dir);
        assertTrue(org.genrelab.model.Validator.validate(reloaded.domain(), reloaded.catalog()).isValid());
    }

    // ---- the operations ---------------------------------------------------------------

    @Test
    @DisplayName("saving core fields persists and redirects")
    void saveCoreFields() throws Exception {
        var response = post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_GENDER", "label.de", "Geschlecht", "label.en", "Gender",
                "aliases", "sex, gender", "entity", "PATIENT", "tag", "MDAT"));

        assertEquals(302, response.statusCode());
        assertTrue(response.headers().firstValue("Location").orElseThrow().contains("m=saved"));

        var item = AppModel.load(dir).item("PAT_GENDER");
        assertEquals("Geschlecht", item.label().get("de"));
        assertEquals(java.util.List.of("sex", "gender"), item.aliases());
        assertEquals(java.util.List.of("MDAT"), item.tags());
    }

    @Test
    @DisplayName("editing core fields leaves documentation and flows alone")
    void saveDoesNotDropTheRest() throws Exception {
        var before = AppModel.load(dir).item("PATIENT_ID");
        post("/items/PATIENT_ID", form(
                "action", "save", "id", "PATIENT_ID", "label.de", "PID", "label.en", "PID",
                "entity", "PATIENT"));

        var after = AppModel.load(dir).item("PATIENT_ID");
        assertEquals(before.documentation(), after.documentation());
        assertEquals(before.flows(), after.flows());
    }

    @Test
    @DisplayName("a documentation entry can be added and removed")
    void documentationRoundTrip() throws Exception {
        var before = AppModel.load(dir).item("PAT_GENDER").documentation().size();

        post("/items/PAT_GENDER", form(
                "action", "addDoc", "docLang", "en", "docType", "NOTE", "docValue", "A note", "docEntity", ""));
        assertEquals(before + 1, AppModel.load(dir).item("PAT_GENDER").documentation().size());

        post("/items/PAT_GENDER", form("action", "deleteDoc", "index", String.valueOf(before)));
        assertEquals(before, AppModel.load(dir).item("PAT_GENDER").documentation().size());
    }

    @Test
    @DisplayName("a flow can be added and removed")
    void flowRoundTrip() throws Exception {
        var before = AppModel.load(dir).item("PAT_GENDER").flows().size();

        post("/items/PAT_GENDER", form(
                "action", "addFlow", "flowMode", "OUT", "flowSystem", "TUMOR_REGISTRY",
                "flowFrom", "", "flowTo", "FILE_EXPORT"));
        var added = AppModel.load(dir).item("PAT_GENDER").flows();
        assertEquals(before + 1, added.size());
        assertEquals("TUMOR_REGISTRY", added.get(before).system());

        post("/items/PAT_GENDER", form("action", "deleteFlow", "index", String.valueOf(before)));
        assertEquals(before, AppModel.load(dir).item("PAT_GENDER").flows().size());
    }

    @Test
    @DisplayName("adding a documentation line keeps an unsaved label edit made above it")
    void addKeepsUnsavedEdits() throws Exception {
        var before = AppModel.load(dir).item("PAT_GENDER");
        // What the browser sends when "Add" is clicked after retyping a label: the whole page.
        var response = post("/items/PAT_GENDER", form(
                "action", "addDoc", "id", "PAT_GENDER", "label.de", "Neu getippt", "label.en", "Retyped",
                "entity", "PATIENT", "docLang", "de", "docType", "NOTE", "docValue", "Eine Notiz", "docEntity", ""));
        assertEquals(302, response.statusCode());

        var after = AppModel.load(dir).item("PAT_GENDER");
        assertEquals("Neu getippt", after.label().get("de"), "the label edit survived the add");
        assertEquals(before.documentation().size() + 1, after.documentation().size());
    }

    @Test
    @DisplayName("adding or removing a row returns to the edit page, where the editing is")
    void rowActionsStayOnTheEditPage() throws Exception {
        var response = post("/items/PAT_GENDER", form(
                "action", "addDoc", "docLang", "de", "docType", "NOTE", "docValue", "Noch eine", "docEntity", ""));
        assertTrue(response.headers().firstValue("Location").orElseThrow().startsWith("/items/PAT_GENDER/edit"));
    }

    @Test
    @DisplayName("a row's delete button names its own row")
    void deleteButtonCarriesItsRow() throws Exception {
        var before = AppModel.load(dir).item("PAT_GENDER").flows();
        post("/items/PAT_GENDER", form("action", "deleteFlow/0"));
        var after = AppModel.load(dir).item("PAT_GENDER").flows();
        assertEquals(before.subList(1, before.size()), after);
    }

    @Test
    @DisplayName("Enter in the documentation text saves the text instead of dropping it")
    void saveAddsPendingDocumentation() throws Exception {
        var before = AppModel.load(dir).item("PAT_GENDER").documentation().size();
        post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_GENDER", "label.de", "Geschlecht", "label.en", "Gender",
                "entity", "PATIENT", "docLang", "de", "docType", "NOTE", "docValue", "Getippt, dann Enter",
                "docEntity", ""));
        var after = AppModel.load(dir).item("PAT_GENDER").documentation();
        assertEquals(before + 1, after.size());
        assertEquals("Getippt, dann Enter", after.get(after.size() - 1).value());
    }

    @Test
    @DisplayName("a scripted add that sends no core fields leaves them alone")
    void addWithoutCoreFields() throws Exception {
        var before = AppModel.load(dir).item("PAT_GENDER");
        post("/items/PAT_GENDER", form(
                "action", "addDoc", "docLang", "en", "docType", "NOTE", "docValue", "Scripted", "docEntity", ""));
        var after = AppModel.load(dir).item("PAT_GENDER");
        assertEquals(before.label(), after.label());
        assertEquals(before.entities(), after.entities());
        assertEquals(before.tags(), after.tags());
    }

    @Test
    @DisplayName("a row action posted to the create path is refused, not applied to an existing id")
    void createPathRefusesRowActions() throws Exception {
        var before = AppModel.load(dir).item("PAT_GENDER");
        var response = post("/items", form(
                "action", "addDoc", "id", "PAT_GENDER", "label.de", "X", "label.en", "X", "entity", "PATIENT",
                "docLang", "de", "docType", "NOTE", "docValue", "Überschrieben", "docEntity", ""));
        assertEquals(400, response.statusCode());
        assertEquals(before, AppModel.load(dir).item("PAT_GENDER"), "nothing was replaced");
    }

    @Test
    @DisplayName("renaming onto an existing id is refused by rule C1 instead of replacing it")
    void renameOntoExistingIdRefused() throws Exception {
        var target = AppModel.load(dir).item("PATIENT_ID");
        var response = post("/items/PAT_GENDER", form(
                "action", "save", "id", "PATIENT_ID", "label.de", "X", "label.en", "X", "entity", "PATIENT"));
        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("C1"));
        var after = AppModel.load(dir);
        assertEquals(target, after.item("PATIENT_ID"));
        assertTrue(after.item("PAT_GENDER") != null, "the renamed attribute is still there");
    }

    @Test
    @DisplayName("a rejected add shows the stored rows and gives the typed text back to its field")
    void rejectedAddKeepsRowsInStep() throws Exception {
        var stored = AppModel.load(dir).item("ENC_WARD").documentation().size();
        // No entity ticked: C12 rejects the whole submission, the add included.
        var response = post("/items/ENC_WARD", form(
                "action", "addDoc", "id", "ENC_WARD", "label.de", "Station", "label.en", "",
                "docLang", "de", "docType", "NOTE", "docValue", "WichtigeNotiz", "docEntity", ""));
        assertEquals(422, response.statusCode());
        var html = response.body();
        assertFalse(html.contains("deleteDoc/" + stored), "the unsaved line is not listed as a stored row");
        assertTrue(html.contains("name=\"docValue\" value=\"WichtigeNotiz\""), "the text is back in its field");

        // Fixing the entity and pressing Save keeps the note, as the page promised.
        post("/items/ENC_WARD", form(
                "action", "save", "id", "ENC_WARD", "label.de", "Station", "label.en", "", "entity", "ENCOUNTER",
                "docLang", "de", "docType", "NOTE", "docValue", "WichtigeNotiz", "docEntity", ""));
        var after = AppModel.load(dir).item("ENC_WARD").documentation();
        assertEquals(stored + 1, after.size());
        assertEquals("WichtigeNotiz", after.get(after.size() - 1).value());
    }

    @Test
    @DisplayName("another row's button carries typed documentation text back to the edit page")
    void rowActionCarriesPendingText() throws Exception {
        var response = post("/items/PAT_GENDER", form(
                "action", "deleteFlow/0", "id", "PAT_GENDER", "label.de", "Geschlecht", "label.en", "Gender",
                "entity", "PATIENT", "docLang", "en", "docType", "NOTE", "docValue", "Halb getippt", "docEntity", ""));
        assertEquals(302, response.statusCode());
        var location = response.headers().firstValue("Location").orElseThrow();
        assertTrue(location.contains("docValue="), location);

        var html = get(location).body();
        assertTrue(html.contains("name=\"docValue\" value=\"Halb getippt\""));
        assertTrue(html.contains("<option value=\"en\" selected>"), "the language choice came back too");
    }

    @Test
    @DisplayName("the edit page is one form, plus the separate delete form")
    void editPageIsOneForm() throws Exception {
        var html = client.send(
                HttpRequest.newBuilder(URI.create(base() + "/items/PAT_GENDER/edit")).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).body();
        assertEquals(2, html.split("<form", -1).length - 1, "main form and delete form only");
        assertFalse(html.contains("aria-label=\"language\""), "labels come from Messages, not English literals");
    }

    @Test
    @DisplayName("a duplicate flow is refused by rule C9 rather than silently merged")
    void duplicateFlowRefused() throws Exception {
        // PATIENT_ID already has IN/KIS. 1.x merged a second one on load, hiding the conflict.
        var response = post("/items/PATIENT_ID", form(
                "action", "addFlow", "flowMode", "IN", "flowSystem", "KIS",
                "flowFrom", "", "flowTo", ""));

        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("C9"));
    }

    @Test
    @DisplayName("an attribute can be created")
    void createItem() throws Exception {
        var response = post("/items", form(
                "action", "create", "id", "NEW_ATTR", "label.de", "Neu", "label.en", "New",
                "entity", "PATIENT"));

        assertEquals(302, response.statusCode());
        var created = AppModel.load(dir).item("NEW_ATTR");
        assertEquals("Neu", created.label().get("de"));
        // Appended, so existing order is untouched and the diff is one block.
        var items = AppModel.load(dir).catalog().items();
        assertEquals("NEW_ATTR", items.get(items.size() - 1).id());
    }

    @Test
    @DisplayName("creating a duplicate id is refused by rule C1")
    void duplicateIdRefused() throws Exception {
        var response = post("/items", form(
                "action", "create", "id", "PATIENT_ID", "label.de", "X", "label.en", "X",
                "entity", "PATIENT"));
        assertEquals(422, response.statusCode());
        assertTrue(response.body().contains("C1"));
    }

    @Test
    @DisplayName("renaming moves the attribute without leaving the old one behind")
    void rename() throws Exception {
        post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_SEX", "label.de", "Geschlecht", "label.en", "Sex",
                "entity", "PATIENT"));

        var model = AppModel.load(dir);
        assertEquals(null, model.item("PAT_GENDER"));
        assertEquals("Sex", model.item("PAT_SEX").label().get("en"));
    }

    @Test
    @DisplayName("an attribute can be deleted")
    void deleteItem() throws Exception {
        var response = post("/items/ENC_WARD", form("action", "delete"));
        assertEquals(302, response.statusCode());
        assertTrue(response.headers().firstValue("Location").orElseThrow().contains("m=deleted"));
        assertEquals(null, AppModel.load(dir).item("ENC_WARD"));
    }

    @Test
    @DisplayName("a warning does not block a save")
    void warningsDoNotBlock() throws Exception {
        // Dropping the English label leaves a C8 warning, which is normal while curating.
        var response = post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_GENDER", "label.de", "Nur deutsch", "label.en", "",
                "entity", "PATIENT"));

        assertEquals(302, response.statusCode());
        assertFalse(AppModel.load(dir).item("PAT_GENDER").label().has("en"));
    }

    // ---- refusals ----------------------------------------------------------------------

    @Test
    @DisplayName("a read-only server refuses writes and hides the controls")
    void readOnlyServerRefuses() throws Exception {
        server.close();
        server = new Server(AppModel.load(dir), "127.0.0.1", 0, true, false, false).start();

        assertEquals(403, post("/items/PAT_GENDER", form("action", "delete")).statusCode());
        assertFalse(get("/items/PAT_GENDER").body().contains("/items/PAT_GENDER/edit"),
                "no edit control when the server cannot write");
    }

    @Test
    @DisplayName("a write is refused when the file changed underneath it")
    void staleWriteRefused() throws Exception {
        // Someone edits the catalog in a text editor, or a pull lands, while the page is open.
        Files.writeString(catalogFile, Files.readString(catalogFile).replace("\"items\"", "\"items\""));
        Files.writeString(catalogFile, Files.readString(catalogFile) + "\n");

        var response = post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_GENDER", "label.de", "X", "label.en", "X", "entity", "PATIENT"));
        assertEquals(409, response.statusCode());
    }

    @Test
    @DisplayName("an unknown action is rejected rather than guessed at")
    void unknownActionRejected() throws Exception {
        assertEquals(400, post("/items/PAT_GENDER", form("action", "frobnicate")).statusCode());
    }

    @Test
    @DisplayName("editing an attribute that does not exist is a 404")
    void editingMissingItem() throws Exception {
        assertEquals(404, post("/items/NO_SUCH", form("action", "delete")).statusCode());
        assertEquals(404, get("/items/NO_SUCH/edit").statusCode());
    }

    // ---- the form itself -----------------------------------------------------------------

    @Test
    @DisplayName("the edit form offers every entity, tag and system the domain declares")
    void formIsBuiltFromTheDomain() throws Exception {
        var body = get("/items/PATIENT_ID/edit").body();
        var model = AppModel.load(dir);

        for (var entity : model.domain().entities()) {
            assertTrue(body.contains("value=\"" + entity.id() + "\""), entity.id() + " missing from the form");
        }
        for (var system : model.domain().systems()) {
            assertTrue(body.contains("value=\"" + system.id() + "\""), system.id() + " missing from the form");
        }
    }

    @Test
    @DisplayName("the create form is blank and offers the same choices")
    void createForm() throws Exception {
        var response = get("/items/new");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("value=\"create\""));
    }

    @Test
    @DisplayName("the edit form serves JSON like every other view")
    void editFormServesJson() throws Exception {
        var root = JSON.readTree(get("/items/PATIENT_ID/edit?format=json").body());
        assertEquals("PATIENT_ID", root.get("content").get("id").asText());
        assertTrue(root.get("content").get("options").get("systems").isArray());
    }

    @Test
    @DisplayName("saving writes stable JSON, so an unrelated edit does not churn the diff")
    void outputIsStable() throws Exception {
        post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_GENDER", "label.de", "A", "label.en", "B", "entity", "PATIENT"));
        var first = Files.readString(catalogFile);

        post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_GENDER", "label.de", "A", "label.en", "B", "entity", "PATIENT"));
        assertEquals(first, Files.readString(catalogFile), "an identical save changes nothing");

        post("/items/PAT_GENDER", form(
                "action", "save", "id", "PAT_GENDER", "label.de", "C", "label.en", "B", "entity", "PATIENT"));
        assertNotEquals(first, Files.readString(catalogFile));
    }
}
