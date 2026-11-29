package org.genrelab.model;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Command line entry point.
 *
 * <pre>
 *   ./gradlew validate                                  validates data/example
 *   ./gradlew :model:run --args="validate &lt;data-dir&gt;"
 *   ./gradlew :model:run --args="migrate &lt;metaData.json&gt; &lt;out.catalog.json&gt; [DOMAIN_ID]"
 * </pre>
 *
 * <p>Exit codes are the contract for CI and for an agent checking its own work:
 * <ul>
 *   <li>{@code 0} valid (warnings may still have been printed)
 *   <li>{@code 1} the data is unusable: unreadable, unparseable, schema violation or rule error
 *   <li>{@code 2} the command line was wrong: missing or unknown arguments
 * </ul>
 */
public final class Cli {

    private static final String USAGE =
            """
            usage:
              validate <data-dir>
                  <data-dir>  a directory holding one *.domain.yaml and one *.catalog.json

              migrate <legacy metaData.json> <out.catalog.json> [DOMAIN_ID]
                  converts a GenreLab 1.x catalog; reports suspect data but does not repair it

              format <file.catalog.json | file.domain.yaml> [--force]
                  rewrite a catalog or a domain definition in canonical form, in place;
                  refuses a domain with comments, which it would drop, unless --force
            """;

    public static void main(String[] args) {
        // System.out's encoding comes from the platform locale, which in a container is often
        // ASCII; catalog text is UTF-8, so set it explicitly rather than mangling umlauts.
        var out = new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8);
        var err = new PrintStream(new FileOutputStream(FileDescriptor.err), true, StandardCharsets.UTF_8);
        System.exit(run(args, out, err));
    }

    /** Separated from {@link #main} so tests can drive it without spawning a JVM. */
    public static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length == 0 || "--help".equals(args[0]) || "-h".equals(args[0])) {
            (args.length == 0 ? err : out).print(USAGE);
            return args.length == 0 ? 2 : 0;
        }

        try {
            return switch (args[0]) {
                case "validate" -> validate(args, out, err);
                case "migrate" -> migrate(args, out, err);
                case "format" -> format(args, out, err);
                default -> {
                    err.printf("unknown command '%s'%n%n%s", args[0], USAGE);
                    yield 2;
                }
            };
        } catch (DataDirectory.LoadException failure) {
            err.println(failure.getMessage());
            return 1;
        }
    }

    private static int validate(String[] args, PrintStream out, PrintStream err) {
        if (args.length < 2) {
            err.printf("validate needs a data directory%n%n%s", USAGE);
            return 2;
        }

        var loaded = DataDirectory.load(Path.of(args[1]));
        var domain = loaded.domain();
        var catalog = loaded.catalog();

        out.printf("domain   %s (%s, languages: %s)%n",
                loaded.domainFile(), domain.id(), String.join(", ", domain.languages()));
        out.printf("catalog  %s (%d item(s))%n%n", loaded.catalogFile(), catalog.items().size());

        var result = Validator.validate(domain, catalog);

        if (!result.warnings().isEmpty()) {
            out.printf("%d warning(s):%n%s%n%n", result.warnings().size(), Finding.format(result.warnings()));
        }

        if (!result.isValid()) {
            err.printf("%d error(s):%n%s%n%n", result.errors().size(), Finding.format(result.errors()));
            err.println("rules violated:");
            for (var code : result.errorCodes()) {
                err.printf("  %-4s %s%n", code, Rules.text(code));
            }
            return 1;
        }

        out.println(result.warnings().isEmpty() ? "valid" : "valid (with warnings)");
        return 0;
    }

    /**
     * Rewrite a catalog exactly as the editor would write it.
     *
     * <p>A catalog produced by hand or by another tool is usually formatted differently from
     * {@link CatalogStore}, so the first edit through the UI reformats the whole file and
     * buries a one-line change in a thousand-line diff. Running this once makes the file
     * canonical, after which every diff shows only what actually changed.
     */
    private static int format(String[] args, PrintStream out, PrintStream err) {
        if (args.length < 2) {
            err.printf("format needs a catalog or domain file%n%n%s", USAGE);
            return 2;
        }

        var file = Path.of(args[1]);
        var before = CatalogStore.revision(file);
        if (file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).contains(".domain.")) {
            var domain = DataDirectory.loadDomain(file);
            // Rewriting drops comments. A domain that still carries reasoning in them -- one
            // written before notes existed -- would lose it without a word; say so instead.
            var force = java.util.Arrays.asList(args).contains("--force");
            var comments = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".json")
                    ? java.util.List.<String>of()
                    : DomainStore.comments(readText(file));
            if (!comments.isEmpty() && !force) {
                err.printf("%s has %d comment(s), which rewriting would drop:%n", file, comments.size());
                comments.stream().limit(10).forEach(c -> err.printf("  # %s%n", c));
                if (comments.size() > 10) {
                    err.printf("  ... and %d more%n", comments.size() - 10);
                }
                err.printf("Move what matters into `note` fields, then run format again;"
                        + " or add --force to drop them.%n");
                return 1;
            }
            String written;
            try {
                written = DomainStore.write(file, domain, null);
            } catch (DomainStore.UnwritableException unwritable) {
                err.printf("%s: %s; nothing was written%n", file, unwritable.getMessage());
                return 1;
            }
            out.printf("%s: domain %s, %s%n", file, domain.id(),
                    written.equals(before) ? "already canonical" : "reformatted");
            return 0;
        }
        var catalog = DataDirectory.loadCatalog(file);
        var after = CatalogStore.write(file, catalog, null);

        out.printf("%s: %d item(s), %s%n", file, catalog.items().size(),
                after.equals(before) ? "already canonical" : "reformatted");
        return 0;
    }

    private static String readText(Path file) {
        try {
            return Files.readString(file);
        } catch (java.io.IOException cause) {
            throw new java.io.UncheckedIOException("cannot read " + file, cause);
        }
    }

    private static int migrate(String[] args, PrintStream out, PrintStream err) {
        if (args.length < 3) {
            err.printf("migrate needs an input and an output path%n%n%s", USAGE);
            return 2;
        }

        var input = Path.of(args[1]);
        var output = Path.of(args[2]);
        var domainId = args.length > 3 ? args[3] : "BIOBANK";

        try {
            var mapper = DataDirectory.jsonMapper();
            var report = LegacyMigration.migrate(mapper.readTree(Files.readString(input)), domainId);
            var json = mapper.writerWithDefaultPrettyPrinter().writeValueAsString(report.catalog());
            Files.writeString(output, json + System.lineSeparator(), StandardCharsets.UTF_8);

            out.printf("migrated %d item(s): %s -> %s%n", report.catalog().items().size(), input, output);
            if (!report.notes().isEmpty()) {
                out.printf("%n%d note(s) from the migration:%n", report.notes().size());
                report.notes().forEach(note -> out.printf("  - %s%n", note));
                out.printf("%nRun validate next.%n");
            }
            return 0;
        } catch (java.io.IOException cause) {
            err.printf("migration failed: %s%n", cause.getMessage());
            return 1;
        }
    }

    private Cli() {}
}
