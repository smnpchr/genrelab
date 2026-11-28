# Data directories

The tool reads a **data directory** at runtime. It is not part of the build, and the
repository ships only a synthetic example.

```
<data-dir>/
  <name>.domain.yaml     exactly one -- the vocabulary
  <name>.catalog.json    exactly one -- the documented attributes
```

YAML for the domain because it is written by hand and comments are valuable there. JSON for
the catalog because the editor rewrites it, and round-tripping YAML without destroying
comments is a problem not worth having.

## Keeping real data out of this repository

GenreLab 1.x stored `metaData.json` inside `app/src/main/resources`, so the documented data was
compiled into the artifact. That is why the committed copy had to be stripped of internal
information before the project could be published -- the coupling, not the data, was the
problem.

Now:

- `data/example/` and `data/minimal/` are synthetic, public, and what the tests run against.
  Keep them that way. Every directory under `data/` is validated by `./gradlew check`, so a
  new fixture is covered automatically.
- A real catalog lives **outside this repository**: a private Git repository, or a local
  folder. `data/local/` and `data/private/` are gitignored for convenience.
- Nothing in `model/` may hard-code a path to, or an assumption about, a real catalog.

## The two shipped fixtures

| | |
| --- | --- |
| `data/minimal/` | Five items: the output of migrating the 1.x sample. Small enough to read in full when debugging the loader. |
| `data/example/` | ~78 attributes over 16 entities and 9 systems, modelled on the publicly documented MII Kerndatensatz. The realistic development posture: big enough to exercise filtering, diagram layout and performance. |

`data/example/` is **illustrative, not normative**. It is built from public MII concepts and
contains nothing from any real installation, but it is not generated from the official FHIR
profiles, and module coverage and element names are approximations. For anything
authoritative, see the MII implementation guides and the FHIR packages published under
`de.medizininformatikinitiative.kerndatensatz.*`.

It deliberately leaves three items with German-only labels, so the `C8` warning path stays
visible while developing the UI. Those items say so in their `meta`.

Check before committing:

```
git status --short data/
```

## Migrating a 1.x catalog

```
./gradlew :model:run --args="migrate /path/to/metaData.json /path/to/out.catalog.json BIOBANK"
./gradlew :model:run --args="validate /path/to/data-dir"
```

The migration is faithful by design: it converts the shape, reports anything that looks wrong,
and changes nothing. Expect to then fix what `validate` reports -- that is the point, and those
findings are real problems 1.x could not surface.

## Editing

```
./gradlew :web:run --args="--data /path/to/private-data --writable --git"
```

`--writable` is off by default. With it, attributes can be created, edited, renamed and
deleted in the browser. Every write is validated before it lands, so the file on disk always
loads; an edit that would break a rule is refused with the rule named and nothing is written.

`--git` commits each save to the data directory's repository, which is what makes the audit
trail automatic. It requires `--writable` and a Git repository; if either is missing the save
still succeeds and the missing commit is reported.

Only the catalog is edited. The domain file stays hand-written, because its comments carry the
reasoning behind the vocabulary.

## Validating a private directory

```
./gradlew :model:run --args="validate /path/to/private-data"
```

Exit codes: `0` valid, `1` the data is unusable, `2` the command line was wrong.

## The wildcard, which is easy to misread

`flow.entities` being **empty means "all of the item's entities"**, not "none". This is
inherited from 1.x's `DataNode.hasEntity` and kept because most flows apply to every entity an
attribute appears on. A non-empty list must only name entities the item declares (rule C5).
