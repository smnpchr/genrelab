package org.genrelab.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Writing a catalog back to its file.
 *
 * <p>Three properties, each of which has a reason:
 *
 * <ul>
 *   <li><b>Atomic.</b> Written to a sibling temporary file and moved into place, so a crash or
 *       a full disk leaves the previous catalog intact rather than a truncated one. The file
 *       is the database here; half of it is worse than none.
 *   <li><b>Stable.</b> Pretty-printed with a fixed field order and no empty collections, so
 *       two writes of the same data are byte-identical and a Git diff shows only what changed.
 *   <li><b>Checked.</b> {@link #revision} fingerprints the file as loaded, so a write can
 *       refuse to clobber a file that changed underneath it -- someone editing in a text
 *       editor, or a `git pull`, while the page was open.
 * </ul>
 */
public final class CatalogStore {

    /** Thrown when the file changed since it was read. */
    public static final class StaleWriteException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public StaleWriteException(String message) {
            super(message);
        }
    }

    private static ObjectMapper mapper() {
        return new ObjectMapper()
                .setSerializationInclusion(JsonInclude.Include.NON_EMPTY)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    /** Serialise exactly as {@link #write} would, for previews and tests. */
    public static String toJson(Catalog catalog) {
        try {
            return mapper().writeValueAsString(catalog) + System.lineSeparator();
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot serialise catalog", cause);
        }
    }

    /** A fingerprint of the file's current bytes, or {@code null} when it does not exist. */
    public static String revision(Path file) {
        try {
            if (!Files.exists(file)) {
                return null;
            }
            return digest(Files.readAllBytes(file));
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot read " + file, cause);
        }
    }

    /**
     * Write the catalog, refusing if the file no longer matches {@code expectedRevision}.
     *
     * @param expectedRevision the revision the caller loaded, or {@code null} to skip the check
     * @return the revision of the file as written
     */
    public static String write(Path file, Catalog catalog, String expectedRevision) {
        return writeBytes(file, toJson(catalog).getBytes(StandardCharsets.UTF_8), expectedRevision);
    }

    /**
     * Write a data file atomically, refusing if it no longer matches {@code expectedRevision}.
     * Shared by the catalog and the domain, which are written the same careful way.
     */
    public static String writeBytes(Path file, byte[] bytes, String expectedRevision) {
        if (expectedRevision != null) {
            var actual = revision(file);
            if (actual != null && !actual.equals(expectedRevision)) {
                throw new StaleWriteException(
                        "%s changed since it was loaded; reload before saving".formatted(file));
            }
        }

        var temp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.write(temp, bytes);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException notAtomic) {
                // Some filesystems cannot move atomically. A plain replace is still better than
                // writing in place, and the temporary file is already complete.
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot write " + file, cause);
        } finally {
            try {
                Files.deleteIfExists(temp);
            } catch (IOException ignored) {
                // The move already succeeded or the write already failed; either way this is noise.
            }
        }
        return digest(bytes);
    }

    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is required of every JVM", impossible);
        }
    }

    private CatalogStore() {}
}
