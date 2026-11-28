package org.genrelab.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Interface wording.
 *
 * <p>These exist because the English set silently fell 34 keys behind the German one between
 * stages 2 and 4: every string added for diagrams, editing and bulk assignment went into
 * German only. Nothing failed -- the lookups returned null, so an English page rendered those
 * labels blank, and one of them reached code that formatted it and threw. A map of strings is
 * exactly the kind of thing no compiler checks, so it gets checked here.
 */
class MessagesTest {

    @Test
    @DisplayName("every language defines exactly the same keys")
    void languagesAgreeOnKeys() {
        var english = Messages.forLang("en").keySet();
        for (var lang : Messages.languages()) {
            assertEquals(english, Messages.forLang(lang).keySet(), "language '" + lang + "'");
        }
    }

    @Test
    @DisplayName("no message is null or blank in any language")
    void noBlanks() {
        for (var lang : Messages.languages()) {
            Messages.forLang(lang).forEach((key, value) -> {
                assertNotNull(value, lang + "." + key);
                assertFalse(value.isBlank(), lang + "." + key);
            });
        }
    }

    @Test
    @DisplayName("an undeclared language falls back to English rather than to nothing")
    void unknownLanguageFallsBack() {
        assertEquals(Messages.forLang("en"), Messages.forLang("fr"));
    }

    @Test
    @DisplayName("German is actually translated, not a copy of English")
    void germanIsTranslated() {
        var en = Messages.forLang("en");
        var de = Messages.forLang("de");
        var shared = de.entrySet().stream().filter(e -> e.getValue().equals(en.get(e.getKey()))).count();

        // A few are legitimately identical ("JSON", "SVG", "Tags"); most should differ.
        assertTrue(shared < de.size() / 3, shared + " of " + de.size() + " German strings equal the English");
    }

    @Test
    @DisplayName("placeholders survive translation, or a count goes missing at runtime")
    void placeholdersAreKept() {
        for (var key : List.of("allMatching", "bulkApplied")) {
            for (var lang : Messages.languages()) {
                assertTrue(Messages.forLang(lang).get(key).contains("{n}"), lang + "." + key);
            }
        }
    }
}
