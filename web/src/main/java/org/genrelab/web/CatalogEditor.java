package org.genrelab.web;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import org.genrelab.model.Catalog;
import org.genrelab.model.CatalogStore;
import org.genrelab.model.Domain;
import org.genrelab.model.DomainStore;
import org.genrelab.model.Finding;
import org.genrelab.model.Validator;

/**
 * The only path by which anything is written: the catalog, and the domain.
 *
 * <p>Every edit goes: apply to an in-memory copy, validate the <em>result</em>, and persist
 * only if it has no errors. So the files on disk are always loadable and always satisfy
 * every rule -- there is no way to save a file that the validator would reject, and therefore
 * no way for the tool to produce data it cannot itself read back. A domain edit is validated
 * together with the catalog, because removing a tag or a system can break attributes that use
 * it; the refusal then names them.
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

        /**
         * Refused for a reason the person can act on, named by a {@link Messages} key -- a
         * domain file that still has comments a write would drop. Nothing was written.
         */
        record Refused(String messageKey, String detail) implements Outcome {}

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
                    && !expectedRevision.equals(current.dataRevision())) {
                return new Outcome.Conflict("the catalog changed since this page was loaded");
            }
            var changed = changedOnDisk(current);
            if (changed != null) {
                return new Outcome.Conflict(changed);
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

    /**
     * A domain edit: the same steps as a catalog edit, under the same lock, validated against
     * the catalog as it stands, and written with {@link DomainStore}.
     */
    Outcome applyDomain(String summary, String expectedRevision, UnaryOperator<Domain> edit) {
        if (!writable) {
            return new Outcome.ReadOnly();
        }

        synchronized (writeLock) {
            var current = model.get();
            if (expectedRevision != null && !expectedRevision.isBlank()
                    && !expectedRevision.equals(current.dataRevision())) {
                return new Outcome.Conflict("the data changed since this page was loaded");
            }
            var changed = changedOnDisk(current);
            if (changed != null) {
                return new Outcome.Conflict(changed);
            }

            // A domain written before notes existed may keep its reasoning in comments, and any
            // write drops them. Say so rather than lose them; the maintainer moves them into
            // notes (or runs `format --force`) once.
            if (!isJson(current.domainFile())) {
                List<String> comments;
                try {
                    comments = DomainStore.comments(Files.readString(current.domainFile()));
                } catch (IOException cause) {
                    return new Outcome.Conflict("cannot read " + current.domainFile() + ": " + cause.getMessage());
                }
                if (!comments.isEmpty()) {
                    return new Outcome.Refused("domainHasComments", String.join("\n", comments));
                }
            }

            var proposed = edit.apply(current.domain());
            var validation = Validator.validate(proposed, current.catalog());
            if (!validation.isValid()) {
                return new Outcome.Invalid(validation.errors());
            }

            try {
                DomainStore.write(current.domainFile(), proposed, current.domainRevision());
            } catch (CatalogStore.StaleWriteException conflict) {
                return new Outcome.Conflict(conflict.getMessage());
            } catch (DomainStore.UnwritableException unwritable) {
                return new Outcome.Refused("domainUnwritable", unwritable.getMessage());
            }

            var reloaded = current.reload();
            model.set(reloaded);

            var note = git == null ? null : git.commit(reloaded.domainFile(), summary);
            return new Outcome.Saved(reloaded, note);
        }
    }

    /**
     * Which file changed on disk since the snapshot was read, or null. Both are checked for
     * either kind of edit: a catalog edit is validated against the domain and a domain edit
     * against the catalog, so validating against a snapshot one of them has moved on from
     * could pass an edit the files on disk would fail. The server reloads changed files only
     * every couple of seconds; this closes the gap.
     */
    private static String changedOnDisk(AppModel current) {
        if (!java.util.Objects.equals(CatalogStore.revision(current.catalogFile()), current.revision())) {
            return current.catalogFile() + " changed since it was loaded";
        }
        if (!java.util.Objects.equals(CatalogStore.revision(current.domainFile()), current.domainRevision())) {
            return current.domainFile() + " changed since it was loaded";
        }
        return null;
    }

    private static boolean isJson(Path file) {
        return file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".json");
    }
}
