package org.genrelab.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Serving the handful of bundled assets.
 *
 * <p>Deliberately narrow. The name must be a single plain filename with a known extension, and
 * it is looked up as a <em>classpath resource</em>, never as a filesystem path. 1.x handed
 * {@code request.pathInfo} straight to {@code new File(resourcePath + pathInfo)}, so
 * {@code /doc-gen/res/../../../etc/passwd} was served; there is no path to traverse here.
 *
 * <p>Nothing is fetched from a CDN. Everything the page needs is in this jar.
 */
public final class StaticFiles {

    private static final Pattern SAFE_NAME = Pattern.compile("^[A-Za-z0-9_-]+\\.[A-Za-z0-9]+$");

    private static final Map<String, String> CONTENT_TYPES = Map.of(
            "css", "text/css; charset=utf-8",
            "js", "application/javascript; charset=utf-8",
            "svg", "image/svg+xml",
            "png", "image/png",
            "woff2", "font/woff2",
            "ico", "image/x-icon");

    public record Asset(byte[] bytes, String contentType) {}

    /** The asset, or null when the name is unsafe or unknown. */
    public static Asset load(String name) {
        if (name == null || !SAFE_NAME.matcher(name).matches()) {
            return null;
        }
        var extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        var contentType = CONTENT_TYPES.get(extension);
        if (contentType == null) {
            return null;
        }

        try (var stream = StaticFiles.class.getClassLoader().getResourceAsStream("static/" + name)) {
            if (stream == null) {
                return null;
            }
            return new Asset(stream.readAllBytes(), contentType);
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot read static/" + name, cause);
        }
    }

    private StaticFiles() {}
}
