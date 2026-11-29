# The metamodel

Two documents. A **domain definition** is the vocabulary; a **catalog** is the data written in
that vocabulary. Separating them is what makes the tool reusable: a different domain is a
different domain file, not a different build.

```
domain definition  (*.domain.yaml)      catalog  (*.catalog.json)
  entities ........ what attributes        items ..... documented attributes
                    describe                 label ... display text per language
  transferModes ... the channel data         entities  which entities it describes
                    moves through            tags ..... filters
  edgeTypes ....... how a transfer is        documentation  prose, per language
                    realised                 flows ... where it comes from / goes to
  systems ......... where data comes
                    from and goes to
  tags ............ cross-cutting filters
  docTypes ........ kinds of prose
  centralSystem ... the system
                    being documented
```

Every definition, and the domain itself, may carry a `note`: the maintainer's reasoning --
why a mode exists, which label is still a placeholder. It is plain text in one language, not
a `label`-style map, because it is written for whoever maintains the vocabulary. It replaces
the YAML comments the domain file used to carry, which no program can write back.

`centralSystem` names the system this catalog is about. Transfer direction only means
anything relative to it: `IN` is into that system, `OUT` is out of it. 1.x hardcoded the
string `"LIMS"` inside `DataNodeGenerator`, which is one reason it could only ever document
a single installation.

## Where it came from

Every concept above was a Groovy enum in 1.x:

| 1.x | now |
| --- | --- |
| `enum DataEntity` + `descriptionGerman`/`descriptionEnglish` | `entities[]` with a `label` map |
| `enum DataNode.Type` + `color` + four `default*` fields | `systems[]` with `color` and `defaultEdges` |
| `enum DataEdge` | `edgeTypes[]` |
| `enum Tag` + PlantUML emoji markup | `tags[]` with a literal `icon` |
| `enum DataNode.TransferMode` | `transferModes[]` with an explicit `direction` |
| `Documentation.DocType` | `docTypes[]` |
| `messages_de.properties` (German only) | `label` maps, in every declared language |

## Shape changes in the catalog, and why

- `name` -> `id`; `descriptions: [{lang, desc}]` -> `label: {lang: text}`. A map instead of a
  list removes the find-by-language scan that appeared in a dozen places.
- `documentation: [{lang, docItems: [...]}]` -> a flat `documentation: [{lang, type, value}]`.
  One level instead of two; a `.filter()` replaces bespoke parsing.
- `dataNodes: {MODE: [node]}` -> `flows: [{mode, system, ...}]`. A flat list with the mode as
  a field, so load-time merging of duplicate entries (`dataNodeMergeHelper`) is unnecessary --
  and two flows for one mode+system is now an error (C9) rather than a silent merge that hid
  conflicting values.
- `docItem.reference` -> `documentation[].entity`, which says what it refers to.

## One subtlety worth knowing

`flow.entities` **empty means "all of the item's entities"**. This wildcard is inherited from
1.x's `DataNode.hasEntity`, and kept because most flows apply to every entity an attribute
appears on, so listing them would be noise. A non-empty list must only name entities the item
declares -- rule C5 below.

## Origins and transfers

A transfer mode is either a **transfer** -- the flow names the system the value moves
between the documented system and (`IN`, `OUT`) -- or an **origin**, declared with
`origin: true` -- the flow names the system the value comes into existence *in* (`MANUAL_IN`:
typed in by hand; `DERIVED`: computed in place). An origin can be in any system, documented
or not. A ward typed into the KIS and sent over HL7 is two flows:

```json
{ "mode": "MANUAL_IN", "system": "KIS", "from": "MANUAL_ENTRY", "to": "NONE" },
{ "mode": "IN",        "system": "KIS", "from": "HL7_V2",       "to": "NONE" }
```

The flag is what makes `{MANUAL_IN, KIS}` mean one thing. Without it, it could equally have
read "copied by hand from the KIS into the LIMS". The flow page draws an origin as a folder
inside the system it happens in, with no arrow; a transfer as a folder with an arrow to the
documented system. A migrated 1.x domain declares no origins (`tools/import-domain.groovy`
does not guess one); a mode on any system other than the documented one is then drawn as a
transfer.

## Rules

Checked by `Validator`, beyond what binding a document can express. Codes are permanent: tests and
CI output reference them, so they are never renumbered or reused.

### Domain

| Code | Rule |
| --- | --- |
| D1 | concept ids are unique within their kind (the same id may appear in two kinds -- the biobank domain has `MANUAL_IN` as both a transfer mode and an edge type) |
| D2 | entity parent references resolve |
| D3 | the entity hierarchy is acyclic (a DAG; several parents are allowed) |
| D4 | `defaultEdges` names a declared transfer mode and a declared edge type |
| D5 | every label covers every declared language (a warning: a missing translation falls back to another language, and declaring a new language must not block every save until all of it is translated) |
| D6 | `defaultLanguage` is one of `languages` |
| D7 | concept ids are UPPER_SNAKE_CASE |
| D8 | system colours are 6-digit hex |
| D9 | language codes look like `de` or `de-AT` |
| D10 | `centralSystem` references a declared system |

### Catalog

| Code | Rule | |
| --- | --- | --- |
| C1 | item ids are unique | error |
| C2 | item entity references resolve | error |
| C3 | tag references resolve, on items and on documentation entries | error |
| C4 | flow `mode`, `system`, `from`, `to` and `entities` resolve | error |
| C5 | a flow only names entities the item declares | error |
| C6 | documentation `type`, `lang` and `entity` resolve, and the entity is one the item declares | error |
| C7 | the catalog's `domain` matches the loaded domain | error |
| C8 | item labels cover every declared language | **warning** |
| C9 | no two flows share a mode and system | error |
| C10 | item ids start with a letter and use only letters, digits, `_`, `.`, `-` | error |
| C11 | a documentation entry has text | error |
| C12 | an item declares at least one entity | error |
| C13 | a value originating outside the documented system has an inbound flow, for each entity the origin covers | **warning** |

C13 is a warning for the same reason: an origin entered before its inbound flow is
unfinished work, not broken data. The inbound flow may come from any system, not only the
one the value originates in: flows are recorded relative to the documented system, so a value
typed into the KIS and passed on through the DIZ is an inbound flow from the DIZ, and nothing
in the catalog could tie it back to the KIS. "Inbound" means a transfer mode whose direction
is not `out`; an undirected transfer counts.

C8 is a warning on purpose: a catalog is curated over time, and failing a build over an
untranslated attribute would make the tool unpleasant to actually use. Errors mean the data
cannot work; warnings mean it is merely incomplete.

### Format rules live here, not in the parser

D7, D8, D9 and C10 check shapes a schema language would normally enforce while parsing. They
are rules instead, because the validator **collects** every finding in one pass while a parser
dies on the first. Fixing a freshly migrated catalog one error per run would be miserable.

### Why C5 exists

The 1.x sample catalog declared `SAMPLE_ID` on `MASTER_SAMPLE` and `ALIQUOT` but scoped all
three of its flows to `PATIENT`. Because `hasEntity` only matched the entity being rendered,
none of those flows could ever appear. That particular file was stripped-down dummy data, so it
is not evidence of anything in a real catalog -- but it is the shape of mistake that
accumulates in any hand-curated catalog, it is invisible without a checker, and it costs
nothing to detect. The migration preserves and reports it; a test pins the shape.
