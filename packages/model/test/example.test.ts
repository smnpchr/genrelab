import { fileURLToPath } from "node:url";
import { describe, expect, it } from "vitest";
import { loadDataDir } from "../src/load.js";
import { validateAll } from "../src/validate.js";
import { formatFindings } from "../src/validate.js";

const EXAMPLE_DIR = fileURLToPath(new URL("../../../data/example", import.meta.url));

/**
 * The shipped example is the thing a newcomer -- or an agent -- runs first. If it does not
 * load and validate, nothing else in the repository can be trusted, so this is the one test
 * worth reading before any other.
 */
describe("the shipped example data", () => {
  it("loads and satisfies every rule", async () => {
    const { domain, catalog } = await loadDataDir(EXAMPLE_DIR);
    const result = validateAll(domain, catalog);
    expect(formatFindings(result.errors)).toBe("");
    expect(result.errors).toEqual([]);
  });

  it("still describes the biobank domain the project was written for", async () => {
    const { domain, catalog } = await loadDataDir(EXAMPLE_DIR);
    expect(domain.id).toBe("BIOBANK");
    expect(domain.languages).toEqual(["de", "en"]);
    expect(domain.entities.map((e) => e.id)).toContain("MASTER_SAMPLE");
    expect(domain.systems.map((s) => s.id)).toEqual(["LIQUID_LIMS", "FORSCHUNGSNETZ", "KIS"]);
    expect(catalog.domain).toBe(domain.id);
    expect(catalog.items.length).toBeGreaterThan(0);
  });

  it("reports a clear error for a directory with no domain file", async () => {
    await expect(loadDataDir(fileURLToPath(new URL(".", import.meta.url)))).rejects.toThrow(
      /no domain definition/,
    );
  });
});
