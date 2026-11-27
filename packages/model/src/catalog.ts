import { z } from "zod";
import { ConceptId, ItemId, LangCode, Localized } from "./common.js";

/**
 * An attribute catalog: the actual documented metadata, written in the vocabulary of a
 * {@link Domain}. This is the part that was always data in GenreLab 1.x -- but its shape
 * has been flattened, see the notes on each type.
 */

/**
 * One attribute moving between the documented system and one other system.
 *
 * 1.x stored these as `Map<TransferMode, List<DataNode>>` and needed
 * `DataItem.dataNodeMergeHelper` to merge duplicate entries on load. Here the mode is just
 * a field on a flat list, so filtering is a `.filter()` and merging is unnecessary.
 */
export const Flow = z
  .object({
    /** A `TransferModeDef.id`. */
    mode: ConceptId,
    /** A `SystemDef.id`. */
    system: ConceptId,
    /**
     * Which of the item's entities this flow applies to.
     *
     * An **empty list means "all of them"** -- the wildcard semantics of 1.x's
     * `DataNode.hasEntity`, kept deliberately because most flows apply to every entity the
     * attribute appears on and listing them all is noise. Rule C5 checks that a non-empty
     * list only names entities the item actually declares.
     */
    entities: z.array(ConceptId).default([]),
    /** An `EdgeTypeDef.id`; defaults to the system's `defaultEdges[mode]` when omitted. */
    from: ConceptId.optional(),
    /** An `EdgeTypeDef.id`; defaults to the system's `defaultEdges[mode]` when omitted. */
    to: ConceptId.optional(),
    note: Localized.optional(),
  })
  .strict();
export type Flow = z.infer<typeof Flow>;

/**
 * A piece of prose about an attribute.
 *
 * 1.x nested these two levels deep (`documentation: [{ lang, docItems: [{ type, value }] }]`).
 * Flattened to one level with `lang` on the entry: the same information, but a single
 * `.filter()` replaces `Documentation.fromJsonParseObject` and the nested lookups in
 * `DataItem.getShortInfo`.
 */
export const DocEntry = z
  .object({
    lang: LangCode,
    /** A `DocTypeDef.id`. */
    type: ConceptId,
    value: z.string().min(1),
    /**
     * Scopes this text to one entity, for attributes that mean something slightly different
     * per entity (1.x called this `DocItem.reference`).
     */
    entity: ConceptId.optional(),
    /** Scopes this text to a tag selection; empty means it always applies. */
    tags: z.array(ConceptId).default([]),
  })
  .strict();
export type DocEntry = z.infer<typeof DocEntry>;

/** A documented attribute. */
export const Item = z
  .object({
    id: ItemId,
    label: Localized,
    /** Other names the same attribute goes by in the systems it lives in. */
    aliases: z.array(z.string()).default([]),
    /** The `EntityDef.id`s this attribute describes. At least one, or it cannot be shown. */
    entities: z.array(ConceptId).min(1),
    tags: z.array(ConceptId).default([]),
    documentation: z.array(DocEntry).default([]),
    flows: z.array(Flow).default([]),
    /** Free-form, non-displayed bookkeeping (ticket ids, review state, provenance). */
    meta: z.record(z.string(), z.string()).default({}),
  })
  .strict();
export type Item = z.infer<typeof Item>;

export const Catalog = z
  .object({
    /** Must match the `Domain.id` this catalog is loaded against (rule C7). */
    domain: ConceptId,
    schemaVersion: z.literal(1),
    items: z.array(Item).default([]),
  })
  .strict();
export type Catalog = z.infer<typeof Catalog>;
