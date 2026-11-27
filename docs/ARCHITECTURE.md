# Architecture and the plan to get there

## Why a rewrite rather than a port

GenreLab 1.x works as a prototype but three of its properties block the stated goal of an
agent-maintained, open-source tool:

1. **The domain is compiled in.** Entities, source systems, interface kinds and tags were
   Groovy enums, so the one thing the project promises -- describing *any* domain -- required
   editing source and rebuilding.
2. **The build does not run.** `app/build.gradle` pins a Java 25 toolchain with no download
   repository, so a fresh machine cannot build it. A project an agent cannot build is a
   project an agent cannot maintain.
3. **The frontend is server-assembled markup.** ~1,500 of 3,400 lines are `MarkupBuilder`
   closures inside servlets. There is no seam to test against and no way to verify a change
   except by looking at a page -- which is precisely what the owner cannot do.

## The stack, and why

**TypeScript end to end, Node 22, npm workspaces.**

The deciding constraint is agent maintainability, and it favours different things than a
human-maintained project would:

- **One language, one toolchain, one test runner.** A single `npm run check` means there is
  no ambiguity about whether a change is good. Mixed-toolchain projects (Gradle + npm, or
  Python + npm) double the number of ways an agent's feedback loop silently breaks.
- **Seconds, not minutes.** The full gate runs in about two seconds. Agentic iteration is
  dominated by loop latency, and a Gradle cold start is a different order of magnitude.
- **One schema, three uses.** Zod produces runtime validation, TypeScript types and
  (later) JSON Schema from one definition. The metamodel-as-data problem and the type-safety
  problem get solved by the same artifact, so they cannot drift.
- **The frontend is TypeScript whichever way we go**, and it is where the real work is. A
  TypeScript backend means a field rename is one edit with the compiler checking both ends.

Rejected, with reasons:

- **Grails** -- would reuse the Groovy model almost verbatim, and that is its only argument.
  Against: fading ecosystem, GORM wants a database we do not need, and it delivers GSP
  server-side templates, i.e. the architecture we are leaving, with a framework around it.
- **Ktor** -- Kotlin is a real improvement over Groovy, but Ktor is backend-only and solves a
  concurrency problem this project does not have, while leaving the frontend question open.
- **Spring Boot** -- the sensible JVM default if we stayed on the JVM, but it keeps the slow
  loop and still needs a separate frontend toolchain.
- **Django** -- the admin is genuinely attractive for curating a small catalog, but it forces
  an ORM and a database, which costs the property below.

## No database. Git is the store.

A database was offered and is being declined, for reasons that would have to change before
it is worth revisiting:

- **Migrations are the single riskiest thing for an unattended agent to get right.** No
  schema in a database means no migration to get wrong.
- **Reviewable diffs are the point.** This is a documentation tool. A metadata change
  arriving as a pull request -- readable, attributable, revertable, with `git blame` on a
  definition -- is more valuable here than any query capability.
- **The scale does not ask for one.** Hundreds to low thousands of attributes is tens to
  hundreds of kilobytes.

Revisit if concurrent multi-user editing with locking becomes a real requirement.

## Tool and data are separate

1.x kept `metaData.json` in `app/src/main/resources`, baking the documented data into the
build artifact -- which is why the committed copy had to be stripped before it could be
published. The data directory is now a runtime input. See `docs/DATA.md`.

## Staged plan

**Stage 1 -- the metamodel becomes data. (done)**
`packages/model`: schemas, a loader, invariant checking by rule code, a faithful migration
from 1.x, and the biobank domain extracted from the enums into `data/example`.

**Stage 2 -- read-only API and the catalog view.**
Serve `{ domain, catalog }` over HTTP (it is kilobytes; no pagination, no caching tier) plus
a browse/filter/search UI. First point at which the owner can see their real catalog in
something new.

**Stage 3 -- diagrams, rendered client-side.**
Interactive lineage: click an attribute to see where it comes from and goes, filter by tag
live, follow a flow between systems. Cytoscape.js or ELK for layout; D3 Sankey for volume.
This deletes the SVG file cache, the tag bitmask in filenames, `storeAndClear()` and
`checkAndCreateEntityDiagram` -- and replaces static images with something you can interrogate.
PlantUML stays, but only as an **export** (emit `.puml` text; no JVM at runtime).

**Stage 4 -- editing.**
Write back to the data directory, validating before every write so an invalid catalog can
never be saved. Optionally commit each change to Git, making the audit trail automatic.

**Stage 5 -- retire `app/`.**
Once the generators are ported and the owner signs off.

## Candidate rules not yet implemented

- translation coverage per item across `documentation` (warning), so gaps are visible
- orphan detection: a domain concept no catalog item references (warning)
- a `--format json` CLI output, for an agent to consume findings programmatically
