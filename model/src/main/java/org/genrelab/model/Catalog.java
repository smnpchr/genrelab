package org.genrelab.model;

import java.util.List;
import java.util.Map;

/**
 * An attribute catalog: the documented metadata, written in the vocabulary of a {@link Domain}.
 *
 * <p>This part was always data in GenreLab 1.x, but its shape has been flattened -- see the
 * notes on each nested type, and docs/METAMODEL.md.
 */
public record Catalog(String domain, int schemaVersion, List<Item> items) {

    public static final int CURRENT_SCHEMA_VERSION = 1;

    public Catalog {
        items = Records.list(items);
    }

    /** A documented attribute. */
    public record Item(
            String id,
            Localized label,
            /** Other names the same attribute goes by in the systems it lives in. */
            List<String> aliases,
            /** The entity ids this attribute describes. At least one, or it cannot be shown. */
            List<String> entities,
            List<String> tags,
            List<DocEntry> documentation,
            List<Flow> flows,
            /** Free-form, non-displayed bookkeeping (ticket ids, review state, provenance). */
            Map<String, String> meta) {

        public Item {
            label = label == null ? new Localized(null) : label;
            aliases = Records.list(aliases);
            entities = Records.list(entities);
            tags = Records.list(tags);
            documentation = Records.list(documentation);
            flows = Records.list(flows);
            meta = Records.map(meta);
        }
    }

    /**
     * One attribute moving between the documented system and one other system.
     *
     * <p>1.x stored these as {@code Map<TransferMode, List<DataNode>>} and needed
     * {@code DataItem.dataNodeMergeHelper} to merge duplicates on load. Here the mode is a field
     * on a flat list, so filtering is a stream and merging is unnecessary -- and two flows for
     * one mode and system is now an error (C9) rather than a silent merge that hid conflicting
     * {@code from}/{@code to} values.
     */
    public record Flow(
            String mode,
            String system,
            /**
             * Which of the item's entities this flow applies to. An <strong>empty list means all
             * of them</strong> -- the wildcard semantics of 1.x's {@code DataNode.hasEntity},
             * kept because most flows apply to every entity the attribute appears on and listing
             * them would be noise. Rule C5 checks a non-empty list only names declared entities.
             */
            List<String> entities,
            /** Edge type id; defaults to the system's {@code defaultEdges[mode]} when null. */
            String from,
            /** Edge type id; defaults to the system's {@code defaultEdges[mode]} when null. */
            String to,
            Localized note) {

        public Flow {
            entities = Records.list(entities);
        }

        /** Convenience for tests and fixtures. */
        public static Flow of(String mode, String system) {
            return new Flow(mode, system, List.of(), null, null, null);
        }
    }

    /**
     * A piece of prose about an attribute.
     *
     * <p>1.x nested these two levels deep ({@code documentation: [{lang, docItems: [...]}]}).
     * Flattened to one level with {@code lang} on the entry: the same information, but a stream
     * filter replaces {@code Documentation.fromJsonParseObject} and the nested lookups in
     * {@code DataItem.getShortInfo}.
     */
    public record DocEntry(
            String lang,
            String type,
            String value,
            /**
             * Scopes this text to one entity, for attributes that mean something slightly
             * different per entity. 1.x called this {@code DocItem.reference}.
             */
            String entity,
            /** Scopes this text to a tag selection; empty means it always applies. */
            List<String> tags) {

        public DocEntry {
            tags = Records.list(tags);
        }
    }
}
