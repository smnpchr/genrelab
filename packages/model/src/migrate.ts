/**
 * Migrate a GenreLab 1.x `metaData.json` to a 2.x catalog.
 *
 * Usage:  npm run migrate -- <legacy metaData.json> <out.catalog.json> [--domain ID]
 *
 * The conversion is deliberately **faithful**: it does not repair questionable data, because
 * silently "fixing" a catalog during migration hides exactly the modelling mistakes the new
 * validator exists to surface. Migrate, then run `npm run validate` and fix what it reports.
 *
 * Shape changes, and why:
 *   name                      -> id
 *   descriptions: [{lang,desc}] -> label: {lang: text}         map, not a list to scan
 *   documentation[].docItems[] -> documentation[]              one level, lang on the entry
 *   docItem.reference         -> documentation[].entity        clearer about what it refers to
 *   dataNodes: {MODE: [...]}  -> flows: [{mode, system, ...}]  flat, no merge-on-load needed
 *   dataNode.type             -> flow.system
 */
import { readFile, writeFile } from "node:fs/promises";
import { Catalog, type DocEntry, type Flow, type Item } from "./catalog.js";
import type { Localized } from "./common.js";

interface LegacyDescription {
  lang?: unknown;
  desc?: unknown;
}

interface LegacyDocItem {
  type?: unknown;
  value?: unknown;
  reference?: unknown;
  tags?: unknown;
}

interface LegacyDataNode {
  type?: unknown;
  descriptions?: unknown;
  entities?: unknown;
  from?: unknown;
  to?: unknown;
}

const asArray = (value: unknown): unknown[] => (Array.isArray(value) ? value : []);
const asString = (value: unknown): string | undefined =>
  typeof value === "string" && value !== "" ? value : undefined;

function toLocalized(raw: unknown): Localized {
  const out: Record<string, string> = {};
  for (const entry of asArray(raw)) {
    const { lang, desc } = entry as LegacyDescription;
    const key = asString(lang);
    if (key !== undefined && typeof desc === "string") out[key] = desc;
  }
  return out;
}

function toStringList(raw: unknown): string[] {
  return asArray(raw).filter((v): v is string => typeof v === "string");
}

function toDocEntries(raw: unknown): DocEntry[] {
  const out: DocEntry[] = [];
  for (const group of asArray(raw)) {
    const { lang, docItems } = group as { lang?: unknown; docItems?: unknown };
    const language = asString(lang);
    if (language === undefined) continue;

    for (const item of asArray(docItems)) {
      const { type, value, reference, tags } = item as LegacyDocItem;
      const docType = asString(type);
      const text = asString(value);
      if (docType === undefined || text === undefined) continue;

      const entity = asString(reference);
      out.push({
        lang: language,
        type: docType,
        value: text,
        tags: toStringList(tags),
        ...(entity !== undefined ? { entity } : {}),
      });
    }
  }
  return out;
}

function toFlows(raw: unknown): Flow[] {
  const out: Flow[] = [];
  if (raw === null || typeof raw !== "object") return out;

  for (const [mode, nodes] of Object.entries(raw as Record<string, unknown>)) {
    for (const node of asArray(nodes)) {
      const { type, descriptions, entities, from, to } = node as LegacyDataNode;
      const system = asString(type);
      if (system === undefined) continue;

      const edgeFrom = asString(from);
      const edgeTo = asString(to);
      const note = toLocalized(descriptions);

      out.push({
        mode,
        system,
        entities: toStringList(entities),
        ...(edgeFrom !== undefined ? { from: edgeFrom } : {}),
        ...(edgeTo !== undefined ? { to: edgeTo } : {}),
        ...(Object.keys(note).length > 0 ? { note } : {}),
      });
    }
  }
  return out;
}

export interface MigrationReport {
  readonly catalog: Catalog;
  readonly notes: readonly string[];
}

export function migrateLegacyCatalog(legacy: unknown, domainId: string): MigrationReport {
  const notes: string[] = [];
  const items: Item[] = [];

  const rawItems = asArray((legacy as { items?: unknown } | null)?.items);
  if (rawItems.length === 0) notes.push("the legacy file contained no items");

  for (const raw of rawItems) {
    const source = raw as Record<string, unknown>;
    const id = asString(source["name"]);
    if (id === undefined) {
      notes.push("skipped an item with no 'name'");
      continue;
    }

    const label = toLocalized(source["descriptions"]);
    if (Object.keys(label).length === 0) {
      notes.push(`${id}: no descriptions; label left empty (rule C8 will warn)`);
    }

    const entities = toStringList(source["entities"]);
    if (entities.length === 0) {
      notes.push(`${id}: no entities; the schema requires at least one -- fix before loading`);
    }

    const flows = toFlows(source["dataNodes"]);
    const declared = new Set(entities);
    for (const flow of flows) {
      const stray = flow.entities.filter((e) => !declared.has(e));
      if (stray.length > 0) {
        notes.push(
          `${id}: flow ${flow.mode}/${flow.system} is scoped to ${stray.join(", ")}, ` +
            `which the item does not declare -- it never rendered in 1.x either (rule C5)`,
        );
      }
    }

    items.push({
      id,
      label,
      aliases: toStringList(source["aliases"]),
      entities,
      tags: toStringList(source["tags"]),
      documentation: toDocEntries(source["documentation"]),
      flows,
      meta: {},
    });
  }

  // Parsed back through the schema so a migration can never emit something unloadable,
  // except for the gaps reported in `notes` above.
  const parsed = Catalog.safeParse({ domain: domainId, schemaVersion: 1, items });
  if (!parsed.success) {
    const detail = parsed.error.issues
      .map((i) => `  ${i.path.join(".")}: ${i.message}`)
      .join("\n");
    throw new Error(`migration produced an invalid catalog:\n${detail}`);
  }

  return { catalog: parsed.data, notes };
}

async function main(argv: readonly string[]): Promise<number> {
  const positional = argv.filter((a) => !a.startsWith("--"));
  const domainFlag = argv.indexOf("--domain");
  const domainId = domainFlag >= 0 ? argv[domainFlag + 1] : undefined;
  const [input, output] = positional;

  if (input === undefined || output === undefined) {
    process.stderr.write(
      "usage: npm run migrate -- <legacy metaData.json> <out.catalog.json> [--domain ID]\n",
    );
    return 2;
  }

  const legacy: unknown = JSON.parse(await readFile(input, "utf8"));
  const { catalog, notes } = migrateLegacyCatalog(legacy, domainId ?? "BIOBANK");

  await writeFile(output, `${JSON.stringify(catalog, null, 2)}\n`, "utf8");

  process.stdout.write(`migrated ${catalog.items.length} item(s): ${input} -> ${output}\n`);
  if (notes.length > 0) {
    process.stdout.write(`\n${notes.length} note(s) from the migration:\n`);
    for (const note of notes) process.stdout.write(`  - ${note}\n`);
    process.stdout.write("\nRun 'npm run validate' next.\n");
  }
  return 0;
}

if (import.meta.url === `file://${process.argv[1]}`) {
  main(process.argv.slice(2)).then(
    (code) => process.exit(code),
    (error: unknown) => {
      process.stderr.write(`migration failed: ${(error as Error).message}\n`);
      process.exit(1);
    },
  );
}
