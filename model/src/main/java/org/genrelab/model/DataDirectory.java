package org.genrelab.model;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

/**
 * Loading a domain and a catalog from a <em>data directory</em>.
 *
 * <p>The data directory is a runtime input, never part of the build. GenreLab 1.x kept
 * {@code metaData.json} inside {@code src/main/resources}, which baked the documented data into
 * the artifact -- so the tool could not be published without publishing the data with it.
 * Keeping the path external is what lets this repository be open source while a real catalog
 * stays in a private repository or a local folder.
 *
 * <p>Conventions, so the directory is self-describing and a glob finds either file:
 * <ul>
 *   <li>the domain is the one file named {@code *.domain.yaml} (or {@code .yml}/{@code .json})
 *   <li>the catalog is the one file named {@code *.catalog.json} (or {@code .yaml}/{@code .yml})
 * </ul>
 *
 * <p>The domain is YAML by convention, because it is the file people read and diff most; the
 * catalog is JSON. Both are written by the tool in canonical form ({@link CatalogStore},
 * {@link DomainStore}), and neither carries comments: reasoning lives in {@code note} fields.
 */
public final class DataDirectory {

    private static final List<String> DOMAIN_SUFFIXES = List.of(".domain.yaml", ".domain.yml", ".domain.json");
    private static final List<String> CATALOG_SUFFIXES = List.of(".catalog.json", ".catalog.yaml", ".catalog.yml");

    /**
     * Whether a file name is one this class would load as a domain or a catalog. The server's
     * change detection watches exactly these, so a README or an editor's backup file next to
     * the data does not count as a change, and a renamed catalog does.
     */
    public static boolean isDataFile(String name) {
        return DOMAIN_SUFFIXES.stream().anyMatch(name::endsWith) || CATALOG_SUFFIXES.stream().anyMatch(name::endsWith);
    }

    /** What a data directory contained, with the paths it came from for error messages. */
    public record Loaded(Domain domain, Catalog catalog, Path domainFile, Path catalogFile) {}

    /** Thrown when a file cannot be read, parsed, or is of an unsupported schema version. */
    public static final class LoadException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public LoadException(String message) {
            super(message);
        }

        public LoadException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static Loaded load(Path dir) {
        var root = dir.toAbsolutePath().normalize();
        var domainFile = pick(root, DOMAIN_SUFFIXES, "domain definition");
        var catalogFile = pick(root, CATALOG_SUFFIXES, "catalog");
        return new Loaded(loadDomain(domainFile), loadCatalog(catalogFile), domainFile, catalogFile);
    }

    public static Domain loadDomain(Path file) {
        var domain = read(file, Domain.class, "domain definition");
        if (domain.schemaVersion() != Domain.CURRENT_SCHEMA_VERSION) {
            throw new LoadException("%s: schemaVersion %d is not supported (expected %d)"
                    .formatted(file, domain.schemaVersion(), Domain.CURRENT_SCHEMA_VERSION));
        }
        return domain;
    }

    public static Catalog loadCatalog(Path file) {
        var catalog = read(file, Catalog.class, "catalog");
        if (catalog.schemaVersion() != Catalog.CURRENT_SCHEMA_VERSION) {
            throw new LoadException("%s: schemaVersion %d is not supported (expected %d)"
                    .formatted(file, catalog.schemaVersion(), Catalog.CURRENT_SCHEMA_VERSION));
        }
        return catalog;
    }

    /** A mapper that refuses unknown properties, so a typo is an error rather than a silent drop. */
    public static ObjectMapper jsonMapper() {
        return configure(new ObjectMapper());
    }

    public static ObjectMapper yamlMapper() {
        return configure(new YAMLMapper());
    }

    private static ObjectMapper configure(ObjectMapper mapper) {
        return mapper.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .setSerializationInclusion(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY);
    }

    private static <T> T read(Path file, Class<T> type, String what) {
        var name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        var mapper = name.endsWith(".yaml") || name.endsWith(".yml") ? yamlMapper() : jsonMapper();
        try {
            return mapper.readValue(Files.readString(file), type);
        } catch (IOException cause) {
            throw new LoadException("cannot read %s '%s': %s".formatted(what, file, cause.getMessage()), cause);
        }
    }

    private static Path pick(Path root, List<String> suffixes, String what) {
        List<Path> matches;
        try (var entries = Files.list(root)) {
            matches = entries.filter(path -> {
                        var name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                        return suffixes.stream().anyMatch(name::endsWith);
                    })
                    .sorted(Comparator.comparing(Path::getFileName))
                    .toList();
        } catch (IOException cause) {
            throw new LoadException("cannot read data directory '%s': %s".formatted(root, cause.getMessage()), cause);
        } catch (UncheckedIOException cause) {
            throw new LoadException("cannot read data directory '%s'".formatted(root), cause);
        }

        if (matches.isEmpty()) {
            throw new LoadException("no %s in '%s' (expected a file ending in %s)"
                    .formatted(what, root, String.join(" or ", suffixes)));
        }
        if (matches.size() > 1) {
            var names = matches.stream().map(p -> p.getFileName().toString()).toList();
            throw new LoadException("found %d %s files in '%s' (%s); expected exactly one"
                    .formatted(matches.size(), what, root, String.join(", ", names)));
        }
        return matches.get(0);
    }

    private DataDirectory() {}
}
