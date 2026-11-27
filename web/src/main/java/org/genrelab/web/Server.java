package org.genrelab.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.genrelab.diagram.DiagramKind;
import org.genrelab.diagram.DiagramSpec;
import org.genrelab.diagram.Diagrams;
import org.genrelab.diagram.PlantUml;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.DataDirectory;

/**
 * The HTTP layer, on the JDK's own server.
 *
 * <p>No servlet container. 1.x ran Jetty 12 through the {@code ee8} compatibility shim against
 * the {@code javax.servlet} 3.0 API -- a dead end, and three dependencies, for an internal
 * documentation tool that serves a few kilobytes. {@code jdk.httpserver} ships with the JDK
 * and is enough; if it ever stops being enough, swapping it affects this file alone, because
 * routes return {@link Page} rather than writing to a response.
 */
public final class Server implements AutoCloseable {

    private final HttpServer http;
    private final AtomicReference<AppModel> model;
    private final AtomicReference<Diagrams> diagramEngine = new AtomicReference<>();
    private final Renderer renderer;

    public Server(AppModel initial, String host, int port, boolean cacheTemplates) {
        this.model = new AtomicReference<>(initial);
        this.renderer = new Renderer(cacheTemplates);
        try {
            this.http = HttpServer.create(new InetSocketAddress(host, port), 0);
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot bind %s:%d".formatted(host, port), cause);
        }
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.createContext("/", this::dispatch);
    }

    public Server start() {
        http.start();
        return this;
    }

    public int port() {
        return http.getAddress().getPort();
    }

    @Override
    public void close() {
        http.stop(0);
    }

    /** Re-read the data directory; the next request sees the new snapshot and a fresh cache. */
    public void reload() {
        model.set(model.get().reload());
        diagramEngine.set(null);
    }

    /**
     * The diagram engine for the current snapshot. Rebuilt lazily after a reload rather than
     * flushed, so a cached SVG can never outlive the data it was drawn from -- which is the
     * bug 1.x worked around by deleting its whole SVG directory on every write.
     */
    private Diagrams diagrams(AppModel snapshot) {
        var engine = diagramEngine.get();
        if (engine == null || engine.context().catalog() != snapshot.catalog()) {
            engine = new Diagrams(
                    org.genrelab.diagram.DiagramContext.of(snapshot.domain(), snapshot.catalog()));
            diagramEngine.set(engine);
        }
        return engine;
    }

    private void dispatch(HttpExchange exchange) throws IOException {
        try {
            if (!"GET".equals(exchange.getRequestMethod())) {
                send(exchange, 405, "text/plain; charset=utf-8", "method not allowed".getBytes(StandardCharsets.UTF_8));
                return;
            }
            route(exchange);
        } catch (RuntimeException failure) {
            // Never leak a stack trace to the browser; log it and say so plainly.
            System.err.printf("error handling %s: %s%n", exchange.getRequestURI(), failure);
            failure.printStackTrace();
            send(exchange, 500, "text/plain; charset=utf-8",
                    "internal error".getBytes(StandardCharsets.UTF_8));
        } finally {
            exchange.close();
        }
    }

    private void route(HttpExchange exchange) throws IOException {
        var path = exchange.getRequestURI().getPath();
        var params = parseQuery(exchange.getRequestURI().getRawQuery());
        var snapshot = model.get();

        if (path.equals("/health")) {
            send(exchange, 200, "text/plain; charset=utf-8", "ok".getBytes(StandardCharsets.UTF_8));
            return;
        }

        if (path.startsWith("/static/")) {
            var asset = StaticFiles.load(path.substring("/static/".length()));
            if (asset == null) {
                send(exchange, 404, "text/plain; charset=utf-8", "not found".getBytes(StandardCharsets.UTF_8));
                return;
            }
            send(exchange, 200, asset.contentType(), asset.bytes());
            return;
        }

        var lang = snapshot.resolveLang(first(params, "lang"));

        if (path.equals("/") || path.isEmpty()) {
            redirect(exchange, Links.catalog(CatalogFilter.NONE, lang));
            return;
        }

        if (path.equals("/catalog")) {
            var filter = new CatalogFilter(
                    first(params, "q"),
                    first(params, "entity"),
                    new java.util.LinkedHashSet<>(params.getOrDefault("tag", List.of())),
                    first(params, "system"),
                    first(params, "mode"));
            respond(exchange, params, CatalogView.build(snapshot, filter, lang));
            return;
        }

        if (path.equals("/diagrams")) {
            respond(exchange, params, DiagramView.build(
                    snapshot, diagrams(snapshot),
                    DiagramKind.of(first(params, "kind"), DiagramKind.WBS),
                    first(params, "entity"),
                    diagramFilter(params),
                    lang,
                    first(params, "hs"),
                    first(params, "hm")));
            return;
        }

        // Exports, not views: a raw file to download, embed in a report, or paste into
        // PlantUML. The rule that a *view* serves HTML and JSON alike does not make an
        // SVG download into a view.
        if (path.equals("/diagram.svg") || path.equals("/diagram.puml")) {
            export(exchange, params, snapshot, lang, path.endsWith(".svg"));
            return;
        }

        if (path.equals("/domain")) {
            respond(exchange, params, DomainView.build(snapshot, lang));
            return;
        }

        if (path.startsWith("/items/")) {
            var id = URLDecoder.decode(path.substring("/items/".length()), StandardCharsets.UTF_8);
            var item = snapshot.item(id);
            if (item == null) {
                notFound(exchange, params, snapshot, lang, id);
                return;
            }
            respond(exchange, params, ItemView.build(snapshot, item, lang));
            return;
        }

        notFound(exchange, params, snapshot, lang, path);
    }

    private static CatalogFilter diagramFilter(Map<String, List<String>> params) {
        return new CatalogFilter(
                first(params, "q"),
                // `fentity` so the filter's entity cannot collide with the diagram's root
                // entity, which is a different thing that happens to share a name.
                first(params, "fentity"),
                new java.util.LinkedHashSet<>(params.getOrDefault("tag", List.of())),
                first(params, "system"),
                first(params, "mode"));
    }

    private void export(
            HttpExchange exchange, Map<String, List<String>> params, AppModel snapshot, String lang, boolean svg)
            throws IOException {

        var kind = DiagramKind.of(first(params, "kind"), DiagramKind.WBS);
        var engine = diagrams(snapshot);
        var entity = first(params, "entity");
        if (kind.isPerEntity() && (entity == null || !snapshot.index().entities().containsKey(entity))) {
            entity = snapshot.index().roots().isEmpty() ? null : snapshot.index().roots().get(0);
        }

        var spec = new DiagramSpec(kind, entity, diagramFilter(params), lang,
                first(params, "hs"), first(params, "hm"));

        if (engine.isEmpty(spec)) {
            send(exchange, 404, "text/plain; charset=utf-8",
                    "nothing to draw".getBytes(StandardCharsets.UTF_8));
            return;
        }

        try {
            var body = svg ? engine.svg(spec) : engine.source(spec);
            send(exchange, 200,
                    svg ? "image/svg+xml; charset=utf-8" : "text/plain; charset=utf-8",
                    body.getBytes(StandardCharsets.UTF_8));
        } catch (PlantUml.RenderException failure) {
            System.err.printf("export %s failed: %s%n--- source ---%n%s%n",
                    kind.id(), failure.getMessage(), failure.source());
            send(exchange, 500, "text/plain; charset=utf-8",
                    "diagram could not be generated".getBytes(StandardCharsets.UTF_8));
        }
    }

    private void notFound(
            HttpExchange exchange, Map<String, List<String>> params, AppModel snapshot, String lang, String what)
            throws IOException {
        var page = new Page(
                "notfound",
                "de".equals(lang) ? "Nicht gefunden" : "Not found",
                Chrome.of(snapshot, lang, null),
                Map.of("what", what, "catalogHref", Links.catalog(CatalogFilter.NONE, lang)));
        respond(exchange, params, page, 404);
    }

    private void respond(HttpExchange exchange, Map<String, List<String>> params, Page page) throws IOException {
        respond(exchange, params, page, 200);
    }

    private void respond(HttpExchange exchange, Map<String, List<String>> params, Page page, int status)
            throws IOException {
        var json = renderer.wantsJson(exchange.getRequestHeaders().getFirst("Accept"), first(params, "format"));
        send(exchange, status, renderer.contentType(json), renderer.render(page, json));
    }

    private static void redirect(HttpExchange exchange, String location) throws IOException {
        exchange.getResponseHeaders().add("Location", location);
        exchange.sendResponseHeaders(302, -1);
    }

    private static void send(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", contentType);
        exchange.sendResponseHeaders(status, body.length);
        try (var out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static String first(Map<String, List<String>> params, String key) {
        var values = params.get(key);
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    static Map<String, List<String>> parseQuery(String rawQuery) {
        var params = new LinkedHashMap<String, List<String>>();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return params;
        }
        for (var pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            var equals = pair.indexOf('=');
            var key = decode(equals < 0 ? pair : pair.substring(0, equals));
            var value = equals < 0 ? "" : decode(pair.substring(equals + 1));
            params.computeIfAbsent(key, unused -> new ArrayList<>()).add(value);
        }
        return params;
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException malformed) {
            // A bad percent-escape is the client's problem, not a 500; treat it literally.
            return value;
        }
    }

    /** Convenience for {@code Main} and tests. */
    public static Server serving(Path dataDir, String host, int port, boolean cacheTemplates) {
        return new Server(AppModel.load(dataDir), host, port, cacheTemplates);
    }

    /** Surface a load failure with the same message the CLI gives. */
    public static AppModel loadOrExplain(Path dataDir) {
        try {
            return AppModel.load(dataDir);
        } catch (DataDirectory.LoadException failure) {
            throw failure;
        }
    }
}
