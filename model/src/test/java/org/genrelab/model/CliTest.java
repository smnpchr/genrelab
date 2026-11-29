package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The exit codes are a contract: CI gates on them, and an agent uses them to tell "I broke the
 * data" from "I typed the command wrong". Pinning them here stops a refactor of the error
 * handling from quietly collapsing every failure into one code.
 */
class CliTest {

    private static final Path EXAMPLE = ShippedDataTest.DATA.resolve("example");
    private static final Path MINIMAL = ShippedDataTest.DATA.resolve("minimal");

    private record Run(int code, String out, String err) {}

    private static Run cli(String... args) {
        var out = new ByteArrayOutputStream();
        var err = new ByteArrayOutputStream();
        int code;
        try (var outStream = new PrintStream(out, true, StandardCharsets.UTF_8);
                var errStream = new PrintStream(err, true, StandardCharsets.UTF_8)) {
            code = Cli.run(args, outStream, errStream);
        }
        return new Run(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private static Path brokenData(Path dir) throws Exception {
        Files.copy(MINIMAL.resolve("biobank.domain.yaml"), dir.resolve("biobank.domain.yaml"));
        Files.writeString(dir.resolve("biobank.catalog.json"), """
                {"domain": "BIOBANK", "schemaVersion": 1,
                 "items": [{"id": "A", "label": {"de": "a", "en": "a"}, "entities": ["GHOST"]}]}
                """);
        return dir;
    }

    @Test
    @DisplayName("exits 0 and says so on valid data")
    void validExitsZero() {
        var run = cli("validate", EXAMPLE.toString());
        assertEquals(0, run.code(), run.err());
        assertTrue(run.out().contains("valid"));
    }

    @Test
    @DisplayName("exits 1 and names the rule on a rule violation")
    void ruleViolationExitsOne(@TempDir Path dir) throws Exception {
        var run = cli("validate", brokenData(dir).toString());
        assertEquals(1, run.code());
        assertTrue(run.err().contains("[C2]"), run.err());
        assertTrue(run.err().contains("must resolve"), run.err());
    }

    @Test
    @DisplayName("exits 1 on a data directory that does not exist")
    void missingDirectoryExitsOne(@TempDir Path dir) {
        assertEquals(1, cli("validate", dir.resolve("nope").toString()).code());
    }

    @Test
    @DisplayName("exits 2 on an unknown command")
    void unknownCommandExitsTwo() {
        assertEquals(2, cli("frobnicate").code());
    }

    @Test
    @DisplayName("exits 2 when validate is given no directory")
    void missingArgumentExitsTwo() {
        assertEquals(2, cli("validate").code());
    }

    @Test
    @DisplayName("exits 2 with usage when given nothing at all")
    void noArgumentsExitsTwo() {
        var run = cli();
        assertEquals(2, run.code());
        assertTrue(run.err().contains("usage:"));
    }

    @Test
    @DisplayName("migrate writes a catalog that then loads and validates")
    void migrateRoundTrips(@TempDir Path dir) throws Exception {
        var legacy = dir.resolve("metaData.json");
        Files.writeString(legacy, """
                {"items": [{
                  "name": "PATIENTID",
                  "descriptions": [{"lang": "de", "desc": "PATIENTID"}, {"lang": "en", "desc": "PATIENTID"}],
                  "entities": ["PATIENT"],
                  "dataNodes": {"IN": [{"type": "KIS", "entities": [], "from": "PROP_INTERFACE", "to": "NONE"}]},
                  "tags": ["CORE"]
                }]}
                """);

        var data = Files.createDirectory(dir.resolve("data"));
        Files.copy(MINIMAL.resolve("biobank.domain.yaml"), data.resolve("biobank.domain.yaml"));

        var migrate = cli("migrate", legacy.toString(), data.resolve("out.catalog.json").toString(), "BIOBANK");
        assertEquals(0, migrate.code(), migrate.err());
        assertTrue(migrate.out().contains("migrated 1 item"));

        // The real assertion: what migrate produced is loadable and valid, not merely written.
        var validate = cli("validate", data.toString());
        assertEquals(0, validate.code(), validate.err());
    }

    @Test
    @DisplayName("format refuses to drop a domain's comments unless forced")
    void formatKeepsComments(@TempDir Path dir) throws Exception {
        var file = dir.resolve("biobank.domain.yaml");
        Files.writeString(file, "# why this domain looks the way it does\n"
                + Files.readString(MINIMAL.resolve("biobank.domain.yaml")));
        var refused = cli("format", file.toString());
        assertEquals(1, refused.code());
        assertTrue(refused.err().contains("why this domain looks the way it does"), refused.err());
        assertTrue(Files.readString(file).startsWith("# why"), "nothing was written");

        assertEquals(0, cli("format", file.toString(), "--force").code());
        assertEquals(Files.readString(MINIMAL.resolve("biobank.domain.yaml")), Files.readString(file));
    }
}
