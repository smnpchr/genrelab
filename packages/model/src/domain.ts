import { z } from "zod";
import { ConceptId, HexColor, LangCode, Localized } from "./common.js";

/**
 * A domain definition: the vocabulary a catalog is written in.
 *
 * Everything in this file was a hard-coded Groovy `enum` in GenreLab 1.x
 * (`DataEntity`, `DataNode.Type`, `DataEdge`, `Tag`, `DataNode.TransferMode`,
 * `Documentation.DocType`). Promoting it to data is what makes the tool usable for a
 * domain other than the one it was written for, without a recompile.
 */

/** A thing attributes can describe -- `PATIENT`, `MASTER_SAMPLE`, `TUMOR`. */
export const EntityDef = z
  .object({
    id: ConceptId,
    label: Localized,
    /**
     * Entities this one hangs off. An entity with no parents is a *root* and gets its own
     * top-level diagram; children are drawn nested inside their parent's diagram.
     * A list, not a single value, because the 1.x model already allowed several
     * (`DataEntity.parentReference` was a `List`) even though no instance used more than one.
     */
    parents: z.array(ConceptId).default([]),
    description: Localized.optional(),
  })
  .strict();
export type EntityDef = z.infer<typeof EntityDef>;

/**
 * Which way data moves, from the documented system's point of view. Used by renderers to
 * decide arrow direction, so it is a closed set of three rather than free text.
 */
export const Direction = z.enum(["in", "out", "none"]);
export type Direction = z.infer<typeof Direction>;

/** `IN`, `OUT`, `MANUAL_IN`, `IF_GENERATED` -- a channel through which an attribute moves. */
export const TransferModeDef = z
  .object({
    id: ConceptId,
    label: Localized,
    direction: Direction,
  })
  .strict();
export type TransferModeDef = z.infer<typeof TransferModeDef>;

/** How a transfer is technically realised -- `via DIZ`, `custom interface`, `manual input`. */
export const EdgeTypeDef = z
  .object({
    id: ConceptId,
    label: Localized,
    description: Localized.optional(),
  })
  .strict();
export type EdgeTypeDef = z.infer<typeof EdgeTypeDef>;

/** A system an attribute can come from or go to -- `KIS`, `LIQUID_LIMS`, `NUM`. */
export const SystemDef = z
  .object({
    id: ConceptId,
    label: Localized,
    /** Used consistently for this system across every diagram and legend. */
    color: HexColor,
    /**
     * The edge type assumed for a flow to/from this system when the flow does not state one,
     * keyed by transfer mode id. Replaces 1.x's `defaultFrom` / `defaultTo` /
     * `defaultManualIn` / `defaultIfGenerated` constructor soup, which could not express
     * a default for a transfer mode added later.
     */
    defaultEdges: z.record(ConceptId, ConceptId).default({}),
    description: Localized.optional(),
  })
  .strict();
export type SystemDef = z.infer<typeof SystemDef>;

/** A cross-cutting marker used to filter the catalog -- `LIQUID`, `TISSUE`, `MIN_LIMS`. */
export const TagDef = z
  .object({
    id: ConceptId,
    label: Localized,
    /**
     * A literal emoji or short glyph, e.g. "🧪". Stored as the character, not as PlantUML's
     * `<:test_tube:>` markup, so that the web UI can render it directly and the PlantUML
     * exporter can translate on the way out. (1.x stored the markup and so could only
     * ever target PlantUML.)
     */
    icon: z.string().optional(),
    description: Localized.optional(),
  })
  .strict();
export type TagDef = z.infer<typeof TagDef>;

/** A kind of prose attached to an attribute -- short description, long description, note. */
export const DocTypeDef = z
  .object({
    id: ConceptId,
    label: Localized,
    icon: z.string().optional(),
    /** Display order in the UI; lower sorts first. */
    order: z.number().int().default(0),
  })
  .strict();
export type DocTypeDef = z.infer<typeof DocTypeDef>;

export const Domain = z
  .object({
    id: ConceptId,
    /** Bumped only on a breaking change to this schema; the loader refuses anything else. */
    schemaVersion: z.literal(1),
    label: Localized,
    /** Every `label` in the domain and the catalog is expected to cover these (rule D5). */
    languages: z.array(LangCode).min(1),
    defaultLanguage: LangCode,
    entities: z.array(EntityDef).min(1),
    transferModes: z.array(TransferModeDef).min(1),
    edgeTypes: z.array(EdgeTypeDef).min(1),
    systems: z.array(SystemDef).min(1),
    tags: z.array(TagDef).default([]),
    docTypes: z.array(DocTypeDef).min(1),
  })
  .strict();
export type Domain = z.infer<typeof Domain>;
