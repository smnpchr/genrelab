import { describe, expect, it } from "vitest";
import { Domain } from "../src/domain.js";
import { indexDomain, validateDomain } from "../src/validate.js";
import { errorCodes, validDomain } from "./fixtures.js";

describe("domain schema", () => {
  it("accepts a well-formed domain", () => {
    expect(Domain.safeParse(validDomain()).success).toBe(true);
  });

  it("rejects unknown keys, so a typo cannot be silently ignored", () => {
    const parsed = Domain.safeParse({ ...validDomain(), entites: [] });
    expect(parsed.success).toBe(false);
  });

  it("rejects a concept id that is not UPPER_SNAKE_CASE", () => {
    const domain = validDomain();
    domain.entities[0]!.id = "lowerCase";
    expect(Domain.safeParse(domain).success).toBe(false);
  });

  it("rejects a colour that is not 6-digit hex", () => {
    const domain = validDomain();
    domain.systems[0]!.color = "MistyRose";
    expect(Domain.safeParse(domain).success).toBe(false);
  });

  it("defaults parents, tags and defaultEdges so they are never undefined downstream", () => {
    const parsed = Domain.parse({
      id: "D",
      schemaVersion: 1,
      label: { de: "d", en: "d" },
      languages: ["de", "en"],
      defaultLanguage: "de",
      entities: [{ id: "E", label: { de: "e", en: "e" } }],
      transferModes: [{ id: "IN", label: { de: "i", en: "i" }, direction: "in" }],
      edgeTypes: [{ id: "W", label: { de: "w", en: "w" } }],
      systems: [{ id: "S", label: { de: "s", en: "s" }, color: "#000000" }],
      docTypes: [{ id: "N", label: { de: "n", en: "n" } }],
    });
    expect(parsed.entities[0]!.parents).toEqual([]);
    expect(parsed.systems[0]!.defaultEdges).toEqual({});
    expect(parsed.tags).toEqual([]);
    expect(parsed.docTypes[0]!.order).toBe(0);
  });
});

describe("domain invariants", () => {
  it("passes a valid domain", () => {
    expect(validateDomain(validDomain()).errors).toEqual([]);
  });

  it("D1: reports a duplicate id within one kind", () => {
    const domain = validDomain();
    domain.entities.push({ id: "ROOT", label: { de: "x", en: "x" }, parents: [] });
    expect(errorCodes(validateDomain(domain))).toContain("D1");
  });

  it("D1: allows the same id across different kinds", () => {
    const domain = validDomain();
    // MANUAL_IN is legitimately both a transfer mode and an edge type in the biobank domain.
    domain.transferModes.push({ id: "SHARED", label: { de: "s", en: "s" }, direction: "in" });
    domain.edgeTypes.push({ id: "SHARED", label: { de: "s", en: "s" } });
    expect(errorCodes(validateDomain(domain))).not.toContain("D1");
  });

  it("D2: reports an unresolved parent", () => {
    const domain = validDomain();
    domain.entities[1]!.parents = ["GHOST"];
    expect(errorCodes(validateDomain(domain))).toContain("D2");
  });

  it("D3: reports a cycle in the entity hierarchy", () => {
    const domain = validDomain();
    domain.entities[0]!.parents = ["CHILD"]; // ROOT -> CHILD -> ROOT
    expect(errorCodes(validateDomain(domain))).toContain("D3");
  });

  it("D3: tolerates an entity with two parents (a DAG, not a tree)", () => {
    const domain = validDomain();
    domain.entities.push({ id: "SECOND", label: { de: "z", en: "z" }, parents: [] });
    domain.entities[1]!.parents = ["ROOT", "SECOND"];
    expect(errorCodes(validateDomain(domain))).not.toContain("D3");
  });

  it("D4: reports a default edge naming an unknown mode or edge type", () => {
    const domain = validDomain();
    domain.systems[0]!.defaultEdges = { GHOST_MODE: "WIRE", IN: "GHOST_EDGE" };
    const result = validateDomain(domain);
    expect(errorCodes(result)).toContain("D4");
    expect(result.errors.filter((e) => e.code === "D4")).toHaveLength(2);
  });

  it("D5: reports a label missing a declared language", () => {
    const domain = validDomain();
    domain.entities[0]!.label = { de: "nur deutsch" };
    expect(errorCodes(validateDomain(domain))).toContain("D5");
  });

  it("D5: treats an empty-string label as missing", () => {
    const domain = validDomain();
    domain.edgeTypes[1]!.label = { de: "keine", en: "" };
    expect(errorCodes(validateDomain(domain))).toContain("D5");
  });

  it("D6: reports a defaultLanguage that is not declared", () => {
    const domain = validDomain();
    domain.defaultLanguage = "fr";
    expect(errorCodes(validateDomain(domain))).toContain("D6");
  });
});

describe("indexDomain", () => {
  it("indexes by id and derives children and roots", () => {
    const index = indexDomain(validDomain());
    expect(index.entities.get("CHILD")?.label["en"]).toBe("Child");
    expect(index.children.get("ROOT")).toEqual(["CHILD"]);
    expect(index.roots).toEqual(["ROOT"]);
  });
});
