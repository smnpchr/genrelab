# GenreLab -- notes for agents

An information system that documents the attributes of a domain as metadata, and visualises
where each attribute originates, which systems it flows to, and how. The reference domain is
biobanking, but the tool is meant to be domain-agnostic.

This project is **maintained primarily by agents**. The owner has limited time and does not
work in frontend code. That shapes everything below: prefer a change a later agent can verify
mechanically over a change that needs someone to eyeball a screen.

## The one command

```
npm run check      # typecheck + tests + validate the example data
```

Run it before claiming any change works. It takes a couple of seconds. There is deliberately
one gate rather than several, so there is no question about what "green" means.

Individually: `npm run typecheck`, `npm test`, `npm run validate`.

## Layout

```
packages/model/        the metamodel: schemas, loading, validation, migration
  src/common.ts        shared primitives (ids, localized text, colours)
  src/domain.ts        a domain definition -- the vocabulary (was Groovy enums)
  src/catalog.ts       an attribute catalog -- the documented data
  src/validate.ts      cross-document invariants, by rule code
  src/load.ts          reads a data directory
  src/migrate.ts       converts a 1.x metaData.json
  src/cli.ts           `validate` command
data/example/          a runnable example domain + catalog, used by tests
app/                   LEGACY GenreLab 1.x (Groovy/Jetty). Reference only -- see below.
docs/                  architecture, metamodel, data handling
```

## Rules that are not negotiable

1. **Rule codes in `validate.ts` are permanent.** `D1`..`D6` and `C1`..`C9` are referenced by
   tests, CI output and commit messages. Add new codes; never renumber or reuse one. Retire a
   rule by leaving a comment where it was.
2. **Zod schemas are the single source of truth** for shape. Do not hand-write a parallel
   TypeScript interface for something a schema already describes -- derive it with
   `z.infer`. If validation and types can drift, they will.
3. **Errors block, warnings do not.** A rule is an error when the data cannot work (a
   reference that does not resolve, a flow that can never render). It is a warning when the
   data is merely incomplete (a missing translation). Do not promote a warning to an error to
   make a catalog look tidy -- it makes the tool hostile to curate with.
4. **Migration is faithful.** `migrate.ts` must not repair suspect data. It converts, reports
   what looks wrong, and lets the validator and the maintainer decide. Silent repair hides
   exactly the modelling bugs the validator exists to find.
5. **Never commit a real catalog.** See `docs/DATA.md`. `data/example/` is synthetic and
   public; anything real lives outside this repository.
6. **New domain concepts go in the domain file, not in code.** If you find yourself adding a
   TypeScript union of entity names, system names, tags or interface kinds, you are
   reintroducing the 1.x mistake this rewrite exists to undo.

## Conventions

- TypeScript is `strict`, plus `noUncheckedIndexedAccess` and `exactOptionalPropertyTypes`.
  Do not loosen `tsconfig.base.json` to make code compile; fix the code.
- No `any`. Parse unknown input through a schema at the boundary and work with typed data
  inside.
- Tests assert on rule codes, not on message wording, so messages stay editable.
- Comments explain *why*, especially where the shape differs from 1.x. The 1.x behaviour is
  often the reason a rule exists.

## Dependency versions are pinned on purpose

TypeScript 5.x, Vitest 3.x and Zod 3.x are chosen over the newest available majors because
this codebase is maintained by models, and those lines have far more settled documentation.
This is a deliberate trade, not neglect. Revisit it consciously, not incidentally while
doing something else.

## The legacy app

`app/` is GenreLab 1.x: Groovy, Jetty 12 on the `ee8` servlet shim, HTML assembled with
`MarkupBuilder`, PlantUML rendered to SVG files on disk. It is kept only as a behavioural
reference for the diagram generators, which have not been ported yet.

It does not build here: `app/build.gradle` requires a Java 25 toolchain with no download
repository configured. Do not invest in fixing it. Known defects, for reference when porting:

- every page loads `res/js/_doc.js`, but the file is `js/bbd_doc.js`, so no page's JavaScript
  has ever run
- `ResourceServlet` passes `request.pathInfo` straight to `new File(...)` (path traversal) and
  strips newlines while reading
- no `svg/` directory is created, so diagram generation throws on a clean checkout
- `DataProperty` and `DataNode.STANDARD_OUT_TYPES` are dead; `AttributeDocServlet` is a
  copy of `TagServlet`; `DataItemDocServlet` is registered nowhere
- there is no `messages_en.properties`, so the English UI renders raw message keys

Delete `app/` once the diagram generators are ported and the owner has signed off.
