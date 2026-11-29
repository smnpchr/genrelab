package org.genrelab.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The domain file is written by the tool, from text people type into the editor. Whatever
 * they type must come back exactly as typed -- or be refused before anything is written,
 * never land as a file that no longer loads.
 */
class DomainStoreTest {

    /** Strings YAML is known to read as something else, or to mangle, when written plainly. */
    private static final List<String> AWKWARD = List.of(
            "no", "No", "off", "yes", "on", "true", "false", "null", "~", "y", "n",
            ".inf", "-.inf", "+.inf", ".Inf", ".INF", ".nan", ".NaN",
            "1", "007", "1.0", "1e3", "0x1F", "0o17", "1_000", "12:30", "1:20:30", "2024-01-01", "2024-01-01T10:00:00",
            "# not a comment", "- not a list", "? not a key", "a: b", "a #b", "---", "...",
            "'quoted'", "\"double\"", "{flow}", "[seq]", "@at", "`tick`", "&anchor", "*alias", "!tag", "%percent", "|", ">",
            "  leading spaces", "trailing spaces  ", "tab\there", "line\nbreak", "\nleading newline",
            "trailing newline\n", "paragraphs\n\nwith a gap", "  indented\n  block", "crlf\r\nline",
            "🧪 emoji", "Universitätsbiobank", "unicode   separator", "\u0085leading NEL", "\u2028leading separator");

    private static Domain withNote(String note) {
        var domain = Fixtures.validDomain();
        return new Domain(domain.id(), domain.schemaVersion(), domain.label(), note, domain.languages(),
                domain.defaultLanguage(), domain.centralSystem(), domain.entities(), domain.transferModes(),
                domain.edgeTypes(), domain.systems(), domain.tags(), domain.docTypes());
    }

    private static Domain withTagIcon(String icon) {
        var domain = Fixtures.validDomain();
        var tags = new ArrayList<>(domain.tags());
        var first = tags.get(0);
        tags.set(0, new Domain.TagDef(first.id(), new Localized(Map.of("de", icon, "en", icon)), icon,
                first.description(), icon));
        return new Domain(domain.id(), domain.schemaVersion(), domain.label(), domain.note(), domain.languages(),
                domain.defaultLanguage(), domain.centralSystem(), domain.entities(), domain.transferModes(),
                domain.edgeTypes(), domain.systems(), tags, domain.docTypes());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"x.domain.yaml", "x.domain.json"})
    @DisplayName("awkward text in notes, labels and icons comes back exactly, or is refused unwritten")
    void awkwardTextRoundTrips(String name, @TempDir Path dir) throws Exception {
        var file = dir.resolve(name);
        var refused = new ArrayList<String>();
        for (var text : AWKWARD) {
            for (var domain : List.of(withNote(text), withTagIcon(text))) {
                Files.deleteIfExists(file);
                try {
                    DomainStore.write(file, domain, null);
                } catch (DomainStore.UnwritableException unwritable) {
                    assertTrue(Files.notExists(file), "a refused write leaves nothing behind: " + text);
                    refused.add(text);
                    continue;
                }
                assertEquals(domain, DataDirectory.loadDomain(file), "read back: " + text.replace("\n", "\\n"));
                assertEquals(Files.readString(file), DomainStore.toText(DataDirectory.loadDomain(file), file),
                        "stable: " + text.replace("\n", "\\n"));
            }
        }
        // Refusing is the safety net, not the plan: every ordinary string above is written.
        // Only a leading invisible line-break character, which YAML reads as a line break
        // wherever it is not escaped, is refused -- never written as something else.
        var invisible = java.util.Set.of("\u0085leading NEL", "\u2028leading separator");
        assertTrue(invisible.containsAll(refused), "refused: " + refused);
    }

    @Test
    @DisplayName("a blank note is no note, so an emptied text box and an absent field are equal")
    void blankNoteIsNone() {
        assertNull(withNote("").note());
        assertNull(withNote("   ").note());
        assertEquals(Fixtures.validDomain(), withNote(""));
    }

    @Test
    @DisplayName("comments are found, and a '#' line inside a note's text is not one")
    void findsComments() {
        var text = """
                # a real comment
                id: X
                note: |-
                  # a heading inside the note
                  more text
                label:  # trailing comment
                  de: x
                """;
        assertEquals(List.of("a real comment", "trailing comment"), DomainStore.comments(text));
    }
}
