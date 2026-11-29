package org.genrelab.web;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogStore;
import org.genrelab.model.Finding;
import org.genrelab.model.Validator;

/**
 * The only path by which anything is written.
 *
 * <p>Every edit goes: apply to an in-memory copy, validate the <em>result</em>, and persist
 * only if it has no errors. So the catalog on disk is always loadable and always satisfies
 * every rule -- there is no way to save a file that the validator would reject, and therefore
 * no way for the tool to produce data it cannot itself read back.
 *
 * <p>Warnings do not block. A half-translated attribute is normal while curating, and a tool
 * that refuses to save one is a tool nobody uses.
 */
final class CatalogEditor {

    /** What happened. Sealed so the caller must handle every case. */
    sealed interface Outcome {
        /**
         * Written; {@code note} carries any Git message. Carries no warnings on purpose: the
         * UI never shows them -- {@code validate} and {@code ./gradlew check} report them.
         */
        record Saved(AppModel model, String note) implements Outcome {}

        /** Rejected: the result would have broken a rule. Nothing was written. */
        record Invalid(List<Finding> errors) implements Outcome {}

        /** The file changed underneath us. Nothing was written. */
        record Conflict(String message) implements Outcome {}

        /** The server is read-only. */
        record ReadOnly() implements Outcome {}
    }

    private final AtomicReference<AppModel> model;
    private final boolean writable;
    private final GitCommit git;

    /** Serialises writes. Concurrency here is one person and maybe an agent, not a crowd. */
    private final Object writeLock = new Object();

    CatalogEditor(AtomicReference<AppModel> model, boolean writable, boolean useGit) {
        this.model = model;
        this.writable = writable;
        this.git = useGit ? new GitCommit(model.get().dataDir()) : null;
    }

    boolean isWritable() {
        return writable;
    }

    Outcome apply(String summary, UnaryOperator<Catalog> edit) {
        return apply(summary, null, edit);
    }

    /**
     * @param expectedRevision the revision the form was built from, or null for none (an older
     *     client): then the snapshot in memory is what the edit is checked against
     */
    Outcome apply(String summary, String expectedRevision, UnaryOperator<Catalog> edit) {
        if (!writable) {
            return new Outcome.ReadOnly();
        }

        synchronized (writeLock) {
            var current = model.get();
            // The page was built from an older catalog than the one now loaded -- another
            // server saved, or a file was edited by hand and reloaded. Applying the edit now
            // would replace what the reader never saw.
            if (expectedRevision != null && !expectedRevision.isBlank()
                    && !expectedRevision.equals(current.revision())) {
                return new Outcome.Conflict("the catalog changed since this page was loaded");
            }
            var proposed = edit.apply(current.catalog());

            var validation = Validator.validateCatalog(proposed, current.domain());
            if (!validation.isValid()) {
                return new Outcome.Invalid(validation.errors());
            }

            try {
                CatalogStore.write(current.catalogFile(), proposed, current.revision());
            } catch (CatalogStore.StaleWriteException conflict) {
                return new Outcome.Conflict(conflict.getMessage());
            }

            // Reload from disk rather than trusting the in-memory copy, so what is served is
            // provably what was written.
            var reloaded = current.reload();
            model.set(reloaded);

            var note = git == null ? null : git.commit(reloaded.catalogFile(), summary);
            return new Outcome.Saved(reloaded, note);
        }
    }
}
