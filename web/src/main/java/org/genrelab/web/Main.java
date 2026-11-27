package org.genrelab.web;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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
            usage: [--data <dir>] [--host <host>] [--port <port>] [--no-cache]

              --data      data directory to serve (default: data/example)
              --host      interface to bind (default: 127.0.0.1)
              --port      port to bind, 0 for any free port (default: 8080)
              --no-cache  recompile templates on every request, for development
            """;

    public static void main(String[] args) {
        // The JVM derives System.out's encoding from the platform locale, which in a container
        // is often POSIX/ASCII -- so 'Universitätsbiobank' prints as 'Universit?tsbiobank'.
        // The data is UTF-8, so say so explicitly rather than depending on the environment.
        useUtf8Console();

        var dataDir = Path.of("data/example");
        var host = "127.0.0.1";
        var port = 8080;
        var cacheTemplates = true;

        for (var i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--data" -> dataDir = Path.of(require(args, ++i, "--data"));
                case "--host" -> host = require(args, ++i, "--host");
                case "--port" -> port = Integer.parseInt(require(args, ++i, "--port"));
                case "--no-cache" -> cacheTemplates = false;
                case "--help", "-h" -> {
                    System.out.print(USAGE);
                    return;
                }
                default -> {
                    System.err.printf("unknown option '%s'%n%n%s", args[i], USAGE);
                    System.exit(2);
                }
            }
        }

        final AppModel model;
        try {
            model = AppModel.load(dataDir);
        } catch (DataDirectory.LoadException failure) {
            System.err.println(failure.getMessage());
            System.exit(1);
            return;
        }

        // The data is served whether or not it validates -- a catalog with problems is exactly
        // when someone needs to look at it -- but the findings are stated here and banner-ed
        // in the UI rather than left to be discovered.
        var validation = model.validation();
        if (!validation.isValid()) {
            System.err.printf("%d error(s) in %s:%n%s%n",
                    validation.errors().size(), dataDir, Finding.format(validation.errors()));
        }
        if (!validation.warnings().isEmpty()) {
            System.out.printf("%d warning(s) in %s%n", validation.warnings().size(), dataDir);
        }

        var server = new Server(model, host, port, cacheTemplates).start();
        Runtime.getRuntime().addShutdownHook(new Thread(server::close));

        System.out.printf("%s: %d attribute(s) from %s%n",
                model.text(model.domain().label(), model.domain().defaultLanguage(), model.domain().id()),
                model.catalog().items().size(),
                dataDir.toAbsolutePath());
        System.out.printf("listening on http://%s:%d%n", host, server.port());
    }

    static void useUtf8Console() {
        System.setOut(new java.io.PrintStream(
                new java.io.FileOutputStream(java.io.FileDescriptor.out), true, StandardCharsets.UTF_8));
        System.setErr(new java.io.PrintStream(
                new java.io.FileOutputStream(java.io.FileDescriptor.err), true, StandardCharsets.UTF_8));
    }

    private static String require(String[] args, int index, String option) {
        if (index >= args.length) {
            System.err.printf("%s needs a value%n%n%s", option, USAGE);
            System.exit(2);
        }
        return args[index];
    }

    private Main() {}
}
