package org.genrelab.web;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fixed interface wording, per language.
 *
 * <p>Domain content is localised by the domain file; this is the surrounding chrome -- column
 * headings, button labels -- which belongs to the application, not to anyone's catalog. Kept
 * as a map so templates read {@code {{chrome.t.dataFlow}}} and stay free of conditionals.
 *
 * <p>A domain declaring a language not covered here falls back to English rather than showing
 * blanks. Extending this is deliberately cheap; it is the one place to add a language.
 */
public final class Messages {

    private static final Map<String, Map<String, String>> BY_LANG = Map.of(
            "de", build(
                    "search", "Attribute durchsuchen",
                    "searchButton", "Suchen",
                    "clearFilters", "Alle Filter zurücksetzen",
                    "attributes", "Attribute",
                    "jumpTo", "Springen zu Entität",
                    "toTop", "Nach oben",
                    "of", "von",
                    "nothingMatches", "Zu diesen Filtern passt nichts.",
                    "dataFlow", "Datenfluss",
                    "transfer", "Transfer",
                    "system", "System",
                    "from", "Von",
                    "to", "Nach",
                    "entities", "Entitäten",
                    "entitiesHeading", "Entitäten",
                    "systemsHeading", "Systeme",
                    "tagsHeading", "Tags",
                    "transferModesHeading", "Transferarten",
                    "edgeTypesHeading", "Schnittstellenarten",
                    "docTypesHeading", "Dokumentationsarten",
                    "inbound", "Eingehend",
                    "outbound", "Ausgehend",
                    "notes", "Notizen",
                    "alsoKnownAs", "auch bekannt als",
                    "all", "alle",
                    "manualEntry", "manuell",
                    "documentedSystem", "dokumentiertes System",
                    "declaredInDomain", "Alles hier ist in der Domänendatei deklariert, nicht im Code.",
                    "documentedFor", "Attribute sind dokumentiert für",
                    "notFound", "Nicht gefunden",
                    "nothingHereFor", "Hier gibt es nichts für",
                    "backToList", "Zurück zur Attributliste",
                    "errorsInData", "Fehler in den geladenen Daten",
                    "diagrams", "Diagramme",
                    "diagram.wbs", "Struktur",
                    "diagram.mindmap", "Mindmap",
                    "diagram.json", "JSON",
                    "navAttributes", "Attribute",
                    "navFlow", "Datenfluss",
                    "viewWeb", "Web",
                    "viewDiagram", "Diagramm",
                    "viewHeading", "Darstellung",
                    "noFlows", "Für diese Auswahl gibt es keine Datenflüsse.",
                    "flowWebIntro", "Woher die Attribute kommen und wohin sie gehen. Die Transferarten stehen an den Verbindungen. Eine Entität aufklappen, um ihre Attribute zu sehen. ● markiert, wo ein Wert entsteht.",
                    "originHere", "Entsteht hier",
                    "noEntity", "Ohne Entität",
                    "navModel", "Modell",
                    "diagramStyle", "Darstellung",
                    "allEntities", "Alle",
                    "highlight", "Einfärben nach System",
                    "highlightHint", "Ein Quadrat je System, das ein Attribut erreicht.",
                    "clearHighlight", "Einfärbung aufheben",
                    "pickSystems", "Wählen Sie ein oder mehrere Systeme aus. Das Diagramm zeigt dann, welche Attribute zwischen dem dokumentierten System und diesen Systemen fließen.",
                    "clearSystems", "Auswahl aufheben",
                    "nothingToDraw", "Zu dieser Auswahl gibt es nichts zu zeichnen.",
                    "diagramFailed", "Das Diagramm konnte nicht erzeugt werden. Details stehen im Log.",
                    "downloadSvg", "SVG",
                    "showSource", "PlantUML-Quelltext",
                    "bulk", "Mehrfachzuweisung",
                    "applyTo", "Anwenden auf",
                    "selected", "ausgewählte",
                    "allMatching", "alle {n} der aktuellen Auswahl",
                    "bulkApplied", "{n} Attribut(e) geändert.",
                    "nothingSelected", "Nichts ausgewählt.",
                    "documentation", "Dokumentation",
                    "edit", "Bearbeiten",
                    "newAttribute", "Neues Attribut",
                    "save", "Speichern",
                    "cancel", "Abbrechen",
                    "delete", "Löschen",
                    "add", "Hinzufügen",
                    "identifier", "Kennung",
                    "label", "Bezeichnung",
                    "aliases", "Aliasse",
                    "aliasesHint", "durch Komma getrennt",
                    "saved", "Gespeichert.",
                    "deleted", "Attribut gelöscht.",
                    "readOnly", "Dieser Server ist schreibgeschützt. Start mit --writable zum Bearbeiten.",
                    "conflict", "Die Datei wurde zwischenzeitlich geändert. Bitte neu laden.",
                    "invalid", "Nicht gespeichert: die Änderung verletzt folgende Regeln.",
                    "wildcardHint", "Ein hier hinzugefügter Datenfluss gilt für alle Entitäten des Attributs.",
                    "findingsTitle", "Fehler in den geladenen Daten",
                    "findingsIntro", "Fehler verhindern, dass die Daten funktionieren, und blockieren das Speichern.",
                    "noFindings", "Die geladenen Daten enthalten keine Fehler.",
                    "errorsHeading", "Fehler",
                    "ruleHeading", "Regel",
                    "attributeHeading", "Attribut",
                    "findingHeading", "Befund",
                    "showFindings", "anzeigen",
                    "language", "Sprache",
                    "docType", "Art",
                    "entityOptional", "Entität (optional)",
                    "text", "Text",
                    "systemDefault", "Vorgabe des Systems",
                    "deleteAttribute", "Attribut löschen",
                    "deleteHint", "Entfernt das Attribut mit seiner Dokumentation und seinen Datenflüssen aus dem Katalog.",
                    "deleteConfirm", "Dieses Attribut wirklich löschen?",
                    "editDomain", "Domäne bearbeiten",
                    "newDefinition", "Neu",
                    "fieldIdHint", "GROSSBUCHSTABEN_MIT_UNTERSTRICH. Nach dem Anlegen nicht mehr änderbar: der Katalog verweist darauf.",
                    "fieldDescription", "Beschreibung",
                    "fieldParents", "Übergeordnete Entitäten",
                    "fieldParentsHint", "Ohne Auswahl ist die Entität eine Wurzel mit eigenem Diagramm.",
                    "fieldDirection", "Richtung",
                    "dirIn", "eingehend",
                    "dirOut", "ausgehend",
                    "dirNone", "ungerichtet",
                    "fieldOrigin", "Entstehung statt Übertragung",
                    "fieldOriginHint", "Der Wert entsteht im genannten System (Eingabe, Berechnung), statt dorthin übertragen zu werden.",
                    "fieldColor", "Farbe",
                    "fieldDefaultEdge", "Standard-Schnittstelle",
                    "fieldIcon", "Symbol",
                    "fieldIconHint", "Ein Zeichen oder Emoji, z. B. 🧪",
                    "fieldOrder", "Reihenfolge",
                    "fieldLanguages", "Sprachen",
                    "fieldLanguagesHint", "Sprachkürzel, durch Komma getrennt, z. B. de, en",
                    "fieldDefaultLanguage", "Standardsprache",
                    "fieldNote", "Anmerkung",
                    "fieldNoteHint", "Für Pflegende: warum es das gibt, was noch offen ist. Steht auf der Modellseite.",
                    "noneOption", "—",
                    "deleteDefinition", "Löschen",
                    "deleteDefinitionHint", "Entfernt die Definition aus der Domäne. Wird sie noch verwendet, wird nicht gespeichert und die Verwendungen werden genannt.",
                    "deleteDefinitionConfirm", "Diese Definition wirklich löschen?",
                    "definitionDeleted", "Definition gelöscht.",
                    "domainHasComments", "Nicht gespeichert: Die Domänendatei enthält noch Kommentare, die beim Speichern verloren gingen. Bitte in Anmerkungen (note) übernehmen oder ./gradlew :model:run --args=\"format <datei> --force\" ausführen.",
                    "domainUnwritable", "Nicht gespeichert: Ein Text lässt sich nicht unverändert in der Domänendatei speichern."),
            "en", build(
                    "search", "Search attributes",
                    "searchButton", "Search",
                    "clearFilters", "Clear all filters",
                    "attributes", "attributes",
                    "jumpTo", "Jump to entity",
                    "toTop", "Back to top",
                    "of", "of",
                    "nothingMatches", "Nothing matches these filters.",
                    "dataFlow", "Data flow",
                    "transfer", "Transfer",
                    "system", "System",
                    "from", "From",
                    "to", "To",
                    "entities", "Entities",
                    "entitiesHeading", "Entities",
                    "systemsHeading", "Systems",
                    "tagsHeading", "Tags",
                    "transferModesHeading", "Transfer modes",
                    "edgeTypesHeading", "Interface kinds",
                    "docTypesHeading", "Documentation types",
                    "inbound", "Inbound",
                    "outbound", "Outbound",
                    "notes", "Notes",
                    "alsoKnownAs", "also known as",
                    "all", "all",
                    "manualEntry", "manual",
                    "documentedSystem", "documented system",
                    "declaredInDomain", "Everything here is declared in the domain file, not in code.",
                    "documentedFor", "attributes are documented for",
                    "notFound", "Not found",
                    "nothingHereFor", "Nothing here for",
                    "backToList", "Back to the attribute list",
                    "errorsInData", "error(s) in the loaded data",
                    "diagrams", "Diagrams",
                    "diagram.wbs", "Structure",
                    "diagram.mindmap", "Mind map",
                    "diagram.json", "JSON",
                    "navAttributes", "Attributes",
                    "navFlow", "Data flow",
                    "viewWeb", "Web",
                    "viewDiagram", "Diagram",
                    "viewHeading", "View",
                    "noFlows", "No data flows match this selection.",
                    "flowWebIntro", "Where the attributes come from and where they go. The transfer modes are on the connections. Open an entity to see its attributes. ● marks where a value comes into existence.",
                    "originHere", "Originates here",
                    "noEntity", "No entity",
                    "navModel", "Model",
                    "diagramStyle", "Style",
                    "allEntities", "All",
                    "highlight", "Colour by system",
                    "highlightHint", "One square per system an attribute reaches.",
                    "clearHighlight", "Clear colouring",
                    "pickSystems", "Pick one or more systems. The diagram then shows which attributes move between the documented system and those systems.",
                    "clearSystems", "Clear selection",
                    "nothingToDraw", "Nothing to draw for this selection.",
                    "diagramFailed", "The diagram could not be generated. Details are in the log.",
                    "downloadSvg", "SVG",
                    "showSource", "PlantUML source",
                    "bulk", "Bulk assignment",
                    "applyTo", "Apply to",
                    "selected", "ticked",
                    "allMatching", "all {n} matching the filter",
                    "bulkApplied", "{n} attribute(s) changed.",
                    "nothingSelected", "Nothing was selected.",
                    "documentation", "Documentation",
                    "edit", "Edit",
                    "newAttribute", "New attribute",
                    "save", "Save",
                    "cancel", "Cancel",
                    "delete", "Delete",
                    "add", "Add",
                    "identifier", "Identifier",
                    "label", "Label",
                    "aliases", "Aliases",
                    "aliasesHint", "comma separated",
                    "saved", "Saved.",
                    "deleted", "Attribute deleted.",
                    "readOnly", "This server is read-only. Start it with --writable to edit.",
                    "conflict", "The file changed in the meantime. Please reload.",
                    "invalid", "Not saved: the change would break these rules.",
                    "wildcardHint", "A flow added here applies to every entity the attribute declares.",
                    "findingsTitle", "Errors in the loaded data",
                    "findingsIntro", "Errors mean the data cannot work, and block saving.",
                    "noFindings", "The loaded data has no errors.",
                    "errorsHeading", "Errors",
                    "ruleHeading", "Rule",
                    "attributeHeading", "Attribute",
                    "findingHeading", "Finding",
                    "showFindings", "show",
                    "language", "Language",
                    "docType", "Type",
                    "entityOptional", "Entity (optional)",
                    "text", "Text",
                    "systemDefault", "System default",
                    "deleteAttribute", "Delete attribute",
                    "deleteHint", "Removes the attribute, with its documentation and data flows, from the catalog.",
                    "deleteConfirm", "Really delete this attribute?",
                    "editDomain", "Edit domain",
                    "newDefinition", "New",
                    "fieldIdHint", "UPPER_SNAKE_CASE. Cannot be changed once created: the catalog refers to it.",
                    "fieldDescription", "Description",
                    "fieldParents", "Parent entities",
                    "fieldParentsHint", "With none ticked the entity is a root with its own diagram.",
                    "fieldDirection", "Direction",
                    "dirIn", "inbound",
                    "dirOut", "outbound",
                    "dirNone", "undirected",
                    "fieldOrigin", "Origin rather than transfer",
                    "fieldOriginHint", "The value comes into existence in the named system (typed in, computed) rather than being transferred to it.",
                    "fieldColor", "Colour",
                    "fieldDefaultEdge", "Default interface",
                    "fieldIcon", "Icon",
                    "fieldIconHint", "One character or emoji, e.g. 🧪",
                    "fieldOrder", "Order",
                    "fieldLanguages", "Languages",
                    "fieldLanguagesHint", "Language codes, comma separated, e.g. de, en",
                    "fieldDefaultLanguage", "Default language",
                    "fieldNote", "Note",
                    "fieldNoteHint", "For maintainers: why it exists, what is still open. Shown on the model page.",
                    "noneOption", "—",
                    "deleteDefinition", "Delete",
                    "deleteDefinitionHint", "Removes the definition from the domain. If anything still uses it, nothing is saved and the uses are listed.",
                    "deleteDefinitionConfirm", "Really delete this definition?",
                    "definitionDeleted", "Definition deleted.",
                    "domainHasComments", "Not saved: the domain file still has comments, which saving would drop. Move them into notes, or run ./gradlew :model:run --args=\"format <file> --force\".",
                    "domainUnwritable", "Not saved: some text cannot be stored unchanged in the domain file."));

    /**
     * Wording for a language: the English set with that language's overrides applied.
     *
     * <p>Layered rather than independent so a key added to one language cannot be missing
     * from another -- a null from this map reaches a template as a blank or, worse, an NPE in
     * code that formats it. English is the base because it is the one set that is complete.
     */
    public static Map<String, String> forLang(String lang) {
        return COMPLETE.getOrDefault(lang, COMPLETE.get("en"));
    }

    /** The declared languages, for tests and for anyone adding one. */
    public static java.util.Set<String> languages() {
        return COMPLETE.keySet();
    }

    /** English first, then each language layered over it; see {@link #forLang}. */
    private static final Map<String, Map<String, String>> COMPLETE = complete();

    private static Map<String, Map<String, String>> complete() {
        var english = BY_LANG.get("en");
        var out = new LinkedHashMap<String, Map<String, String>>();
        BY_LANG.forEach((lang, overrides) -> {
            var merged = new LinkedHashMap<>(english);
            merged.putAll(overrides);
            out.put(lang, Map.copyOf(merged));
        });
        return Map.copyOf(out);
    }

    private static Map<String, String> build(String... pairs) {
        var map = new LinkedHashMap<String, String>();
        for (var i = 0; i < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return Map.copyOf(map);
    }

    private Messages() {}
}
