import { execFile } from "node:child_process";
import { mkdtemp, rm, writeFile, copyFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { fileURLToPath } from "node:url";
import { promisify } from "node:util";
import { afterAll, beforeAll, describe, expect, it } from "vitest";

const run = promisify(execFile);
const CLI = fileURLToPath(new URL("../src/cli.ts", import.meta.url));
const EXAMPLE = fileURLToPath(new URL("../../../data/example", import.meta.url));

/** Run the CLI and resolve with its exit code and streams, never throwing on failure. */
async function cli(...args: string[]): Promise<{ code: number; stdout: string; stderr: string }> {
  try {
    const { stdout, stderr } = await run("npx", ["tsx", CLI, ...args]);
    return { code: 0, stdout, stderr };
  } catch (error) {
    const e = error as { code?: number; stdout?: string; stderr?: string };
    return { code: e.code ?? -1, stdout: e.stdout ?? "", stderr: e.stderr ?? "" };
  }
}

/**
 * The exit codes are a contract: CI gates on them, and an agent uses them to tell "I broke
 * the data" from "I typed the command wrong". Asserting them here stops a refactor of the
 * error handling from quietly turning every failure into the same code.
 */
describe("cli exit codes", () => {
  let broken: string;

  beforeAll(async () => {
    broken = await mkdtemp(join(tmpdir(), "genrelab-cli-"));
    await copyFile(join(EXAMPLE, "biobank.domain.yaml"), join(broken, "biobank.domain.yaml"));
    await writeFile(
      join(broken, "biobank.catalog.json"),
      JSON.stringify({
        domain: "BIOBANK",
        schemaVersion: 1,
        items: [{ id: "A", label: { de: "a", en: "a" }, entities: ["GHOST"] }],
      }),
    );
  }, 30_000);

  afterAll(async () => {
    await rm(broken, { recursive: true, force: true });
  });

  it("exits 0 and says so on valid data", async () => {
    const { code, stdout } = await cli("validate", EXAMPLE);
    expect(code).toBe(0);
    expect(stdout).toContain("valid");
  }, 30_000);

  it("exits 1 and names the rule on a rule violation", async () => {
    const { code, stderr } = await cli("validate", broken);
    expect(code).toBe(1);
    expect(stderr).toContain("[C2]");
    expect(stderr).toContain("must resolve");
  }, 30_000);

  it("exits 1 on a data directory that does not exist", async () => {
    const { code } = await cli("validate", join(broken, "nope"));
    expect(code).toBe(1);
  }, 30_000);

  it("exits 2 on an unknown command", async () => {
    const { code } = await cli("frobnicate");
    expect(code).toBe(2);
  }, 30_000);

  it("exits 2 when validate is given no directory", async () => {
    const { code } = await cli("validate");
    expect(code).toBe(2);
  }, 30_000);
});
