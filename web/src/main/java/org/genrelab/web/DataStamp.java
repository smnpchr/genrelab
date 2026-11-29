package org.genrelab.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a data directory looked like on disk: each file's name, size and modification time.
 *
 * <p>Enough to tell that something changed, without reading or hashing a file. Saves replace
 * a file by an atomic move, which gives it a new modification time; a hand edit does too. The
 * whole directory is stamped rather than the two files loaded, so a catalog file that is
 * renamed, added or removed counts as a change as well.
 */
record DataStamp(Map<String, String> files) {

    static DataStamp of(Path dir) {
        var files = new TreeMap<String, String>();
        try (var listing = Files.list(dir)) {
            for (var file : listing.toList()) {
                var name = file.getFileName().toString();
                // Hidden files and a save's temporary file are not data.
                if (Files.isRegularFile(file) && !name.startsWith(".") && !name.endsWith(".tmp")) {
                    // The file key (an inode on Linux) as well: a save's atomic move makes a
                    // new file, so two saves in the same millisecond with the same size still
                    // differ.
                    var attributes = Files.readAttributes(file, BasicFileAttributes.class);
                    files.put(name, attributes.size() + "@"
                            + attributes.lastModifiedTime().toMillis() + "#" + attributes.fileKey());
                }
            }
        } catch (IOException cause) {
            throw new UncheckedIOException("cannot list " + dir, cause);
        }
        return new DataStamp(Map.copyOf(files));
    }
}
