package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RendererTest {

    private static final Renderer RENDERER = new Renderer(true);

    @Test
    @DisplayName("format=json wins over any Accept header")
    void formatParameterWins() {
        assertTrue(RENDERER.wantsJson("text/html", "json"));
        assertFalse(RENDERER.wantsJson("application/json", "html"));
    }

    @Test
    @DisplayName("an API Accept header selects JSON")
    void apiClientGetsJson() {
        assertTrue(RENDERER.wantsJson("application/json", null));
        assertTrue(RENDERER.wantsJson("application/json, */*", null));
    }

    @Test
    @DisplayName("a browser Accept header selects HTML even though it allows anything")
    void browserGetsHtml() {
        assertFalse(RENDERER.wantsJson(
                "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8", null));
        assertFalse(RENDERER.wantsJson("*/*", null));
        assertFalse(RENDERER.wantsJson(null, null));
    }
}

class StaticFilesTest {

    @Test
    @DisplayName("a known asset loads with its content type")
    void knownAsset() {
        var asset = StaticFiles.load("app.css");
        org.junit.jupiter.api.Assertions.assertNotNull(asset);
        assertTrue(asset.contentType().startsWith("text/css"));
        assertTrue(asset.bytes().length > 0);
    }

    @Test
    @DisplayName("anything that is not a plain filename is refused before touching the classpath")
    void unsafeNamesRefused() {
        for (var name : new String[] {
            "../app.css", "../../etc/passwd", "sub/app.css", "app.css/../x", "", ".env", "app", null,
        }) {
            assertNull(StaticFiles.load(name), String.valueOf(name));
        }
    }

    @Test
    @DisplayName("an unknown extension is refused even if the file existed")
    void unknownExtensionRefused() {
        assertNull(StaticFiles.load("app.exe"));
    }
}
