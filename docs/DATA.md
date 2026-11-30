# Data directories

The tool reads a **data directory** at runtime. It is not part of the build, and the
repository ships only a synthetic example.

```
<data-dir>/
  <name>.domain.yaml     exactly one -- the vocabulary
  <name>.catalog.json    exactly one -- the documented attributes
```

YAML for the domain because people still read and diff it most, JSON for the catalog because
it is large and regular. Both are written by the tool in one canonical form (`format` produces
it). Neither carries comments: the domain's reasoning lives in `note` fields on the domain and
on any definition, which survive a save where a YAML comment would not.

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

It deliberately leaves three items with German-only labels, so `validate` and `./gradlew check`
always exercise the `C8` warning path. The web UI shows errors only, never warnings. Those items say so in their `meta`.

Check before committing:

```
git status --short data/
```

## Migrating from GenreLab 1.x

Two things have to move, and they come from different places. The **catalog** was already
data, in `metaData.json`. The **vocabulary** was not: it lived in Groovy enums
(`DataEntity`, `DataNode.Type`, `DataEdge`, `Tag`, `TransferMode`, `Documentation.DocType`).

Both are automated. Nothing has to be transcribed by hand.

### 1. The domain, from the compiled enums

```
./gradlew importDomain \
    -Pclasses=/path/to/1x/build/classes/groovy/main \
    -Pout=mydata/biobank.domain.yaml \
    -Pmessages=/path/to/messages_de.properties \
    -PdomainId=BIOBANK -PcentralSystem=LIQUID_LIMS
```

`-Pclasses` takes a full classpath, not just one directory -- a 1.x build needs its own
dependencies present to load. `-Pmessages` is optional but worth giving: doc types and
transfer modes carried no labels in the enums, only in the bundle.

Labels, colours, the entity hierarchy and the default edges all come out of the enum fields.
Four things cannot, and each is listed as a `TODO` in the generated domain's `note`:

| not in the enums | why |
| --- | --- |
| transfer mode direction | 1.x's `TransferMode` was a bare enum; direction lived in a `switch` in `DataNodeGenerator`. The four known values are mapped; anything else is written as `none`. |
| `centralSystem` | 1.x hardcoded the string `"LIMS"`, which was not a `DataNode.Type` value. Pass `-PcentralSystem`. |
| English labels | 1.x shipped no `messages_en`, so the German text is copied and every instance is flagged. |
| tag icons | stored as PlantUML markup (`<:test_tube:>`), which would render as literal text. Replace with the glyph. |

Read the TODO list in the note and fix what it lists before going further, then put the file
in canonical form:

```
./gradlew :model:run --args="format mydata/biobank.domain.yaml"
```

### 2. The catalog

```
./gradlew :model:run --args="migrate /path/to/metaData.json mydata/biobank.catalog.json BIOBANK"
./gradlew :model:run --args="validate mydata"
```

The migration is faithful by design: it converts the shape, reports anything that looks wrong,
and changes nothing. Expect to then fix what `validate` reports -- that is the point, and those
findings are real problems 1.x could not surface.

## Server settings

Settings can be kept in a YAML file instead of on the command line:

```
cp genrelab.example.yaml genrelab.yaml     # then edit it
./gradlew :web:run
```

`genrelab.yaml` is picked up from the directory the server starts in -- the repository root,
for `./gradlew :web:run` -- and is ignored by Git, because it names where the real data is.
`--config <file>` uses another file instead. A relative `data` path is relative to the file.

The command line overrides the file, which overrides the defaults. An unknown key or a value
of the wrong type stops the server with a message. The file is read once, at startup.

By default every diagram is drawn twice, light and dark. The page shows the one that matches
the browser's light or dark setting, and offers both as SVG downloads. Each page therefore
carries every diagram twice; `darkDiagrams: false` (or `--no-dark-diagrams`) draws only the
light one. `--dark-diagrams` turns it back on over a file that turns it off.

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

### A read-only server for others, an editing server for you

Two servers can share one data directory:

```
./gradlew :web:run --args="--data /path/to/private-data --read-only --host 0.0.0.0 --port 8080"   # the network
./gradlew :web:run --args="--data /path/to/private-data --writable --port 8081"                   # this machine
```

Keep `--read-only` on the network server: without it, a `genrelab.yaml` with `writable: true`
would make that server editable too.

Every server looks at its data files at most every two seconds, on a page request, and
reloads when their contents changed, so the read-only one shows a save within moments, with
no restart. The same goes for a file edited by hand. A file that no longer loads -- a hand
edit half done -- leaves the last good version served and is reported once on the console;
the next change is tried again. Saves replace a file by an atomic move where the filesystem
supports one, so a server does not read a save half-written.

A save is checked against the data its form was built from -- the catalog and the domain,
because each is validated against the other: if either changed since the page was loaded --
another server saved, the vocabulary was edited, or a file was edited by hand -- it is
refused, and the page has to be reloaded first. Nothing is overwritten that the person saving
never saw.

Keep the editing server on `127.0.0.1`: there is no login, so anyone who can reach it can edit.

### Editing the domain

On a writable server the Model page edits the vocabulary: every entity, system, tag, transfer
mode, interface kind and documentation type has an edit link, each section a link for a new
one, and the domain itself an "Edit domain" button. A save is validated together with the
catalog, so deleting a tag still on attributes is refused with those attributes linked, and
nothing is written. Ids are fixed once created; labels, descriptions, colours, default
interfaces and notes change freely.

A language is added under "Edit domain" by adding its code to the languages. Every form then
has a field for it; until a definition is translated its label falls back to another language,
and `validate` lists what is missing (D5, a warning). A language is removed the same way, which
is refused while documentation in that language exists (C6). Labels in a removed language are
kept in the file, not dropped, when their definition is next saved.

The domain file is written in canonical form, and has no comments: the reasoning behind a
definition goes in its `note`, which the Model page shows under it. A domain file that still
has comments is not rewritten -- the save is refused, listing them -- until they are moved
into notes, or dropped with `./gradlew :model:run --args="format <file> --force"`. The file can
still be edited by hand; run `format` on it afterwards.

## Keeping a catalog diff-friendly

```
./gradlew :model:run --args="format <catalog.json>"
```

Rewrites a catalog exactly as the editor would. Worth running once on any catalog produced by
hand or by another tool: until then the first edit through the UI reformats the whole file and
buries a one-line change in a thousand-line diff. After it, every diff shows only what
changed. The shipped fixtures are kept canonical by a test.

## Validating a private directory

```
./gradlew :model:run --args="validate /path/to/private-data"
```

Exit codes: `0` valid, `1` the data is unusable, `2` the command line was wrong.

## The wildcard, which is easy to misread

`flow.entities` being **empty means "all of the item's entities"**, not "none". This is
inherited from 1.x's `DataNode.hasEntity` and kept because most flows apply to every entity an
attribute appears on. A non-empty list must only name entities the item declares (rule C5).
