package org.genrelab.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.genrelab.model.DataDirectory;

/**
 * How to run the server: the defaults, overridden by a YAML file, overridden by the command
 * line.
 *
 * <p>The file is the one {@code --config} names, or {@value #DEFAULT_FILE} in the working
 * directory when there is one. An unknown key is an error, like everywhere else YAML is read:
 * a misspelt {@code writeable} silently ignored is a setting nobody can find.
 *
 * <p>The defaults live here and nowhere else. The Gradle {@code run} task used to pass
 * {@code --data data/example} itself, so changing the default in the code had no effect.
 */
record Settings(Path data, String host, int port, boolean cache, boolean writable, boolean git,
        boolean darkDiagrams, Path configFile) {

    static final String DEFAULT_FILE = "genrelab.yaml";

    /** What the file may say. Boxed, because a key left out means the default. */
    record FileSettings(String data, String host, Integer port, Boolean cache, Boolean writable, Boolean git,
            Boolean darkDiagrams) {
        static final FileSettings NONE = new FileSettings(null, null, null, null, null, null, null);
    }

    /** Settings that cannot be used; the message is for the person starting the server. */
    static final class InvalidException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        InvalidException(String message) {
            super(message);
        }
    }

    /**
     * @param workingDir where {@value #DEFAULT_FILE} is looked for, and what a relative
     *     {@code --config} is relative to. {@code --data} stays relative to the process.
     */
    static Settings resolve(String[] args, Path workingDir) {
        // First, wherever it stands: every other option overrides what the file says.
        Path named = null;
        for (var i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--config" -> named = workingDir.resolve(value(args, ++i));
                case "--data", "--host", "--port" -> i++;
                default -> { }
            }
        }
        var found = workingDir.resolve(DEFAULT_FILE);
        var configFile = named != null ? named : Files.exists(found) ? found : null;
        var file = configFile == null
                ? FileSettings.NONE
                : read(configFile);

        // Relative to the file, not to wherever the server was started from, so the file
        // means the same thing from any directory.
        var data = file.data() == null
                ? Path.of("data/example")
                : configFile.toAbsolutePath().resolveSibling(file.data()).normalize();
        var host = file.host() == null ? "127.0.0.1" : file.host();
        var port = file.port() == null ? 8080 : file.port();
        var cache = file.cache() == null || file.cache();
        var writable = file.writable() != null && file.writable();
        var git = file.git() != null && file.git();
        var darkDiagrams = file.darkDiagrams() == null || file.darkDiagrams();

        for (var i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--config" -> i++;
                case "--data" -> data = Path.of(value(args, ++i));
                case "--host" -> host = value(args, ++i);
                case "--port" -> port = number(value(args, ++i));
                case "--no-cache" -> cache = false;
                case "--writable" -> writable = true;
                case "--read-only" -> {
                    // Git commits saves and there are none, so a file's `git: true` goes too.
                    writable = false;
                    git = false;
                }
                case "--git" -> git = true;
                case "--dark-diagrams" -> darkDiagrams = true;
                case "--no-dark-diagrams" -> darkDiagrams = false;
                default -> throw new InvalidException("unknown option '%s'".formatted(args[i]));
            }
        }
        if (port < 0 || port > 65535) {
            throw new InvalidException("port %d is not between 0 and 65535".formatted(port));
        }
        return new Settings(data, host, port, cache, writable, git, darkDiagrams, configFile);
    }

    private static FileSettings read(Path file) {
        try {
            var mapper = DataDirectory.yamlMapper();
            var tree = mapper.readTree(Files.readString(file));
            // Empty, or every line commented out: nothing is set, which is not a mistake.
            if (tree == null || tree.isMissingNode() || tree.isNull()) {
                return FileSettings.NONE;
            }
            return mapper.treeToValue(tree, FileSettings.class);
        } catch (JsonProcessingException cause) {
            throw new InvalidException("configuration '%s': %s".formatted(file, cause.getOriginalMessage()));
        } catch (IOException cause) {
            throw new InvalidException("cannot read configuration '%s': %s".formatted(file, cause));
        }
    }

    private static String value(String[] args, int index) {
        if (index >= args.length) {
            throw new InvalidException("%s needs a value".formatted(args[index - 1]));
        }
        return args[index];
    }

    private static int number(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException notANumber) {
            throw new InvalidException("--port needs a number, not '%s'".formatted(value));
        }
    }
}
