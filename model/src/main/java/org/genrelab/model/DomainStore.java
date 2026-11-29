package org.genrelab.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import com.fasterxml.jackson.dataformat.yaml.util.StringQuotingChecker;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.events.CommentEvent;

/**
 * Writing a domain definition back to its file, the way {@link CatalogStore} writes a
 * catalog: atomic, revision-checked, and stable -- one canonical form, so two writes of the
 * same domain are byte-identical and a diff shows only what changed.
 *
 * <p>The domain used to be hand-written YAML whose comments carried the reasoning behind the
 * vocabulary, and was therefore never written by a program: any YAML writer drops comments.
 * The reasoning now lives in {@code note} fields, so nothing is lost by writing the file, and
 * the domain can be edited like the catalog. A file that still has comments is found by
 * {@link #comments}, so the caller can refuse instead of dropping them.
 *
 * <p>YAML stays YAML and JSON stays JSON: the format follows the file's extension.
 *
 * <p>Every write is read back before it lands. Text typed into the editor reaches this file,
 * and YAML reads some plain words as something else -- {@code .inf} as a number, for one --
 * so a domain that would not load back exactly as given is refused rather than written.
 */
public final class DomainStore {

    /** Thrown when the written form would not read back as the same domain. */
    public static final class UnwritableException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        UnwritableException(String message) {
            super(message);
        }
    }

    /**
     * Quote anything a YAML reader -- this one, or 1.1-era ones like PyYAML -- might read as
     * other than a string: Jackson's own checks, plus anything starting like a number, a date,
     * an infinity or a not-a-number. Quoting a string that did not need it costs two
     * characters; not quoting one that did makes the file unloadable.
     */
    private static final class Quoting extends StringQuotingChecker.Default {
        private static final long serialVersionUID = 1L;
        private static final Pattern NOT_PLAIN = Pattern.compile("(?i)^[-+]?(\\.?[0-9]|\\.(inf|nan)\\b).*");

        @Override
        public boolean needToQuoteName(String name) {
            return super.needToQuoteName(name) || NOT_PLAIN.matcher(name).matches();
        }

        @Override
        public boolean needToQuoteValue(String value) {
            return super.needToQuoteValue(value) || NOT_PLAIN.matcher(value).matches();
        }
    }

    private static ObjectMapper yaml() {
        var factory = YAMLFactory.builder()
                .stringQuotingChecker(new Quoting())
                .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
                .enable(YAMLGenerator.Feature.MINIMIZE_QUOTES)
                .enable(YAMLGenerator.Feature.ALWAYS_QUOTE_NUMBERS_AS_STRINGS)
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

    /**
     * Serialise exactly as {@link #write} would for this file, for previews and tests.
     *
     * @throws UnwritableException when the text would not read back as the same domain
     */
    public static String toText(Domain domain, Path file) {
        String text;
        Domain readBack;
        try {
            var yaml = isYaml(file);
            text = yaml ? yaml().writeValueAsString(domain) : json().writeValueAsString(domain) + System.lineSeparator();
            readBack = (yaml ? DataDirectory.yamlMapper() : DataDirectory.jsonMapper()).readValue(text, Domain.class);
        } catch (IOException cause) {
            throw new UnwritableException("the domain would not read back from its file: " + cause.getMessage());
        }
        if (!domain.equals(readBack)) {
            throw new UnwritableException(
                    "the domain would not read back unchanged from its file; some text in it is not representable");
        }
        return text;
    }

    /**
     * Write the domain, refusing if the file no longer matches {@code expectedRevision}.
     *
     * @param expectedRevision the revision the caller loaded, or {@code null} to skip the check
     * @return the revision of the file as written
     */
    public static String write(Path file, Domain domain, String expectedRevision) {
        return DataFiles.write(file, toText(domain, file).getBytes(StandardCharsets.UTF_8), expectedRevision);
    }

    /**
     * The comments in a YAML text -- what a write would drop. Real comments only: a line
     * starting with {@code #} inside a note's block of text is part of the note.
     */
    public static List<String> comments(String yamlText) {
        var options = new LoaderOptions();
        options.setProcessComments(true);
        var out = new ArrayList<String>();
        for (var event : new Yaml(options).parse(new StringReader(yamlText))) {
            if (event instanceof CommentEvent comment && !comment.getValue().isBlank()) {
                out.add(comment.getValue().strip());
            }
        }
        return List.copyOf(out);
    }

    private DomainStore() {}
}
