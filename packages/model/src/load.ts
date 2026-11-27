import { readdir, readFile } from "node:fs/promises";
import { extname, join, resolve } from "node:path";
import { parse as parseYaml } from "yaml";
import { z } from "zod";
import { Catalog } from "./catalog.js";
import { Domain } from "./domain.js";

/**
 * Loading a domain + catalog from a *data directory*.
 *
 * The data directory is deliberately a runtime input, not part of the build. GenreLab 1.x
 * kept `metaData.json` inside `app/src/main/resources`, which baked the documented data into
 * the artifact -- so the tool could not be published without publishing the data with it.
 * Keeping the path external is what lets this repository be open source while a real catalog
 * stays in a private repository or a local folder.
 */

export class LoadError extends Error {
  constructor(
    message: string,
    readonly file: string,
  ) {
    super(message);
    this.name = "LoadError";
  }
}

function formatZodError(error: z.ZodError): string {
  return error.issues
    .map((issue) => {
      const path = issue.path.length > 0 ? issue.path.join(".") : "(root)";
      return `  ${path}: ${issue.message}`;
    })
    .join("\n");
}

/** Parse YAML or JSON by file extension. */
function parseByExtension(text: string, file: string): unknown {
  const ext = extname(file).toLowerCase();
  try {
    if (ext === ".yaml" || ext === ".yml") return parseYaml(text);
    if (ext === ".json") return JSON.parse(text);
  } catch (cause) {
    throw new LoadError(
      `${file} is not valid ${ext === ".json" ? "JSON" : "YAML"}: ${(cause as Error).message}`,
      file,
    );
  }
  throw new LoadError(`unsupported file type '${ext}' (expected .yaml, .yml or .json)`, file);
}

async function loadFile<T extends z.ZodTypeAny>(
  path: string,
  schema: T,
  what: string,
): Promise<z.infer<T>> {
  let text: string;
  try {
    text = await readFile(path, "utf8");
  } catch (cause) {
    throw new LoadError(`cannot read ${what} '${path}': ${(cause as Error).message}`, path);
  }

  const parsed = schema.safeParse(parseByExtension(text, path));
  if (!parsed.success) {
    throw new LoadError(
      `${what} '${path}' does not match the schema:\n${formatZodError(parsed.error)}`,
      path,
    );
  }
  return parsed.data;
}

export const loadDomainFile = (path: string): Promise<Domain> =>
  loadFile(path, Domain, "domain definition");

export const loadCatalogFile = (path: string): Promise<Catalog> =>
  loadFile(path, Catalog, "catalog");

export interface LoadedData {
  readonly domain: Domain;
  readonly catalog: Catalog;
  readonly domainFile: string;
  readonly catalogFile: string;
}

/**
 * Load the single domain definition and single catalog from a directory.
 *
 * Conventions, chosen so the directory is self-describing and a glob can find either file:
 *   - the domain is the one file named `*.domain.{yaml,yml,json}`
 *   - the catalog is the one file named `*.catalog.{json,yaml,yml}`
 *
 * The domain is YAML by convention because it is written by hand and benefits from comments;
 * the catalog is JSON because it is rewritten by the editor and round-tripping YAML without
 * destroying comments is a problem not worth having.
 */
export async function loadDataDir(dir: string): Promise<LoadedData> {
  const root = resolve(dir);
  let names: string[];
  try {
    names = await readdir(root);
  } catch (cause) {
    throw new LoadError(`cannot read data directory '${root}': ${(cause as Error).message}`, root);
  }

  const pick = (suffixes: readonly string[], what: string): string => {
    const matches = names.filter((name) => suffixes.some((s) => name.endsWith(s))).sort();
    const [first] = matches;
    if (first === undefined) {
      throw new LoadError(
        `no ${what} in '${root}' (expected a file ending in ${suffixes.join(" or ")})`,
        root,
      );
    }
    if (matches.length > 1) {
      throw new LoadError(
        `found ${matches.length} ${what} files in '${root}' (${matches.join(", ")}); ` +
          `expected exactly one`,
        root,
      );
    }
    return join(root, first);
  };

  const domainFile = pick([".domain.yaml", ".domain.yml", ".domain.json"], "domain definition");
  const catalogFile = pick([".catalog.json", ".catalog.yaml", ".catalog.yml"], "catalog");

  return {
    domain: await loadDomainFile(domainFile),
    catalog: await loadCatalogFile(catalogFile),
    domainFile,
    catalogFile,
  };
}
