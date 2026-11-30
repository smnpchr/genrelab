package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SettingsTest {

    @TempDir
    Path dir;

    private Settings resolve(String... args) {
        return Settings.resolve(args, dir);
    }

    private void file(String name, String yaml) throws IOException {
        Files.writeString(dir.resolve(name), yaml);
    }

    @Test
    @DisplayName("without a file or options, the defaults: local, read-only, dark diagrams too")
    void defaults() {
        assertEquals(new Settings(Path.of("data/example"), "127.0.0.1", 8080, true, false, false, true, null),
                resolve());
    }

    @Test
    @DisplayName("genrelab.yaml is picked up, and its data path is relative to it")
    void pickedUp() throws IOException {
        file("genrelab.yaml", "data: mine\nhost: 0.0.0.0\nport: 9000\ncache: false\nwritable: true\ngit: true\n"
                + "darkDiagrams: false\n");
        assertEquals(new Settings(dir.resolve("mine").toAbsolutePath().normalize(), "0.0.0.0", 9000, false, true,
                true, false, dir.resolve("genrelab.yaml")), resolve());
    }

    @Test
    @DisplayName("the command line overrides the file, wherever --config stands")
    void commandLineWins() throws IOException {
        file("genrelab.yaml", "port: 9000\n");
        file("other.yaml", "port: 9001\nhost: 0.0.0.0\n");
        var settings = resolve("--port", "9002", "--data", "elsewhere", "--config", "other.yaml");
        assertEquals(9002, settings.port());
        assertEquals("0.0.0.0", settings.host(), "from the named file, not genrelab.yaml");
        assertEquals(Path.of("elsewhere"), settings.data());
        assertTrue(settings.darkDiagrams());
        assertFalse(resolve("--no-dark-diagrams").darkDiagrams());
        file("genrelab.yaml", "darkDiagrams: false\n");
        assertFalse(resolve().darkDiagrams());
        assertTrue(resolve("--dark-diagrams").darkDiagrams());
    }

    @Test
    @DisplayName("--read-only overrides a file that allows editing")
    void readOnlyWins() throws IOException {
        file("genrelab.yaml", "writable: true\ngit: true\n");
        assertTrue(resolve().writable());
        assertFalse(resolve("--read-only").writable());
        assertFalse(resolve("--read-only").git());
    }

    @Test
    @DisplayName("an empty or fully commented file sets nothing")
    void emptyFile() throws IOException {
        for (var yaml : new String[] {"", "# port: 9000\n"}) {
            file("genrelab.yaml", yaml);
            assertEquals(8080, resolve().port());
        }
    }

    @Test
    @DisplayName("a mistake is refused, not ignored")
    void mistakes() throws IOException {
        assertThrows(Settings.InvalidException.class, () -> resolve("--nonsense"));
        assertThrows(Settings.InvalidException.class, () -> resolve("--port"));
        assertThrows(Settings.InvalidException.class, () -> resolve("--port", "many"));
        assertThrows(Settings.InvalidException.class, () -> resolve("--port", "70000"));
        assertThrows(Settings.InvalidException.class, () -> resolve("--config", "missing.yaml"));
        for (var yaml : new String[] {"writeable: true\n", "port: many\n", "port: [\n", "- port\n"}) {
            file("genrelab.yaml", yaml);
            assertThrows(Settings.InvalidException.class, this::resolve, yaml);
        }
    }

    @Test
    @DisplayName("the committed template is valid and states the defaults")
    void template() {
        var root = ViewTest.DATA.toAbsolutePath().getParent();
        var settings = Settings.resolve(new String[] {"--config", "genrelab.example.yaml"}, root);
        var defaults = resolve();
        assertEquals(root.resolve(defaults.data()).normalize(), settings.data());
        assertEquals(defaults, new Settings(defaults.data(), settings.host(), settings.port(), settings.cache(),
                settings.writable(), settings.git(), settings.darkDiagrams(), null));
        assertNull(defaults.configFile());
    }

    @Test
    @DisplayName("the Gradle run task passes no options of its own: they would override everything")
    void buildPassesNoOptions() throws IOException {
        var build = Files.readString(ViewTest.DATA.toAbsolutePath().getParent().resolve("web/build.gradle.kts"));
        assertFalse(build.contains("\"--"), build);
    }
}
