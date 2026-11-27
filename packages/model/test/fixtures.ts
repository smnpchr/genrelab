import type { Catalog } from "../src/catalog.js";
import type { Domain } from "../src/domain.js";

/**
 * A minimal domain that satisfies every rule, for tests to break one thing at a time.
 * Keep it small: a test that has to read 200 lines of fixture to understand one assertion
 * is not a useful test.
 */
export function validDomain(): Domain {
  return {
    id: "TESTDOMAIN",
    schemaVersion: 1,
    label: { de: "Test", en: "Test" },
    languages: ["de", "en"],
    defaultLanguage: "de",
    entities: [
      { id: "ROOT", label: { de: "Wurzel", en: "Root" }, parents: [] },
      { id: "CHILD", label: { de: "Kind", en: "Child" }, parents: ["ROOT"] },
    ],
    transferModes: [
      { id: "IN", label: { de: "Eingehend", en: "Inbound" }, direction: "in" },
      { id: "OUT", label: { de: "Ausgehend", en: "Outbound" }, direction: "out" },
    ],
    edgeTypes: [
      { id: "WIRE", label: { de: "Leitung", en: "Wire" } },
      { id: "NONE", label: { de: "keine", en: "none" } },
    ],
    systems: [
      {
        id: "SOURCE",
        label: { de: "Quelle", en: "Source" },
        color: "#112233",
        defaultEdges: { IN: "WIRE", OUT: "NONE" },
      },
    ],
    tags: [{ id: "MARKED", label: { de: "Markiert", en: "Marked" } }],
    docTypes: [{ id: "NOTE", label: { de: "Hinweis", en: "Note" }, order: 0 }],
  };
}

/** A minimal catalog valid against {@link validDomain}. */
export function validCatalog(): Catalog {
  return {
    domain: "TESTDOMAIN",
    schemaVersion: 1,
    items: [
      {
        id: "ATTR_ONE",
        label: { de: "Attribut", en: "Attribute" },
        aliases: [],
        entities: ["ROOT"],
        tags: ["MARKED"],
        documentation: [{ lang: "de", type: "NOTE", value: "ein Hinweis", tags: [] }],
        flows: [{ mode: "IN", system: "SOURCE", entities: [] }],
        meta: {},
      },
    ],
  };
}

/** The rule codes reported as errors, deduplicated and sorted. */
export function errorCodes(result: { errors: readonly { code: string }[] }): string[] {
  return [...new Set(result.errors.map((e) => e.code))].sort();
}

/** The rule codes reported as warnings, deduplicated and sorted. */
export function warningCodes(result: { warnings: readonly { code: string }[] }): string[] {
  return [...new Set(result.warnings.map((w) => w.code))].sort();
}
