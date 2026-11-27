package org.genrelab.frontend

import org.genrelab.util.MessageResources

enum ServletType {

    MAIN("index"), DATA_NODE("node"), TAG("tag"), DOC_NODE("doc")

    String targetRef

    ServletType(String targetRef) {
        this.targetRef = targetRef
    }

    String getTargetRef() {
        return "${targetRef}?"
    }

    String getDisplayName(String lang) {
        return getDisplayName(Locale.forLanguageTag(lang))
    }

    String getDisplayName(Locale locale) {
        return MessageResources.get("servletType.${name()}", locale)
    }
}