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
```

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

## Rules

Checked by `validate.ts`, beyond what the schemas can express. Codes are permanent: tests and
CI output reference them, so they are never renumbered or reused.

### Domain

| Code | Rule |
| --- | --- |
| D1 | concept ids are unique within their kind (the same id may appear in two kinds -- the biobank domain has `MANUAL_IN` as both a transfer mode and an edge type) |
| D2 | entity parent references resolve |
| D3 | the entity hierarchy is acyclic (a DAG; several parents are allowed) |
| D4 | `defaultEdges` names a declared transfer mode and a declared edge type |
| D5 | every label covers every declared language |
| D6 | `defaultLanguage` is one of `languages` |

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

C8 is a warning on purpose: a catalog is curated over time, and failing a build over an
untranslated attribute would make the tool unpleasant to actually use. Errors mean the data
cannot work; warnings mean it is merely incomplete.

### C5 is not hypothetical

The 1.x sample catalog declared `SAMPLE_ID` on `MASTER_SAMPLE` and `ALIQUOT`, but scoped all
three of its flows to `PATIENT`. Because `hasEntity` only matched the entity being rendered,
**none of those flows ever appeared anywhere** -- a copy-paste from the item above it that the
old code had no way to detect. The migration preserves it and reports it; the test suite pins
the shape so the rule cannot regress.
