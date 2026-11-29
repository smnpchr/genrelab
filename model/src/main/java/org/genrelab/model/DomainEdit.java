package org.genrelab.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Pure edits to a domain definition: a domain in, a changed domain out. Nothing is validated
 * or written here; the caller validates the result against the catalog and persists it, the
 * way {@link CatalogEdit} works for the catalog.
 *
 * <p>An edit keeps a definition where it was. The order of each list is meaningful -- it is the
 * order the sidebar, the diagrams and the legend show -- so replacing a system must not move
 * it to the end, and a new one is added last.
 *
 * <p>Ids are not changed here. The catalog refers to definitions by id, so renaming a system
 * would mean rewriting every flow that names it. {@code upsert} replaces the definition with
 * the id it already has; {@code add} appends, so creating one with an id already in use
 * leaves a duplicate for rule D1 to refuse.
 */
public final class DomainEdit {

    /** The kinds of definition a domain holds, named as the file names their lists. */
    public enum Kind {
        ENTITIES("entities"),
        TRANSFER_MODES("transferModes"),
        EDGE_TYPES("edgeTypes"),
        SYSTEMS("systems"),
        TAGS("tags"),
        DOC_TYPES("docTypes");

        private final String key;

        Kind(String key) {
            this.key = key;
        }

        /** The name in the file and in URLs: {@code systems}, {@code docTypes}. */
        public String key() {
            return key;
        }

        /** The kind a URL or file key names, or null. */
        public static Kind of(String key) {
            for (var kind : values()) {
                if (kind.key.equals(key) || kind.name().equals(key.toUpperCase(Locale.ROOT))) {
                    return kind;
                }
            }
            return null;
        }
    }

    public static Domain upsert(Domain domain, Domain.EntityDef def) {
        return entities(domain, replace(domain.entities(), def, Domain.EntityDef::id));
    }

    public static Domain upsert(Domain domain, Domain.TransferModeDef def) {
        return transferModes(domain, replace(domain.transferModes(), def, Domain.TransferModeDef::id));
    }

    public static Domain upsert(Domain domain, Domain.EdgeTypeDef def) {
        return edgeTypes(domain, replace(domain.edgeTypes(), def, Domain.EdgeTypeDef::id));
    }

    public static Domain upsert(Domain domain, Domain.SystemDef def) {
        return systems(domain, replace(domain.systems(), def, Domain.SystemDef::id));
    }

    public static Domain upsert(Domain domain, Domain.TagDef def) {
        return tags(domain, replace(domain.tags(), def, Domain.TagDef::id));
    }

    public static Domain upsert(Domain domain, Domain.DocTypeDef def) {
        return docTypes(domain, replace(domain.docTypes(), def, Domain.DocTypeDef::id));
    }

    /*
     * Adding appends, without looking for the id: a new definition whose id is taken is then a
     * duplicate that rule D1 refuses when the result is validated, instead of an upsert that
     * replaces a definition the person creating never saw.
     */

    public static Domain add(Domain domain, Domain.EntityDef def) {
        return entities(domain, append(domain.entities(), def));
    }

    public static Domain add(Domain domain, Domain.TransferModeDef def) {
        return transferModes(domain, append(domain.transferModes(), def));
    }

    public static Domain add(Domain domain, Domain.EdgeTypeDef def) {
        return edgeTypes(domain, append(domain.edgeTypes(), def));
    }

    public static Domain add(Domain domain, Domain.SystemDef def) {
        return systems(domain, append(domain.systems(), def));
    }

    public static Domain add(Domain domain, Domain.TagDef def) {
        return tags(domain, append(domain.tags(), def));
    }

    public static Domain add(Domain domain, Domain.DocTypeDef def) {
        return docTypes(domain, append(domain.docTypes(), def));
    }

    /**
     * Remove a definition. What still refers to it -- an attribute tagged with it, a flow
     * through it, a child entity -- is not touched: validating the result reports it, and the
     * edit is refused with those references named, rather than half of them silently removed.
     */
    public static Domain delete(Domain domain, Kind kind, String id) {
        return switch (kind) {
            case ENTITIES -> entities(domain, without(domain.entities(), id, Domain.EntityDef::id));
            case TRANSFER_MODES -> transferModes(domain, without(domain.transferModes(), id, Domain.TransferModeDef::id));
            case EDGE_TYPES -> edgeTypes(domain, without(domain.edgeTypes(), id, Domain.EdgeTypeDef::id));
            case SYSTEMS -> systems(domain, without(domain.systems(), id, Domain.SystemDef::id));
            case TAGS -> tags(domain, without(domain.tags(), id, Domain.TagDef::id));
            case DOC_TYPES -> docTypes(domain, without(domain.docTypes(), id, Domain.DocTypeDef::id));
        };
    }

    /** Whether a definition of this kind has this id. */
    public static boolean has(Domain domain, Kind kind, String id) {
        var list = switch (kind) {
            case ENTITIES -> domain.entities().stream().map(Domain.EntityDef::id).toList();
            case TRANSFER_MODES -> domain.transferModes().stream().map(Domain.TransferModeDef::id).toList();
            case EDGE_TYPES -> domain.edgeTypes().stream().map(Domain.EdgeTypeDef::id).toList();
            case SYSTEMS -> domain.systems().stream().map(Domain.SystemDef::id).toList();
            case TAGS -> domain.tags().stream().map(Domain.TagDef::id).toList();
            case DOC_TYPES -> domain.docTypes().stream().map(Domain.DocTypeDef::id).toList();
        };
        return list.contains(id);
    }

    /** The domain's own fields: everything but the six lists. */
    public static Domain withHeader(Domain domain, Localized label, String note, List<String> languages,
            String defaultLanguage, String centralSystem) {
        return new Domain(domain.id(), domain.schemaVersion(), label, note, languages, defaultLanguage,
                centralSystem, domain.entities(), domain.transferModes(), domain.edgeTypes(), domain.systems(),
                domain.tags(), domain.docTypes());
    }

    private static <T> List<T> replace(List<T> list, T def, Function<T, String> idOf) {
        var out = new ArrayList<T>(list);
        var id = idOf.apply(def);
        for (var i = 0; i < out.size(); i++) {
            if (idOf.apply(out.get(i)).equals(id)) {
                out.set(i, def);
                return List.copyOf(out);
            }
        }
        out.add(def);
        return List.copyOf(out);
    }

    private static <T> List<T> append(List<T> list, T def) {
        var out = new ArrayList<T>(list);
        out.add(def);
        return List.copyOf(out);
    }

    private static <T> List<T> without(List<T> list, String id, Function<T, String> idOf) {
        return list.stream().filter(def -> !idOf.apply(def).equals(id)).toList();
    }

    private static Domain entities(Domain d, List<Domain.EntityDef> v) {
        return new Domain(d.id(), d.schemaVersion(), d.label(), d.note(), d.languages(), d.defaultLanguage(),
                d.centralSystem(), v, d.transferModes(), d.edgeTypes(), d.systems(), d.tags(), d.docTypes());
    }

    private static Domain transferModes(Domain d, List<Domain.TransferModeDef> v) {
        return new Domain(d.id(), d.schemaVersion(), d.label(), d.note(), d.languages(), d.defaultLanguage(),
                d.centralSystem(), d.entities(), v, d.edgeTypes(), d.systems(), d.tags(), d.docTypes());
    }

    private static Domain edgeTypes(Domain d, List<Domain.EdgeTypeDef> v) {
        return new Domain(d.id(), d.schemaVersion(), d.label(), d.note(), d.languages(), d.defaultLanguage(),
                d.centralSystem(), d.entities(), d.transferModes(), v, d.systems(), d.tags(), d.docTypes());
    }

    private static Domain systems(Domain d, List<Domain.SystemDef> v) {
        return new Domain(d.id(), d.schemaVersion(), d.label(), d.note(), d.languages(), d.defaultLanguage(),
                d.centralSystem(), d.entities(), d.transferModes(), d.edgeTypes(), v, d.tags(), d.docTypes());
    }

    private static Domain tags(Domain d, List<Domain.TagDef> v) {
        return new Domain(d.id(), d.schemaVersion(), d.label(), d.note(), d.languages(), d.defaultLanguage(),
                d.centralSystem(), d.entities(), d.transferModes(), d.edgeTypes(), d.systems(), v, d.docTypes());
    }

    private static Domain docTypes(Domain d, List<Domain.DocTypeDef> v) {
        return new Domain(d.id(), d.schemaVersion(), d.label(), d.note(), d.languages(), d.defaultLanguage(),
                d.centralSystem(), d.entities(), d.transferModes(), d.edgeTypes(), d.systems(), d.tags(), v);
    }

    private DomainEdit() {}
}
