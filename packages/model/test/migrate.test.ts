import { describe, expect, it } from "vitest";
import { migrateLegacyCatalog } from "../src/migrate.js";
import { validateCatalog } from "../src/validate.js";
import { errorCodes, validDomain } from "./fixtures.js";

/** A legacy item in the exact shape GenreLab 1.x wrote. */
const legacyItem = {
  name: "SAMPLE_ID",
  descriptions: [
    { lang: "de", desc: "Proben-ID" },
    { lang: "en", desc: "Sample ID" },
  ],
  aliases: ["SAMPLEID"],
  entities: ["MASTER_SAMPLE", "ALIQUOT"],
  documentation: [
    {
      lang: "de",
      docItems: [
        { type: "DESC_SHORT", value: "Eindeutige Proben-ID", tags: [] },
        { type: "DESC", value: "Format: ...", reference: "MASTER_SAMPLE", tags: [] },
      ],
    },
  ],
  dataNodes: {
    IN: [
      { type: "KIS", descriptions: [], entities: [], from: "PROP_INTERFACE", to: "NONE" },
      { type: "LIQUID_LIMS", descriptions: [], entities: ["PATIENT"] },
    ],
    OUT: [{ type: "FORSCHUNGSNETZ", descriptions: [], entities: ["PATIENT"], to: "DIZ" }],
    MANUAL_IN: [],
  },
  tags: ["TISSUE", "LIQUID"],
};

describe("migrating a 1.x catalog", () => {
  const { catalog, notes } = migrateLegacyCatalog({ items: [legacyItem] }, "BIOBANK");
  const item = catalog.items[0]!;

  it("sets the target domain and schema version", () => {
    expect(catalog.domain).toBe("BIOBANK");
    expect(catalog.schemaVersion).toBe(1);
  });

  it("maps name to id and descriptions to a label map", () => {
    expect(item.id).toBe("SAMPLE_ID");
    expect(item.label).toEqual({ de: "Proben-ID", en: "Sample ID" });
  });

  it("flattens documentation to one level, keeping the language on each entry", () => {
    expect(item.documentation).toHaveLength(2);
    expect(item.documentation[0]).toMatchObject({
      lang: "de",
      type: "DESC_SHORT",
      value: "Eindeutige Proben-ID",
    });
  });

  it("renames docItem.reference to entity", () => {
    expect(item.documentation[1]!.entity).toBe("MASTER_SAMPLE");
  });

  it("flattens the dataNodes map into a list of flows carrying their mode", () => {
    expect(item.flows).toHaveLength(3);
    expect(item.flows.map((f) => `${f.mode}/${f.system}`)).toEqual([
      "IN/KIS",
      "IN/LIQUID_LIMS",
      "OUT/FORSCHUNGSNETZ",
    ]);
  });

  it("drops a transfer mode that held no nodes", () => {
    expect(item.flows.some((f) => f.mode === "MANUAL_IN")).toBe(false);
  });

  it("omits from/to when the legacy node did not set them", () => {
    const liquid = item.flows.find((f) => f.system === "LIQUID_LIMS")!;
    expect(liquid.from).toBeUndefined();
    expect(liquid.to).toBeUndefined();
    const kis = item.flows.find((f) => f.system === "KIS")!;
    expect(kis.from).toBe("PROP_INTERFACE");
    expect(kis.to).toBe("NONE");
  });

  it("migrates faithfully and reports suspect data instead of repairing it", () => {
    // The flows scoped to PATIENT are preserved exactly as 1.x stored them...
    expect(item.flows.find((f) => f.system === "LIQUID_LIMS")!.entities).toEqual(["PATIENT"]);
    // ...and surfaced as a note, so the fix is a decision the maintainer makes.
    expect(notes.filter((n) => n.includes("does not declare"))).toHaveLength(2);
  });

  it("produces data the validator then flags under C5", () => {
    const domain = validDomain();
    domain.entities.push(
      { id: "MASTER_SAMPLE", label: { de: "s", en: "s" }, parents: [] },
      { id: "ALIQUOT", label: { de: "a", en: "a" }, parents: [] },
      { id: "PATIENT", label: { de: "p", en: "p" }, parents: [] },
    );
    domain.systems.push(
      { id: "KIS", label: { de: "k", en: "k" }, color: "#ffffff", defaultEdges: {} },
      { id: "LIQUID_LIMS", label: { de: "l", en: "l" }, color: "#ffffff", defaultEdges: {} },
      { id: "FORSCHUNGSNETZ", label: { de: "f", en: "f" }, color: "#ffffff", defaultEdges: {} },
    );
    domain.edgeTypes.push(
      { id: "PROP_INTERFACE", label: { de: "p", en: "p" } },
      { id: "DIZ", label: { de: "d", en: "d" } },
    );
    domain.tags.push(
      { id: "TISSUE", label: { de: "t", en: "t" } },
      { id: "LIQUID", label: { de: "l", en: "l" } },
    );
    domain.docTypes.push(
      { id: "DESC_SHORT", label: { de: "k", en: "s" }, order: 0 },
      { id: "DESC", label: { de: "b", en: "d" }, order: 1 },
    );

    expect(errorCodes(validateCatalog(catalog, domain))).toContain("C5");
  });

  it("skips an item with no name rather than emitting a broken one", () => {
    const { catalog: result, notes: skipped } = migrateLegacyCatalog(
      { items: [{ descriptions: [] }] },
      "BIOBANK",
    );
    expect(result.items).toEqual([]);
    expect(skipped.some((n) => n.includes("no 'name'"))).toBe(true);
  });

  it("reports an empty legacy file instead of failing", () => {
    const { catalog: result, notes: empty } = migrateLegacyCatalog({ items: [] }, "BIOBANK");
    expect(result.items).toEqual([]);
    expect(empty.some((n) => n.includes("no items"))).toBe(true);
  });
});
