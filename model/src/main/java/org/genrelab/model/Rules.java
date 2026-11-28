package org.genrelab.model;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The rule catalogue.
 *
 * <p><strong>Codes are permanent.</strong> They appear in tests, in CI output and in commit
 * messages. Add new codes freely; never renumber or reuse one. Retire a rule by leaving its
 * entry here with a note rather than deleting it.
 */
public final class Rules {

    private static final Map<String, String> TEXT = new LinkedHashMap<>();

    static {
        // Domain rules.
        TEXT.put("D1", "concept ids must be unique within their kind");
        TEXT.put("D2", "entity parent references must resolve");
        TEXT.put("D3", "the entity hierarchy must be acyclic");
        TEXT.put("D4", "system defaultEdges must reference a declared transfer mode and edge type");
        TEXT.put("D5", "domain labels must cover every declared language");
        TEXT.put("D6", "defaultLanguage must be one of the declared languages");
        TEXT.put("D7", "concept ids must be UPPER_SNAKE_CASE");
        TEXT.put("D8", "system colours must be 6-digit hex");
        TEXT.put("D9", "language codes must look like 'de' or 'de-AT'");
        TEXT.put("D10", "centralSystem must reference a declared system");

        // Catalog rules.
        TEXT.put("C1", "item ids must be unique");
        TEXT.put("C2", "item entity references must resolve");
        TEXT.put("C3", "tag references must resolve");
        TEXT.put("C4", "flow references (mode, system, from, to, entities) must resolve");
        TEXT.put("C5", "a flow may only name entities the item declares");
        TEXT.put("C6", "documentation type, language and entity references must resolve");
        TEXT.put("C7", "the catalog's domain id must match the loaded domain");
        TEXT.put("C8", "item labels should cover every declared language");
        TEXT.put("C9", "an item must not have two flows for the same mode and system");
        TEXT.put("C10", "item ids must start with a letter and use only letters, digits, _ . -");
        TEXT.put("C11", "a documentation entry must have text");
        TEXT.put("C12", "an item must declare at least one entity");
        TEXT.put("C13", "a value originating outside the documented system should have an inbound flow, for each of its entities");
    }

    /** Human-readable text for a rule code, for CLI output and error messages. */
    public static String text(String code) {
        return TEXT.getOrDefault(code, "unknown rule");
    }

    public static Map<String, String> all() {
        return Map.copyOf(TEXT);
    }

    private Rules() {}
}
