package org.genrelab.web;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Committing each saved change, when asked for.
 *
 * <p>Opt-in, because a data directory need not be a Git repository and a tool that commits
 * without being told to is a surprise. When it is on, the audit trail that justified keeping
 * Git as the store -- who changed which definition, and when -- becomes automatic instead of
 * depending on someone remembering.
 *
 * <p>Failures here never fail the save: the catalog is already on disk and correct. A commit
 * that did not happen is reported and can be made by hand.
 */
final class GitCommit {

    private static final int TIMEOUT_SECONDS = 20;

    private final Path workingDir;

    GitCommit(Path workingDir) {
        this.workingDir = workingDir;
    }

    /** Stage and commit one file. Returns a short note for the UI, or null when nothing happened. */
    String commit(Path file, String summary) {
        try {
            var add = run(List.of("git", "add", "--", file.toAbsolutePath().toString()));
            if (add != 0) {
                return "git add failed (exit %d); the file is saved but not committed".formatted(add);
            }

            // `git commit` exits non-zero when there is nothing staged, which is normal if the
            // save produced identical bytes. That is not a failure worth reporting as one.
            var commit = run(List.of("git", "commit", "--quiet",
                    "-m", "genrelab: " + summary,
                    "--", file.toAbsolutePath().toString()));
            return commit == 0 ? null : "nothing to commit";
        } catch (IOException notInstalled) {
            return "git is not available; the file is saved but not committed";
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return "git was interrupted; the file is saved but not committed";
        }
    }

    private int run(List<String> command) throws IOException, InterruptedException {
        var process = new ProcessBuilder(command)
                .directory(workingDir.toFile())
                .redirectErrorStream(true)
                .start();
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            return -1;
        }
        return process.exitValue();
    }
}
