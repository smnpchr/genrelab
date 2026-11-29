package org.genrelab.model;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Writing a data file -- a catalog or a domain -- the careful way both are written: to a
 * sibling temporary file moved into place, and refused when the file changed since the
 * caller read it. {@link CatalogStore} and {@link DomainStore} decide what the bytes are.
 */
final class DataFiles {

    /**
     * Write a data file atomically, refusing if it no longer matches {@code expectedRevision}.
     */
    static String write(Path file, byte[] bytes, String expectedRevision) {
        if (expectedRevision != null) {
            var actual = CatalogStore.revision(file);
            if (actual != null && !actual.equals(expectedRevision)) {
                throw new CatalogStore.StaleWriteException(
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
        return CatalogStore.digest(bytes);
    }

    private DataFiles() {}
}
