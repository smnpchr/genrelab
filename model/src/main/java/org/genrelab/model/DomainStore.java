package org.genrelab.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Writing a domain definition back to its file, the way {@link CatalogStore} writes a
 * catalog: atomic, revision-checked, and stable -- one canonical form, so two writes of the
 * same domain are byte-identical and a diff shows only what changed.
 *
 * <p>The domain used to be hand-written YAML whose comments carried the reasoning behind the
 * vocabulary, and was therefore never written by a program: any YAML writer drops comments.
 * The reasoning now lives in {@code note} fields, so nothing is lost by writing the file, and
 * the domain can be edited like the catalog.
 *
 * <p>YAML stays YAML and JSON stays JSON: the format follows the file's extension.
 */
public final class DomainStore {

    private static ObjectMapper yaml() {
        var factory = YAMLFactory.builder()
                .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
                .enable(YAMLGenerator.Feature.MINIMIZE_QUOTES)
                .enable(YAMLGenerator.Feature.INDENT_ARRAYS_WITH_INDICATOR)
                // A note of several paragraphs stays readable in the file, not one escaped line.
                .enable(YAMLGenerator.Feature.LITERAL_BLOCK_STYLE)
                // Long lines stay whole: wrapped ones get backslash continuations.
                .disable(YAMLGenerator.Feature.SPLIT_LINES)
                .build();
        return new ObjectMapper(factory).setSerializationInclusion(JsonInclude.Include.NON_EMPTY);
    }

    private static ObjectMapper json() {
        return new ObjectMapper()
                .setSerializationInclusion(JsonInclude.Include.NON_EMPTY)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    private static boolean isYaml(Path file) {
        var name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        return name.endsWith(".yaml") || name.endsWith(".yml");
    }

    /** Serialise exactly as {@link #write} would for this file, for previews and tests. */
    public static String toText(Domain domain, Path file) {
        try {
            if (isYaml(file)) {
                return yaml().writeValueAsString(domain);
            }
            return json().writeValueAsString(domain) + System.lineSeparator();
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot serialise domain", cause);
        }
    }

    /**
     * Write the domain, refusing if the file no longer matches {@code expectedRevision}.
     *
     * @param expectedRevision the revision the caller loaded, or {@code null} to skip the check
     * @return the revision of the file as written
     */
    public static String write(Path file, Domain domain, String expectedRevision) {
        return CatalogStore.writeBytes(file, toText(domain, file).getBytes(StandardCharsets.UTF_8), expectedRevision);
    }

    private DomainStore() {}
}
