package org.genrelab.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import org.genrelab.model.CatalogStore;
import org.genrelab.model.DataDirectory;

/**
 * What the data files in a directory contained: each one's name and a digest of its bytes.
 *
 * <p>The content rather than size and modification time. On a filesystem with one- or
 * two-second timestamps, a hand edit that keeps a file's size -- a digit changed, a typo
 * fixed -- inside the same tick would otherwise look like no change at all. The files are
 * kilobytes and this runs at most every couple of seconds, so reading them costs nothing
 * worth saving.
 *
 * <p>Only the files {@link DataDirectory} would load are stamped: a README or an editor's
 * backup file beside them is not a change, while a catalog added, removed or renamed is.
 */
record DataStamp(Map<String, String> files) {

    static DataStamp of(Path dir) {
        var files = new TreeMap<String, String>();
        try (var listing = Files.list(dir)) {
            for (var file : listing.toList()) {
                var name = file.getFileName().toString();
                if (!DataDirectory.isDataFile(name) || !Files.isRegularFile(file)) {
                    continue;
                }
                try {
                    var digest = CatalogStore.revision(file);
                    if (digest != null) {
                        files.put(name, digest);
                    }
                } catch (UncheckedIOException gone) {
                    // Removed between the listing and the read: it is simply not there.
                    if (!(gone.getCause() instanceof NoSuchFileException)) {
                        throw gone;
                    }
                }
            }
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot list " + dir, cause);
        }
        return new DataStamp(Map.copyOf(files));
    }
}
