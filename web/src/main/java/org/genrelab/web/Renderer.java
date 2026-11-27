package org.genrelab.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.Template;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turning a {@link Page} into bytes, as HTML or JSON.
 *
 * <p>Both come from the same object, so they cannot describe different things. JSON is chosen
 * when the request asks for it by {@code Accept} header or by {@code ?format=json}; the query
 * parameter exists because testing an API from a browser or a shell should not require
 * setting headers.
 */
public final class Renderer {

    private static final String HTML = "text/html; charset=utf-8";
    private static final String JSON = "application/json; charset=utf-8";

    private final Mustache.Compiler compiler;
    private final Map<String, Template> cache = new ConcurrentHashMap<>();
    private final ObjectMapper mapper;
    private final boolean cacheTemplates;

    public Renderer(boolean cacheTemplates) {
        this.cacheTemplates = cacheTemplates;
        this.compiler = Mustache.compiler()
                .escapeHTML(true)
                // A missing key is a bug in a view model, not something to render as a blank.
                .strictSections(true)
                .withLoader(name -> new InputStreamReader(resource(name), StandardCharsets.UTF_8));
        this.mapper = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }

    public boolean wantsJson(String acceptHeader, String formatParam) {
        if ("json".equalsIgnoreCase(formatParam)) {
            return true;
        }
        if ("html".equalsIgnoreCase(formatParam) || acceptHeader == null) {
            return false;
        }
        var accept = acceptHeader.toLowerCase(Locale.ROOT);
        // Browsers send a long Accept list including */*; only prefer JSON when it is asked for
        // ahead of HTML, which is what an API client does.
        return accept.contains("application/json") && !accept.contains("text/html");
    }

    public String contentType(boolean json) {
        return json ? JSON : HTML;
    }

    public byte[] render(Page page, boolean json) {
        return json ? renderJson(page) : renderHtml(page);
    }

    private byte[] renderJson(Page page) {
        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(page);
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot serialise " + page.view(), cause);
        }
    }

    private byte[] renderHtml(Page page) {
        var template = cacheTemplates
                ? cache.computeIfAbsent(page.view(), this::compile)
                : compile(page.view());
        return template.execute(page).getBytes(StandardCharsets.UTF_8);
    }

    private Template compile(String view) {
        try (var reader = new InputStreamReader(resource(view), StandardCharsets.UTF_8)) {
            return compiler.compile(reader);
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot read template " + view, cause);
        }
    }

    /**
     * Templates come from the classpath, never from a filesystem path derived from a request.
     * 1.x's {@code ResourceServlet} passed {@code request.pathInfo} straight to {@code new File},
     * which served anything above the resource directory.
     */
    private static java.io.InputStream resource(String view) {
        var name = "templates/" + view + ".mustache";
        var stream = Renderer.class.getClassLoader().getResourceAsStream(name);
        if (stream == null) {
            throw new IllegalArgumentException("no template " + name);
        }
        return stream;
    }
}
