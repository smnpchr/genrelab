/*
 * Write a 2.x domain definition from the enums of a compiled GenreLab 1.x build.
 *
 * The 1.x vocabulary lived in Groovy enums, and almost all of it is still there in the
 * compiled classes as ordinary fields: labels, colours, parent references, default edges.
 * So this loads the classes and reads them. It does not parse source, and it does not ask
 * anyone to fill in a skeleton -- transcription by hand is how the first domain file was
 * made, and it is exactly the step this removes.
 *
 * Written in Groovy because the 1.x classes are Groovy: the runtime has to be on the
 * classpath to load them at all, so using the language costs nothing and reads their
 * properties directly instead of through reflection ceremony.
 *
 * Run through Gradle, which puts Groovy and the legacy classes on the classpath:
 *
 *   ./gradlew importDomain -Pclasses=<1.x classes dir or jar> -Pout=<file.yaml> \
 *                          [-Pmessages=<messages_de.properties>] \
 *                          [-PdomainId=BIOBANK] [-PcentralSystem=LIQUID_LIMS]
 *
 * What it cannot read, and says so in the output:
 *   - transfer mode direction. 1.x's TransferMode is a bare enum; direction lived in a
 *     switch in DataNodeGenerator. The four known values are mapped below; anything else
 *     is written as `none` with a TODO.
 *   - centralSystem. 1.x hardcoded the string "LIMS" in DataNodeGenerator, and it was not a
 *     DataNode.Type value at all. Pass -PcentralSystem, or the first system is used.
 *   - labels for doc types and transfer modes, which carried none; those come from the
 *     message bundle when -Pmessages is given.
 *   - English, for anything whose label came from the bundle: 1.x shipped no messages_en,
 *     so the German text is copied and every instance is listed as a TODO.
 *
 * Verifying it (there is no automated test, because that would need real 1.x classes --
 * `./gradlew check` only proves this file still compiles):
 *
 *   1. extract the 1.x model, generator and AppContext sources from the history at d1cd5b4
 *      -- not the frontend package, which drags in Jetty and is not needed
 *   2. compile them against groovy-all 5.1.3, logback-classic and plantuml
 *   3. run this against the result and compare with data/minimal/biobank.domain.yaml
 *
 * Done once, in the commit that added this. Every id set matched -- 11 entities, 3 systems,
 * 7 edge types, 5 tags, 4 transfer modes, 3 doc types -- as did the hierarchy and every
 * colour. The only differences were English labels, and in each case this script was the
 * more faithful of the two: the hand-written file had quietly invented "HIS" for KIS and
 * names for three tags that 1.x never labelled at all.
 */

// ---------------------------------------------------------------------------------------
// Arguments
// ---------------------------------------------------------------------------------------

def todos = []

def options = [:]
for (int i = 0; i < args.length - 1; i++) {
    if (args[i].startsWith("--")) {
        options[args[i].substring(2)] = args[i + 1]
    }
}

def outPath = options["out"]
if (!outPath) {
    System.err.println("usage: import-domain.groovy --out <file.yaml> [--messages <f>] " +
            "[--domain-id ID] [--central-system ID]")
    System.exit(2)
}
def domainId = options["domain-id"] ?: "BIOBANK"

// ---------------------------------------------------------------------------------------
// The 1.x classes. Hardcoded on purpose: this converts one specific legacy format.
// ---------------------------------------------------------------------------------------

def load = { String name ->
    try {
        return Class.forName(name, true, this.class.classLoader)
    } catch (ClassNotFoundException missing) {
        System.err.println("cannot find ${name} on the classpath.")
        System.err.println("Pass -Pclasses=<directory or jar holding the compiled 1.x classes>.")
        System.exit(1)
    }
}

def entityClass = load("org.genrelab.model.DataEntity")
def systemClass = load("org.genrelab.model.DataNode\$Type")
def modeClass = load("org.genrelab.model.DataNode\$TransferMode")
def edgeClass = load("org.genrelab.model.DataEdge")
def tagClass = load("org.genrelab.model.Tag")
def docTypeClass = load("org.genrelab.model.Documentation\$DocType")

// ---------------------------------------------------------------------------------------
// Optional message bundle, for the labels the enums do not carry
// ---------------------------------------------------------------------------------------

def messages = new Properties()
if (options["messages"]) {
    def file = new File(options["messages"] as String)
    if (!file.exists()) {
        System.err.println("messages file not found: ${file}")
        System.exit(1)
    }
    // 1.x bundles are ISO-8859-1 with \\uXXXX escapes, which Properties.load handles.
    file.withInputStream { messages.load(it) }
    System.err.println("read ${messages.size()} message(s) from ${file.name}")
}

// ---------------------------------------------------------------------------------------
// Colour names -> hex (rule D8 wants hex, 1.x stored X11 names)
// ---------------------------------------------------------------------------------------

def cssColors = new Properties()
def colorFile = new File("tools/css-colors.properties")
if (colorFile.exists()) {
    colorFile.withInputStream { cssColors.load(it) }
} else {
    System.err.println("warning: ${colorFile} missing; colour names cannot be converted")
}

def toHex = { String value, String systemId ->
    if (!value) {
        todos << "system ${systemId}: no colour in 1.x; a placeholder was written"
        return "#CCCCCC"
    }
    if (value ==~ /(?i)#[0-9a-f]{6}/) {
        return value.toUpperCase()
    }
    def hex = cssColors.getProperty(value.toLowerCase().replaceAll("[^a-z]", ""))
    if (hex) {
        return hex
    }
    todos << "system ${systemId}: colour '${value}' is not a known CSS name; a placeholder was written"
    return "#CCCCCC"
}

// ---------------------------------------------------------------------------------------
// YAML emission. Hand-rolled for a readable file; the section comments are dropped at the
// end, and the provenance and the TODO list become the domain's `note` field, because the
// editor rewrites the domain file and a comment would not survive the first save.
// ---------------------------------------------------------------------------------------

def scalar = { Object value ->
    def text = value == null ? "" : value.toString()
    // Quote anything that YAML would read as something other than a plain string.
    if (text.isEmpty() || text ==~ /[\s].*|.*[\s]/ || text ==~ /[-?:,\[\]{}#&*!|>'"%@`].*/
            || text.contains(": ") || text.contains(" #")
            || text.toLowerCase() in ["true", "false", "null", "yes", "no", "on", "off", "~"]
            || text ==~ /-?\d+(\.\d+)?/) {
        return '"' + text.replace("\\", "\\\\").replace('"', '\\"') + '"'
    }
    return text
}

/*
 * 1.x shipped no English message bundle, so for anything whose label came from the bundle
 * the only text available is German. Writing it under `en:` unflagged would ship German
 * labelled as English, which is worse than an obvious gap -- so every fallback is recorded.
 */
def labelOf = { String de, String en, String fallback, String what ->
    if (!de && !en) {
        return "{ de: ${scalar(fallback)}, en: ${scalar(fallback)} }"
    }
    if (!en) {
        todos << "${what}: no English label in 1.x; the German text was copied -- translate it"
        return "{ de: ${scalar(de)}, en: ${scalar(de)} }"
    }
    return "{ de: ${scalar(de ?: en)}, en: ${scalar(en)} }"
}

def out = new StringBuilder()
def line = { String text = "" -> out.append(text).append("\n") }

// ---------------------------------------------------------------------------------------
// Read the enums
// ---------------------------------------------------------------------------------------

def entities = entityClass.values()
def systems = systemClass.values()
def modes = modeClass.values()
def edges = edgeClass.values()
def tags = tagClass.values()
def docTypes = docTypeClass.values()

// Direction never existed as data in 1.x; it was a switch in DataNodeGenerator.
def knownDirections = [IN: "in", OUT: "out", MANUAL_IN: "in", IF_GENERATED: "none"]

def centralSystem = options["central-system"]
if (!centralSystem) {
    centralSystem = systems ? systems[0].name() : "UNKNOWN"
    todos << "centralSystem was not given, so '${centralSystem}' was assumed; " +
            "1.x hardcoded the string \"LIMS\" and it was not a DataNode.Type value"
}

// ---------------------------------------------------------------------------------------
// Write
// ---------------------------------------------------------------------------------------

line "# Domain definition imported from a compiled GenreLab 1.x build."
line "#"
line "# Generated by tools/import-domain.groovy by reading the 1.x enums (DataEntity,"
line "# DataNode.Type, DataEdge, Tag, DataNode.TransferMode, Documentation.DocType). Labels,"
line "# colours, the entity hierarchy and the default edges all came out of their fields."
line "#"
line "# Review it before use. Anything the enums could not supply is marked TODO below."
line()
line "id: ${scalar(domainId)}"
line "schemaVersion: 1"
line "note: __NOTE__"
todos << "the domain label is the id; give it a readable name"
line "label: ${labelOf(null, null, domainId, 'the domain')}"
line()
line "languages: [de, en]"
line "defaultLanguage: de"
line()
line "# The system this catalog documents. IN and OUT are relative to it."
line "centralSystem: ${centralSystem}"
line()

line "# ---------------------------------------------------------------------------------"
line "# Entities   (1.x: enum DataEntity -- descriptionGerman, descriptionEnglish,"
line "#             parentReference)"
line "# ---------------------------------------------------------------------------------"
line "entities:"
entities.each { e ->
    line "  - id: ${e.name()}"
    line "    label: ${labelOf(e.descriptionGerman, e.descriptionEnglish, e.name(), "entity ${e.name()}")}"
    def parents = (e.parentReference ?: []).findAll { it != null }.collect { it.name() }
    if (parents) {
        line "    parents: [${parents.join(', ')}]"
    }
}
line()

line "# ---------------------------------------------------------------------------------"
line "# Transfer modes   (1.x: enum DataNode.TransferMode -- a bare enum. Direction lived in"
line "#                   DataNodeGenerator.arrowByTransferMode, not in the data.)"
line "# ---------------------------------------------------------------------------------"
line "transferModes:"
modes.each { m ->
    def id = m.name()
    def direction = knownDirections[id]
    if (!direction) {
        direction = "none"
        todos << "transfer mode ${id}: 1.x carried no direction for it; 'none' was written"
    }
    def fromBundle = messages.getProperty(id)
    line "  - id: ${id}"
    line "    label: ${labelOf(fromBundle, null, id, "transfer mode ${id}")}"
    line "    direction: ${direction}"
}
line()

line "# ---------------------------------------------------------------------------------"
line "# Edge types   (1.x: enum DataEdge -- descriptionGerman, descriptionEnglish)"
line "# ---------------------------------------------------------------------------------"
line "edgeTypes:"
edges.each { edge ->
    // 1.x gave NONE empty descriptions so arrow captions came out blank; an empty label
    // fails rule D5, so it gets a real one and renderers decide whether to draw it.
    def de = edge.descriptionGerman
    def en = edge.descriptionEnglish
    if (!de && !en) {
        todos << "edge type ${edge.name()}: 1.x had no description; the id was used as the label"
    }
    line "  - id: ${edge.name()}"
    line "    label: ${labelOf(de, en, edge.name(), "edge type ${edge.name()}")}"
}
line()

line "# ---------------------------------------------------------------------------------"
line "# Systems   (1.x: enum DataNode.Type -- displayName, color, defaultFrom/To/"
line "#            ManualIn/IfGenerated)"
line "# ---------------------------------------------------------------------------------"
line "systems:"
systems.each { sys ->
    def id = sys.name()
    def fromBundle = messages.getProperty(id)
    def display = sys.displayName
    if (fromBundle && display && fromBundle != display) {
        todos << "system ${id}: DataNode.Type said '${display}' but the message bundle said " +
                "'${fromBundle}'; the enum won"
    }
    line "  - id: ${id}"
    line "    label: ${labelOf(display, null, id, "system ${id}")}"
    line "    color: ${scalar(toHex(sys.color as String, id))}"
    line "    defaultEdges:"
    modes.each { m ->
        def edge = sys.defaultEdge(m)
        if (edge != null) {
            line "      ${m.name()}: ${edge.name()}"
        }
    }
}
line()

line "# ---------------------------------------------------------------------------------"
line "# Tags   (1.x: enum Tag -- emoji, displayNames)"
line "# ---------------------------------------------------------------------------------"
line "tags:"
tags.each { tag ->
    def id = tag.name()
    def names = tag.displayNames ?: [:]
    def de = names["de"]
    def en = names["en"]
    if (!de && !en) {
        todos << "tag ${id}: 1.x had no display name, so the UI printed the id; it was kept"
    }
    line "  - id: ${id}"
    line "    label: ${labelOf(de, en, id, "tag ${id}")}"
    // 1.x stored PlantUML markup like <:test_tube:>; the 2.x field is a literal glyph, and
    // the markup would render as text, so it is dropped with a note rather than copied.
    def emoji = tag.emoji
    if (emoji) {
        todos << "tag ${id}: 1.x icon was PlantUML markup '${emoji}'; replace it with the glyph"
        line "    # TODO icon: 1.x had ${emoji} -- put the literal character here"
    }
}
line()

line "# ---------------------------------------------------------------------------------"
line "# Documentation types   (1.x: Documentation.DocType -- emoji, icon; labels came from"
line "#                        the message bundle)"
line "# ---------------------------------------------------------------------------------"
line "docTypes:"
docTypes.eachWithIndex { docType, index ->
    def id = docType.name()
    def fromBundle = messages.getProperty(id)
    if (!fromBundle) {
        todos << "doc type ${id}: no label in the message bundle; the id was used"
    }
    line "  - id: ${id}"
    line "    label: ${labelOf(fromBundle, null, id, "doc type ${id}")}"
    line "    order: ${index}"
}

def note = [
        "Imported from a compiled GenreLab 1.x build by tools/import-domain.groovy, which read the " +
                "1.x enums (DataEntity, DataNode.Type, DataEdge, Tag, DataNode.TransferMode, " +
                "Documentation.DocType). Labels, colours, the entity hierarchy and the default edges " +
                "all came out of their fields. Review it before use."]
if (todos) {
    note << "TODO -- things the 1.x enums could not supply:"
    note << todos.collect { "- ${it}" }.join("\n")
}
def noteBlock = "|-\n" + note.join("\n\n").readLines().collect { it.isEmpty() ? "" : "  ${it}" }.join("\n")
def text = out.toString().readLines()
        .findAll { !it.trim().startsWith("#") }
        .collect { it == "note: __NOTE__" ? "note: ${noteBlock}" : it }
        .join("\n") + "\n"

def target = new File(outPath as String)
if (target.parentFile) {
    target.parentFile.mkdirs()
}
target.text = text

System.err.println("wrote ${target} -- ${entities.size()} entities, ${systems.size()} systems, " +
        "${edges.size()} edge types, ${tags.size()} tags, ${modes.size()} transfer modes, " +
        "${docTypes.size()} doc types")
if (todos) {
    System.err.println("${todos.size()} thing(s) need a look; they are listed in the domain's note")
}
System.err.println("next: ./gradlew :model:run --args=\"migrate <metaData.json> " +
        "<out.catalog.json> ${domainId}\"")
