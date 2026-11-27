package org.genrelab.util

class UnescapeHTML {

    /* very incomplete atm */
    static def isoLatin1HexEncodingMap = [
            "+": " ",
            "%20": " ",
            "%21": "!",
            "%22": "\"",
            "%23": "#",
            "%24": "\$",
            "%25": "%",
            "%26": "&",
            "%27": "'",
            "%28": "(",
            "%29": ")",
            "%2A": "*",
            "%2B": "+",
            "%2C": ",",
            "%2D": "-",
            "%2E": ".",
            "%2F": "/",
            "%2B": "+",
            "%E4": "ä",
            "%F6": "ö",
            "%FC": "ü",
            "%C4": "Ä",
            "%D6": "Ö",
            "%DC": "Ü",
            "%DF": "ß",
            "%3A": ":",
            "%3B": ";",
            "%3C": "<",
            "%3D": "=",
            "%3E": ">",
            "%3F": "?",
            "%40": "@",
            "%5B": "[",
            "%5C": "\\",
            "%5D": "]",
            "%5E": "^",
            "%5F": "_",
            "%60": "`",
            "%7B": "{",
            "%7C": "|",
            "%7D": "}"
    ]

    static String unescapeHTML(String escapeString) {
        return escapeString.replace(isoLatin1HexEncodingMap)
    }
}
