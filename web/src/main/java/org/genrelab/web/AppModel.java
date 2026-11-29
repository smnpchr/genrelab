package org.genrelab.web;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import org.genrelab.model.Catalog;
import org.genrelab.model.DataDirectory;
import org.genrelab.model.Domain;
import org.genrelab.model.DomainIndex;
import org.genrelab.model.Localized;
import org.genrelab.model.ValidationResult;
import org.genrelab.model.Validator;

/**
 * The loaded data directory, plus the lookups every page needs.
 *
 * <p>Held in memory and reloaded when the files change rather than read per request: a
 * catalog is kilobytes, read far more often than written, and keeping one immutable
 * snapshot means no page ever sees a half-written file. {@link #stamp()} is how the server
 * tells that the files changed. 1.x reloaded on a singleton and deleted its whole SVG cache on every
 * write; neither is necessary at this size.
 */
public final class AppModel {

    private final Domain domain;
    private final Catalog catalog;
    private final DomainIndex index;
    private final ValidationResult validation;
    private final Path dataDir;
    private final Path catalogFile;
    private final Path domainFile;
    private final String revision;
    private final String domainRevision;
    private final DataStamp stamp;

    private AppModel(Domain domain, Catalog catalog, Path dataDir, Path catalogFile, Path domainFile,
            DataStamp stamp) {
        this.domain = domain;
        this.catalog = catalog;
        this.index = DomainIndex.of(domain);
        this.validation = Validator.validate(domain, catalog);
        this.dataDir = dataDir;
        this.catalogFile = catalogFile;
        this.domainFile = domainFile;
        this.revision = org.genrelab.model.CatalogStore.revision(catalogFile);
        this.domainRevision = org.genrelab.model.CatalogStore.revision(domainFile);
        this.stamp = stamp;
    }

    public static AppModel load(Path dataDir) {
        // Stamped before reading: a change that lands while the files are read then shows up
        // as a difference at the next check, rather than being stamped as already loaded.
        var stamp = DataStamp.of(dataDir);
        var loaded = DataDirectory.load(dataDir);
        return new AppModel(loaded.domain(), loaded.catalog(), dataDir, loaded.catalogFile(), loaded.domainFile(),
                stamp);
    }

    /** The data directory as it was when this snapshot was read. */
    DataStamp stamp() {
        return stamp;
    }

    /** Re-read from disk, returning a fresh snapshot; the old one stays valid for in-flight work. */
    public AppModel reload() {
        return load(dataDir);
    }

    public Domain domain() {
        return domain;
    }

    public Catalog catalog() {
        return catalog;
    }

    public DomainIndex index() {
        return index;
    }

    /**
     * Findings for the loaded data. Surfaced in the UI rather than only on the command line:
     * if a catalog has problems, the person reading it should see that it does.
     */
    public ValidationResult validation() {
        return validation;
    }

    public Path dataDir() {
        return dataDir;
    }

    public Path catalogFile() {
        return catalogFile;
    }

    /**
     * Fingerprint of the catalog file as loaded. A write carries this back so it can refuse to
     * clobber a file someone changed in the meantime -- in an editor, or with a `git pull`.
     */
    public String revision() {
        return revision;
    }

    public Path domainFile() {
        return domainFile;
    }

    /** A fingerprint of the domain file as loaded, for a revision-checked domain write. */
    public String domainRevision() {
        return domainRevision;
    }

    /**
     * Both files' revisions as one value: what a form carries. A catalog edit is validated
     * against the domain and a domain edit against the catalog, so a page goes stale when
     * either file changes, not only the one it writes.
     */
    public String dataRevision() {
        return revision + "." + domainRevision;
    }

    /** A language the request may ask for, falling back to the domain's default. */
    public String resolveLang(String requested) {
        return requested != null && domain.languages().contains(requested)
                ? requested
                : domain.defaultLanguage();
    }

    /** Localise, falling back through the domain's other languages, then to the id. */
    public String text(Localized label, String lang, String fallbackId) {
        var resolved = label == null ? null : label.getOrFallback(lang, domain.languages());
        return resolved != null ? resolved : fallbackId;
    }

    public Ref entity(String id, String lang) {
        var def = index.entities().get(id);
        return Ref.of(id, def == null ? id : text(def.label(), lang, id));
    }

    public Ref system(String id, String lang) {
        var def = index.systems().get(id);
        if (def == null) {
            return Ref.of(id, id);
        }
        return Ref.of(id, text(def.label(), lang, id)).withColor(def.color());
    }

    public Ref tag(String id, String lang) {
        var def = index.tags().get(id);
        if (def == null) {
            return Ref.of(id, id);
        }
        return Ref.of(id, text(def.label(), lang, id)).withIcon(def.icon());
    }

    public Ref transferMode(String id, String lang) {
        var def = index.transferModes().get(id);
        return Ref.of(id, def == null ? id : text(def.label(), lang, id));
    }

    public Ref edgeType(String id, String lang) {
        if (id == null) {
            return null;
        }
        var def = index.edgeTypes().get(id);
        return Ref.of(id, def == null ? id : text(def.label(), lang, id));
    }

    public Ref docType(String id, String lang) {
        var def = index.docTypes().get(id);
        if (def == null) {
            return Ref.of(id, id);
        }
        return Ref.of(id, text(def.label(), lang, id)).withIcon(def.icon());
    }

    /** Documentation types in their declared display order. */
    public List<Domain.DocTypeDef> docTypesInOrder() {
        return domain.docTypes().stream()
                .sorted(java.util.Comparator.comparingInt(Domain.DocTypeDef::order)
                        .thenComparing(Domain.DocTypeDef::id))
                .toList();
    }

    public Catalog.Item item(String id) {
        return catalog.items().stream().filter(i -> i.id().equals(id)).findFirst().orElse(null);
    }

    /** Items sorted for display: by localised label, then id, so order never depends on file order. */
    public List<Catalog.Item> sorted(List<Catalog.Item> items, String lang) {
        return items.stream()
                .sorted(java.util.Comparator
                        .comparing((Catalog.Item i) -> text(i.label(), lang, i.id()).toLowerCase(Locale.ROOT))
                        .thenComparing(Catalog.Item::id))
                .toList();
    }
}
