# GenreLab

An information system that documents the **attributes of a domain as metadata**, and shows
where each attribute originates, which systems it flows to, and how.

Written for biobanking -- patients, samples, aliquots, diagnoses, consent -- but the domain
itself is data, so it describes any domain with the same shape: things, attributes of those
things, and systems those attributes move between.

> **Status: the rewrite is complete.** The metamodel (`model/`), diagrams (`diagram/`) and
> the UI with its JSON API and editing (`web/`) are current and tested. The 1.x Groovy
> prototype has been removed; see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how this
> got here and what is still missing.

## Quick start

Needs a JDK 21. Nothing else -- no Node, no npm, no database, no Graphviz.

```bash
./gradlew check                                        # compile + tests + validate the fixtures
./gradlew :web:run                                     # browse at http://127.0.0.1:8080
./gradlew :web:run --args="--writable --git"           # ...and edit, committing each change
cp genrelab.example.yaml genrelab.yaml                 # optional: settings in a file, not options
./gradlew :model:run --args="validate data/example"    # validate one data directory
```

The UI gives you faceted filtering over entity, tag, system and transfer mode, full-text
search, an attribute page showing where each value comes from and goes to, a page describing
the domain's own vocabulary, and **diagrams**: a work-breakdown tree, a mind map, a JSON view
and a system data-flow picture, all driven by the same filter as the list and all clickable.
Every one of those URLs also serves JSON -- append `?format=json` or send
`Accept: application/json` -- and diagrams additionally export as `/diagram.svg` and
`/diagram.puml`.

Diagrams are PlantUML, rendered in-process with `!pragma layout smetana`, so **no Graphviz
install is needed**.

Editing is off unless you pass `--writable`. Attributes can be edited one at a time, or in
bulk from the browse page: tick some, or apply to everything the current filter matches, then
add or remove a tag or a data flow. Every write is validated before it lands, so the
catalog on disk always loads and always satisfies every rule; writes are atomic and
byte-stable, and `--git` commits each change so the history is kept without anyone having to
remember.

## What it models

A **domain definition** is the vocabulary: the entities attributes can describe, the systems
data moves between, the interface kinds those transfers use, and the tags you filter by. A
**catalog** is the documented attributes, written in that vocabulary.

```yaml
id: MII_BIOBANK                 # data/example/mii.domain.yaml, excerpt
centralSystem: BIOBANK_LIMS
entities:
  - id: SPECIMEN
    label:
      de: Bioprobe
      en: Biospecimen
systems:
  - id: KIS
    label:
      de: KIS
      en: HIS
    color: "#FFE4E1"
    defaultEdges:
      IN: HL7_V2
      OUT: NONE
transferModes:
  - id: MANUAL_IN
    label:
      de: Manuelle Eingabe
      en: Manual input
    direction: in
    origin: true
    note: "An origin, not a transfer: the flow names the system the value is typed *into*. ..."
```

`centralSystem` is the system being documented; `IN` and `OUT` are relative to it. The file is
written by the tool in one canonical form, so reasoning goes in `note` fields, not comments.

```json
// data/example/mii.catalog.json  (excerpt)
{
  "id": "SPECIMEN_TYPE",
  "label": { "de": "Probenart", "en": "Specimen type" },
  "entities": ["SPECIMEN", "ALIQUOT"],
  "tags": ["KDS_EXTENSION", "MANDATORY", "TISSUE", "LIQUID"],
  "flows": [{ "mode": "OUT", "system": "DIZ", "from": "NONE", "to": "FHIR_REST" }]
}
```

Everything in the domain file was a compiled-in Groovy `enum` in 1.x. Both documents are
validated, and cross-references between them are checked by rule -- see
[docs/METAMODEL.md](docs/METAMODEL.md).

## The shipped fixtures

Two, both synthetic and safe to publish:

- **`data/example/`** -- ~78 attributes over 16 entities and 9 systems, modelled on the
  publicly documented [MII Kerndatensatz](https://www.medizininformatik-initiative.de/):
  person, encounter, diagnosis, oncology, laboratory, medication, consent and biospecimen,
  flowing between a hospital information system, laboratory and pathology systems, a cancer
  registry, consent management, a data integration centre (DIZ) and the national research data
  portal. Illustrative, not a normative reproduction of the standard.
- **`data/minimal/`** -- five items, for debugging the loader.

## Your own data

The data directory is a runtime input, never part of the build, so a real catalog stays out of
this repository. Migration from a 1.x `metaData.json` is one command. See
[docs/DATA.md](docs/DATA.md).

## Dependencies

Deliberately few, and verified. `gradle/verification-metadata.xml` pins a SHA-256 for every
artifact in the build, so a substituted jar fails it. Runtime: PlantUML, Jackson, snakeyaml, jmustache.
Nothing is fetched from a CDN at runtime.

## Documentation

| | |
| --- | --- |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | the stack decision, what was rejected, the staged plan |
| [docs/METAMODEL.md](docs/METAMODEL.md) | the two documents, the shape changes from 1.x, the rules |
| [docs/DATA.md](docs/DATA.md) | data directories, keeping real data private, migrating |
| [CLAUDE.md](CLAUDE.md) | conventions for agents maintaining this repository |

## Licence

Apache License 2.0 -- see [LICENSE](LICENSE) and [NOTICE](NOTICE).

Every runtime dependency is permissively licensed too. PlantUML in particular is the
`plantuml-asl` artifact, its Apache-2.0 distribution, rather than the default GPL one;
keep it that way, or a distributed jar falls under the GPL.
