package org.genrelab.model

import groovy.util.logging.Slf4j

@Slf4j
class Documentation {

    String lang
    List<DocItem> docItems

    enum DocType {
        DESC_SHORT("<:information_source:>", "<&info>"),
        DESC("<:page_facing_up:>", "<&list>"),
        NOTE("<:grey_exclamation:>", "<&warning>")

        final String emoji
        final String icon

        DocType(String emoji, String icon) {
            this.emoji = emoji
            this.icon = icon
        }
    }

    static class DocItem {
        DocType type
        String value
        DataEntity reference
        List<Tag> tags
    }

    static Documentation fromJsonParseObject(def parseObject) {
        assert parseObject
        assert parseObject.lang

        Documentation doc = new Documentation(lang: parseObject.lang, docItems: [])
        parseObject.docItems?.each { def docItemRaw ->
            assert docItemRaw.type
            assert docItemRaw.value

            DocItem docItem = new DocItem(
                    type: docItemRaw.type as DocType,
                    value: docItemRaw.value as String,
                    reference: docItemRaw.reference ?: null as DataEntity,
                    tags: [])

            docItemRaw.tags?.each { def tag ->
                log.info("Adding ${tag} to docItem ${docItem.value}")
                docItem.tags.add(Tag.valueOf(tag.toString()))
            }

            doc.docItems.add(docItem)
        }

        return doc
    }
}
