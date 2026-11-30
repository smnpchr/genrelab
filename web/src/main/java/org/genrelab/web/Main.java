package org.genrelab.web;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.genrelab.model.DataDirectory;
import org.genrelab.model.Finding;

/**
 * Starts the server.
 *
 * <pre>
 *   ./gradlew :web:run                                  serves data/example on 127.0.0.1:8080
 *   ./gradlew :web:run --args="--data <dir> --port 9000"
 * </pre>
 */
public final class Main {

    private static final String USAGE =
            """
            usage: [--config <file>] [--data <dir>] [--host <host>] [--port <port>]
                   [--no-cache] [--writable | --read-only] [--git]
                   [--dark-diagrams | --no-dark-diagrams]

              --config    YAML settings file (default: genrelab.yaml, if there is one);
                          the options below override it
              --data      data directory to serve (default: data/example)
              --host      interface to bind (default: 127.0.0.1)
              --port      port to bind, 0 for any free port (default: 8080)
              --no-cache  recompile templates on every request, for development
              --writable  allow editing; read-only unless given
              --read-only no editing, whatever the settings file says
              --git       commit each saved change (requires --writable and a git repository)
              --dark-diagrams
                          draw diagrams dark for browsers set to dark, and offer both as
                          SVG (default); overrides the settings file
              --no-dark-diagrams
                          light diagrams only, whatever the settings file says
            """;

    public static void main(String[] args) {
        // The JVM derives System.out's encoding from the platform locale, which in a container
        // is often POSIX/ASCII -- so 'Universitätsbiobank' prints as 'Universit?tsbiobank'.
        // The data is UTF-8, so say so explicitly rather than depending on the environment.
        useUtf8Console();

        if (List.of(args).contains("--help") || List.of(args).contains("-h")) {
            System.out.print(USAGE);
            return;
        }

        final Settings settings;
        try {
            settings = Settings.resolve(args, Path.of(""));
        } catch (Settings.InvalidException invalid) {
            System.err.printf("%s%n%n%s", invalid.getMessage(), USAGE);
            System.exit(2);
            return;
        }
        var dataDir = settings.data();
        var host = settings.host();
        var writable = settings.writable();
        var useGit = settings.git();

        final AppModel model;
        try {
            model = AppModel.load(dataDir);
        } catch (DataDirectory.LoadException failure) {
            System.err.println(failure.getMessage());
            System.exit(1);
            return;
        }

        // The data is served whether or not it validates -- a catalog with problems is exactly
        // when someone needs to look at it -- but errors are stated here and banner-ed in the
        // UI rather than left to be discovered. Warnings are the check's business: validate.
        var validation = model.validation();
        if (!validation.isValid()) {
            System.err.printf("%d error(s) in %s:%n%s%n",
                    validation.errors().size(), dataDir, Finding.format(validation.errors()));
        }

        if (useGit && !writable) {
            System.err.println("git has no effect unless the server is writable");
        }

        var server = new Server(model, host, settings.port(), settings.cache(), writable, useGit && writable,
                settings.darkDiagrams()).start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));

        if (settings.configFile() != null) {
            System.out.printf("settings from %s%n", settings.configFile().toAbsolutePath());
        }
        System.out.printf("%s: %d attribute(s) from %s%n",
                model.text(model.domain().label(), model.domain().defaultLanguage(), model.domain().id()),
                model.catalog().items().size(),
                dataDir.toAbsolutePath());
        System.out.printf("listening on http://%s:%d (%s)%n",
                host, server.port(),
                writable ? (useGit ? "writable, committing to git" : "writable") : "read-only");
    }

    static void useUtf8Console() {
        System.setOut(new java.io.PrintStream(
                new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new java.io.PrintStream(
                new java.io.FileOutputStream(java.io.FileDescriptor.err), true, StandardCharsets.UTF_8));
    }

    private Main() {}
}
