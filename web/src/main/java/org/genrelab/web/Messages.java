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
                    "warningsInData", "Warnung(en) in den geladenen Daten",
                    "diagrams", "Diagramme",
                    "diagram.wbs", "Struktur",
                    "diagram.mindmap", "Mindmap",
                    "diagram.json", "JSON",
                    "diagram.flow", "Datenfluss",
                    "highlight", "Einfärben",
                    "clearHighlight", "Einfärbung aufheben",
                    "nothingToDraw", "Zu dieser Auswahl gibt es nichts zu zeichnen.",
                    "diagramFailed", "Das Diagramm konnte nicht erzeugt werden. Details stehen im Log.",
                    "downloadSvg", "SVG",
                    "showSource", "PlantUML-Quelltext",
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
                    "wildcardHint", "leer = alle Entitäten des Attributs"),
            "en", build(
                    "search", "Search attributes",
                    "searchButton", "Search",
                    "clearFilters", "Clear all filters",
                    "attributes", "attributes",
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
                    "warningsInData", "warning(s) in the loaded data"));

    public static Map<String, String> forLang(String lang) {
        return BY_LANG.getOrDefault(lang, BY_LANG.get("en"));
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
