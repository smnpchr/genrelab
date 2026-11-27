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

- `data/example/` is synthetic, public, and what the tests run against. Keep it that way.
- A real catalog lives **outside this repository**: a private Git repository, or a local
  folder. `data/local/` and `data/private/` are gitignored for convenience.
- Nothing in `model/` may hard-code a path to, or an assumption about, a real catalog.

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

## Validating a private directory

```
./gradlew :model:run --args="validate /path/to/private-data"
```

Exit codes: `0` valid, `1` the data is unusable, `2` the command line was wrong.

## The wildcard, which is easy to misread

`flow.entities` being **empty means "all of the item's entities"**, not "none". This is
inherited from 1.x's `DataNode.hasEntity` and kept because most flows apply to every entity an
attribute appears on. A non-empty list must only name entities the item declares (rule C5).
