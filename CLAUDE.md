# GenreLab -- notes for agents

An information system that documents the attributes of a domain as metadata, and visualises
where each attribute originates, which systems it flows to, and how. The reference domain is
biobanking, but the tool is meant to be domain-agnostic.

This project is **maintained primarily by agents**. The owner has limited time and does not
work in frontend code. That shapes everything below: prefer a change a later agent can verify
mechanically over a change that needs someone to eyeball a screen.

## The one command

```
./gradlew check      # compile + tests + validate every fixture under data/
```

Run it before claiming any change works. It takes a second or two. There is deliberately one
gate rather than several, so there is no question about what "green" means.

Useful extras:

```
./gradlew :web:run                       # serve data/example on http://127.0.0.1:8080
./gradlew :web:run --args="--data <dir> --port 9000 --no-cache"
./gradlew :web:run --args="--data <dir> --writable --git"
./gradlew :web:run --args="--config <file>"   # default: genrelab.yaml, if there is one
./gradlew :model:run --args="validate <data-dir>"
./gradlew :model:run --args="migrate <metaData.json> <out.catalog.json> [DOMAIN_ID]"
./gradlew importDomain -Pclasses=<1.x classpath> -Pout=<file.yaml>   # see docs/DATA.md
```

`--no-cache` recompiles templates per request, which is what you want while editing them.
`--writable` is off by default: a server nobody asked to be editable should not be.
Servers reload their data directory when its files change (checked at most every two
seconds), so a read-only server on the network follows an editing one on `127.0.0.1` that
shares the directory; see `docs/DATA.md`.

## Layout

```
model/                 the metamodel: records, loading, validation, migration
  Domain.java          a domain definition -- the vocabulary (was Groovy enums)
  Catalog.java         an attribute catalog -- the documented data
  Validator.java       cross-document invariants, by rule code
  Rules.java           the rule catalogue; codes are permanent
  DataDirectory.java   reads a data directory
  LegacyMigration.java converts a 1.x metaData.json
  Cli.java             validate + migrate commands
  Flows.java           resolving a flow's edge types and entity wildcard
  CatalogFilter.java   selecting a subset of a catalog
  CatalogEdit.java     pure edits: a catalog in, a changed catalog out
  CatalogStore.java    atomic, stable, revision-checked writing
  DomainStore.java     the same for the domain, YAML or JSON by the file's extension
  DomainEdit.java      pure edits to a domain: a definition replaced, added or removed
diagram/               PlantUML generation and rendering
  DiagramKind.java     WBS, mind map, JSON, flow -- the one enum that still names things
  WbsSource.java       \
  MindMapSource.java    > PlantUML text for a root entity and its nested entities
  JsonSource.java      /
  FlowSource.java      systems and what moves between them
  Theme.java           light and dark: every diagram colour that is not a system's
  Colors.java          adapting system colours so markers and text show in either theme
  PlantUml.java        source -> SVG, refusing to return a picture of a failure
  Diagrams.java        the facade, with an in-memory cache
web/                   the UI, the JSON API, and the editor for catalog and domain
  Settings.java        defaults < genrelab.yaml < command line; the only place for defaults
  Server.java          routing on the JDK's own HTTP server
  Renderer.java        one Page rendered as HTML (Mustache) or JSON
  CatalogView.java     the Attributes tab's web view and home page: facets + attributes
                       grouped by entity, each flow drawn as a fork
  ItemView.java        one attribute: documentation and data flow
  DomainView.java      the vocabulary itself
  DiagramView.java     the Attributes tab's diagram view: every root entity, systems marked
  DiagramQuery.java    that page's state as one value; each link is it with one thing changed
  FlowWebView.java     the Data flow tab's web view: every system as HTML, none cut off
  FlowView.java        its diagram view: picked systems only; owns the tab's shared sidebar
  FlowQuery.java       that tab's state, both views; switching keeps it
  Facets.java          the filter sidebar, shared by list and diagram
  FindingsView.java    every validation error, linked to its attribute; the banner leads here.
                       Warnings stay out of the UI: `validate` and `./gradlew check` report them
  EditView.java        the edit form
  DomainEditView.java  the form for a domain definition: typed fields, not a template per kind
  EditHandler.java     form fields -> an edit, testable without HTTP
  CatalogEditor.java   the only write path: validate the result, then persist
  GitCommit.java       optional commit per save
  Messages.java        fixed interface wording, per language
  resources/templates  Mustache templates
  resources/static     the one stylesheet, served from the jar
tools/                 one-shot migration tooling, not part of any module
  import-domain.groovy writes a domain definition from a compiled 1.x build's enums
  css-colors.properties colour names -> hex, for 1.x's X11 colour names
data/minimal/          five items: the migrated 1.x sample, for debugging the loader
data/example/          ~78 attributes modelled on the MII Kerndatensatz: the dev posture
docs/                  architecture, metamodel, data handling
```

## The stack, in one paragraph

Java 21, Gradle, no Node, no npm, no database. PlantUML in-process for diagrams, with
`!pragma layout smetana` so no native Graphviz install is needed. Server-rendered HTML with
JMustache templates; HTMX vendored as a single committed file when partial updates are needed.
Nothing is ever loaded from a CDN. Reasoning in `docs/ARCHITECTURE.md`.

## Rules that are not negotiable

1. **Rule codes in `Rules.java` are permanent.** `D1`..`D10` and `C1`..`C13` appear in tests, in
   CI output and in commit messages. Add new codes; never renumber or reuse one. Retire a rule
   by leaving its entry in `Rules.java` with a note rather than deleting it.
2. **Errors block, warnings do not.** A rule is an error when the data cannot work (a reference
   that does not resolve, a flow that can never render). It is a warning when the data is
   merely incomplete (a missing translation). Do not promote a warning to an error to make a
   catalog look tidy -- it makes the tool hostile to curate with.
3. **Migration is faithful.** `LegacyMigration` must not repair suspect data. It converts,
   reports what looks wrong, and lets the validator and the maintainer decide.
4. **Never commit a real catalog.** See `docs/DATA.md`. Everything under `data/` is synthetic
   and public; anything real lives outside this repository. `data/example/` is modelled on the
   public MII Kerndatensatz and is illustrative, not a normative reproduction -- do not
   present it as one.
5. **New domain concepts go in the domain file, not in code.** No enum, no constant, no switch,
   and **no template branch** keyed to a specific entity, system, tag or interface kind. The UI
   iterates what the domain declares. A per-concept code path reintroduces the exact mistake
   this rewrite exists to undo -- 1.x had both the generic loop *and* leftovers like
   `FrontendConstants.KEY_ITEM_ENTITY_CHECKBOX_PATIENT`.
6. **Every view that serves HTML also serves JSON.** A route returns a `Page`, never a string;
   `Renderer` decides. That is what keeps a richer frontend (an interactive lineage canvas,
   say) an addition rather than a rewrite. Do not add a route that writes a response directly.
7. **Nothing is fetched from a CDN at runtime.** Vendor it, commit it, and record where it came
   from. 1.x pulled Font Awesome from `cdnjs.cloudflare.com` on every page; that is the habit
   being broken. There is no icon font: icons are the literal glyphs declared in the domain.
8. **Static assets are classpath resources, never a path from the request.** `StaticFiles`
   accepts one plain filename with a known extension. 1.x's `ResourceServlet` handed
   `request.pathInfo` to `new File(...)` and served whatever was above the resource directory.
9. **Interface wording goes in `Messages`, domain wording in the domain file.** Column headings
   belong to the application; entity and system names belong to the catalog. Do not put either
   in the other.
10. **Never serve a PlantUML error image.** PlantUML draws failures *into* the picture instead
    of throwing, so a broken diagram looks like a successful render of an apology. `PlantUml`
    checks for both shapes of failure -- a `PSystemError` diagram, and the "Cannot find
    Graphviz" text that a *successful* render can contain -- and throws. Do not relax that.
11. **Any graph-layout diagram emits `!pragma layout smetana`.** Without it PlantUML shells out
    to a native `dot`, which is not installed and need not be. This is why 1.x's system-flow
    view was a picture of an error on most machines.
12. **Diagrams filter with `CatalogFilter`, the same object the list uses.** A facet count and
    the picture beside it must never disagree.
13. **Every write goes through `CatalogEditor`** -- `apply` for the catalog, `applyDomain` for
    the domain, under one lock. Each applies the edit to a copy, validates the *result*, and
    persists only when there are no errors -- so the files on disk always load and always
    satisfy every rule. A domain edit is validated together with the catalog, because
    deleting a tag or a system breaks the attributes that use it. Never write a catalog or a
    domain from anywhere else, and never persist first and validate after.
14. **Warnings never block a save.** A half-translated attribute is normal while curating.
    Blocking on C8 would make the editor useless; see rule 2.
15. **The domain is data, not a hand-written document.** Its reasoning goes in `note` fields
    -- on the domain and on any definition -- never in YAML comments: the domain file is
    written by `DomainStore`, and a comment would be gone after the first save.
    `ShippedDataTest` fails on a comment in a shipped domain file, and the editor refuses to
    write a domain file that still has comments rather than drop them. The vocabulary is
    edited on the Model page; ids are fixed once created, because the catalog refers to them.
    (An earlier version kept the domain hand-written and out of the editor to protect its
    comments; that was a model's choice, not the owner's, and the owner wants it editable.)
16. **Tests that write must copy the fixture to a temp directory first.** A suite that writes
    to `data/example` corrupts the repository's own data the first time one fails halfway.
17. **Committed catalogs and domains stay in canonical form.** `ShippedDataTest` asserts that
    each file is byte-identical to what `CatalogStore` or `DomainStore` would write. A file
    formatted any other way is rewritten wholesale by the first edit, burying a one-line
    change in a thousand-line diff -- which is exactly what happened the first time a bulk
    edit ran against a fixture a script had generated. Fix a failure with
    `./gradlew :model:run --args="format <file>"`, never by relaxing the test.
18. **Every message key exists in every language.** `MessagesTest` enforces it. The English
    set once fell 34 keys behind the German one across three stages: lookups returned null,
    English pages rendered blank labels, and one reached code that formatted it and threw.
    Nothing else catches a missing map entry.
19. **Bulk operations are explicit and idempotent.** Add to, or remove from, exactly the items
    named -- never 1.x's "unchecked means remove", which with a filtered list would strip
    tags from attributes the person cannot see. Adding something an item already has is
    skipped, or one already-correct attribute would fail the whole batch under rule C9.

## Conventions

- Compilation runs with `-Xlint:all -Werror`. Fix warnings; do not suppress them to get green.
- Records are the default for model types. Normalise nulls to empty collections in the compact
  constructor (see `Records`), so nothing downstream null-checks a collection. That discipline
  is what stands in for Kotlin's null safety here.
- Parse unknown input through Jackson at the boundary; work with typed records inside.
- The validator **collects** findings, never throws. One run must report every problem in a
  file, which is what makes a freshly migrated catalog fixable in one pass.
- Tests assert on rule codes, not on message wording, so messages stay editable.
- A test that matches generated PlantUML text should anchor on the part that carries meaning,
  not the syntax around it. Two broke when a link gained a tooltip because they searched for
  `[[/items/X ` with a trailing space; `[[/items/X{` says the same thing and survives.
- Comments explain *why*, especially where the shape differs from 1.x.

## Dependencies

Versions live in `gradle/libs.versions.toml`, nowhere else.

`gradle/verification-metadata.xml` pins a SHA-256 for every artifact in the build; a changed
or substituted jar fails the build. After deliberately adding or upgrading a dependency,
regenerate it **against a cold dependency cache**:

```
rm -rf /tmp/genrelab-cold && mkdir -p /tmp/genrelab-cold
ln -s ~/.gradle/wrapper /tmp/genrelab-cold/wrapper          # reuse the distribution only
GRADLE_USER_HOME=/tmp/genrelab-cold \
    ./gradlew --write-verification-metadata sha256 resolveAll
GRADLE_USER_HOME=/tmp/genrelab-cold ./gradlew clean check   # prove it on that cold cache
```

Both halves matter, and skipping either is how the file came to be wrong once already:

- **`resolveAll`**, because Gradle records only what the build actually resolves. Running it
  against `check` misses configurations that task does not touch.
- **A cold cache**, because Gradle caches *parsed* module metadata. On a warm cache it never
  re-reads a parent POM, so no checksum is written for it -- and the file then passes locally
  and fails on a clean machine or in CI. That is precisely what happened: four parent POMs and
  BOMs this project never names, which Gradle must read to parse the POMs of things it does
  (`jackson-base`, `jackson-dataformats-text`, `junit-bom` 5.10.2 and the `.pom` beside
  `junit-bom` 5.11.4's `.module`).

Review the resulting diff before committing -- that review is the point of the file. A
regeneration that adds artifacts you did not expect is worth understanding, not waving
through.

Keep the dependency count small and justify additions. Current runtime set: PlantUML, Jackson
(databind, yaml), snakeyaml and jmustache. `NOTICE` lists each one with its licence; keep it in
step when that set changes.

The project is Apache-2.0, so every runtime dependency must be permissively licensed. PlantUML
is the `plantuml-asl` artifact, its Apache-2.0 build; the default `plantuml` artifact is GPL-3.0
and would put any distributed jar under the GPL. Do not "simplify" it back.

Groovy is declared too, in a `legacyImport` configuration of its own at the repository root.
It exists only for `tools/import-domain.groovy`, which has to load Groovy-compiled 1.x
classes, and it is deliberately not a dependency of any module -- `./gradlew :web:run` must
not pull in a language runtime that only a one-off migration needs.

## GenreLab 1.x

The Groovy/Jetty prototype this replaced was deleted once the rewrite reached parity. It is in
the Git history (`git show d1cd5b4`) if a behavioural question ever needs settling, and its
only durable artefact is `model/src/test/resources/legacy/metaData-1x.json` -- the real 1.x
catalog, kept because `LegacyFileMigrationTest` migrates it on every build. That is the last
dependency on 1.x and the reason the file outlived the code.

**Do not reintroduce it as a module.** The defects it shipped are recorded in the commit that
removed it, and the rules above exist because of them.

### Migrating from it

`tools/import-domain.groovy` reads the enums out of a compiled 1.x build and writes the
domain definition; `./gradlew :model:run --args="migrate ..."` converts the catalog. Together
they replace what used to be a transcription exercise. See `docs/DATA.md` for the procedure
and the script's own header for how it was verified.

### What 1.x could do that this cannot

Nothing outstanding. Bulk assignment, the last gap, is on the browse page.

Deliberately not ported: `ERGenerator`, which was never constructed anywhere in 1.x and whose
output the model page and the flow diagram now cover; `DataItemDocServlet`, registered on no
route; and `AttributeDocServlet`, a copy of `TagServlet` that updated tags from a page that
did not show them.
