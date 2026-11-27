package org.genrelab.model

import org.genrelab.frontend.FrontendConstants

enum Tag {
    LIQUID("<:test_tube:>"),
    TISSUE("<:microscope:>"),
    CORE("", "Keine Messprofile", "No labor profiles"),
    STUDIE_Y(""),
    MIN_LIMS("", "Minimaler LIMS-Import Datensatz", "Minimum LIMS data set")

    String emoji
    Map<String, String> displayNames

    Tag(String emoji) {
        this(emoji, null, null)
    }

    Tag(String emoji, String displayNameDe, String displayNameEn) {
        displayNames = [:]
        this.emoji = emoji

        displayNames[FrontendConstants.LANG_DE] = displayNameDe
        displayNames[FrontendConstants.LANG_EN] = displayNameEn
    }

    static BigInteger bits(Collection<Tag> tagSelection) {
        BigInteger bits = 0
        values().eachWithIndex{ Tag tag, int i ->
            bits |= (tagSelection.contains(tag) ? 1 : 0) << i
        }

        return bits
    }

    String getDisplayName(String lang) {
        return displayNames[lang] ?: name()
    }
}