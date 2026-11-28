package org.genrelab.model;

import java.util.List;

/**
 * A domain definition: the vocabulary a catalog is written in.
 *
 * <p>Every type referenced here was a hard-coded Groovy {@code enum} in GenreLab 1.x
 * ({@code DataEntity}, {@code DataNode.Type}, {@code DataEdge}, {@code Tag},
 * {@code DataNode.TransferMode}, {@code Documentation.DocType}). Promoting them to data is
 * what lets the tool describe a domain other than the one it was written for, without a
 * recompile -- which was always the premise of the project.
 */
public record Domain(
        String id,
        int schemaVersion,
        Localized label,
        /** Every label in the domain and the catalog is expected to cover these (rule D5). */
        List<String> languages,
        String defaultLanguage,
        /**
         * The system this catalog documents, as a {@code SystemDef.id}. Transfer direction is
         * meaningful only relative to it: {@code IN} means into this system, {@code OUT} means
         * out of it. 1.x hardcoded the string "LIMS" inside {@code DataNodeGenerator}, which is
         * why the tool could only ever document one system.
         */
        String centralSystem,
        List<EntityDef> entities,
        List<TransferModeDef> transferModes,
        List<EdgeTypeDef> edgeTypes,
        List<SystemDef> systems,
        List<TagDef> tags,
        List<DocTypeDef> docTypes) {

    /** Bumped only on a breaking change to this shape; the loader refuses anything else. */
    public static final int CURRENT_SCHEMA_VERSION = 1;

    public Domain {
        label = label == null ? new Localized(null) : label;
        languages = Records.list(languages);
        entities = Records.list(entities);
        transferModes = Records.list(transferModes);
        edgeTypes = Records.list(edgeTypes);
        systems = Records.list(systems);
        tags = Records.list(tags);
        docTypes = Records.list(docTypes);
    }

    /** A thing attributes can describe -- {@code PATIENT}, {@code MASTER_SAMPLE}, {@code TUMOR}. */
    public record EntityDef(String id, Localized label, List<String> parents, Localized description) {
        public EntityDef {
            label = label == null ? new Localized(null) : label;
            // A list, not a single value, because 1.x's DataEntity.parentReference was already a
            // List even though no instance used more than one. An entity with no parents is a
            // root and gets its own top-level diagram.
            parents = Records.list(parents);
        }
    }

    /**
     * {@code IN}, {@code OUT}, {@code MANUAL_IN} -- a channel through which an attribute moves.
     *
     * <p>{@code origin} marks a mode that says how a value comes into existence rather than how
     * it moves: typed in by hand, computed in place. A flow in such a mode names the system the
     * value originates <em>in</em>, which may be the documented system or any other -- a value
     * typed into the KIS and then sent on is {@code {MANUAL_IN, KIS}} plus {@code {IN, KIS}}.
     * A transfer mode ({@code origin} false, the default) names the system the value moves
     * between the documented system and. Without the flag, a manual-entry flow on the KIS could
     * as well have meant "copied by hand from the KIS into the LIMS", and nothing could draw it.
     */
    public record TransferModeDef(String id, Localized label, Direction direction, boolean origin) {
        public TransferModeDef {
            label = label == null ? new Localized(null) : label;
        }

        /** A transfer mode: the default, and what every 1.x mode migrates as. */
        public TransferModeDef(String id, Localized label, Direction direction) {
            this(id, label, direction, false);
        }
    }

    /** How a transfer is realised -- {@code via DIZ}, {@code custom interface}. */
    public record EdgeTypeDef(String id, Localized label, Localized description) {
        public EdgeTypeDef {
            label = label == null ? new Localized(null) : label;
        }
    }

    /** A system an attribute can come from or go to -- {@code KIS}, {@code LIQUID_LIMS}. */
    public record SystemDef(
            String id,
            Localized label,
            /** Used consistently for this system across every diagram and legend. */
            String color,
            /**
             * The edge type assumed for a flow to or from this system when the flow does not
             * state one, keyed by transfer mode id. Replaces 1.x's {@code defaultFrom} /
             * {@code defaultTo} / {@code defaultManualIn} / {@code defaultIfGenerated}
             * constructor overloads, which could not express a default for a transfer mode
             * added later.
             */
            java.util.Map<String, String> defaultEdges,
            Localized description) {
        public SystemDef {
            label = label == null ? new Localized(null) : label;
            defaultEdges = Records.map(defaultEdges);
        }
    }

    /** A cross-cutting marker used to filter the catalog -- {@code LIQUID}, {@code MIN_LIMS}. */
    public record TagDef(
            String id,
            Localized label,
            /**
             * A literal emoji or short glyph, e.g. "🧪". Stored as the character, not
             * as PlantUML's {@code <:test_tube:>} markup, so the web UI can render it directly
             * and the PlantUML exporter translates on the way out. 1.x stored the markup and so
             * could only ever target PlantUML.
             */
            String icon,
            Localized description) {
        public TagDef {
            label = label == null ? new Localized(null) : label;
        }
    }

    /** A kind of prose attached to an attribute -- short description, description, note. */
    public record DocTypeDef(String id, Localized label, String icon, int order) {
        public DocTypeDef {
            label = label == null ? new Localized(null) : label;
        }
    }
}
