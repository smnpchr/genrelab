# GenreLab

An information system that documents the **attributes of a domain as metadata**, and shows
where each attribute originates, which systems it flows to, and how.

Written for biobanking -- patients, samples, aliquots, diagnoses, consent -- but the domain
itself is data, so it describes any domain with the same shape: things, attributes of those
things, and systems those attributes move between.

> **Status: rewrite in progress.** The metamodel (`packages/model`) is current and tested. The
> API, the UI and the diagrams are not built yet; `app/` is the 1.x Groovy prototype, kept as
> a reference. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the plan.

## Quick start

```bash
npm install
npm run check              # typecheck + tests + validate the example data
npm run validate           # validate data/example on its own
```

## What it models

A **domain definition** is the vocabulary: the entities attributes can describe, the systems
data moves between, the interface kinds those transfers use, and the tags you filter by. A
**catalog** is the documented attributes, written in that vocabulary.

```yaml
# data/example/biobank.domain.yaml  (excerpt)
entities:
  - id: MASTER_SAMPLE
    label: { de: Stammprobe, en: Master sample }
systems:
  - id: KIS
    label: { de: KIS, en: HIS }
    color: "#FFE4E1"
    defaultEdges: { IN: PROP_INTERFACE, OUT: NONE }
```

```json
// data/example/biobank.catalog.json  (excerpt)
{
  "id": "SAMPLE_ID",
  "label": { "de": "Proben-ID", "en": "Sample ID" },
  "entities": ["MASTER_SAMPLE", "ALIQUOT"],
  "flows": [{ "mode": "IN", "system": "KIS", "from": "PROP_INTERFACE", "to": "NONE" }]
}
```

Both are validated, and cross-references between them are checked by rule -- see
[docs/METAMODEL.md](docs/METAMODEL.md).

## Your own data

The data directory is a runtime input, never part of the build, so a real catalog stays out
of this repository. Migration from a 1.x `metaData.json` is one command. See
[docs/DATA.md](docs/DATA.md).

## Documentation

| | |
| --- | --- |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | the stack decision, what was rejected, the staged plan |
| [docs/METAMODEL.md](docs/METAMODEL.md) | the two documents, the shape changes from 1.x, the rules |
| [docs/DATA.md](docs/DATA.md) | data directories, keeping real data private, migrating |
| [CLAUDE.md](CLAUDE.md) | conventions for agents maintaining this repository |

## Licence

MIT.
