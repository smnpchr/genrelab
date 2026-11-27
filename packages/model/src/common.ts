import { z } from "zod";

/**
 * Identifier for a *domain concept* (entity, system, tag, transfer mode, edge type, doc type).
 *
 * These are enum-like: a small, closed, hand-curated set that is cross-referenced from the
 * catalog and from diagrams. They are never shown to a user -- every concept carries a
 * `label` for that. Keeping them UPPER_SNAKE_CASE makes a reference visually distinct from
 * a label at a glance, in YAML and in diffs.
 */
export const ConceptId = z
  .string()
  .regex(
    /^[A-Z][A-Z0-9_]*$/,
    "concept ids must be UPPER_SNAKE_CASE, starting with a letter (e.g. MASTER_SAMPLE)",
  );

/**
 * Identifier for a catalog item (a documented attribute).
 *
 * Deliberately looser than {@link ConceptId}: attribute names come from the source systems
 * being documented, so they have to tolerate conventions we do not control
 * (e.g. `PATIENTID`, `patient.birthDate`, `sample-id`).
 */
export const ItemId = z
  .string()
  .regex(
    /^[A-Za-z][A-Za-z0-9_.-]*$/,
    "item ids must start with a letter and contain only letters, digits, '_', '.' or '-'",
  );

/** An IETF-style language code, e.g. `de`, `en`, `de-AT`. */
export const LangCode = z
  .string()
  .regex(/^[a-z]{2}(-[A-Z]{2})?$/, "language codes look like 'de' or 'de-AT'");

/**
 * Human-readable text, keyed by language code: `{ de: "Stammprobe", en: "Master sample" }`.
 *
 * Which languages are *required* is not expressible here -- it depends on the
 * `languages` declared by the domain, so it is enforced by the invariant checker
 * (see rule D5) rather than by this schema.
 */
export const Localized = z.record(LangCode, z.string());
export type Localized = z.infer<typeof Localized>;

/**
 * A CSS hex colour. Hex rather than a colour *name* because the renderers need to compute
 * contrast and hover shades from it, and because the legacy model's X11 names
 * (`MistyRose`, `MediumOrchid`) are only coincidentally shared between PlantUML and CSS.
 */
export const HexColor = z
  .string()
  .regex(/^#[0-9a-fA-F]{6}$/, "colours must be 6-digit hex, e.g. #BA55D3");

/** Pick the best available translation, falling back through the domain's language order. */
export function localize(
  value: Localized | undefined,
  lang: string,
  fallbackOrder: readonly string[] = [],
): string | undefined {
  if (!value) return undefined;
  const direct = value[lang];
  if (direct !== undefined && direct !== "") return direct;
  for (const candidate of fallbackOrder) {
    const text = value[candidate];
    if (text !== undefined && text !== "") return text;
  }
  return undefined;
}
