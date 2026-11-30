package org.genrelab.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.genrelab.diagram.DiagramKind;
import org.genrelab.diagram.DiagramSpec;
import org.genrelab.diagram.Diagrams;
import org.genrelab.diagram.PlantUml;
import org.genrelab.diagram.Theme;
import org.genrelab.model.CatalogFilter;
import org.genrelab.model.DomainEdit;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogEdit;
import org.genrelab.model.DataDirectory;
import org.genrelab.model.Finding;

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
    private final CatalogEditor editor;
    private final boolean darkDiagrams;

    /**
     * How often, at most, a request looks at the data directory for changes. A request after
     * an edit -- through another server's editor, or by hand -- sees the new data within this
     * long, with no restart. Looking costs a directory listing, so it is not done per request.
     */
    static final Duration RECHECK = Duration.ofSeconds(2);

    private final Duration recheck;
    private volatile long lastCheck = System.nanoTime();
    /** A change that failed to load, so a broken file is reported once, not on every request. */
    private DataStamp failedStamp;
    /** Whether an unreadable directory was already reported. */
    private boolean reportedUnreadable;
    /** Reloads that failed, for tests: a broken file is tried once, not per request. */
    private final java.util.concurrent.atomic.AtomicInteger failedReloads = new java.util.concurrent.atomic.AtomicInteger();

    public Server(AppModel initial, String host, int port, boolean cacheTemplates) {
        this(initial, host, port, cacheTemplates, false, false);
    }

    public Server(
            AppModel initial, String host, int port, boolean cacheTemplates, boolean writable, boolean useGit) {
        this(initial, host, port, cacheTemplates, writable, useGit, false);
    }

    public Server(AppModel initial, String host, int port, boolean cacheTemplates, boolean writable, boolean useGit,
            boolean darkDiagrams) {
        this(initial, host, port, cacheTemplates, writable, useGit, darkDiagrams, RECHECK);
    }

    Server(AppModel initial, String host, int port, boolean cacheTemplates, boolean writable, boolean useGit,
            Duration recheck) {
        this(initial, host, port, cacheTemplates, writable, useGit, false, recheck);
    }

    private Server(AppModel initial, String host, int port, boolean cacheTemplates, boolean writable, boolean useGit,
            boolean darkDiagrams, Duration recheck) {
        this.darkDiagrams = darkDiagrams;
        this.recheck = recheck;
        this.model = new AtomicReference<>(initial);
        this.editor = new CatalogEditor(this.model, writable, useGit);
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

    int failedReloads() {
        return failedReloads.get();
    }

    /**
     * Reload when the files changed since the snapshot was read, looking at most once per
     * {@link #recheck}. Two servers can share one data directory this way -- a read-only one
     * on the network and an editing one on this machine -- and the read-only one follows.
     *
     * <p>A file that no longer loads (a hand edit half done, a syntax error) leaves the last
     * good snapshot in place: an outage over a typo would be worse than a few minutes of old
     * data. The failure is logged once, and the next change is tried again.
     */
    private void refreshIfChanged() {
        if (System.nanoTime() - lastCheck < recheck.toNanos()) {
            return;
        }
        synchronized (this) {
            if (System.nanoTime() - lastCheck < recheck.toNanos()) {
                return;
            }
            lastCheck = System.nanoTime();
            var current = model.get();
            DataStamp onDisk;
            try {
                onDisk = DataStamp.of(current.dataDir());
                reportedUnreadable = false;
            } catch (RuntimeException unreadable) {
                // The directory itself is gone or unreadable: keep serving what was loaded.
                if (!reportedUnreadable) {
                    reportedUnreadable = true;
                    System.err.printf("cannot read %s; still serving the previous version: %s%n",
                            current.dataDir(), unreadable.getMessage());
                }
                return;
            }
            if (onDisk.equals(current.stamp()) || onDisk.equals(failedStamp)) {
                return;
            }
            try {
                var reloaded = current.reload();
                // Only over the snapshot this check started from. The editor may have saved
                // and installed a newer one meanwhile; replacing it with this older read would
                // serve stale data and make the next save a spurious conflict.
                if (model.compareAndSet(current, reloaded)) {
                    diagramEngine.set(null);
                    System.out.printf("reloaded %s%n", current.dataDir());
                }
                failedStamp = null;
            } catch (RuntimeException failure) {
                failedStamp = onDisk;
                failedReloads.incrementAndGet();
                System.err.printf("data changed but does not load; still serving the previous version: %s%n",
                        failure.getMessage());
            }
        }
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
            var method = exchange.getRequestMethod();
            if ("POST".equals(method)) {
                // No refresh before a save. The save is checked against the revision its form
                // was built from, and failing that against the snapshot in memory; reloading
                // first would apply it on top of a change the reader never saw.
                post(exchange);
                return;
            }
            if (!"GET".equals(method)) {
                send(exchange, 405, "text/plain; charset=utf-8", "method not allowed".getBytes(StandardCharsets.UTF_8));
                return;
            }
            refreshIfChanged();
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

        // The Attributes tab's web view is the home page: every attribute, nothing cut off.
        // The diagrams, 1.x's home page, are one click away inside the same tab.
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
            // The flow diagram used to be a kind on this page. Old links land where it went.
            if ("flow".equalsIgnoreCase(first(params, "kind"))) {
                redirect(exchange, flowQuery(params, lang).asDiagram(true).href());
                return;
            }
            respond(exchange, params, DiagramView.build(snapshot, diagrams(snapshot), new DiagramQuery(
                    DiagramKind.of(first(params, "kind"), DiagramKind.WBS),
                    params.getOrDefault("entity", List.of()),
                    diagramFilter(params),
                    params.getOrDefault("sys", List.of()),
                    params.getOrDefault("tm", List.of()),
                    lang), darkDiagrams));
            return;
        }

        if (path.equals("/flow")) {
            respond(exchange, params, FlowWebView.build(snapshot, flowQuery(params, lang)));
            return;
        }

        if (path.equals("/flow/diagram")) {
            respond(exchange, params, FlowView.build(snapshot, diagrams(snapshot),
                    flowQuery(params, lang).asDiagram(true), darkDiagrams));
            return;
        }

        // Exports, not views: a raw file to download, embed in a report, or paste into
        // PlantUML. The rule that a *view* serves HTML and JSON alike does not make an
        // SVG download into a view.
        if (path.equals("/diagram.svg") || path.equals("/diagram.puml")) {
            export(exchange, params, snapshot, lang, path.endsWith(".svg"));
            return;
        }

        if (path.equals("/findings")) {
            respond(exchange, params, FindingsView.build(snapshot, lang));
            return;
        }

        if (path.equals("/domain")) {
            respond(exchange, params, DomainView.build(snapshot, lang, editor.isWritable()));
            return;
        }

        if (path.startsWith("/domain/")) {
            domainForm(exchange, params, snapshot, lang, path.substring("/domain/".length()));
            return;
        }

        if (path.equals("/items/new")) {
            respond(exchange, params, EditView.build(
                    snapshot, CatalogEdit.blank(""), true, lang, List.of()));
            return;
        }

        if (path.startsWith("/items/") && path.endsWith("/edit")) {
            var id = URLDecoder.decode(
                    path.substring("/items/".length(), path.length() - "/edit".length()),
                    StandardCharsets.UTF_8);
            var item = snapshot.item(id);
            if (item == null) {
                notFound(exchange, params, snapshot, lang, id);
                return;
            }
            // A row button that redirected here carries the add-documentation text that was
            // typed but not added, so the click does not throw it away.
            respond(exchange, params, EditView.build(snapshot, item, false, lang, List.of(),
                    new EditView.Pending(params)));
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

    /** Form bodies are small; a cap stops a malformed or hostile request from filling memory. */
    private static final int MAX_FORM_BYTES = 1 << 20;

    private void post(HttpExchange exchange) throws IOException {
        var path = exchange.getRequestURI().getPath();
        var params = parseQuery(exchange.getRequestURI().getRawQuery());
        var body = exchange.getRequestBody().readNBytes(MAX_FORM_BYTES);
        var form = parseQuery(new String(body, StandardCharsets.UTF_8));

        var snapshot = model.get();
        var lang = snapshot.resolveLang(firstOf(form, params, "lang"));
        var t = Messages.forLang(lang);

        if (path.equals("/domain") || path.startsWith("/domain/")) {
            domainPost(exchange, params, form, snapshot, lang, t, path.substring("/domain".length()));
            return;
        }

        // Before the per-item branch: "/items/bulk" is an operation, not an attribute id.
        if (path.equals("/items/bulk")) {
            bulk(exchange, form, snapshot, lang, t);
            return;
        }

        var creating = path.equals("/items");
        if (!creating && !path.startsWith("/items/")) {
            send(exchange, 405, "text/plain; charset=utf-8",
                    "method not allowed".getBytes(StandardCharsets.UTF_8));
            return;
        }

        if (!editor.isWritable()) {
            send(exchange, 403, "text/plain; charset=utf-8", t.get("readOnly").getBytes(StandardCharsets.UTF_8));
            return;
        }

        var action = EditHandler.Action.of(first(form, "action"));
        var pathId = creating
                ? null
                : URLDecoder.decode(path.substring("/items/".length()), StandardCharsets.UTF_8);

        var existing = pathId == null ? null : snapshot.item(pathId);
        if (!creating && existing == null) {
            notFound(exchange, params, snapshot, lang, pathId);
            return;
        }

        var base = creating ? CatalogEdit.blank("") : existing;
        var languages = snapshot.domain().languages();

        // The edit page is one form, so every button sends the core fields as they stand on
        // screen, typed changes included, and they are applied before the button's own action.
        // When it was four forms, adding a documentation line threw away an unsaved label
        // edit above it.
        var edited = action == EditHandler.Action.DELETE ? base : EditHandler.applyCoreFields(base, form, languages);

        // Build the item the edit would produce, so a rejection can show it back with the
        // submitted values rather than throwing the person's typing away.
        final Catalog.Item proposed = switch (action) {
            // Enter in the documentation text field submits the form through its first
            // button, which is Save. Text typed there is added rather than silently dropped.
            case SAVE -> !creating && EditHandler.hasPendingDocumentation(form)
                    ? CatalogEdit.addDocumentation(edited, EditHandler.documentationFrom(form))
                    : edited;
            case CREATE -> edited;
            case ADD_DOC -> CatalogEdit.addDocumentation(edited, EditHandler.documentationFrom(form));
            case DELETE_DOC -> CatalogEdit.removeDocumentation(edited, EditHandler.index(form));
            case ADD_FLOW -> CatalogEdit.addFlow(edited, EditHandler.flowFrom(form));
            case DELETE_FLOW -> CatalogEdit.removeFlow(edited, EditHandler.index(form));
            case DELETE, UNKNOWN -> base;
        };

        if (action == EditHandler.Action.UNKNOWN) {
            send(exchange, 400, "text/plain; charset=utf-8", "unknown action".getBytes(StandardCharsets.UTF_8));
            return;
        }
        // The create page has one button. A row action posted to /items would build an item
        // from a blank base under whatever id the form names.
        if (creating != (action == EditHandler.Action.CREATE)) {
            send(exchange, 400, "text/plain; charset=utf-8", "unknown action".getBytes(StandardCharsets.UTF_8));
            return;
        }

        // Taking an existing id -- by creating, or by renaming onto it -- has to be caught here:
        // upsert *replaces*, so the duplicate never exists for rule C1 to find, and the save
        // would silently clobber an attribute someone else wrote.
        var takesId = action != EditHandler.Action.DELETE && (creating || !pathId.equals(proposed.id()));
        if (takesId && snapshot.item(proposed.id()) != null) {
            var clash = new org.genrelab.model.Finding("C1", org.genrelab.model.Severity.ERROR, "id",
                    "an attribute with id '%s' already exists".formatted(proposed.id()));
            respond(exchange, params,
                    decorate(EditView.build(snapshot, edited, creating, lang, List.of(clash),
                                    new EditView.Pending(form)),
                            t.get("invalid"), true, first(form, "revision")),
                    422);
            return;
        }

        var targetId = action == EditHandler.Action.DELETE ? pathId : proposed.id();
        var summary = EditHandler.summarise(action, targetId);

        var outcome = editor.apply(summary, first(form, "revision"), catalog -> {
            if (action == EditHandler.Action.DELETE) {
                return CatalogEdit.delete(catalog, pathId);
            }
            // A changed id is a rename: drop the old entry and add the new one in its place.
            var renamed = (pathId != null && !pathId.equals(proposed.id()))
                    ? CatalogEdit.delete(catalog, pathId)
                    : catalog;
            return CatalogEdit.upsert(renamed, proposed);
        });

        switch (outcome) {
            case CatalogEditor.Outcome.Saved saved -> {
                if (action == EditHandler.Action.DELETE) {
                    redirect(exchange, Links.withParam(Links.catalog(CatalogFilter.NONE, lang), "m", "deleted"));
                } else if (action == EditHandler.Action.SAVE || action == EditHandler.Action.CREATE) {
                    redirect(exchange, Links.withParam(Links.item(proposed.id(), lang), "m", "saved"));
                } else {
                    // Adding or removing a row is a step in editing, not the end of it. Text
                    // typed into the add-documentation field rides along unless this click
                    // was the one adding it.
                    var back = Links.withParam(Links.edit(proposed.id(), lang), "m", "saved");
                    if (action != EditHandler.Action.ADD_DOC && EditHandler.hasPendingDocumentation(form)) {
                        for (var field : List.of("docLang", "docType", "docEntity", "docValue")) {
                            var value = first(form, field);
                            if (value != null && !value.isEmpty()) {
                                back = Links.withParam(back, field, value);
                            }
                        }
                    }
                    redirect(exchange, back);
                }
                if (saved.note() != null) {
                    System.err.printf("git: %s%n", saved.note());
                }
            }
            case CatalogEditor.Outcome.Invalid invalid -> {
                // 422: the request was understood, the result would not be a valid catalog.
                // The page shows the stored rows with the submitted core fields, and the add
                // rows as they were typed. Showing the proposed rows instead listed a row
                // that was never saved, and numbered the rows differently from the stored
                // list the next click is applied to -- so Save dropped it and Delete could
                // hit the wrong row.
                var page = EditView.build(snapshot, edited, creating, lang, invalid.errors(),
                        new EditView.Pending(form));
                respond(exchange, params, decorate(page, t.get("invalid"), true, first(form, "revision")), 422);
            }
            case CatalogEditor.Outcome.Conflict conflict -> {
                System.err.printf("write conflict: %s%n", conflict.message());
                send(exchange, 409, "text/plain; charset=utf-8",
                        t.get("conflict").getBytes(StandardCharsets.UTF_8));
            }
            case CatalogEditor.Outcome.Refused refused -> refuse(exchange, t, refused);
            case CatalogEditor.Outcome.ReadOnly ignored ->
                send(exchange, 403, "text/plain; charset=utf-8",
                        t.get("readOnly").getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Apply one change to many attributes at once.
     *
     * <p>The selection is either the boxes that were ticked, or everything the current filter
     * matches -- recomputed here from the filter rather than trusted from the form, so
     * "all 23 matching" means the 23 the server can see and not whatever a stale page sent.
     */
    private void bulk(
            HttpExchange exchange,
            Map<String, List<String>> form,
            AppModel snapshot,
            String lang,
            Map<String, String> t)
            throws IOException {

        var filter = new CatalogFilter(
                first(form, "q"),
                first(form, "entity"),
                new java.util.LinkedHashSet<>(form.getOrDefault("tag", List.of())),
                first(form, "system"),
                first(form, "mode"));

        var ids = "filtered".equals(first(form, "scope"))
                ? filter.apply(snapshot.catalog()).stream().map(Catalog.Item::id)
                        .collect(java.util.stream.Collectors.toSet())
                : Set.copyOf(form.getOrDefault("item", List.of()));

        var action = first(form, "action");
        var tag = first(form, "bulkTag");
        var mode = first(form, "bulkMode");
        var system = first(form, "bulkSystem");

        java.util.function.UnaryOperator<Catalog> edit = switch (action == null ? "" : action) {
            case "addTag" -> catalog -> CatalogEdit.addTag(catalog, ids, tag);
            case "removeTag" -> catalog -> CatalogEdit.removeTag(catalog, ids, tag);
            case "addFlow" -> catalog -> CatalogEdit.addFlow(catalog, ids, mode, system);
            case "removeFlow" -> catalog -> CatalogEdit.removeFlow(catalog, ids, mode, system);
            default -> null;
        };

        if (edit == null) {
            send(exchange, 400, "text/plain; charset=utf-8", "unknown action".getBytes(StandardCharsets.UTF_8));
            return;
        }

        var back = Links.catalog(filter, lang);
        if (ids.isEmpty()) {
            redirect(exchange, Links.withParam(back, "m", "nothingSelected"));
            return;
        }

        var summary = switch (action) {
            case "addTag" -> "tag %d attribute(s) with %s".formatted(ids.size(), tag);
            case "removeTag" -> "remove tag %s from %d attribute(s)".formatted(tag, ids.size());
            case "addFlow" -> "add flow %s/%s to %d attribute(s)".formatted(mode, system, ids.size());
            default -> "remove flow %s/%s from %d attribute(s)".formatted(mode, system, ids.size());
        };

        // One validation and one write for the whole batch, so a bulk change is one commit
        // and one all-or-nothing decision rather than thirty partial ones.
        var before = snapshot.catalog();
        var outcome = editor.apply(summary, first(form, "revision"), edit);

        switch (outcome) {
            case CatalogEditor.Outcome.Saved saved -> {
                var changed = CatalogEdit.changedItems(before, saved.model().catalog());
                redirect(exchange, Links.withParam(
                        Links.withParam(back, "m", "bulkApplied"), "n", String.valueOf(changed)));
                if (saved.note() != null) {
                    System.err.printf("git: %s%n", saved.note());
                }
            }
            case CatalogEditor.Outcome.Invalid invalid -> {
                System.err.printf("bulk rejected: %s%n", Finding.format(invalid.errors()));
                send(exchange, 422, "text/plain; charset=utf-8",
                        (t.get("invalid") + "\n" + Finding.format(invalid.errors()))
                                .getBytes(StandardCharsets.UTF_8));
            }
            case CatalogEditor.Outcome.Conflict conflict -> {
                System.err.printf("write conflict: %s%n", conflict.message());
                send(exchange, 409, "text/plain; charset=utf-8",
                        t.get("conflict").getBytes(StandardCharsets.UTF_8));
            }
            case CatalogEditor.Outcome.Refused refused -> refuse(exchange, t, refused);
            case CatalogEditor.Outcome.ReadOnly ignored ->
                send(exchange, 403, "text/plain; charset=utf-8",
                        t.get("readOnly").getBytes(StandardCharsets.UTF_8));
        }
    }

    private static String firstOf(Map<String, List<String>> a, Map<String, List<String>> b, String key) {
        var value = first(a, key);
        return value != null ? value : first(b, key);
    }

    private static FlowQuery flowQuery(Map<String, List<String>> params, String lang) {
        return new FlowQuery(params.getOrDefault("sys", List.of()), params.getOrDefault("tm", List.of()), lang);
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

        // The flow export takes no catalog filter: the flow page has none to pass.
        var filter = kind == DiagramKind.FLOW ? CatalogFilter.NONE : diagramFilter(params);
        var spec = new DiagramSpec(kind, entity, filter, lang,
                params.getOrDefault("sys", List.of()), params.getOrDefault("tm", List.of()),
                darkDiagrams ? Theme.of(first(params, "theme")) : Theme.LIGHT);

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

    // ---- the domain ----------------------------------------------------------------------

    /**
     * The forms: {@code edit} (the domain's own fields), {@code <kind>/new}, and
     * {@code <kind>/<id>/edit}. Only on a writable server: a form nobody can save is a trap.
     */
    private void domainForm(HttpExchange exchange, Map<String, List<String>> params, AppModel snapshot, String lang,
            String rest) throws IOException {
        var t = Messages.forLang(lang);
        if (!editor.isWritable()) {
            send(exchange, 403, "text/plain; charset=utf-8", t.get("readOnly").getBytes(StandardCharsets.UTF_8));
            return;
        }
        var parts = rest.split("/", -1);
        if (parts.length == 1 && parts[0].equals("edit")) {
            respond(exchange, params, decorate(DomainEditView.build(snapshot, null, null,
                    DomainEditView.values(snapshot.domain()), List.of(), lang), null, true));
            return;
        }
        var kind = DomainEdit.Kind.of(parts[0]);
        if (kind != null && parts.length == 2 && parts[1].equals("new")) {
            respond(exchange, params, decorate(DomainEditView.build(snapshot, kind, null,
                    DomainEditView.blank(snapshot.domain(), kind), List.of(), lang), null, true));
            return;
        }
        if (kind != null && parts.length == 3 && parts[2].equals("edit")) {
            var id = URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            var values = DomainEditView.values(snapshot.domain(), kind, id);
            if (values != null) {
                respond(exchange, params, decorate(DomainEditView.build(snapshot, kind, id, values, List.of(), lang),
                        null, true));
                return;
            }
        }
        notFound(exchange, params, snapshot, lang, "/domain/" + rest);
    }

    /** Saves: {@code /domain}, {@code /domain/<kind>} (create), {@code /domain/<kind>/<id>}. */
    private void domainPost(HttpExchange exchange, Map<String, List<String>> params, Map<String, List<String>> form,
            AppModel snapshot, String lang, Map<String, String> t, String rest) throws IOException {
        if (!editor.isWritable()) {
            send(exchange, 403, "text/plain; charset=utf-8", t.get("readOnly").getBytes(StandardCharsets.UTF_8));
            return;
        }
        var parts = rest.isEmpty() ? new String[0] : rest.substring(1).split("/", -1);
        var values = DomainEditView.of(form);
        var deleting = "delete".equals(first(form, "action"));

        DomainEdit.Kind kind = null;
        String id = null;
        if (parts.length >= 1) {
            kind = DomainEdit.Kind.of(parts[0]);
            if (kind == null || parts.length > 2) {
                notFound(exchange, params, snapshot, lang, "/domain" + rest);
                return;
            }
            if (parts.length == 2) {
                id = URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
                if (!DomainEdit.has(snapshot.domain(), kind, id)) {
                    notFound(exchange, params, snapshot, lang, "/domain" + rest);
                    return;
                }
            }
        }
        if (deleting && id == null) {
            send(exchange, 400, "text/plain; charset=utf-8", "nothing to delete".getBytes(StandardCharsets.UTF_8));
            return;
        }

        // Creating onto an id that exists would replace that definition; refuse it as D1,
        // the rule it would break, rather than let the form overwrite what it never showed.
        if (kind != null && id == null) {
            var wanted = values.first("id").strip();
            if (!wanted.isEmpty() && DomainEdit.has(snapshot.domain(), kind, wanted)) {
                var clash = new org.genrelab.model.Finding("D1", org.genrelab.model.Severity.ERROR,
                        kind.key() + "." + wanted, "a definition with id '%s' already exists".formatted(wanted));
                respond(exchange, params, decorate(DomainEditView.build(snapshot, kind, null, values,
                        List.of(clash), lang), t.get("invalid"), true, first(form, "revision")), 422);
                return;
            }
            if (wanted.isEmpty()) {
                var missing = new org.genrelab.model.Finding("D7", org.genrelab.model.Severity.ERROR,
                        kind.key() + ".id", "an id is required");
                respond(exchange, params, decorate(DomainEditView.build(snapshot, kind, null, values,
                        List.of(missing), lang), t.get("invalid"), true, first(form, "revision")), 422);
                return;
            }
        }

        final var editKind = kind;
        final var editId = id;
        java.util.function.UnaryOperator<org.genrelab.model.Domain> edit = editKind == null
                ? domain -> DomainEditView.parseHeader(domain, values)
                : deleting
                        ? domain -> DomainEdit.delete(domain, editKind, editId)
                        : domain -> DomainEditView.parse(domain, editKind, editId, values);
        var target = editKind == null ? "domain"
                : editKind.key() + " " + (editId != null ? editId : values.first("id").strip());
        var summary = (deleting ? "delete " : "save ") + target;

        var outcome = editor.applyDomain(summary, first(form, "revision"), edit);
        switch (outcome) {
            case CatalogEditor.Outcome.Saved saved -> {
                if (saved.note() != null) {
                    System.err.printf("git: %s%n", saved.note());
                }
                redirect(exchange, Links.withParam(Links.domain(lang), "m", deleting ? "definitionDeleted" : "saved"));
            }
            case CatalogEditor.Outcome.Invalid invalid -> {
                // Shown again with what was typed; a refused delete shows the stored values
                // and what still uses the definition.
                var shown = deleting ? DomainEditView.values(snapshot.domain(), editKind, editId) : values;
                var page = DomainEditView.build(snapshot, editKind, editId, shown, invalid.errors(), lang);
                respond(exchange, params, decorate(page, t.get("invalid"), true, first(form, "revision")), 422);
            }
            case CatalogEditor.Outcome.Conflict conflict -> {
                System.err.printf("write conflict: %s%n", conflict.message());
                send(exchange, 409, "text/plain; charset=utf-8", t.get("conflict").getBytes(StandardCharsets.UTF_8));
            }
            case CatalogEditor.Outcome.Refused refused -> refuse(exchange, t, refused);
            case CatalogEditor.Outcome.ReadOnly ignored ->
                send(exchange, 403, "text/plain; charset=utf-8", t.get("readOnly").getBytes(StandardCharsets.UTF_8));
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
        var notice = noticeFor(first(params, "m"), first(params, "n"), page.chrome().t());
        var decorated = decorate(page, notice, editor.isWritable());
        var json = renderer.wantsJson(exchange.getRequestHeaders().getFirst("Accept"), first(params, "format"));
        send(exchange, status, renderer.contentType(json), renderer.render(decorated, json));
    }

    private Page decorate(Page page, String notice, boolean writable) {
        return page.withChrome(page.chrome().withNotice(notice).withWritable(writable));
    }

    /** A refusal the person can act on: the reason in their language, the detail below it. */
    private void refuse(HttpExchange exchange, Map<String, String> t, CatalogEditor.Outcome.Refused refused)
            throws IOException {
        System.err.printf("refused (%s): %s%n", refused.messageKey(), refused.detail());
        var text = t.get(refused.messageKey()) + (refused.detail() == null ? "" : "\n\n" + refused.detail());
        send(exchange, 409, "text/plain; charset=utf-8", text.getBytes(StandardCharsets.UTF_8));
    }

    /** A form shown again after a refused submit keeps the revision it was first built from. */
    private Page decorate(Page page, String notice, boolean writable, String revision) {
        var decorated = decorate(page, notice, writable);
        return revision == null || revision.isBlank()
                ? decorated
                : decorated.withChrome(decorated.chrome().withRevision(revision));
    }

    /**
     * Flash messages travel as a key in the URL rather than in a session: there is no session
     * here, and a key keeps the message localisable and the URL harmless to share.
     */
    private static String noticeFor(String key, Map<String, String> t) {
        return key == null ? null : t.get(key);
    }

    /** Like {@link #noticeFor}, but fills in how many attributes a bulk edit touched. */
    private static String noticeFor(String key, String count, Map<String, String> t) {
        var message = noticeFor(key, t);
        if (message == null || count == null) {
            return message;
        }
        return message.replace("{n}", count);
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
