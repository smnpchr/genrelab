# Architecture and the plan to get there

## Why a rewrite rather than a port

GenreLab 1.x works as a prototype, but three properties block the goal of an agent-maintained,
open-source tool:

1. **The domain was compiled in.** Entities, source systems, interface kinds and tags were
   Groovy enums, so the one thing the project promises -- describing *any* domain -- required
   editing source and rebuilding.
2. **The build did not run.** It pinned a Java 25 toolchain with no download repository, so a
   fresh machine could not build it. A project an agent cannot build is one an agent cannot
   maintain.
3. **The frontend was server-assembled markup with no seam.** ~1,500 of 3,400 lines were
   `MarkupBuilder` closures inside servlets, which both queried the model and emitted HTML in
   the same closure. Nothing to test, and no way to verify a change except by looking at a
   page -- exactly what the owner cannot do.

## The stack, and why

**Java 21, Gradle, PlantUML in-process, server-rendered HTML. No Node, no npm, no database.**

The deciding constraints were, in order: a small and auditable dependency surface; nothing
fetched from third-party CDNs at runtime; PlantUML stays, because its concise text syntax
handles dense data well; and the whole thing has to be maintainable by models.

- **PlantUML is a JVM library.** Keeping it in-process means no subprocess, no second runtime,
  no PlantUML server. Any other backend language would need a JVM alongside it anyway --
  strictly more moving parts.
- **Dependency verification is real.** `gradle/verification-metadata.xml` pins a SHA-256 for
  every artifact; a substituted jar fails the build. That is a concrete answer to supply-chain
  risk rather than a preference between package managers, and the risk was never npm-specific
  -- Maven is equally exposed.
- **A small surface.** Runtime: PlantUML, Jackson (databind + yaml), snakeyaml. The web layer
  is the JDK's own `com.sun.net.httpserver`, not a servlet container -- 1.x ran Jetty 12 on the
  `ee8` compatibility shim with the `javax.servlet` 3.0 API, which is a dead end.
- **No build step for the frontend**, so there is no bundler, transpiler or package manager
  between a change and seeing it.

Rejected, with reasons:

- **TypeScript/Node** -- was the earlier recommendation here, on the grounds of one toolchain
  and a fast loop. Withdrawn once the constraints above were clear: it cannot hold PlantUML,
  and the supply-chain concern it was partly chosen to address turned out not to be
  npm-specific.
- **Kotlin** -- nicer language, and the natural pick if a type-safe markup DSL were needed. It
  is not: the model is parsed data, PlantUML source is string assembly, and diagrams arrive as
  SVG. That left only one more compiler in the chain and tighter Gradle-plugin coupling.
- **Python/Go** -- both would need a JVM beside them for PlantUML.
- **Grails** -- fading, wants a database, and delivers GSP templates: the architecture being
  left, with a framework around it.
- **Django** -- the admin is attractive for curating a small catalog, but it forces an ORM and
  a database, which costs the property below.

## No database. Git is the store.

A database was offered and declined. What would have to change before revisiting:

- **Migrations are the riskiest thing for an unattended agent to get right.** No schema in a
  database means no migration to get wrong.
- **Reviewable diffs are the point.** This is a documentation tool. A metadata change arriving
  as a pull request -- readable, attributable, revertable, with `git blame` on a definition --
  is worth more here than query capability.
- **The scale does not ask for one.** Hundreds to low thousands of attributes is tens to
  hundreds of kilobytes.

Revisit if concurrent multi-user editing with locking becomes a real requirement.

## Tool and data are separate

1.x kept `metaData.json` in `src/main/resources`, baking the documented data into the build
artifact -- which is why the committed copy had to be stripped before it could be published.
The data directory is now a runtime input. See `docs/DATA.md`.

## Keeping the frontend extensible rather than merely ported

Server-rendered HTML plus PlantUML SVG is, on its face, close to what 1.x did. Two commitments
are what make this a staging post rather than a nicer-looking port:

1. **Every view serves JSON as well as HTML** -- the same view model, two serialisations. The
   HTMX UI consumes the HTML; a future interactive view (a draggable lineage canvas, say)
   consumes the JSON. Both coexist and neither is a rewrite of the other. This costs almost
   nothing now and is expensive to retrofit.
2. **PlantUML is one serialiser, not the rendering engine.** Domain data to PlantUML text is a
   function; domain data to a node/edge graph is another, added later without disturbing the
   first. 1.x had a `Generator` abstraction, but it was welded to PlantUML, to file output and
   to the enum model.

The honest limit: PlantUML SVG is a static layout. Elements can be made clickable and
styleable, and regenerating on filter change feels responsive, but nodes cannot be dragged and
layouts cannot animate. If that is eventually wanted, it arrives as one additional view against
the JSON endpoint -- which is precisely why the endpoint exists from the start.

## Diagrams: PlantUML without Graphviz

Verified against PlantUML 1.2023.10 on a machine with no `dot` installed:

| Diagram type | Needs Graphviz? |
| --- | --- |
| WBS, mindmap, JSON (the entity views) | No -- PlantUML's own layout |
| component/deployment (the system-flow view, 1.x's `DataNodeGenerator`) | Yes, **or** Smetana |

Without Graphviz the component diagram does not fail -- it renders an *error image* saying
"Cannot find Graphviz". So 1.x has an undeclared native dependency, and its most interesting
view silently produces a broken picture wherever `dot` is absent.

`!pragma layout smetana` selects PlantUML's bundled pure-Java port of dot and removes the
dependency entirely. It was tested against the full nested shape `DataNodeGenerator` produces
(clouds containing folders containing json nodes, with labelled bidirectional arrows) and lays
it out correctly. **Use it on every graph-layout diagram.**

## Staged plan

**Stage 1 -- the metamodel becomes data. (done)**
`model/`: records, a loader, invariant checking by rule code, a faithful 1.x migration, and the
biobank domain extracted from the enums into `data/example`.

**Stage 2 -- read-only views, HTML and JSON.**
Serve the catalog: browse, filter, search, attribute detail. JSON alongside HTML from the
first endpoint. First point at which the owner can see a real catalog in something new.

The browse list is grouped by entity, in the domain's tree order, with a jump bar at the top;
an attribute on two entities is listed under both, its entity chips marking the group it is
shown in and linking to the other. Each row
draws its data flow as a fork -- sources fanning into the documented system, targets fanning
out, the interface on each wire -- in plain HTML and CSS. Not Mermaid or PlantUML: one diagram
per row would mean a vendored script or 78 renders per page, for a shape CSS draws exactly.

**Stage 3 -- diagrams. (done)**
`diagram/`: the WBS, mind map and JSON views per root entity, plus the system-flow view, all
driven by the same `CatalogFilter` as the browse list. Colouring by system -- 1.x's
"Einfärben" -- works against any declared system rather than a compiled-in enum.

Two tabs, because they answer two questions, and each has a **web** view and a **diagram**
view, switched inside the tab. The switch keeps what the two views share: in Data flow,
everything (both views take the same systems and modes); in Attributes, the filter as the
other view can show it -- the list's entity becomes its root's tree and its system a system
marked on the trees, and the diagram's style, trees and marks, which the list has no use for,
are left behind. The web view is the default:
HTML has no size limit, where a diagram has to cap its boxes and ask for a selection first.

- **Attributes**: the web view is the browse list, `/catalog`, which is the home page; the
  diagram view is `/diagrams`.
- **Data flow**: the web view is `/flow`; the diagram view is `/flow/diagram`.

The diagram pages:

- **`/diagrams`** -- the attributes, one tree per root entity, all of them on
  one page as 1.x's landing page had it (`entity=` narrows it to some). Any number of systems
  can be marked (`sys=`, repeatable, optionally narrowed by `tm=` to one transfer mode): each
  attribute that reaches one gets one coloured square per marked system. A square per system
  rather than a fill per node, because a node has one fill and an attribute often reaches
  several of the systems being compared. Pastel system colours are darkened for the squares
  (`Colors.marker`) so they show on white; the sidebar draws its key with the same function.
- **`/flow/diagram`** -- the documented system and the systems ticked in the sidebar, and what
  moves between them. Its sidebar offers systems and transfer modes only. It draws nothing
  until a system is ticked: every system at once is too dense to read.

The data flow's web view, `/flow`, shares that sidebar and shows every system when none is
ticked. The flow has a star's shape -- every flow runs between the documented system and one
other -- so it is the list's fork one level up: sources in a column on the left, targets on
the right, the documented system between them, wires in CSS. Each system lists its entities,
and each entity opens (a native `<details>`) to its attributes, none cut off. No script: a
layout engine would only be needed for lines between arbitrary boxes, which a star never has.

Transfer modes label the forks, not the boxes. A mode is worded from the documented system's
side, so "Inbound" as a heading inside the KIS read as a property of the KIS; on the fork
into the documented system it reads as it does on the diagram's arrows. Origins are on no
wire, so they label no fork: an attribute that comes into existence in a system is marked
with a dot there instead.

The first rewrite had the flow diagram as a fourth "kind" on the attribute page. It shared
that page's entity and tag filters, and its "colour by" control -- which the flow diagram
ignored, so ticking a system there changed nothing and every system was drawn anyway.
`/diagrams?kind=flow` now redirects to `/flow/diagram`.

SVG is **inlined** into the page, not referenced with `<img src>`, so the links PlantUML puts
in the diagram work as ordinary page links: click an attribute in the picture and you land on
its page. `/diagram.svg` and `/diagram.puml` export the same thing for a report or for pasting
into PlantUML.

The disk cache is gone: no `svg/` tree, no tag bitmask in filenames, no `storeAndClear()`
deleting everything on each write. An in-memory map keyed by the request replaces all of it,
and is rebuilt when the data reloads so a cached picture cannot outlive its data.

**Stage 4 -- editing.**
Write back to the data directory, validating before every write so an invalid catalog can never
be saved. Optionally commit each change, making the audit trail automatic.

**Bulk assignment. (done)**
The last thing 1.x could do that the rewrite could not. On the browse page: tick attributes,
or apply to everything the current filter matches, then add or remove a tag or a flow.

Deliberately *not* 1.x's semantics. `TagServlet` read "checked" as "should have these tags"
and swept the whole catalog on submit, removing the tags from everything unchecked -- safe
only because 1.x always rendered every item. Here the list is filtered, so the same rule
would silently strip tags from attributes the person could not see. Add and remove are
separate actions on exactly the items named, and "all N matching" is resolved from the filter
on the server rather than trusted from the form.

Operations are idempotent: adding a tag an item already carries, or a flow it already has, is
skipped. Otherwise one already-correct attribute in a batch of thirty would fail the whole
operation under rule C9. The batch is validated and written once, so it is one commit and one
all-or-nothing decision.

**Stage 5 -- retire the 1.x prototype. (done)**
Deleted once the generators were ported and the owner signed off. It survives in the Git
history, and its catalog survives as a test fixture: `LegacyFileMigrationTest` migrates the
real 1.x file on every build, so the migration path stays exercised against something other
than a hand-written example.

## Known gaps after stage 4

- No authentication. `--writable` should only be pointed at a port you control; anyone who
  can reach it can edit. Putting it behind something is a deployment decision, not a code one.
- One writer at a time, enforced by a lock plus the revision check. Two people editing
  different attributes still serialise, and the second gets a 409 rather than a merge. At this
  scale that is the right trade; a merge would need per-item revisions.
- Definition ids cannot be renamed in the UI. The catalog refers to them, so a rename means
  rewriting every reference in both files together; labels change freely.
- No undo beyond Git. With `--git` every change is a commit, so `git revert` is the undo;
  without it there is none.
- Diagrams are static layouts. Nodes cannot be dragged and layouts cannot animate; that would
  need a client-side renderer against the JSON endpoint, which is the reason the endpoint
  exists. What is here is clickable and filterable, which covers the documentation job.
- The flow view caps each box at twelve attributes. Beyond that the picture stops being
  readable, so it says "+N" and expects the filter to be used.
- `Messages` covers German and English. A domain declaring another language gets English
  chrome with localised content, which is correct but not complete.
- No pagination. At 78 attributes the full list is fine; a catalog in the thousands would want
  it, and the facet counts already give the shape of the data.
- Filtering recomputes facet counts per request. Trivial at this size; memoise if it ever
  shows up in a profile, not before.

## Candidate rules not yet implemented

- translation coverage per item across `documentation` (warning), so gaps are visible
- orphan detection: a domain concept no catalog item references (warning)
- a `--format json` CLI output, for an agent to consume findings programmatically
