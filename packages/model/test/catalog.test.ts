import { describe, expect, it } from "vitest";
import { Catalog } from "../src/catalog.js";
import { validateCatalog } from "../src/validate.js";
import { errorCodes, validCatalog, validDomain, warningCodes } from "./fixtures.js";

describe("catalog schema", () => {
  it("accepts a well-formed catalog", () => {
    expect(Catalog.safeParse(validCatalog()).success).toBe(true);
  });

  it("rejects an item with no entities, which could never be displayed", () => {
    const catalog = validCatalog();
    catalog.items[0]!.entities = [];
    expect(Catalog.safeParse(catalog).success).toBe(false);
  });

  it("allows item ids the source systems impose, unlike concept ids", () => {
    for (const id of ["PATIENTID", "patient.birthDate", "sample-id", "PAT_SURNAME"]) {
      const catalog = validCatalog();
      catalog.items[0]!.id = id;
      expect(Catalog.safeParse(catalog).success, id).toBe(true);
    }
  });

  it("fills in defaults for the optional collections", () => {
    const parsed = Catalog.parse({
      domain: "TESTDOMAIN",
      schemaVersion: 1,
      items: [{ id: "A", label: { de: "a" }, entities: ["ROOT"] }],
    });
    const item = parsed.items[0]!;
    expect(item.aliases).toEqual([]);
    expect(item.tags).toEqual([]);
    expect(item.documentation).toEqual([]);
    expect(item.flows).toEqual([]);
    expect(item.meta).toEqual({});
  });
});

describe("catalog invariants", () => {
  const domain = validDomain();
  const check = (mutate: (catalog: ReturnType<typeof validCatalog>) => void) => {
    const catalog = validCatalog();
    mutate(catalog);
    return validateCatalog(catalog, domain);
  };

  it("passes a valid catalog with no warnings", () => {
    const result = validateCatalog(validCatalog(), domain);
    expect(result.errors).toEqual([]);
    expect(result.warnings).toEqual([]);
  });

  it("C1: reports a duplicate item id", () => {
    expect(
      errorCodes(
        check((c) => {
          c.items.push({ ...c.items[0]!, label: { de: "x", en: "x" } });
        }),
      ),
    ).toContain("C1");
  });

  it("C2: reports an unknown entity on an item", () => {
    expect(errorCodes(check((c) => void (c.items[0]!.entities = ["GHOST"])))).toContain("C2");
  });

  it("C3: reports an unknown tag on an item and on a doc entry", () => {
    expect(errorCodes(check((c) => void (c.items[0]!.tags = ["GHOST"])))).toContain("C3");
    expect(
      errorCodes(check((c) => void (c.items[0]!.documentation[0]!.tags = ["GHOST"]))),
    ).toContain("C3");
  });

  it("C4: reports unknown mode, system and edge references on a flow", () => {
    const result = check((c) => {
      c.items[0]!.flows = [
        { mode: "GHOST", system: "GHOST", entities: [], from: "GHOST", to: "GHOST" },
      ];
    });
    expect(errorCodes(result)).toContain("C4");
    expect(result.errors.filter((e) => e.code === "C4")).toHaveLength(4);
  });

  it("C5: reports a flow scoped to an entity the item does not declare", () => {
    // This is the real bug found in the 1.x sample data: SAMPLE_ID declared
    // MASTER_SAMPLE/ALIQUOT but scoped its flows to PATIENT, so they never rendered.
    const result = check((c) => {
      c.items[0]!.entities = ["ROOT"];
      c.items[0]!.flows = [{ mode: "IN", system: "SOURCE", entities: ["CHILD"] }];
    });
    expect(errorCodes(result)).toContain("C5");
    expect(result.errors[0]!.message).toMatch(/can never render/);
  });

  it("C5: treats an empty entity list as the wildcard, not as an error", () => {
    const result = check((c) => {
      c.items[0]!.flows = [{ mode: "IN", system: "SOURCE", entities: [] }];
    });
    expect(errorCodes(result)).not.toContain("C5");
  });

  it("C6: reports an unknown doc type", () => {
    expect(errorCodes(check((c) => void (c.items[0]!.documentation[0]!.type = "GHOST")))).toContain(
      "C6",
    );
  });

  it("C6: reports documentation in a language the domain does not declare", () => {
    expect(errorCodes(check((c) => void (c.items[0]!.documentation[0]!.lang = "fr")))).toContain(
      "C6",
    );
  });

  it("C6: reports documentation scoped to an entity the item does not declare", () => {
    const result = check((c) => {
      c.items[0]!.entities = ["ROOT"];
      c.items[0]!.documentation[0]!.entity = "CHILD";
    });
    expect(errorCodes(result)).toContain("C6");
  });

  it("C7: reports a catalog written against a different domain", () => {
    expect(errorCodes(check((c) => void (c.domain = "OTHERDOMAIN")))).toContain("C7");
  });

  it("C8: warns rather than errors on a missing translation", () => {
    const result = check((c) => void (c.items[0]!.label = { de: "nur deutsch" }));
    expect(result.errors).toEqual([]);
    expect(warningCodes(result)).toContain("C8");
  });

  it("C9: reports two flows for the same mode and system", () => {
    const result = check((c) => {
      c.items[0]!.flows = [
        { mode: "IN", system: "SOURCE", entities: [], to: "WIRE" },
        { mode: "IN", system: "SOURCE", entities: [], to: "NONE" },
      ];
    });
    expect(errorCodes(result)).toContain("C9");
  });

  it("C9: allows the same system on different modes", () => {
    const result = check((c) => {
      c.items[0]!.flows = [
        { mode: "IN", system: "SOURCE", entities: [] },
        { mode: "OUT", system: "SOURCE", entities: [] },
      ];
    });
    expect(errorCodes(result)).not.toContain("C9");
  });
});
