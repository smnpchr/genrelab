import type { Catalog, Item } from "./catalog.js";
import type { Domain } from "./domain.js";

/**
 * Cross-reference and consistency rules that a JSON/Zod schema cannot express, because they
 * span documents (a catalog referring to a domain) or whole collections (uniqueness, cycles).
 *
 * Every rule has a stable code. Codes are part of the contract: tests assert on them, CI
 * output is grepped for them, and they are what a maintainer -- human or agent -- searches
 * for. **Never renumber a code.** Retire one by leaving a comment in its place.
 */

export type Severity = "error" | "warning";

export interface Finding {
  /** Stable rule code, e.g. "C5". Never reused for a different rule. */
  readonly code: string;
  readonly severity: Severity;
  /** Dotted path into the offending document, e.g. `items[3].flows[1].system`. */
  readonly path: string;
  readonly message: string;
}

export interface ValidationResult {
  readonly errors: readonly Finding[];
  readonly warnings: readonly Finding[];
}

const RULES: Record<string, string> = {
  D1: "concept ids must be unique within their kind",
  D2: "entity parent references must resolve",
  D3: "the entity hierarchy must be acyclic",
  D4: "system defaultEdges must reference a declared transfer mode and edge type",
  D5: "domain labels must cover every declared language",
  D6: "defaultLanguage must be one of the declared languages",
  C1: "item ids must be unique",
  C2: "item entity references must resolve",
  C3: "tag references must resolve",
  C4: "flow references (mode, system, from, to) must resolve",
  C5: "a flow may only name entities the item declares",
  C6: "documentation type, language and entity references must resolve",
  C7: "the catalog's domain id must match the loaded domain",
  C8: "item labels should cover every declared language",
  C9: "an item must not have two flows for the same mode and system",
};

/** Human-readable text for a rule code, for CLI output and error messages. */
export function ruleText(code: string): string {
  return RULES[code] ?? "unknown rule";
}

function dupes(ids: readonly string[]): string[] {
  const seen = new Set<string>();
  const out = new Set<string>();
  for (const id of ids) {
    if (seen.has(id)) out.add(id);
    seen.add(id);
  }
  return [...out];
}

/** Fast lookup tables over a domain, so consumers never rescan the arrays. */
export interface DomainIndex {
  readonly entities: ReadonlyMap<string, Domain["entities"][number]>;
  readonly transferModes: ReadonlyMap<string, Domain["transferModes"][number]>;
  readonly edgeTypes: ReadonlyMap<string, Domain["edgeTypes"][number]>;
  readonly systems: ReadonlyMap<string, Domain["systems"][number]>;
  readonly tags: ReadonlyMap<string, Domain["tags"][number]>;
  readonly docTypes: ReadonlyMap<string, Domain["docTypes"][number]>;
  /** Entity id -> ids of entities that declare it as a parent. */
  readonly children: ReadonlyMap<string, readonly string[]>;
  /** Entities with no parents: the roots that get their own top-level diagram. */
  readonly roots: readonly string[];
}

export function indexDomain(domain: Domain): DomainIndex {
  const byId = <T extends { id: string }>(xs: readonly T[]) =>
    new Map(xs.map((x) => [x.id, x] as const));

  const children = new Map<string, string[]>();
  for (const entity of domain.entities) {
    for (const parent of entity.parents) {
      const list = children.get(parent);
      if (list) list.push(entity.id);
      else children.set(parent, [entity.id]);
    }
  }

  return {
    entities: byId(domain.entities),
    transferModes: byId(domain.transferModes),
    edgeTypes: byId(domain.edgeTypes),
    systems: byId(domain.systems),
    tags: byId(domain.tags),
    docTypes: byId(domain.docTypes),
    children,
    roots: domain.entities.filter((e) => e.parents.length === 0).map((e) => e.id),
  };
}

export function validateDomain(domain: Domain): ValidationResult {
  const errors: Finding[] = [];
  const warnings: Finding[] = [];
  const err = (code: string, path: string, message: string) =>
    errors.push({ code, severity: "error", path, message });

  // D1 -- uniqueness per kind. Ids may repeat *across* kinds (the biobank domain legitimately
  // has MANUAL_IN as both a transfer mode and an edge type), so each kind is checked alone.
  const kinds = [
    ["entities", domain.entities],
    ["transferModes", domain.transferModes],
    ["edgeTypes", domain.edgeTypes],
    ["systems", domain.systems],
    ["tags", domain.tags],
    ["docTypes", domain.docTypes],
  ] as const;
  for (const [kind, defs] of kinds) {
    for (const dup of dupes(defs.map((d) => d.id))) {
      err("D1", `${kind}`, `duplicate id '${dup}'`);
    }
  }

  const index = indexDomain(domain);

  // D2 -- parents resolve.
  domain.entities.forEach((entity, i) => {
    entity.parents.forEach((parent, j) => {
      if (!index.entities.has(parent)) {
        err("D2", `entities[${i}].parents[${j}]`, `unknown entity '${parent}'`);
      }
    });
  });

  // D3 -- no cycles. Iterative DFS with a three-colour marking; only reports each cycle once,
  // at the edge that closes it.
  const state = new Map<string, "open" | "done">();
  const walk = (id: string, trail: string[]): void => {
    if (state.get(id) === "done") return;
    if (state.get(id) === "open") {
      const from = trail.indexOf(id);
      err("D3", `entities`, `cycle: ${[...trail.slice(from), id].join(" -> ")}`);
      return;
    }
    state.set(id, "open");
    for (const parent of index.entities.get(id)?.parents ?? []) {
      if (index.entities.has(parent)) walk(parent, [...trail, id]);
    }
    state.set(id, "done");
  };
  for (const entity of domain.entities) walk(entity.id, []);

  // D4 -- default edges resolve on both sides.
  domain.systems.forEach((system, i) => {
    for (const [mode, edge] of Object.entries(system.defaultEdges)) {
      if (!index.transferModes.has(mode)) {
        err("D4", `systems[${i}].defaultEdges`, `unknown transfer mode '${mode}'`);
      }
      if (!index.edgeTypes.has(edge)) {
        err("D4", `systems[${i}].defaultEdges.${mode}`, `unknown edge type '${edge}'`);
      }
    }
  });

  // D5 -- every domain label covers every declared language. Domain concepts are few and
  // hand-curated, so a gap here is a mistake rather than work in progress (contrast C8).
  const missing = (label: Record<string, string>) =>
    domain.languages.filter((lang) => {
      const text = label[lang];
      return text === undefined || text === "";
    });
  const labelled = [
    ["entities", domain.entities],
    ["transferModes", domain.transferModes],
    ["edgeTypes", domain.edgeTypes],
    ["systems", domain.systems],
    ["tags", domain.tags],
    ["docTypes", domain.docTypes],
  ] as const;
  for (const [kind, defs] of labelled) {
    defs.forEach((def, i) => {
      for (const lang of missing(def.label)) {
        // An intentionally blank label (NONE renders as an empty arrow caption) is written as
        // a single space, which passes; a truly absent one is reported.
        err("D5", `${kind}[${i}].label.${lang}`, `'${def.id}' has no '${lang}' label`);
      }
    });
  }
  for (const lang of missing(domain.label)) {
    err("D5", `label.${lang}`, `the domain has no '${lang}' label`);
  }

  // D6 -- the fallback language has to be one we actually have.
  if (!domain.languages.includes(domain.defaultLanguage)) {
    err(
      "D6",
      "defaultLanguage",
      `'${domain.defaultLanguage}' is not in languages [${domain.languages.join(", ")}]`,
    );
  }

  return { errors, warnings };
}

export function validateCatalog(catalog: Catalog, domain: Domain): ValidationResult {
  const errors: Finding[] = [];
  const warnings: Finding[] = [];
  const err = (code: string, path: string, message: string) =>
    errors.push({ code, severity: "error", path, message });
  const warn = (code: string, path: string, message: string) =>
    warnings.push({ code, severity: "warning", path, message });

  const index = indexDomain(domain);

  // C7 -- the catalog must be written against this domain.
  if (catalog.domain !== domain.id) {
    err(
      "C7",
      "domain",
      `catalog targets domain '${catalog.domain}' but '${domain.id}' was loaded`,
    );
  }

  // C1 -- item ids are the cross-reference key for the whole UI; duplicates silently shadow.
  for (const dup of dupes(catalog.items.map((item) => item.id))) {
    err("C1", "items", `duplicate item id '${dup}'`);
  }

  catalog.items.forEach((item: Item, i: number) => {
    const at = `items[${i}]`;

    // C2 -- entities resolve.
    item.entities.forEach((entity, j) => {
      if (!index.entities.has(entity)) {
        err("C2", `${at}.entities[${j}]`, `unknown entity '${entity}' on item '${item.id}'`);
      }
    });

    // C3 -- tags resolve.
    item.tags.forEach((tag, j) => {
      if (!index.tags.has(tag)) {
        err("C3", `${at}.tags[${j}]`, `unknown tag '${tag}' on item '${item.id}'`);
      }
    });

    // C8 -- missing translations are a warning: a catalog is curated over time, and blocking
    // CI on an untranslated attribute would make the tool hostile to use.
    for (const lang of domain.languages) {
      const text = item.label[lang];
      if (text === undefined || text === "") {
        warn("C8", `${at}.label.${lang}`, `item '${item.id}' has no '${lang}' label`);
      }
    }

    const declared = new Set(item.entities);

    item.flows.forEach((flow, j) => {
      const flowAt = `${at}.flows[${j}]`;

      // C4 -- every reference on the flow resolves.
      if (!index.transferModes.has(flow.mode)) {
        err("C4", `${flowAt}.mode`, `unknown transfer mode '${flow.mode}'`);
      }
      if (!index.systems.has(flow.system)) {
        err("C4", `${flowAt}.system`, `unknown system '${flow.system}'`);
      }
      for (const end of ["from", "to"] as const) {
        const edge = flow[end];
        if (edge !== undefined && !index.edgeTypes.has(edge)) {
          err("C4", `${flowAt}.${end}`, `unknown edge type '${edge}'`);
        }
      }

      // C5 -- the rule that catches the SAMPLE_ID bug in the 1.x sample data: a flow scoped to
      // an entity the item does not declare can never match, so the flow silently never
      // renders anywhere. Empty stays legal and means "all of the item's entities".
      flow.entities.forEach((entity, k) => {
        if (!index.entities.has(entity)) {
          err("C4", `${flowAt}.entities[${k}]`, `unknown entity '${entity}'`);
        } else if (!declared.has(entity)) {
          err(
            "C5",
            `${flowAt}.entities[${k}]`,
            `flow is scoped to '${entity}', which item '${item.id}' does not declare ` +
              `(declares: ${item.entities.join(", ")}) -- this flow can never render`,
          );
        }
      });
    });

    // C9 -- two flows for one mode+system pair make the edge type ambiguous. 1.x merged them
    // on load (DataItem.dataNodeMergeHelper), which hid conflicting from/to values.
    for (const dup of dupes(item.flows.map((f) => `${f.mode}/${f.system}`))) {
      err("C9", `${at}.flows`, `item '${item.id}' has more than one flow for '${dup}'`);
    }

    item.documentation.forEach((doc, j) => {
      const docAt = `${at}.documentation[${j}]`;

      // C6 -- doc type, language and entity scope all resolve.
      if (!index.docTypes.has(doc.type)) {
        err("C6", `${docAt}.type`, `unknown documentation type '${doc.type}'`);
      }
      if (!domain.languages.includes(doc.lang)) {
        err(
          "C6",
          `${docAt}.lang`,
          `language '${doc.lang}' is not declared by the domain ` +
            `[${domain.languages.join(", ")}]`,
        );
      }
      if (doc.entity !== undefined) {
        if (!index.entities.has(doc.entity)) {
          err("C6", `${docAt}.entity`, `unknown entity '${doc.entity}'`);
        } else if (!declared.has(doc.entity)) {
          err(
            "C6",
            `${docAt}.entity`,
            `documentation is scoped to '${doc.entity}', which item '${item.id}' ` +
              `does not declare -- it will never be shown`,
          );
        }
      }

      // C3 -- tags on a doc entry resolve too.
      doc.tags.forEach((tag, k) => {
        if (!index.tags.has(tag)) {
          err("C3", `${docAt}.tags[${k}]`, `unknown tag '${tag}'`);
        }
      });
    });
  });

  return { errors, warnings };
}

/** Validate a domain and a catalog together. */
export function validateAll(domain: Domain, catalog: Catalog): ValidationResult {
  const d = validateDomain(domain);
  const c = validateCatalog(catalog, domain);
  return {
    errors: [...d.errors, ...c.errors],
    warnings: [...d.warnings, ...c.warnings],
  };
}

/** Render findings as lines for a terminal or a CI log. */
export function formatFindings(findings: readonly Finding[]): string {
  return findings
    .map((f) => `  ${f.severity === "error" ? "ERROR" : "warn "} [${f.code}] ${f.path}: ${f.message}`)
    .join("\n");
}
